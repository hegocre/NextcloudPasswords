package com.hegocre.nextcloudpasswords.ui.components

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.LifecycleRegistry
import androidx.lifecycle.compose.LocalLifecycleOwner
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test

class AutofillReplyEffectTest {
    @get:Rule
    val composeTestRule = createComposeRule()

    private val isLocked = MutableStateFlow(true)
    private var replies = 0

    private val activity = object : LifecycleOwner {
        override val lifecycle = LifecycleRegistry(this)
    }

    private fun setContent(state: Lifecycle.State) {
        composeTestRule.runOnUiThread { activity.lifecycle.currentState = state }
        composeTestRule.setContent {
            CompositionLocalProvider(LocalLifecycleOwner provides activity) {
                AutofillReplyEffect(awaitUnlocked = { isLocked.first { !it } }) { replies++ }
            }
        }
        composeTestRule.waitForIdle()
    }

    @Test
    fun repliesOnlyAfterTheUnlock() {
        setContent(Lifecycle.State.RESUMED)
        assertEquals(0, replies)

        isLocked.value = false
        composeTestRule.waitForIdle()
        assertEquals(1, replies)
    }

    @Test
    fun repliesOnlyWhileOnScreen() {
        setContent(Lifecycle.State.STARTED)
        isLocked.value = false
        composeTestRule.waitForIdle()
        assertEquals(0, replies)

        composeTestRule.runOnUiThread { activity.lifecycle.currentState = Lifecycle.State.RESUMED }
        composeTestRule.waitForIdle()
        assertEquals(1, replies)
    }
}
