package com.hegocre.nextcloudpasswords.ui.components

import androidx.window.core.layout.WindowSizeClass
import com.hegocre.nextcloudpasswords.ui.NCPScreen
import org.junit.Assert.assertEquals
import org.junit.Test

class PasswordDetailPaneTest {
    private val phoneWindow = WindowSizeClass(minWidthDp = 411, minHeightDp = 800)
    private val unfoldedFoldableWindow = WindowSizeClass(minWidthDp = 933, minHeightDp = 700)

    private fun openDetailsPlacement(windowSizeClass: WindowSizeClass, currentScreen: NCPScreen) =
        passwordDetailsPlacement(
            windowSizeClass = windowSizeClass,
            currentScreen = currentScreen,
            detailsOpen = true,
            hasVisiblePassword = true,
        )

    @Test
    fun phoneShowsDetailsInBottomSheet() {
        assertEquals(
            PasswordDetailsPlacement.BottomSheet,
            openDetailsPlacement(phoneWindow, NCPScreen.Passwords)
        )
    }

    @Test
    fun unfoldedFoldableShowsDetailsInSidePane() {
        assertEquals(
            PasswordDetailsPlacement.SidePane,
            openDetailsPlacement(unfoldedFoldableWindow, NCPScreen.Passwords)
        )
        assertEquals(
            PasswordDetailsPlacement.SidePane,
            openDetailsPlacement(unfoldedFoldableWindow, NCPScreen.Favorites)
        )
    }

    @Test
    fun editorsHideOpenDetailsInsteadOfShowingThemInBottomSheet() {
        listOf(phoneWindow, unfoldedFoldableWindow).forEach { window ->
            assertEquals(
                PasswordDetailsPlacement.Hidden,
                openDetailsPlacement(window, NCPScreen.PasswordEdit)
            )
            assertEquals(
                PasswordDetailsPlacement.Hidden,
                openDetailsPlacement(window, NCPScreen.FolderEdit)
            )
        }
    }

    @Test
    fun closedDetailsStayHidden() {
        assertEquals(
            PasswordDetailsPlacement.Hidden,
            passwordDetailsPlacement(
                windowSizeClass = unfoldedFoldableWindow,
                currentScreen = NCPScreen.Passwords,
                detailsOpen = false,
                hasVisiblePassword = true,
            )
        )
    }

    @Test
    fun detailsRestoredWithoutPasswordStayHidden() {
        listOf(phoneWindow, unfoldedFoldableWindow).forEach { window ->
            assertEquals(
                PasswordDetailsPlacement.Hidden,
                passwordDetailsPlacement(
                    windowSizeClass = window,
                    currentScreen = NCPScreen.Passwords,
                    detailsOpen = true,
                    hasVisiblePassword = false,
                )
            )
        }
    }
}
