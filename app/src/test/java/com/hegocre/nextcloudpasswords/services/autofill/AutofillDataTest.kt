package com.hegocre.nextcloudpasswords.services.autofill

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AutofillDataTest {

    @Test
    fun passwordAutofillData_propertiesAreAssignedCorrectly() {
        val data = PasswordAutofillData(
            id = "pwd-123",
            label = "Nextcloud",
            username = "user@example.com",
            password = "secretpassword"
        )
        assertEquals("pwd-123", data.id)
        assertEquals("Nextcloud", data.label)
        assertEquals("user@example.com", data.username)
        assertEquals("secretpassword", data.password)
    }

    @Test
    fun saveData_propertiesAreAssignedCorrectly() {
        val saveData = SaveData(
            label = "My Site",
            username = "admin",
            password = "password123",
            url = "https://example.com"
        )
        assertEquals("My Site", saveData.label)
        assertEquals("admin", saveData.username)
        assertEquals("password123", saveData.password)
        assertEquals("https://example.com", saveData.url)
    }

    @Test
    fun autofillData_fromId_isAutofillReturnsTrue_isSaveReturnsFalse() {
        val data = AutofillData.FromId(id = "123", structures = emptyList())
        assertTrue(data.isAutofill())
        assertFalse(data.isSave())
        assertEquals("123", data.id)
        assertTrue(data.structures.isEmpty())
    }

    @Test
    fun autofillData_choosePwd_isAutofillReturnsTrue_isSaveReturnsFalse() {
        val data = AutofillData.ChoosePwd(searchHint = "search", structures = emptyList())
        assertTrue(data.isAutofill())
        assertFalse(data.isSave())
        assertEquals("search", data.searchHint)
    }

    @Test
    fun choosePwd_searchStartsWithHint() {
        val data = AutofillData.ChoosePwd(searchHint = "search", structures = emptyList())
        assertEquals("search", data.searchQuery)
    }

    @Test
    fun choosePwd_searchStartsEmptyIfNothingMatched() {
        val data = AutofillData.ChoosePwd(searchHint = "search", structures = emptyList(), nothingMatched = true)
        assertEquals("", data.searchQuery)
        assertEquals("search", data.searchHint)
    }

    @Test
    fun autofillData_saveAutofill_isAutofillReturnsTrue_isSaveReturnsTrue() {
        val saveData = SaveData("label", "user", "pass", "url")
        val data = AutofillData.SaveAutofill(searchHint = "hint", saveData = saveData, structures = emptyList())
        assertTrue(data.isAutofill())
        assertTrue(data.isSave())
        assertEquals("hint", data.searchHint)
        assertEquals(saveData, data.saveData)
    }

    @Test
    fun autofillData_save_isAutofillReturnsFalse_isSaveReturnsTrue() {
        val saveData = SaveData("label", "user", "pass", "url")
        val data = AutofillData.Save(searchHint = "hint", saveData = saveData)
        assertFalse(data.isAutofill())
        assertTrue(data.isSave())
        assertEquals(saveData, data.saveData)
    }
}
