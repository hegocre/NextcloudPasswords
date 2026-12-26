package com.hegocre.nextcloudpasswords.ui.components

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle

/**
 * Calls [onReply] without any user action, once the app is unlocked and on screen.
 *
 * The content of the app is also composed while the lock screen covers it, so an effect that hands out
 * a password has to wait for the unlock itself.
 */
@Composable
internal fun AutofillReplyEffect(awaitUnlocked: suspend () -> Unit, onReply: () -> Unit) {
    val lifecycleOwner = LocalLifecycleOwner.current
    val currentOnReply by rememberUpdatedState(onReply)

    LaunchedEffect(lifecycleOwner) {
        lifecycleOwner.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            awaitUnlocked()
            currentOnReply()
        }
    }
}
