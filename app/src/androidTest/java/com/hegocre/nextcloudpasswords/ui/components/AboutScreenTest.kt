package com.hegocre.nextcloudpasswords.ui.components

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.longClick
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.onAllNodesWithText
import androidx.test.platform.app.InstrumentationRegistry
import com.hegocre.nextcloudpasswords.R
import com.hegocre.nextcloudpasswords.ui.theme.NextcloudPasswordsTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

/** Tests for [NCPAboutScreen] navigation callbacks and the [LicensesDialog]. */
class AboutScreenTest {
    @get:Rule
    val composeTestRule = createComposeRule()

    private val context = InstrumentationRegistry.getInstrumentation().targetContext

    private var backPressed = false
    private var logoLongPressed = false

    private fun setAboutScreen() {
        composeTestRule.setContent {
            NextcloudPasswordsTheme {
                NCPAboutScreen(
                    onBackPressed = { backPressed = true },
                    onLogoLongPressed = { logoLongPressed = true }
                )
            }
        }
    }

    @Test
    fun showsAboutTitleAndAppName() {
        setAboutScreen()

        composeTestRule.waitUntil(timeoutMillis = 5_000) {
            composeTestRule.onAllNodesWithText(context.getString(R.string.screen_about))
                .fetchSemanticsNodes().isNotEmpty()
        }
        composeTestRule.onNodeWithText(context.getString(R.string.screen_about))
            .assertIsDisplayed()
        composeTestRule.onNodeWithText(context.getString(R.string.app_name))
            .assertIsDisplayed()
    }

    @Test
    fun backButtonInvokesCallback() {
        setAboutScreen()

        composeTestRule
            .onNodeWithContentDescription(context.getString(R.string.navigation_back))
            .performClick()

        assertTrue(backPressed)
    }

    @Test
    fun longPressingVersionRowInvokesLogoLongPressed() {
        setAboutScreen()

        composeTestRule.onNodeWithText(context.getString(R.string.version))
            .performTouchInput { longClick() }

        assertTrue(logoLongPressed)
    }

    @Test
    fun licensesDialogShowsNoticesAndOkDismisses() {
        var dismissed = false
        composeTestRule.setContent {
            NextcloudPasswordsTheme {
                // Mirror production usage in NCPAboutScreen: the dialog is
                // only composed while showLicensesDialog is true.
                var showDialog by remember { mutableStateOf(true) }
                if (showDialog) {
                    LicensesDialog(
                        licenses = listOf(
                            LicenseNotice(
                                name = "Example Library",
                                copyright = "Copyright (C) Example",
                                licenseName = "Apache License 2.0",
                                licenseUrl = "https://example.com/license"
                            ),
                            LicenseNotice(
                                name = "No Copyright Lib",
                                copyright = "",
                                licenseName = "MIT License",
                                licenseUrl = "https://example.com/mit"
                            )
                        ),
                        onDismissRequest = {
                            dismissed = true
                            showDialog = false
                        }
                    )
                }
            }
        }

        composeTestRule.onNodeWithText(context.getString(R.string.licenses)).assertIsDisplayed()
        composeTestRule.onNodeWithText("Example Library").assertIsDisplayed()
        composeTestRule.onNodeWithText("Copyright (C) Example").assertIsDisplayed()
        composeTestRule.onNodeWithText("Apache License 2.0").assertIsDisplayed()
        composeTestRule.onNodeWithText("No Copyright Lib").assertIsDisplayed()

        composeTestRule.onNodeWithText(context.getString(android.R.string.ok)).performClick()

        assertTrue(dismissed)
        composeTestRule.onNodeWithText("Example Library").assertDoesNotExist()
        assertEquals(true, dismissed)
    }
}
