package com.hegocre.nextcloudpasswords.services.autofill

import android.annotation.SuppressLint
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.IntentSender
import android.graphics.BlendMode
import android.graphics.drawable.Icon
import android.os.Build
import android.service.autofill.Dataset
import android.service.autofill.Field
import android.service.autofill.InlinePresentation
import android.service.autofill.Presentations
import android.view.autofill.AutofillId
import android.view.autofill.AutofillValue
import android.widget.RemoteViews
import android.widget.inline.InlinePresentationSpec
import androidx.annotation.RequiresApi
import androidx.autofill.inline.v1.InlineSuggestionUi
import com.hegocre.nextcloudpasswords.R
import com.hegocre.nextcloudpasswords.ui.activities.MainActivity
import android.service.autofill.SaveInfo
import android.os.Bundle
import android.util.Log

@RequiresApi(Build.VERSION_CODES.O)
object AutofillHelper {
    internal fun buildDataset(
        context: Context,
        helper: AssistStructureParser,
        inlinePresentationSpec: InlinePresentationSpec?,
        password: PasswordAutofillData?,
        intent: IntentSender?,
        needsAppLock: Boolean,
        intentIdx: Int = 0,
        kind: DatasetKind = DatasetKind.BOTH
    ): Dataset {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            if (inlinePresentationSpec != null) {
                buildInlineDataset(
                    context,
                    helper,
                    inlinePresentationSpec,
                    password,
                    intent,
                    needsAppLock,
                    intentIdx,
                    kind
                )
            } else {
                buildPresentationDataset(
                    context, 
                    helper, 
                    password, 
                    intent, 
                    needsAppLock, 
                    intentIdx,
                    kind
                )
            }
        } else {
            buildPresentationDataset(
                context, 
                helper, 
                password, 
                intent, 
                needsAppLock, 
                intentIdx,
                kind
            )
        }
    }

    /**
     * Request code of the pending intent behind a dataset. Datasets listed at the same time need
     * different codes, or creating one cancels the other.
     */
    internal fun requestCode(base: Int, kind: DatasetKind): Int =
        if (kind == DatasetKind.PASSWORD_FIELD) base + PASSWORD_FIELD_REQUEST_CODE_OFFSET else base

    @RequiresApi(Build.VERSION_CODES.P)
    fun buildSaveInfo(helper: AssistStructureParser, searchHint: String): Pair<SaveInfo, Bundle?>? {
        val requiredIds = mutableListOf<AutofillId>()
        val optionalIds = mutableListOf<AutofillId>()

        Log.d(NCPAutofillService.TAG, "Building SaveInfo, usernameAutofillIds: ${helper.usernameAutofillIds}, passwordAutofillIds: ${helper.passwordAutofillIds}")
        
        if (helper.passwordAutofillIds.size == 1) requiredIds += helper.passwordAutofillIds[0]
        else optionalIds += helper.passwordAutofillIds
        
        if (helper.usernameAutofillIds.size == 1) requiredIds += helper.usernameAutofillIds[0]
        else optionalIds += helper.usernameAutofillIds

        Log.d(NCPAutofillService.TAG, "Required IDs: $requiredIds, Optional IDs: $optionalIds")

        val type = if (helper.usernameAutofillIds.isNotEmpty()) {
            SaveInfo.SAVE_DATA_TYPE_USERNAME or SaveInfo.SAVE_DATA_TYPE_PASSWORD
        } else {
            SaveInfo.SAVE_DATA_TYPE_PASSWORD
        } 

        val builder = if (requiredIds.isNotEmpty()) {
            SaveInfo.Builder(type, requiredIds.toTypedArray())
        } else {
            SaveInfo.Builder(type)
        }

        // if there are only username views but no password views, then delay the save on supported devices
        if(helper.usernameAutofillIds.isNotEmpty() && helper.passwordAutofillIds.isEmpty() && Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            return Pair(
                builder.apply {
                    setFlags(SaveInfo.FLAG_SAVE_ON_ALL_VIEWS_INVISIBLE or SaveInfo.FLAG_DELAY_SAVE)
                    if (optionalIds.isNotEmpty()) setOptionalIds(optionalIds.toTypedArray())
                }.build(),
                Bundle().apply {
                    putCharSequence(SEARCH_HINT, searchHint)
                }
            )
        } else if (helper.passwordAutofillIds.isNotEmpty()) {
            return Pair(
                builder.apply {
                    setFlags(SaveInfo.FLAG_SAVE_ON_ALL_VIEWS_INVISIBLE)
                    if (optionalIds.isNotEmpty()) setOptionalIds(optionalIds.toTypedArray())
                }.build(), 
                null
            )
        } else {
            // if not delaying save and no password views, do not save
            return null
        }
    }

    @RequiresApi(Build.VERSION_CODES.R)
    private fun buildInlineDataset(
        context: Context,
        helper: AssistStructureParser,
        inlinePresentationSpec: InlinePresentationSpec,
        password: PasswordAutofillData?,
        intent: IntentSender? = null,
        needsAppLock: Boolean = false,
        intentIdx: Int,
        kind: DatasetKind = DatasetKind.BOTH
    ): Dataset {
        val usernamePlan = fieldPlan(kind, FieldType.USERNAME)
        val passwordPlan = fieldPlan(kind, FieldType.PASSWORD)

        // build redacted dataset when app lock is needed
        return if (needsAppLock && password?.id != null) {
            Dataset.Builder().apply {
                if (usernamePlan != null) {
                    helper.usernameAutofillIds.forEach { autofillId ->
                        addInlineAutofillValue(
                            context,
                            autofillId,
                            inlinePresentationSpec,
                            password.label,
                            null,
                            usernamePlan.showsSuggestion
                        )
                    }
                }
                if (passwordPlan != null) {
                    helper.passwordAutofillIds.forEach { autofillId ->
                        addInlineAutofillValue(
                            context,
                            autofillId,
                            inlinePresentationSpec,
                            password.label,
                            null,
                            passwordPlan.showsSuggestion
                        )
                    }
                }
                setAuthentication(buildIntent(
                    context, 
                    1005+intentIdx, 
                    AutofillData.FromId(
                        id = password.id,
                        structures = helper.structures,
                        passwordOnly = kind == DatasetKind.PASSWORD_FIELD
                    )
                ))
            }.build()
        } else {
            Dataset.Builder().apply {
                if (usernamePlan != null) {
                    helper.usernameAutofillIds.forEach { autofillId ->
                        addInlineAutofillValue(
                            context,
                            autofillId,
                            inlinePresentationSpec,
                            password?.label,
                            if (usernamePlan.fillsValue) valueToFill(password?.username) else null,
                            usernamePlan.showsSuggestion
                        )
                    }
                }
                if (passwordPlan != null) {
                    helper.passwordAutofillIds.forEach { autofillId ->
                        addInlineAutofillValue(
                            context,
                            autofillId,
                            inlinePresentationSpec,
                            password?.label,
                            if (passwordPlan.fillsValue) valueToFill(password?.password) else null,
                            passwordPlan.showsSuggestion
                        )
                    }
                }
                intent?.let { setAuthentication(it) }
            }.build()
        }
    }

    private fun buildPresentationDataset(
        context: Context,
        helper: AssistStructureParser,
        password: PasswordAutofillData?,
        intent: IntentSender? = null,
        needsAppLock: Boolean = false,
        intentIdx: Int,
        kind: DatasetKind = DatasetKind.BOTH
    ): Dataset {
        val usernamePlan = fieldPlan(kind, FieldType.USERNAME)
        val passwordPlan = fieldPlan(kind, FieldType.PASSWORD)

        // build redacted dataset when app lock is needed
        return if (needsAppLock && password?.id != null) {
            Dataset.Builder().apply {
                if (usernamePlan != null) {
                    helper.usernameAutofillIds.forEach { autofillId ->
                        addAutofillValue(
                            context, autofillId, password.label, null, usernamePlan.showsSuggestion
                        )
                    }
                }
                if (passwordPlan != null) {
                    helper.passwordAutofillIds.forEach { autofillId ->
                        addAutofillValue(
                            context, autofillId, password.label, null, passwordPlan.showsSuggestion
                        )
                    }
                }
                setAuthentication(buildIntent(
                    context, 
                    1005+intentIdx, 
                    AutofillData.FromId(
                        id = password.id,
                        structures = helper.structures,
                        passwordOnly = kind == DatasetKind.PASSWORD_FIELD
                    )
                ))
            }.build()
        } else {
            Dataset.Builder().apply {
                if (usernamePlan != null) {
                    helper.usernameAutofillIds.forEach { autofillId ->
                        addAutofillValue(
                            context,
                            autofillId,
                            password?.label,
                            if (usernamePlan.fillsValue) valueToFill(password?.username) else null,
                            usernamePlan.showsSuggestion
                        )
                    }
                }
                if (passwordPlan != null) {
                    helper.passwordAutofillIds.forEach { autofillId ->
                        addAutofillValue(
                            context,
                            autofillId,
                            password?.label,
                            if (passwordPlan.fillsValue) valueToFill(password?.password) else null,
                            passwordPlan.showsSuggestion
                        )
                    }
                }
                intent?.let { setAuthentication(it) }
            }.build()
        }
    }

    /**
     * Adds a field that the dataset fills but for which it lists no suggestion. Android shows a
     * dataset on the focused field only if the dataset has a presentation for that field.
     */
    @RequiresApi(Build.VERSION_CODES.TIRAMISU)
    private fun Dataset.Builder.addFieldWithoutSuggestion(autofillId: AutofillId, value: String?) {
        if (value == null) return // Neither shown nor filled
        setField(autofillId, Field.Builder().setValue(AutofillValue.forText(value)).build())
    }

    @SuppressLint("RestrictedApi")
    private fun Dataset.Builder.addAutofillValue(
        context: Context,
        autofillId: AutofillId,
        label: String?,
        value: String?,
        showSuggestion: Boolean = true,
    ) {
        if (!showSuggestion && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            addFieldWithoutSuggestion(autofillId, value)
            return
        }

        val presentation = buildMenuPresentation(context, label)

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val fieldBuilder = Field.Builder()
            value?.let {
                fieldBuilder.setValue(AutofillValue.forText(it))
            }
            val dialogPresentation = Presentations.Builder().apply {
                setMenuPresentation(presentation)
            }.build()
            fieldBuilder.setPresentations(dialogPresentation)
            setField(autofillId, fieldBuilder.build())
        } else {
            @Suppress("DEPRECATION")
            setValue(
                autofillId,
                value?.let { AutofillValue.forText(it) },
                presentation
            )
        }
    }

    @SuppressLint("RestrictedApi")
    @RequiresApi(Build.VERSION_CODES.R)
    private fun Dataset.Builder.addInlineAutofillValue(
        context: Context,
        autofillId: AutofillId,
        inlinePresentationSpec: InlinePresentationSpec,
        label: String?,
        value: String?,
        showSuggestion: Boolean = true,
    ) {
        if (!showSuggestion && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            addFieldWithoutSuggestion(autofillId, value)
            return
        }

        val autofillLabel = label ?: context.getString(R.string.app_name)

        val authIntent = Intent(AUTOFILL_INTENT_ID).apply {
            setPackage(context.packageName)
        }

        val intentFlags = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            PendingIntent.FLAG_CANCEL_CURRENT or PendingIntent.FLAG_MUTABLE
        } else {
            PendingIntent.FLAG_CANCEL_CURRENT
        }

        val pendingIntent = PendingIntent.getActivity(
            context,
            1001,
            authIntent,
            intentFlags
        )

        val inlinePresentation = InlinePresentation(
            InlineSuggestionUi.newContentBuilder(pendingIntent).apply {
                setTitle(autofillLabel)
                setStartIcon(
                    Icon.createWithResource(context, R.mipmap.ic_launcher)
                        .setTintBlendMode(BlendMode.DST)
                )
            }.build().slice, inlinePresentationSpec, false
        )

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val fieldBuilder = Field.Builder()
            value?.let {
                fieldBuilder.setValue(AutofillValue.forText(it))
            }
            val dialogPresentation = Presentations.Builder().apply {
                setInlinePresentation(inlinePresentation)
            }.build()
            fieldBuilder.setPresentations(dialogPresentation)
            setField(autofillId, fieldBuilder.build())
        } else {
            val presentation = buildMenuPresentation(context, label)

            @Suppress("DEPRECATION")
            setValue(
                autofillId,
                value?.let { AutofillValue.forText(it) },
                presentation,
                inlinePresentation
            )
        }
    }

    internal fun buildMenuPresentation(context: Context, label: String?): RemoteViews {
        val autofillLabel = label ?: context.getString(R.string.app_name)

        return if (label == null) {
            RemoteViews(context.packageName, R.layout.password_list_item).apply {
                setTextViewText(R.id.text, autofillLabel)
            }
        } else {
            RemoteViews(context.packageName, R.layout.autofill_menu_item).apply {
                setTextViewText(R.id.text, autofillLabel)
            }
        }
    }

    fun buildIntent(context: Context, code: Int, autofillData: AutofillData): IntentSender {
        val appIntent = Intent(context, MainActivity::class.java).apply {
            putExtra(NCPAutofillService.AUTOFILL_DATA, autofillData)
        }

        val intentFlags = PendingIntent.FLAG_CANCEL_CURRENT or PendingIntent.FLAG_IMMUTABLE

        return PendingIntent.getActivity(
            context, code, appIntent, intentFlags
        ).intentSender
    }

    private const val AUTOFILL_INTENT_ID = "com.hegocre.nextcloudpasswords.intents.autofill"
    private const val PASSWORD_FIELD_REQUEST_CODE_OFFSET = 100_000
    const val SEARCH_HINT = "search_hint"
}