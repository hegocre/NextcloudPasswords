package com.hegocre.nextcloudpasswords.services.autofill

import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.IntentSender
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.service.autofill.FillResponse
import android.service.autofill.SaveInfo
import android.service.autofill.SaveRequest
import android.view.autofill.AutofillId
import android.view.autofill.AutofillValue
import androidx.annotation.RequiresApi
import com.hegocre.nextcloudpasswords.R
import java.util.UUID

@RequiresApi(30)
internal object ProfileSave {
    const val REVIEW = "profile_review"
    const val IDS = "profile_ids"

    fun attach(context: Context, builder: FillResponse.Builder, forms: List<ProfileForm>) {
        val targets = forms.flatMap { it.targets }
        val ids = ArrayList(targets.map { it.id }.distinct())
        val types = targets.fold(0) { type, target ->
            type or when {
                target.field.card -> SaveInfo.SAVE_DATA_TYPE_CREDIT_CARD
                target.field == ProfileAutofillField.EMAIL -> SaveInfo.SAVE_DATA_TYPE_EMAIL_ADDRESS
                else -> SaveInfo.SAVE_DATA_TYPE_ADDRESS
            }
        }
        builder.setSaveInfo(SaveInfo.Builder(types)
            .setOptionalIds(ids.toTypedArray())
            .setDescription(context.getString(R.string.profile_review))
            .setFlags(SaveInfo.FLAG_SAVE_ON_ALL_VIEWS_INVISIBLE).build())
        builder.setClientState(Bundle().apply { putParcelableArrayList(IDS, ids) })
    }

    @Suppress("DEPRECATION")
    fun review(context: Context, request: SaveRequest): IntentSender? {
        val structure = request.fillContexts.lastOrNull()?.structure ?: return null
        val allowed = request.clientState?.getParcelableArrayList<AutofillId>(IDS)?.toSet() ?: return null
        val values = mutableMapOf<AutofillId, AutofillValue>()
        val inputs = ProfileForm.collect(context, structure, values).mapNotNull { form ->
            val pairs = form.targets.mapNotNull field@{ t ->
                if (t.id !in allowed) return@field null
                val value = values[t.id] ?: return@field null
                val content = when {
                    value.isText -> value.textValue?.toString()
                    value.isList -> t.options?.getOrNull(value.listValue)
                    else -> null
                }
                content?.let { t.field to it }
            }
            ProfileInput.from(form.host, form.card, pairs)
        }
        if (inputs.isEmpty()) return null
        val token = enqueue(inputs)
        val intent = Intent(context, ProfileActivity::class.java).setAction(token).putExtra(REVIEW, token)
        return PendingIntent.getActivity(context, 0, intent,
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_ONE_SHOT).intentSender
    }

    // Only the opaque handle traverses Android's activity manager. No disk or saved-state fallback.
    private val pending = linkedMapOf<String, Pair<Long, List<ProfileInput>>>()
    private const val TTL = 60_000L
    @Synchronized fun enqueue(inputs: List<ProfileInput>): String {
        val token = UUID.randomUUID().toString()
        if (pending.size >= 4) pending.remove(pending.keys.first())
        pending[token] = SystemClock.elapsedRealtime() + TTL to inputs
        Handler(Looper.getMainLooper()).postDelayed({ consume(token) }, TTL)
        return token
    }
    @Synchronized fun consume(token: String) = pending.remove(token)
        ?.takeIf { it.first > SystemClock.elapsedRealtime() }?.second
}
