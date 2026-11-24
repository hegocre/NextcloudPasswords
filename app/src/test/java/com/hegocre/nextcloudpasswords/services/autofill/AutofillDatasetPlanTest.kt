package com.hegocre.nextcloudpasswords.services.autofill

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Unit tests for the plan that decides which autofill datasets are offered on which field and
 * what they fill. Picking a password must not touch a username the user has already typed.
 */
class AutofillDatasetPlanTest {
    private fun kinds(username: Boolean, password: Boolean, perField: Boolean = true) =
        datasetKinds(username, password, perField)

    /** Number of datasets that list a suggestion on a field of this type. */
    private fun suggestionsOn(kinds: List<DatasetKind>, field: FieldType) =
        kinds.count { fieldPlan(it, field)?.showsSuggestion == true }

    @Test
    fun formWithBothFieldsGetsOneDatasetPerFieldType() {
        assertEquals(
            listOf(DatasetKind.USERNAME_FIELD, DatasetKind.PASSWORD_FIELD),
            kinds(username = true, password = true)
        )
    }

    @Test
    fun passwordPickNeverTouchesTheUsernameField() {
        // The dataset shown on the password field does not contain the username field at all.
        assertNull(fieldPlan(DatasetKind.PASSWORD_FIELD, FieldType.USERNAME))
        assertNotNull(fieldPlan(DatasetKind.PASSWORD_FIELD, FieldType.PASSWORD))
    }

    @Test
    fun usernamePickStillFillsBothFields() {
        assertEquals(
            FieldPlan(fillsValue = true, showsSuggestion = true),
            fieldPlan(DatasetKind.USERNAME_FIELD, FieldType.USERNAME)
        )
        // The password is filled, but its suggestion is not listed on the password field.
        assertEquals(
            FieldPlan(fillsValue = true, showsSuggestion = false),
            fieldPlan(DatasetKind.USERNAME_FIELD, FieldType.PASSWORD)
        )
    }

    @Test
    fun everyFieldTypeListsExactlyOneSuggestionPerPassword() {
        for ((username, password) in listOf(true to true, true to false, false to true)) {
            val kinds = kinds(username, password)
            if (username) assertEquals("username", 1, suggestionsOn(kinds, FieldType.USERNAME))
            if (password) assertEquals("password", 1, suggestionsOn(kinds, FieldType.PASSWORD))
        }
    }

    @Test
    fun formWithOnlyOneKindOfFieldKeepsASingleDataset() {
        assertEquals(listOf(DatasetKind.PASSWORD_FIELD), kinds(username = false, password = true))
        assertEquals(listOf(DatasetKind.USERNAME_FIELD), kinds(username = true, password = false))
    }

    @Test
    fun androidWithoutPerFieldPresentationsKeepsTheSingleDataset() {
        assertEquals(
            listOf(DatasetKind.BOTH),
            kinds(username = true, password = true, perField = false)
        )
        assertEquals(
            FieldPlan(fillsValue = true, showsSuggestion = true),
            fieldPlan(DatasetKind.BOTH, FieldType.USERNAME)
        )
        assertEquals(
            FieldPlan(fillsValue = true, showsSuggestion = true),
            fieldPlan(DatasetKind.BOTH, FieldType.PASSWORD)
        )
    }

    @Test
    fun blankValuesAreNotFilled() {
        assertNull(valueToFill(null))
        assertNull(valueToFill(""))
        assertNull(valueToFill("   "))
        assertEquals("user@example.test", valueToFill("user@example.test"))
    }

    @Test
    fun valuesAreNotTrimmedOrChanged() {
        assertEquals(" pass word ", valueToFill(" pass word "))
        assertTrue(valueToFill("a") == "a")
    }
}
