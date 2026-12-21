package com.hegocre.nextcloudpasswords.ui.components

import android.content.Intent
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.test.platform.app.InstrumentationRegistry
import com.hegocre.nextcloudpasswords.R
import com.hegocre.nextcloudpasswords.ui.theme.NextcloudPasswordsTheme
import org.junit.Assert.assertFalse
import org.junit.Rule
import org.junit.Test

/**
 * Tests for [LoginView] URL validation. Only the rejecting branches are
 * exercised: a valid URL would launch the real WebLoginActivity/WebView.
 */
class LoginViewTest {
    @get:Rule
    val composeTestRule = createComposeRule()

    private val context = InstrumentationRegistry.getInstrumentation().targetContext

    private var loginSucceeded = false
    private var loginFailed = false

    private fun setLoginView() {
        composeTestRule.setContent {
            NextcloudPasswordsTheme {
                LoginView(
                    loginIntent = Intent(),
                    onLoginSuccess = { loginSucceeded = true },
                    onLoginFailed = { loginFailed = true }
                )
            }
        }
    }

    private fun captionText(): String =
        "${context.getString(R.string.example)}: https://cloud.example.com/"

    private fun clickLogin() {
        composeTestRule.onNodeWithText(context.getString(R.string.action_login))
            .performClick()
    }

    @Test
    fun showsServerUrlFieldCaptionAndVersion() {
        setLoginView()

        composeTestRule.onNodeWithText(context.getString(R.string.login_server_url))
            .assertIsDisplayed()
        composeTestRule.onNodeWithText(captionText()).assertIsDisplayed()
        composeTestRule.onNodeWithText(
            "v${context.getString(R.string.version_name)} (${context.getString(R.string.version_code)})"
        ).assertIsDisplayed()
    }

    @Test
    fun blankUrlShowsEmptyErrorInsteadOfCaption() {
        setLoginView()

        clickLogin()

        composeTestRule.onNodeWithText(context.getString(R.string.error_url_cannot_be_empty))
            .assertIsDisplayed()
        composeTestRule.onNodeWithText(captionText()).assertDoesNotExist()
        assertFalse(loginSucceeded)
        assertFalse(loginFailed)
    }

    @Test
    fun httpUrlShowsMustStartWithHttpsError() {
        setLoginView()

        composeTestRule.onNode(hasSetTextAction()).performTextInput("http://cloud.example.com")
        // (onNode is a member of the compose rule)
        clickLogin()

        composeTestRule.onNodeWithText(context.getString(R.string.error_url_must_start_https))
            .assertIsDisplayed()
        assertFalse(loginSucceeded)
        assertFalse(loginFailed)
    }
}
