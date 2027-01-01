package com.hegocre.nextcloudpasswords.services.autofill

/**
 * Which datasets are offered for a login form, and what each one does to which field.
 *
 * Android lists a dataset on the focused field only if the dataset has a presentation for that
 * field, and picking it fills every field of the dataset that has a value. With one dataset per
 * password, picking it on the password field also overwrote a username the user had already typed.
 * So the password field gets its own dataset, which does not contain the username field.
 */
internal enum class DatasetKind {
    /** One dataset listed on every field, filling all of them (Android 12 and older). */
    BOTH,

    /** Listed on the username fields, fills the username and the password. */
    USERNAME_FIELD,

    /** Listed on the password fields, fills only the password. */
    PASSWORD_FIELD,
}

internal enum class FieldType { USERNAME, PASSWORD }

/** What a dataset does with one field: [fillsValue] puts the value in, [showsSuggestion] lists it there. */
internal data class FieldPlan(val fillsValue: Boolean, val showsSuggestion: Boolean)

/**
 * The datasets to build for each password (and for the "more" and "new password" entries).
 *
 * @param perFieldPresentations whether the Android version lets a dataset have a presentation for
 * only some of its fields (Android 13 and newer). Older versions keep a single dataset.
 */
internal fun datasetKinds(
    hasUsernameFields: Boolean,
    hasPasswordFields: Boolean,
    perFieldPresentations: Boolean,
): List<DatasetKind> = when {
    !perFieldPresentations -> listOf(DatasetKind.BOTH)
    hasUsernameFields && hasPasswordFields ->
        listOf(DatasetKind.USERNAME_FIELD, DatasetKind.PASSWORD_FIELD)
    hasUsernameFields -> listOf(DatasetKind.USERNAME_FIELD)
    else -> listOf(DatasetKind.PASSWORD_FIELD)
}

/** The plan for [field] in a dataset of [kind], or null if the dataset leaves that field alone. */
internal fun fieldPlan(kind: DatasetKind, field: FieldType): FieldPlan? = when (kind) {
    DatasetKind.BOTH -> FieldPlan(fillsValue = true, showsSuggestion = true)
    DatasetKind.USERNAME_FIELD -> when (field) {
        FieldType.USERNAME -> FieldPlan(fillsValue = true, showsSuggestion = true)
        // Filled together with the username, but not listed on the password field: the dataset
        // for that field is the password-only one.
        FieldType.PASSWORD -> FieldPlan(fillsValue = true, showsSuggestion = false)
    }
    DatasetKind.PASSWORD_FIELD -> when (field) {
        FieldType.USERNAME -> null
        FieldType.PASSWORD -> FieldPlan(fillsValue = true, showsSuggestion = true)
    }
}

/** A blank value means "no change"; it must never clear what the user has already typed. */
internal fun valueToFill(value: String?): String? = value?.takeIf { it.isNotBlank() }
