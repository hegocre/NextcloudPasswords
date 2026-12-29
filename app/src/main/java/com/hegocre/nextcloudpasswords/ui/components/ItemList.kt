package com.hegocre.nextcloudpasswords.ui.components

import android.widget.Toast
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsBottomHeight
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Autorenew
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.twotone.Security
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment.Companion.CenterVertically
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.hegocre.nextcloudpasswords.R
import com.hegocre.nextcloudpasswords.api.Server
import com.hegocre.nextcloudpasswords.data.folder.Folder
import com.hegocre.nextcloudpasswords.data.password.CustomField
import com.hegocre.nextcloudpasswords.data.password.Password
import com.hegocre.nextcloudpasswords.data.password.UpdatedPassword
import com.hegocre.nextcloudpasswords.ui.theme.NextcloudPasswordsTheme
import com.hegocre.nextcloudpasswords.ui.theme.statusBreached
import com.hegocre.nextcloudpasswords.ui.theme.statusGood
import com.hegocre.nextcloudpasswords.ui.theme.statusWeak
import com.hegocre.nextcloudpasswords.data.otp.OTP
import com.hegocre.nextcloudpasswords.data.otp.OTP.Companion.formatOtp
import com.hegocre.nextcloudpasswords.ui.components.common.RemoteIcon
import com.hegocre.nextcloudpasswords.utils.common.copyToClipboard
import kotlinx.coroutines.delay
import kotlinx.serialization.json.Json
import kotlin.time.Duration.Companion.milliseconds

@Composable
fun MixedLazyColumn(
    passwords: List<Password> = listOf(),
    folders: List<Folder> = listOf(),
    onPasswordClick: ((Password) -> Unit)? = null,
    onPasswordLongClick: ((Password) -> Unit)? = null,
    onFolderClick: ((Folder) -> Unit)? = null,
    onFolderLongClick: ((Folder) -> Unit)? = null,
    shouldShowIcon: Boolean = false,
    getFaviconServiceRequest: ((String) -> Pair<String, Server>)? = null,
    folderPasswordCounts: Map<String, Int>? = null
) {
    val listState = rememberLazyListState()
    val knobRatio = (10f / (passwords.size + folders.size)).coerceIn(0f, 1f)
    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .then(
                if (knobRatio == 1f) Modifier else Modifier.scrollbar(
                    state = listState,
                    horizontal = false,
                    visibleAlpha = 0.5f,
                    fixedKnobRatio = knobRatio,
                    knobCornerRadius = 0.dp
                )
            ),
        state = listState,
        contentPadding = SegmentedListPadding,
        verticalArrangement = Arrangement.spacedBy(ListItemDefaults.SegmentedGap)
    ) {
        val folderCount = folders.size
        val rowCount = folderCount + (passwords.size)
        itemsIndexed(items = folders, key = { _, folder -> "folder_${folder.id}" }) { index, folder ->
            FolderRow(
                folder = folder,
                passwordCount = folderPasswordCounts?.let { folderPasswordCounts[folder.id] ?: 0 },
                onFolderClick = onFolderClick,
                onFolderLongClick = onFolderLongClick,
                modifier = Modifier.clip(segmentedRowShape(index, rowCount))
            )
        }
        itemsIndexed(items = passwords, key = { _, password -> "password_${password.id}" }) { index, password ->
            PasswordRow(
                password = password,
                shouldShowIcon = shouldShowIcon,
                onPasswordClick = onPasswordClick,
                onPasswordLongClick = onPasswordLongClick,
                getFaviconServiceRequest = getFaviconServiceRequest,
                modifier = Modifier.clip(segmentedRowShape(folderCount + index, rowCount))
            )
        }
        navigationBarSpace()
    }
}

