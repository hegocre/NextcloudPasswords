package com.hegocre.nextcloudpasswords.ui.components

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.window.core.layout.WindowSizeClass
import com.hegocre.nextcloudpasswords.R
import com.hegocre.nextcloudpasswords.ui.NCPScreen

enum class PasswordDetailsPlacement { Hidden, SidePane, BottomSheet }

/**
 * Password details open in a side pane next to the list on expanded width windows, such as an
 * unfolded foldable, and in a bottom sheet otherwise. Editors always get the full width.
 *
 * The opened password lives only in memory, so after the app process is recreated the details
 * stay hidden instead of showing an empty pane.
 */
fun passwordDetailsPlacement(
    windowSizeClass: WindowSizeClass,
    currentScreen: NCPScreen,
    detailsOpen: Boolean,
    hasVisiblePassword: Boolean,
): PasswordDetailsPlacement = when {
    !detailsOpen || !hasVisiblePassword -> PasswordDetailsPlacement.Hidden
    currentScreen == NCPScreen.PasswordEdit || currentScreen == NCPScreen.FolderEdit ->
        PasswordDetailsPlacement.Hidden
    windowSizeClass.isWidthAtLeastBreakpoint(WindowSizeClass.WIDTH_DP_EXPANDED_LOWER_BOUND) ->
        PasswordDetailsPlacement.SidePane
    else -> PasswordDetailsPlacement.BottomSheet
}

@Composable
fun PasswordDetailPane(
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
    content: @Composable (contentModifier: Modifier) -> Unit
) {
    val screenWidth = LocalWindowInfo.current.containerDpSize.width
    val panelWidth = screenWidth * 0.4f

    Surface(
        color = MaterialTheme.colorScheme.surfaceContainer,
        modifier = modifier
            .windowInsetsPadding(
                WindowInsets.safeDrawing.only(WindowInsetsSides.Top + WindowInsetsSides.End)
            )
            .padding(top = 8.dp, end = 16.dp)
            .width(panelWidth)
            .widthIn(min = 320.dp, max = 480.dp)
            .fillMaxHeight()
    ) {
        Column {
            IconButton(
                onClick = onClose,
                modifier = Modifier.align(Alignment.End)
            ) {
                Icon(
                    imageVector = Icons.Filled.Close,
                    contentDescription = stringResource(id = R.string.action_close_password_details)
                )
            }

            content(
                Modifier
                    .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Bottom))
                    .padding(bottom = 16.dp)
            )
        }
    }
}
