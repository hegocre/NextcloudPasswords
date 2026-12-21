package com.hegocre.nextcloudpasswords.ui

import com.hegocre.nextcloudpasswords.R
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test

/** Tests for [NCPScreen.fromRoute] and the top-level/hidden screen metadata. */
class NCPScreenTest {

    @Test
    fun fromRoute_mapsEveryScreenName() {
        assertEquals(NCPScreen.Passwords, NCPScreen.fromRoute("Passwords"))
        assertEquals(NCPScreen.Favorites, NCPScreen.fromRoute("Favorites"))
        assertEquals(NCPScreen.Folders, NCPScreen.fromRoute("Folders"))
        assertEquals(NCPScreen.OTP, NCPScreen.fromRoute("OTP"))
        assertEquals(NCPScreen.PasswordEdit, NCPScreen.fromRoute("PasswordEdit"))
        assertEquals(NCPScreen.FolderEdit, NCPScreen.fromRoute("FolderEdit"))
        assertEquals(NCPScreen.TrashedPasswords, NCPScreen.fromRoute("TrashedPasswords"))
    }

    @Test
    fun fromRoute_nullDefaultsToPasswords() {
        assertEquals(NCPScreen.Passwords, NCPScreen.fromRoute(null))
    }

    @Test
    fun fromRoute_routeWithArgumentsMatchesOnPrefix() {
        assertEquals(NCPScreen.Passwords, NCPScreen.fromRoute("Passwords/password-123"))
        assertEquals(NCPScreen.FolderEdit, NCPScreen.fromRoute("FolderEdit/folder-9"))
    }

    @Test
    fun fromRoute_unknownOrEmptyRouteThrows() {
        assertThrowsIllegalArgument { NCPScreen.fromRoute("Settings") }
        assertThrowsIllegalArgument { NCPScreen.fromRoute("") }
        assertThrowsIllegalArgument { NCPScreen.fromRoute("passwords") }
    }

    @Test
    fun hiddenScreensAreEditorsAndTrashOnly() {
        assertTrue(NCPScreen.PasswordEdit.hidden)
        assertTrue(NCPScreen.FolderEdit.hidden)
        assertTrue(NCPScreen.TrashedPasswords.hidden)

        assertFalse(NCPScreen.Passwords.hidden)
        assertFalse(NCPScreen.Favorites.hidden)
        assertFalse(NCPScreen.Folders.hidden)
        assertFalse(NCPScreen.OTP.hidden)
    }

    @Test
    fun titlesPointAtExpectedStringResources() {
        assertEquals(R.string.passwords, NCPScreen.Passwords.title)
        assertEquals(R.string.favorites, NCPScreen.Favorites.title)
        assertEquals(R.string.folders, NCPScreen.Folders.title)
        assertEquals(R.string.otp_title, NCPScreen.OTP.title)
        assertEquals(R.string.action_edit_password, NCPScreen.PasswordEdit.title)
        assertEquals(R.string.edit_folder, NCPScreen.FolderEdit.title)
        assertEquals(R.string.deleted_passwords, NCPScreen.TrashedPasswords.title)
    }

    @Test
    fun visibleScreensUseDistinctSelectedAndUnselectedIcons() {
        for (screen in listOf(
            NCPScreen.Passwords, NCPScreen.Favorites, NCPScreen.Folders, NCPScreen.OTP
        )) {
            assertTrue(
                "${screen.name} should have distinct selected/unselected icons",
                screen.selectedIcon !== screen.unselectedIcon
            )
        }
    }

    @Test
    fun hiddenScreensReuseTheSameIconForBothStates() {
        for (screen in listOf(
            NCPScreen.PasswordEdit, NCPScreen.FolderEdit, NCPScreen.TrashedPasswords
        )) {
            assertSame(screen.selectedIcon, screen.unselectedIcon)
        }
    }

    private fun assertThrowsIllegalArgument(block: () -> Unit) {
        try {
            block()
            fail("Expected IllegalArgumentException")
        } catch (_: IllegalArgumentException) {
            // expected
        }
    }
}