@Composable
fun OTPLazyColumn(
    updatePassword: (updatedPassword: UpdatedPassword, shouldEncrypt: Boolean, onSuccess: () -> Unit, onFailure: () -> Unit) -> Unit,
    passwords: List<Password> = listOf(),
    onPasswordLongClick: ((Password) -> Unit)? = null,
    shouldShowIcon: Boolean = false,
    getFaviconServiceRequest: ((String) -> Pair<String, Server>)? = null,
) {
    val listState = rememberLazyListState()
    val knobRatio = (10f / passwords.size).coerceIn(0f, 1f)
    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .then(
                if (knobRatio == 1f) Modifier else Modifier.scrollbar(
                    state = listState,
                    horizontal = false,
                    visibleAlpha = 0.5f,
                    fixedKnobRatio = knobRatio,
                    knobCornerRadius = 0.dp
                )
            ),
        state = listState,
        contentPadding = SegmentedListPadding,
        verticalArrangement = Arrangement.spacedBy(ListItemDefaults.SegmentedGap)
    ) {
        itemsIndexed(items = passwords, key = { _, password -> password.id }) { index, password ->
            PasswordOTPRow(
                password = password,
                shouldShowIcon = shouldShowIcon,
                onPasswordLongClick = onPasswordLongClick,
                getFaviconServiceRequest = getFaviconServiceRequest,
                updatePassword = updatePassword,
                modifier = Modifier.clip(segmentedRowShape(index, passwords.size))
            )
        }
        navigationBarSpace()
    }
}

// Rows are drawn as one segmented group on a tinted background, as in Material 3 Expressive lists
private val SegmentedListPadding = PaddingValues(horizontal = 8.dp, vertical = 8.dp)

// The list scrolls under the navigation bar, so its last row must still be able to clear it
private fun LazyListScope.navigationBarSpace() {
    item { Spacer(modifier = Modifier.windowInsetsBottomHeight(WindowInsets.navigationBars)) }
}

@Composable
private fun segmentedRowShape(index: Int, count: Int): Shape =
    ListItemDefaults.segmentedShapes(index = index, count = count).shape

@Composable
fun PasswordRow(
    password: Password,
    modifier: Modifier = Modifier,
    shouldShowIcon: Boolean = false,
    onPasswordClick: ((Password) -> Unit)? = null,
    onPasswordLongClick: ((Password) -> Unit)? = null,
    getFaviconServiceRequest: ((String) -> Pair<String, Server>)? = null,
) {
    ListItem(
        verticalAlignment = CenterVertically,
        modifier = modifier
            .combinedClickable(
                onClick = {
                    onPasswordClick?.invoke(password)
                },
                onLongClick = {
                    onPasswordLongClick?.invoke(password)
                }
            ),
        content = {
            Text(
                text = password.label,
            )
        },
        supportingContent = if (password.username.isNotBlank()) {
            {
                Text(
                    text = password.username,
                )
            }
        } else null,
        trailingContent = if (password.status != 3) {
            {
                Icon(
                    imageVector = Icons.TwoTone.Security,
                    contentDescription = stringResource(id = R.string.password_attr_security_status),
                    modifier = Modifier
                        .size(40.dp)
                        .padding(all = 8.dp),
                    tint = (when (password.status) {
                        0 -> MaterialTheme.colorScheme.statusGood
                        1 -> MaterialTheme.colorScheme.statusWeak
                        2 -> MaterialTheme.colorScheme.statusBreached
                        else -> Color.Unspecified
                    })
                )
            }
        } else null,
        leadingContent = if (shouldShowIcon) {
            {
                getFaviconServiceRequest?.let { faviconServiceRequest ->
                    val (url, server) = remember (
                        password.url,
                        password.label,
                        faviconServiceRequest
                    ) {
                        faviconServiceRequest(password.url.ifBlank { password.label })
                    }
                    RemoteIcon(
                        url = url,
                        server = server,
                        placeholder = Icons.Outlined.Lock,
                        contentDescription = stringResource(R.string.content_description_site_favicon),
                        modifier = Modifier
                            .size(45.dp)
                            .padding(all = 8.dp)
                            .clip(RoundedCornerShape(4.dp))
                    )
                }
            }
        } else null,
    )
}


