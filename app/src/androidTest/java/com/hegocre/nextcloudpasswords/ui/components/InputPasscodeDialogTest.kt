package com.hegocre.nextcloudpasswords.ui.components

import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Rule
import org.junit.Test

class InputPasscodeDialogTest {
    @get:Rule
    val composeTestRule = createComposeRule()

    private var passcode: String? = null

    private fun enter(digits: String) {
        composeTestRule.setContent {
            InputPasscodeDialog(title = "Input passcode", onInputPasscode = { passcode = it })
        }
        composeTestRule.onNode(hasSetTextAction()).performTextInput(digits)
        composeTestRule.onNodeWithText("OK").performClick()
        composeTestRule.waitForIdle()
    }

    @Test
    fun longestPasscodeIsAccepted() {
        enter("9876543210987654")
        assertEquals("9876543210987654", passcode)
    }

    @Test
    fun shortPasscodeIsAccepted() {
        enter("2580")
        assertEquals("2580", passcode)
    }

    @Test
    fun tooShortPasscodeIsRejected() {
        enter("258")
        assertNull(passcode)
    }
}
