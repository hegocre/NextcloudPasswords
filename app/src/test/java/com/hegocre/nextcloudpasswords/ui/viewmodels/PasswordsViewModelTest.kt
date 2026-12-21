package com.hegocre.nextcloudpasswords.ui.viewmodels

import com.hegocre.nextcloudpasswords.data.password.Password
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/**
 * Unit tests for state models and password count aggregation logic in [PasswordsViewModel].
 */
class PasswordsViewModelTest {
    private fun password(
        id: String,
        folder: String = "root",
        hidden: Boolean = false,
        trashed: Boolean = false,
        favorite: Boolean = false,
        customFields: String = ""
    ) = Password(
        id = id,
        label = id,
        username = "",
        password = "",
        url = "",
        notes = "",
        customFields = customFields,
        status = 0,
        statusCode = "GOOD",
        hash = "",
        folder = folder,
        revision = "",
        share = null,
        shared = false,
        cseType = "",
        cseKey = "",
        sseType = "",
        client = "",
        hidden = hidden,
        trashed = trashed,
        favorite = favorite,
        editable = true,
        edited = 0,
        created = 0,
        updated = 0
    )

    private val folderA = "folder-a"
    private val folderB = "folder-b"
    private val folderC = "folder-c"
    private val otpCustomField = """[{"label":"client.ios.otp","type":"text","value":"{\"secret\":\"JBSWY3DPEHPK3PXP\"}"}]"""

    @Test
    fun passwordCounts_defaultConstructor_hasAllNullValues() {
        val defaultCounts = PasswordsViewModel.PasswordCounts()

        assertNull(defaultCounts.total)
        assertNull(defaultCounts.favorites)
        assertNull(defaultCounts.otp)
        assertNull(defaultCounts.folderCounts)
    }

    @Test
    fun calculatePasswordCounts_emptyList_returnsZeroAndEmptyMap() {
        val counts = PasswordsViewModel.calculatePasswordCounts(emptyList())

        assertEquals(0, counts.total)
        assertEquals(0, counts.favorites)
        assertEquals(0, counts.otp)
        assertEquals(emptyMap<String, Int>(), counts.folderCounts)
    }

    @Test
    fun calculatePasswordCounts_aggregatesTotalFavoritesAndOtp() {
        val passwords = listOf(
            password("1", folderA, favorite = true),
            password("2", folderA, customFields = otpCustomField),
            password("3", folderB)
        )

        val counts = PasswordsViewModel.calculatePasswordCounts(passwords)

        assertEquals(3, counts.total)
        assertEquals(1, counts.favorites)
        assertEquals(1, counts.otp)
        assertEquals(2, counts.folderCounts?.get(folderA))
        assertEquals(1, counts.folderCounts?.get(folderB))
    }

    @Test
    fun calculatePasswordCounts_excludesHiddenAndTrashedPasswords() {
        val passwords = listOf(
            password("1", folderA),
            password("2", folderA, hidden = true),
            password("3", folderA, trashed = true)
        )

        val counts = PasswordsViewModel.calculatePasswordCounts(passwords)

        assertEquals(1, counts.total)
        assertEquals(1, counts.folderCounts?.get(folderA))
    }

    @Test
    fun calculatePasswordCounts_hiddenOrTrashedFavoritesAreExcludedFromCounts() {
        val passwords = listOf(
            password("1", folderA, favorite = true),
            password("2", folderA, favorite = true, hidden = true),
            password("3", folderA, favorite = true, trashed = true)
        )

        val counts = PasswordsViewModel.calculatePasswordCounts(passwords)

        assertEquals(1, counts.total)
        assertEquals(1, counts.favorites)
        assertEquals(1, counts.folderCounts?.get(folderA))
    }

    @Test
    fun calculatePasswordCounts_hiddenOrTrashedOtpPasswordsAreExcludedFromCounts() {
        val passwords = listOf(
            password("1", folderA, customFields = otpCustomField),
            password("2", folderA, customFields = otpCustomField, hidden = true),
            password("3", folderA, customFields = otpCustomField, trashed = true)
        )

        val counts = PasswordsViewModel.calculatePasswordCounts(passwords)

        assertEquals(1, counts.total)
        assertEquals(1, counts.otp)
        assertEquals(1, counts.folderCounts?.get(folderA))
    }

    @Test
    fun calculatePasswordCounts_folderWithOnlyHiddenOrTrashedPasswordsIsAbsentFromMap() {
        val passwords = listOf(
            password("1", folderA, hidden = true),
            password("2", folderA, trashed = true)
        )

        val counts = PasswordsViewModel.calculatePasswordCounts(passwords)

        assertEquals(0, counts.total)
        assertNull(counts.folderCounts?.get(folderA))
    }

    @Test
    fun calculatePasswordCounts_multipleFoldersGroupedAccurately() {
        val passwords = listOf(
            password("1", folderA),
            password("2", folderA),
            password("3", folderB),
            password("4", folderC),
            password("5", folderC),
            password("6", folderC)
        )

        val counts = PasswordsViewModel.calculatePasswordCounts(passwords)

        assertEquals(6, counts.total)
        assertEquals(2, counts.folderCounts?.get(folderA))
        assertEquals(1, counts.folderCounts?.get(folderB))
        assertEquals(3, counts.folderCounts?.get(folderC))
    }

    @Test
    fun calculatePasswordCounts_invalidCustomFieldsJsonDoesNotCrashAndReturnsZeroOtp() {
        val passwords = listOf(
            password("1", folderA, customFields = "{invalid-json}"),
            password("2", folderA, customFields = "[{\"label\":\"PIN\",\"type\":\"secret\",\"value\":\"1234\"}]")
        )

        val counts = PasswordsViewModel.calculatePasswordCounts(passwords)

        assertEquals(2, counts.total)
        assertEquals(0, counts.otp)
    }

    @Test
    fun vaultLists_defaultConstructor_hasExpectedInitialState() {
        val defaultVault = PasswordsViewModel.VaultLists()

        assertEquals(emptyList<Password>(), defaultVault.passwords)
        assertEquals(emptyList<Password>(), defaultVault.favorites)
        assertEquals(emptyList<Password>(), defaultVault.otp)
        assertEquals(emptyList<Password>(), defaultVault.trashed)
        assertEquals(emptyList<com.hegocre.nextcloudpasswords.data.folder.Folder>(), defaultVault.folders)
        assertEquals(false, defaultVault.isSearching)
        assertEquals(true, defaultVault.isLoading)
    }
}
