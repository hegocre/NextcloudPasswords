package com.hegocre.nextcloudpasswords.services.autofill

import android.app.PendingIntent
import android.app.assist.AssistStructure
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Parcelable
import android.service.autofill.Dataset
import android.view.View
import android.view.autofill.AutofillId
import android.view.autofill.AutofillValue
import android.widget.inline.InlinePresentationSpec
import androidx.annotation.RequiresApi
import com.hegocre.nextcloudpasswords.R
import kotlinx.parcelize.Parcelize
import org.json.JSONObject
import java.util.UUID
import java.util.Locale

@RequiresApi(30)
@Parcelize
internal class ProfileTarget(
    val id: AutofillId, val field: ProfileAutofillField, val limit: Int,
    val monthInput: Boolean, val options: List<String>?
) : Parcelable {
    fun resolve(profile: LocalProfile): AutofillValue? {
        val value = profile.value(field, limit, monthInput) ?: return null
        if (options == null) return AutofillValue.forText(value)
        val candidates = mutableListOf(value)
        when (field) {
            ProfileAutofillField.CARD_MONTH -> candidates.add(value.trimStart('0'))
            ProfileAutofillField.CARD_YEAR -> candidates.add(value.takeLast(2))
            ProfileAutofillField.COUNTRY_CODE, ProfileAutofillField.COUNTRY -> {
                val code = profile.value(ProfileAutofillField.COUNTRY_CODE) ?: return null
                candidates.addAll(listOf(code, Locale("", code).displayCountry, Locale("", code).getDisplayCountry(Locale.ENGLISH)))
            }
            else -> Unit
        }
        for (candidate in candidates) {
            val i = options.indexOfFirst { it.trim().equals(candidate, true) }
            if (i >= 0) return AutofillValue.forList(i)
        }
        return null
    }
}

@RequiresApi(30)
@Parcelize
internal class ProfileForm(val host: String, val targets: List<ProfileTarget>) : Parcelable {
    val card get() = targets.first().field.card
    val title get() = if (card) R.string.profile_card else R.string.profile_address

    fun suggestion(context: Context, spec: InlinePresentationSpec?): Dataset {
        val intent = Intent(context, ProfileActivity::class.java)
            .setAction(UUID.randomUUID().toString()).putExtra("form", this)
        val pending = PendingIntent.getActivity(context, 0, intent,
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_ONE_SHOT)
        return Dataset.Builder().apply {
            targets.forEach { target ->
                AutofillHelper.addProfileSuggestion(this, context, target.id, spec, context.getString(title))
            }
            setAuthentication(pending.intentSender)
        }.build()
    }

    fun values(profile: LocalProfile) = targets.mapNotNull { target ->
        target.resolve(profile)?.let { target to it }
    }

    @Suppress("DEPRECATION")
    fun result(context: Context, profile: LocalProfile): Dataset {
        val menu = AutofillHelper.buildMenuPresentation(context, context.getString(title))
        return Dataset.Builder(menu).apply {
            values(profile).forEach { (target, value) -> setValue(target.id, value) }
        }.build()
    }

