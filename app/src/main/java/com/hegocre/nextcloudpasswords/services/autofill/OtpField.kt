package com.hegocre.nextcloudpasswords.services.autofill

import android.app.assist.AssistStructure
import android.text.InputType
import android.view.View
import android.view.autofill.AutofillId
import androidx.annotation.RequiresApi

internal object OtpField {
    private val specific = setOf("otp", "onetimecode", "onetimepassword", "totp", "2facode",
        "smsotpcode", "verificationcode", "authenticationcode", "authenticatorcode",
        "bestätigungscode", "einmalcode", "anmeldecode", "authentifizierungscode")

    fun matches(pkg: String, labels: List<String>, numeric: Boolean, manual: Boolean): Boolean {
        val tokens = labels.map { it.trim().lowercase().replace(Regex("[ _-]"), "") }
        if (tokens.any { it.contains("password") && it != "onetimepassword" ||
                it.contains("creditcard") || it.contains("cvv") || it.contains("cvc") ||
                it.contains("postal") || it.contains("pin") }) return false
        if (tokens.any { it in specific }) return true
        // Instagram uses a generic numeric input, sometimes without a hint.
        return pkg == "com.instagram.android" && numeric &&
            ("code" in tokens || manual)
    }

    @RequiresApi(30)
    fun find(structure: AssistStructure, manual: Boolean): AutofillId? {
        val pkg = structure.activityComponent.packageName
        val ids = mutableSetOf<AutofillId>()
        fun walk(node: AssistStructure.ViewNode) {
            if (node.visibility != View.VISIBLE || node.webDomain != null || node.htmlInfo != null ||
                node.className?.endsWith("WebView") == true) return
            val numeric = node.inputType and InputType.TYPE_MASK_CLASS == InputType.TYPE_CLASS_NUMBER
            if (node.isFocused && node.isEnabled && node.autofillType == View.AUTOFILL_TYPE_TEXT &&
                node.inputType and InputType.TYPE_MASK_VARIATION != InputType.TYPE_NUMBER_VARIATION_PASSWORD &&
                matches(pkg, node.autofillHints.orEmpty().toList() +
                    listOfNotNull(node.hint, node.idEntry, node.contentDescription?.toString()), numeric, manual)) {
                node.autofillId?.let(ids::add)
            }
            repeat(node.childCount) { walk(node.getChildAt(it)) }
        }
        repeat(structure.windowNodeCount) { walk(structure.getWindowNodeAt(it).rootViewNode) }
        return ids.singleOrNull()
    }
}