@Composable
fun PasswordOTPRow(
    password: Password,
    modifier: Modifier = Modifier,
    updatePassword: (updatedPassword: UpdatedPassword, shouldEncrypt: Boolean, onSuccess: () -> Unit, onFailure: () -> Unit) -> Unit,
    shouldShowIcon: Boolean = false,
    onPasswordLongClick: ((Password) -> Unit)? = null,
    getFaviconServiceRequest: ((String) -> Pair<String, Server>)? = null,
) {
    val context = LocalContext.current

    val customFields = remember(password.customFields) {
        try {
            if (password.customFields.isNotBlank()) {
                Json.decodeFromString<List<CustomField>>(password.customFields)
            } else {
                listOf()
            }
        } catch (_: Exception) {
            listOf()
        }
    }

    val customFieldOtp = remember(customFields) {
        customFields.find { it.label == OTP.CUSTOM_FIELD_LABEL }
    }

    customFieldOtp?.let { otpField ->
        var otp by remember(otpField) {
            mutableStateOf(
                try {
                    Json.decodeFromString<OTP>(otpField.value)
                } catch (_: Exception) {
                    null
                }
            )
        }

        otp?.let { otpNotNull ->
            var currentOtp by remember(otpNotNull) {
                mutableStateOf(runCatching { otpNotNull.getCurrent() }.getOrElse { Pair(null, null) })
            }
            currentOtp.first?.let { code ->
                val progress = remember { Animatable(0f) }
                var waitingForNewRevision by remember(password.id) { mutableStateOf(false) }
                var initialRevision by remember(password.id) { mutableStateOf(password.revision) }

                LaunchedEffect(password.revision) {
                    if (password.revision != initialRevision) {
                        waitingForNewRevision = false
                        initialRevision = password.revision
                    }
                }

                ListItem(
                    verticalAlignment = CenterVertically,
                    content = {
                        Text(
                            text = "${password.label} (${password.username})",
                            style = LocalTextStyle.current.copy(fontSize = 12.sp, lineHeight = 20.sp)
                        )
                    },
                    supportingContent = {
                        Text(
                            text = code.formatOtp(),
                            maxLines = 1,
                            style = LocalTextStyle.current.copy(fontSize = 24.sp)
                        )
                    },
                    leadingContent = if (shouldShowIcon) {
                        {
                            getFaviconServiceRequest?.let { faviconServiceRequest ->
                                val (url, server) = remember (
                                    password.url, password.label, faviconServiceRequest
                                ) {
                                    faviconServiceRequest(password.url.ifBlank { password.label })
                                }
                                RemoteIcon(
                                    url = url,
                                    server = server,
                                    placeholder = Icons.Outlined.Lock,
                                    contentDescription = stringResource(R.string.content_description_site_favicon),
                                    modifier = Modifier
                                        .size(45.dp)
                                        .padding(all = 8.dp)
                                        .clip(RoundedCornerShape(4.dp))
                                )
                            }
                        }
                    } else null,
                    trailingContent = {
                        Row {
                            if (otp?.type == OTP.Companion.Type.HOTP) {
                                if (waitingForNewRevision) {
                                    CircularProgressIndicator(
                                        modifier = Modifier
                                            .align(CenterVertically)
                                            .padding(end = 16.dp)
                                            .width(20.dp)
                                            .height(20.dp),
                                        trackColor = Color.Transparent,
                                        strokeWidth = 2.dp
                                    )
                                } else {
                                    val resources = LocalResources.current

                                    IconButton(onClick = {
                                        waitingForNewRevision = true
                                        initialRevision = password.revision
                                        val newOtp = otpNotNull.getNext()
                                        otp = newOtp

                                        if (password.editable) {
                                            customFields.indexOfFirst { it.label == OTP.CUSTOM_FIELD_LABEL }.let { otpIndex ->
                                                if (otpIndex != -1) {
                                                    val newCustomFields = customFields.toMutableList()
                                                    newCustomFields[otpIndex] = CustomField(
                                                        label = OTP.CUSTOM_FIELD_LABEL,
                                                        type = CustomField.TYPE_DATA,
                                                        value = Json.encodeToString(newOtp),
                                                    )
                                                    val encodedCustomFields = Json.encodeToString(newCustomFields)

                                                    val updatedPassword = UpdatedPassword(
                                                        id = password.id,
                                                        revision = password.revision,
                                                        password = password.password,
                                                        label = password.label,
                                                        username = password.username,
                                                        url = password.url,
                                                        notes = password.notes,
                                                        customFields = encodedCustomFields,
                                                        hash = password.hash,
                                                        cseType = "none",
                                                        cseKey = "",
                                                        folder = password.folder,
                                                        edited = password.edited,
                                                        hidden = password.hidden,
                                                        favorite = password.favorite
                                                    )

                                                    updatePassword(
                                                        updatedPassword,
                                                        password.cseType == "CSEv1r1",
                                                        {},
                                                        {
                                                            waitingForNewRevision = false
                                                            Toast.makeText(
                                                                context,
                                                                resources.getString(R.string.error_could_not_sync_counter),
                                                                Toast.LENGTH_LONG
                                                            ).show()
                                                        }
                                                    )
                                                } else {
                                                    waitingForNewRevision = false
                                                }
                                            }
                                        } else {
                                            waitingForNewRevision = false
                                        }
                                    }) {
                                        Icon(
                                            imageVector = Icons.Default.Autorenew,
                                            contentDescription = stringResource(id = R.string.generate_next_otp_hotp)
                                        )
                                    }
                                }
                            }

                            if (currentOtp.second != null && otpNotNull.type == OTP.Companion.Type.TOTP) {
                                CircularProgressIndicator(
                                    progress = { progress.value },
                                    modifier = Modifier
                                        .scale(scaleX = -1f, scaleY = 1f)
                                        .align(CenterVertically)
                                        .padding(horizontal = 14.dp)
                                        .width(20.dp)
                                        .height(20.dp),
                                    trackColor = Color.Transparent,
                                    strokeWidth = 3.dp
                                )
                            }
                        }
                    },
                    colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                    // The background is drawn around the extra vertical padding, so the row fills its card
                    modifier = modifier
                        .background(MaterialTheme.colorScheme.surface)
                        .combinedClickable(
                            onClick = {
                                context.copyToClipboard(code, isSensitive = true)
                            },
                            onLongClick = {
                                onPasswordLongClick?.invoke(password)
                            }
                        )
                        .padding(vertical = 4.dp)
                )

                currentOtp.second?.let { endTimeInMillis ->
                    if (otpNotNull.type == OTP.Companion.Type.TOTP) {
                        LaunchedEffect(endTimeInMillis) {
                            val totalMillis = otpNotNull.period * 1000f
                            val remaining = endTimeInMillis - System.currentTimeMillis()

                            if (remaining > 0L && totalMillis > 0f) {
                                progress.snapTo((remaining / totalMillis).coerceIn(0f, 1f))
                                progress.animateTo(
                                    targetValue = 0f,
                                    animationSpec = tween(
                                        durationMillis = remaining.toInt(),
                                        easing = LinearEasing
                                    )
                                )
                            } else {
                                progress.snapTo(0f)
                            }
                        }

                        LaunchedEffect(endTimeInMillis) {
                            val remaining = endTimeInMillis - System.currentTimeMillis()
                            if (remaining > 0L) {
                                delay(remaining.milliseconds)
                            }
                            currentOtp = otpNotNull.getCurrent()
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun FolderRow(
    folder: Folder,
    modifier: Modifier = Modifier,
    passwordCount: Int? = null,
    onFolderClick: ((Folder) -> Unit)? = null,
    onFolderLongClick: ((Folder) -> Unit)? = null,
    containerColor: Color? = null
) {
    ListItem(
        verticalAlignment = CenterVertically,
        leadingContent = {
            Image(
                imageVector = Icons.Filled.Folder,
                contentDescription = stringResource(R.string.content_description_folder_icon),
                colorFilter = ColorFilter.tint(MaterialTheme.colorScheme.primary),
                modifier = Modifier
                    .size(45.dp)
                    .padding(8.dp)
            )
        },
        content = {
            Text(text = folder.label)
        },
        trailingContent = passwordCount?.let { count ->
            {
                Text(
                    text = count.toString(),
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        },
        modifier = modifier
            .combinedClickable(
                onClick = {
                    onFolderClick?.invoke(folder)
                },
                onLongClick = {
                    onFolderLongClick?.invoke(folder)
                }
            ),
        colors = ListItemDefaults.colors()
            .copy(
                containerColor = containerColor ?: ListItemDefaults.colors().containerColor,
                draggedContainerColor = ListItemDefaults.colors().draggedContainerColor
            )
    )
}

// Scrollbars added from https://stackoverflow.com/questions/66341823/jetpack-compose-scrollbars/71932181#71932181
@Composable
fun Modifier.scrollbar(
    state: LazyListState,
    horizontal: Boolean,
    alignEnd: Boolean = true,
    thickness: Dp = 4.dp,
    fixedKnobRatio: Float? = null,
    knobCornerRadius: Dp = 4.dp,
    trackCornerRadius: Dp = 2.dp,
    knobColor: Color = MaterialTheme.colorScheme.onSurface,
    padding: Dp = 0.dp,
    visibleAlpha: Float = 1f,
    hiddenAlpha: Float = 0f,
    fadeInAnimationDurationMs: Int = 150,
    fadeOutAnimationDurationMs: Int = 500,
    fadeOutAnimationDelayMs: Int = 1000,
): Modifier {
    check(thickness > 0.dp) { "Thickness must be a positive integer." }
    check(fixedKnobRatio == null || fixedKnobRatio < 1f) {
        "A fixed knob ratio must be smaller than 1."
    }
    check(knobCornerRadius >= 0.dp) { "Knob corner radius must be greater than or equal to 0." }
    check(trackCornerRadius >= 0.dp) { "Track corner radius must be greater than or equal to 0." }
    check(hiddenAlpha <= visibleAlpha) { "Hidden alpha cannot be greater than visible alpha." }
    check(fadeInAnimationDurationMs >= 0) {
        "Fade in animation duration must be greater than or equal to 0."
    }
    check(fadeOutAnimationDurationMs >= 0) {
        "Fade out animation duration must be greater than or equal to 0."
    }
    check(fadeOutAnimationDelayMs >= 0) {
        "Fade out animation delay must be greater than or equal to 0."
    }

    val targetAlpha =
        if (state.isScrollInProgress) {
            visibleAlpha
        } else {
            hiddenAlpha
        }
    val animationDurationMs =
        if (state.isScrollInProgress) {
            fadeInAnimationDurationMs
        } else {
            fadeOutAnimationDurationMs
        }
    val animationDelayMs =
        if (state.isScrollInProgress) {
            0
        } else {
            fadeOutAnimationDelayMs
        }

    val alpha by
    animateFloatAsState(
        targetValue = targetAlpha,
        animationSpec =
        tween(delayMillis = animationDelayMs, durationMillis = animationDurationMs),
        label = "alpha"
    )

    return drawWithContent {
        drawContent()

        state.layoutInfo.visibleItemsInfo.firstOrNull()?.let { firstVisibleItem ->
            if (state.isScrollInProgress || alpha > 0f) {
                // Size of the viewport, the entire size of the scrollable composable we are decorating with
                // this scrollbar.
                val viewportSize =
                    if (horizontal) {
                        size.width
                    } else {
                        size.height
                    } - padding.toPx() * 2

                // The size of the first visible item. We use this to estimate how many items can fit in the
                // viewport. Of course, this works perfectly when all items have the same size. When they
                // don't, the scrollbar knob size will grow and shrink as we scroll.
                val firstItemSize = firstVisibleItem.size

                // The *estimated* size of the entire scrollable composable, as if it's all on screen at
                // once. It is estimated because it's possible that the size of the first visible item does
                // not represent the size of other items. This will cause the scrollbar knob size to grow
                // and shrink as we scroll, if the item sizes are not uniform.
                val estimatedFullListSize = firstItemSize * state.layoutInfo.totalItemsCount

                // The difference in position between the first pixels visible in our viewport as we scroll
                // and the top of the fully-populated scrollable composable, if it were to show all the
                // items at once. At first, the value is 0 since we start all the way to the top (or start
                // edge). As we scroll down (or towards the end), this number will grow.
                val viewportOffsetInFullListSpace =
                    state.firstVisibleItemIndex * firstItemSize + state.firstVisibleItemScrollOffset

                // Where we should render the knob in our composable.
                val knobPosition =
                    (viewportSize / estimatedFullListSize) * viewportOffsetInFullListSpace + padding.toPx()
                // How large should the knob be.
                val knobSize =
                    fixedKnobRatio?.let { it * viewportSize }
                        ?: ((viewportSize * viewportSize) / estimatedFullListSize)

                // Draw the knob
                drawRoundRect(
                    color = knobColor,
                    topLeft =
                    when {
                        // When the scrollbar is horizontal and aligned to the bottom:
                        horizontal && alignEnd -> Offset(
                            knobPosition,
                            size.height - thickness.toPx()
                        )
                        // When the scrollbar is horizontal and aligned to the top:
                        horizontal && !alignEnd -> Offset(knobPosition, 0f)
                        // When the scrollbar is vertical and aligned to the end:
                        alignEnd -> Offset(size.width - thickness.toPx(), knobPosition)
                        // When the scrollbar is vertical and aligned to the start:
                        else -> Offset(0f, knobPosition)
                    },
                    size =
                    if (horizontal) {
                        Size(knobSize, thickness.toPx())
                    } else {
                        Size(thickness.toPx(), knobSize)
                    },
                    alpha = alpha,
                    cornerRadius = CornerRadius(
                        x = knobCornerRadius.toPx(),
                        y = knobCornerRadius.toPx()
                    ),
                )
            }
        }
    }
}

@Preview
@Composable
fun PasswordRowPreview() {
    NextcloudPasswordsTheme {
        PasswordRow(
            password = Password(
                id = "",
                label = "Nextcloud",
                username = "john_doe",
                password = "secret_value",
                url = "https://nextcloud.com/",
                notes = "",
                customFields = "",
                status = 0,
                statusCode = "GOOD",
                hash = "",
                folder = "",
                revision = "",
                share = null,
                shared = false,
                cseType = "",
                cseKey = "",
                sseType = "",
                client = "",
                hidden = false,
                trashed = false,
                favorite = true,
                editable = true,
                edited = 0,
                created = 0,
                updated = 0
            ),
            shouldShowIcon = false
        )
    }
}

@Preview
@Composable
fun PasswordOTPRowPreview() {
    NextcloudPasswordsTheme {
        PasswordOTPRow(
            password = Password(
                id = "",
                label = "Nextcloud Cloud Hosting",
                username = "john_doe@nextcloud.example",
                password = "secret_value",
                url = "https://nextcloud.com/",
                notes = "",
                customFields = Json.encodeToString(listOf(CustomField(
                    label = OTP.CUSTOM_FIELD_LABEL,
                    type = CustomField.TYPE_DATA,
                    value = Json.encodeToString(OTP(secret = "ABABABABBABABABABABABABABBABA"))
                ))),
                status = 0,
                statusCode = "GOOD",
                hash = "",
                folder = "",
                revision = "",
                share = null,
                shared = false,
                cseType = "",
                cseKey = "",
                sseType = "",
                client = "",
                hidden = false,
                trashed = false,
                favorite = true,
                editable = true,
                edited = 0,
                created = 0,
                updated = 0
            ),
            shouldShowIcon = false,
            updatePassword = { _, _, _, _ -> }
        )
    }
}

@Preview
@Composable
fun FolderRowPreview() {
    NextcloudPasswordsTheme {
        FolderRow(
            folder = Folder(
                id = "",
                label = "Management",
                parent = "00000000-0000-0000-0000-000000000000",
                revision = "",
                cseType = "",
                cseKey = "",
                sseType = "",
                client = "",
                hidden = false,
                trashed = false,
                favorite = false,
                created = 0,
                updated = 0,
                edited = 0
            )
        )
    }
}