    companion object {
        private fun trusted(context: Context, pkg: String): Boolean {
            val apps = context.assets.open("passkey_browsers.json").bufferedReader().use {
                JSONObject(it.readText()).getJSONArray("apps")
            }
            for (i in 0 until apps.length()) {
                val info = apps.getJSONObject(i).getJSONObject("info")
                if (info.getString("package_name") != pkg) continue
                val signatures = info.getJSONArray("signatures")
                for (j in 0 until signatures.length()) {
                    val sig = signatures.getJSONObject(j)
                    if (sig.getString("build") != "release") continue
                    val digest = sig.getString("cert_fingerprint_sha256").split(":")
                        .map { it.toInt(16).toByte() }.toByteArray()
                    if (context.packageManager.hasSigningCertificate(pkg, digest, PackageManager.CERT_INPUT_SHA256)) return true
                }
            }
            return false
        }

        // Each Chromium form has a separate virtual subtree. Never merge across contexts,
        // windows, frames, autocomplete sections, billing/shipping, or card/contact data.
        fun collect(context: Context, structure: AssistStructure,
                    submitted: MutableMap<AutofillId, AutofillValue>? = null): List<ProfileForm> {
            val pkg = structure.activityComponent.packageName
            if (pkg == context.packageName) return emptyList()
            val browser = trusted(context, pkg)
            val forms = mutableListOf<ProfileForm>()
            fun section(root: AssistStructure.ViewNode, host: String, web: Boolean) {
                val groups = mutableMapOf<Pair<String, Boolean>, MutableList<ProfileTarget>>()
                fun add(n: AssistStructure.ViewNode) {
                    if (n.visibility != View.VISIBLE || !n.isEnabled) return
                    if (!web) {
                        if (n.webDomain != null || n.htmlInfo != null || n.className == "android.webkit.WebView") return
                        for (i in 0 until n.childCount) add(n.getChildAt(i))
                    }
                    val id = n.autofillId ?: return
                    if (n.width <= 0 || n.height <= 0 || n.inputType.isSensitiveInput()) return
                    val attrs = n.htmlInfo?.attributes?.associate { it.first to it.second }.orEmpty()
                    val (section, field) = if (web) {
                        if (attrs["visibility"] == "invisible" || attrs["type"] in setOf("password", "hidden") ||
                            n.webDomain != host || n.webScheme != "https") return
                        ProfileHints.web(n.autofillHints, attrs) ?: return
                    } else "" to (ProfileHints.android(n.autofillHints) ?: return)
                    val options = when (n.autofillType) {
                        View.AUTOFILL_TYPE_TEXT -> null
                        View.AUTOFILL_TYPE_LIST -> n.autofillOptions?.takeIf { opts ->
                            opts.size <= 600 && opts.sumOf { it.length } <= 16000
                        }?.map { it.toString() } ?: return
                        else -> return
                    }
                    val group = groups.getOrPut(section to field.card) { mutableListOf() }
                    if (group.size >= 40) return
                    group.add(ProfileTarget(id, field, attrs["maxlength"]?.toIntOrNull() ?: 0,
                        attrs["type"] == "month", options))
                    if (submitted != null) n.autofillValue?.let { submitted[id] = it }
                }
                if (web) for (i in 0 until root.childCount) add(root.getChildAt(i)) else add(root)
                for (group in groups.values) {
                    // Repeated email/phone confirmation fields can use the same value.
                    // Ambiguous repeated address or card blocks must remain independent.
                    val repeated = group.groupBy { it.field }.any { (f, items) ->
                        items.size > 1 && f != ProfileAutofillField.EMAIL && f != ProfileAutofillField.PHONE
                    }
                    if (repeated) group.forEach { forms.add(ProfileForm(host, listOf(it))) }
                    else forms.add(ProfileForm(host, group))
                }
            }
            fun visit(node: AssistStructure.ViewNode) {
                if (node.visibility != View.VISIBLE) return
                if (node.htmlInfo?.tag != "form") {
                    for (i in 0 until node.childCount) visit(node.getChildAt(i))
                    return
                }
                val host = node.webDomain ?: return
                if (node.webScheme == "https" && Regex("[a-zA-Z0-9.-]{1,253}").matches(host))
                    section(node, host, true)
            }
            for (i in 0 until structure.windowNodeCount) {
                val root = structure.getWindowNodeAt(i).rootViewNode
                if (browser) visit(root) else section(root, "App · $pkg", false)
            }
            if (com.hegocre.nextcloudpasswords.BuildConfig.DEBUG) {
                android.util.Log.d("NCPAutofillService", "Profile groups: ${forms.size}")
            }
            return forms.take(12)
        }
    }
}

private fun Int.isSensitiveInput(): Boolean {
    val type = this and (android.text.InputType.TYPE_MASK_CLASS or android.text.InputType.TYPE_MASK_VARIATION)
    return type in setOf(0x81, 0x91, 0xe1, 0x12)
}
