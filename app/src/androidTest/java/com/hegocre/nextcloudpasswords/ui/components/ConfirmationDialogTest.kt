package com.hegocre.nextcloudpasswords.ui.components

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import com.hegocre.nextcloudpasswords.ui.theme.NextcloudPasswordsTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

/** Tests for the shared [ConfirmationDialog] confirm/cancel wiring. */
class ConfirmationDialogTest {
    @get:Rule
    val composeTestRule = createComposeRule()

    private var confirmations = 0
    private var dismissals = 0

    private fun setConfirmationDialog() {
        composeTestRule.setContent {
            NextcloudPasswordsTheme {
                ConfirmationDialog(
                    title = TITLE,
                    text = TEXT,
                    confirmButtonText = CONFIRM,
                    cancelButtonText = CANCEL,
                    onConfirmButton = { confirmations++ },
                    onDismissRequest = { dismissals++ }
                )
            }
        }
    }

    @Test
    fun showsTitleTextAndButtons() {
        setConfirmationDialog()

        composeTestRule.onNodeWithText(TITLE).assertIsDisplayed()
        composeTestRule.onNodeWithText(TEXT).assertIsDisplayed()
        composeTestRule.onNodeWithText(CONFIRM).assertIsDisplayed()
        composeTestRule.onNodeWithText(CANCEL).assertIsDisplayed()
    }

    @Test
    fun confirmButtonInvokesConfirmAndDismiss() {
        setConfirmationDialog()

        composeTestRule.onNodeWithText(CONFIRM).performClick()

        assertEquals(1, confirmations)
        assertEquals(1, dismissals)
        assertTrue(dismissals == 1)
    }

    @Test
    fun cancelButtonInvokesDismissOnly() {
        setConfirmationDialog()

        composeTestRule.onNodeWithText(CANCEL).performClick()

        assertEquals(0, confirmations)
        assertEquals(1, dismissals)
    }

    private companion object {
        const val TITLE = "Delete everything?"
        const val TEXT = "This cannot be undone."
        const val CONFIRM = "Delete"
        const val CANCEL = "Cancel"
    }
}
