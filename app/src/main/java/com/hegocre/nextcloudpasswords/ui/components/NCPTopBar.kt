package com.hegocre.nextcloudpasswords.ui.components

import android.content.Intent
import android.content.res.Configuration
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.input.clearText
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.Logout
import androidx.compose.material.icons.filled.AccountCircle
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.outlined.AccountCircle
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.ManageAccounts
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material3.BasicAlertDialog
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SearchBarDefaults
import androidx.compose.material3.SearchBarState
import androidx.compose.material3.SearchBarValue
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.TopAppBarScrollBehavior
import androidx.compose.material3.rememberSearchBarState
import androidx.compose.material3.rememberTopAppBarState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.DialogProperties
import com.hegocre.nextcloudpasswords.R
import com.hegocre.nextcloudpasswords.api.Server
import com.hegocre.nextcloudpasswords.ui.theme.NextcloudPasswordsTheme
import com.hegocre.nextcloudpasswords.services.autofill.AutofillData
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

@Composable
fun NCPSearchTopBar(
    getServer: () -> Server,
    modifier: Modifier = Modifier,
    searchPlaceholder: String = stringResource(R.string.action_search),
    scrollBehavior: TopAppBarScrollBehavior = TopAppBarDefaults.enterAlwaysScrollBehavior(
        rememberTopAppBarState()
    ),
    getAvatarServiceRequest: () -> Pair<String, Server>,
    searchQueryState: TextFieldState = rememberTextFieldState(),
    autofillData: AutofillData? = null,
    onTrashedPasswordsClick: () -> Unit = {},
    onLogoutClick: () -> Unit = {},
    searchBarState: SearchBarState = rememberSearchBarState(),
) {
    // The status bar inset stays put, so the list never scrolls under the status bar icons
    Column(
        modifier = modifier
            .background(MaterialTheme.colorScheme.surfaceContainer)
            .windowInsetsPadding(SearchBarDefaults.windowInsets.only(WindowInsetsSides.Top))
    ) {
        CollapsingOnScroll(scrollBehavior = scrollBehavior) {
            SearchPillAppBar(
                searchQueryState = searchQueryState,
                searchBarState = searchBarState,
                placeholder = searchPlaceholder,
                actions = {
                    if (autofillData == null) {
                        AccountMenuButton(
                            getServer = getServer,
                            userAvatar = { size ->
                                val (url, server) = getAvatarServiceRequest()

                                RemoteIcon(
                                    url = url,
                                    server = server,
                                    placeholder = Icons.Outlined.AccountCircle,
                                    contentDescription = "",
                                    modifier = Modifier
                                        .clip(CircleShape)
                                        .size(size)
                                )
                            },
                            onTrashedPasswordsClick = onTrashedPasswordsClick,
                            onLogoutClick = onLogoutClick
                        )
                    }
                }
            )
        }
    }
}

/**
 * The search field placeholder names the scope of the search and how many passwords it covers,
 * since the list has no title of its own. [label] is given for a folder other than the root.
 */
@Composable
fun searchPlaceholder(passwordCount: Int?, label: String? = null): String = when {
    passwordCount == null -> stringResource(R.string.action_search)
    label == null -> stringResource(R.string.action_search_with_count, passwordCount)
    else -> stringResource(R.string.action_search_in_place_with_count, label, passwordCount)
}

/**
 * An always visible search field that filters the content below it as the user types, instead of
 * opening a separate results view.
 */
@Composable
fun SearchPillAppBar(
    searchQueryState: TextFieldState,
    searchBarState: SearchBarState,
    placeholder: String = stringResource(R.string.action_search),
    actions: @Composable RowScope.() -> Unit = {}
) {
    val keyboardController = LocalSoftwareKeyboardController.current
    val focusManager = LocalFocusManager.current
    val coroutineScope = rememberCoroutineScope()
    LaunchedEffect(searchBarState.currentValue) {
        if (searchBarState.currentValue == SearchBarValue.Collapsed) focusManager.clearFocus()
    }

    // AppBarWithSearch is not used, because it disables the keyboard in its collapsed field and
    // expects a separate expanded results view, while search here filters the list in place
    Row(
        modifier = Modifier
            .windowInsetsPadding(SearchBarDefaults.windowInsets)
            .padding(vertical = 8.dp)
            .padding(end = 4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        val showClearText by remember { derivedStateOf { searchQueryState.text.isNotEmpty() } }
        Surface(
            shape = SearchBarDefaults.inputFieldShape,
            color = SearchBarDefaults.colors().containerColor,
            modifier = Modifier
                .weight(1f)
                .padding(start = 16.dp, end = 8.dp)
        ) {
            SearchBarDefaults.InputField(
                textFieldState = searchQueryState,
                searchBarState = searchBarState,
                onSearch = { keyboardController?.hide() },
                modifier = Modifier.fillMaxWidth(),
                placeholder = {
                    Text(text = placeholder, maxLines = 1, overflow = TextOverflow.Ellipsis)
                },
                leadingIcon = {
                    if (searchBarState.currentValue == SearchBarValue.Expanded) {
                        IconButton(onClick = {
                            searchQueryState.clearText()
                            coroutineScope.launch {
                                searchBarState.animateToCollapsed()
                            }
                        }) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                                contentDescription = stringResource(id = R.string.navigation_back)
                            )
                        }
                    } else {
                        Icon(imageVector = Icons.Outlined.Search, contentDescription = null)
                    }
                },
                trailingIcon = if (showClearText) {
                    {
                        IconButton(onClick = { searchQueryState.clearText() }) {
                            Icon(
                                imageVector = Icons.Default.Clear,
                                contentDescription = stringResource(id = R.string.action_clear_search_query)
                            )
                        }
                    }
                } else null
            )
        }
        actions()
    }
}

@Composable
private fun AccountMenuButton(
    getServer: () -> Server,
    userAvatar: @Composable (Dp) -> Unit,
    onTrashedPasswordsClick: () -> Unit,
    onLogoutClick: () -> Unit
) {
    var menuExpanded by rememberSaveable { mutableStateOf(false) }
    // Not remembered, so that the menu shows the current account after switching to another one
    val server = getServer()

    Box {
        IconButton(onClick = { menuExpanded = true }) {
            userAvatar(32.dp)
        }

        PopupAppMenu(
            username = server.username,
            serverAddress = server.url,
            menuExpanded = menuExpanded,
            userAvatar = userAvatar,
            onDismissRequest = { menuExpanded = false },
            onTrashedPasswordsClick = onTrashedPasswordsClick,
            onLogoutClick = onLogoutClick
        )
    }
}

/**
 * Slides [content] up and out of view as the list scrolls, driven by [scrollBehavior] in the same
 * way as a top app bar, so an enter always behavior brings it back on any scroll up.
 */
@Composable
private fun CollapsingOnScroll(
    scrollBehavior: TopAppBarScrollBehavior,
    content: @Composable () -> Unit
) {
    val state = scrollBehavior.state

    Layout(
        content = content,
        modifier = Modifier
            .fillMaxWidth()
            .clipToBounds()
    ) { measurables, constraints ->
        val placeable = measurables.single().measure(constraints.copy(minHeight = 0))
        val expandedHeight = placeable.height.toFloat()
        if (state.heightOffsetLimit != -expandedHeight) state.heightOffsetLimit = -expandedHeight

        val height = (expandedHeight + state.heightOffset).roundToInt().coerceIn(0, placeable.height)
        layout(constraints.maxWidth, height) {
            placeable.placeRelative(0, height - placeable.height)
        }
    }
}

@Composable
fun PopupAppMenu(
    username: String,
    serverAddress: String,
    menuExpanded: Boolean,
    userAvatar: @Composable (Dp) -> Unit,
    onDismissRequest: () -> Unit,
    onTrashedPasswordsClick: () -> Unit,
    onLogoutClick: () -> Unit
) {
    val context = LocalContext.current

    val dismissSheet = Modifier
        .pointerInput(Unit) {
            detectTapGestures {
                onDismissRequest()
            }
        }

    val orientation = LocalConfiguration.current.orientation

    if (menuExpanded) {
        BasicAlertDialog(
            onDismissRequest = onDismissRequest,
            modifier = Modifier.fillMaxWidth().then(dismissSheet),
            properties = DialogProperties(
                usePlatformDefaultWidth = false
            )
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .fillMaxHeight(),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {

                if (orientation == Configuration.ORIENTATION_PORTRAIT) {
                    Spacer(
                        modifier = Modifier
                            .height(72.dp)
                    )
                }

                Surface(
                    modifier = Modifier
                        .padding(horizontal = 16.dp)
                        .readableFormWidth()
                        .clickable(
                            enabled = false,
                            onClick = {},
                            indication = null,
                            interactionSource = remember { MutableInteractionSource() }
                        ),
                    color = MaterialTheme.colorScheme.surface,
                    shape = MaterialTheme.shapes.large
                ) {
                    Column(
                        modifier = Modifier
                            .padding(vertical = 8.dp)
                            .verticalScroll(rememberScrollState()),
                    ) {
                        Row(
                            modifier = Modifier
                                .padding(vertical = 12.dp)
                                .padding(horizontal = 16.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Box(
                                modifier = Modifier
                                    .padding(all = 8.dp)
                                    .padding(end = 12.dp)
                            ) {
                                userAvatar(40.dp)
                            }

                            Column {
                                Text(
                                    text = username,
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold,
                                    textAlign = TextAlign.Start
                                )

                                CompositionLocalProvider(
                                    LocalContentColor provides MaterialTheme.colorScheme.onSurfaceVariant
                                ) {
                                    Text(
                                        text = serverAddress,
                                        style = MaterialTheme.typography.bodyMedium,
                                        fontSize = 14.sp
                                    )
                                }
                            }
                        }

                        HorizontalDivider(modifier = Modifier.padding(vertical = 8.dp))

                        DropdownMenuItem(
                            onClick = {
                                onTrashedPasswordsClick()
                                onDismissRequest()
                            },
                            text = {
                                Text(
                                    text = stringResource(id = R.string.deleted_passwords),
                                    modifier = Modifier.padding(end = 16.dp)
                                )
                            },
                            leadingIcon = {
                                Icon(
                                    imageVector = Icons.Outlined.Delete,
                                    contentDescription = stringResource(id = R.string.deleted_passwords),
                                    modifier = Modifier
                                        .padding(end = 8.dp)
                                        .padding(start = 16.dp)
                                )
                            }
                        )

                        HorizontalDivider(modifier = Modifier.padding(vertical = 8.dp))

                        DropdownMenuItem(
                            onClick = {
                                val intent =
                                    Intent("com.hegocre.nextcloudpasswords.action.settings")
                                        .setPackage(context.packageName)
                                context.startActivity(intent)
                                onDismissRequest()
                            },
                            text = {
                                Text(
                                    text = stringResource(id = R.string.screen_settings),
                                    modifier = Modifier.padding(end = 16.dp)
                                )
                            },
                            leadingIcon = {
                                Icon(
                                    imageVector = Icons.Outlined.Settings,
                                    contentDescription = stringResource(id = R.string.screen_settings),
                                    modifier = Modifier
                                        .padding(end = 8.dp)
                                        .padding(start = 16.dp)
                                )
                            }
                        )

                        DropdownMenuItem(
                            onClick = {
                                val intent =
                                    Intent("com.hegocre.nextcloudpasswords.action.accounts")
                                        .setPackage(context.packageName)
                                context.startActivity(intent)
                                onDismissRequest()
                            },
                            text = {
                                Text(
                                    text = stringResource(id = R.string.screen_manage_accounts),
                                    modifier = Modifier.padding(end = 16.dp)
                                )
                            },
                            leadingIcon = {
                                Icon(
                                    imageVector = Icons.Outlined.ManageAccounts,
                                    contentDescription = stringResource(id = R.string.screen_manage_accounts),
                                    modifier = Modifier
                                        .padding(end = 8.dp)
                                        .padding(start = 16.dp)
                                )
                            }
                        )

                        DropdownMenuItem(
                            onClick = {
                                val intent = Intent("com.hegocre.nextcloudpasswords.action.about")
                                    .setPackage(context.packageName)
                                context.startActivity(intent)
                                onDismissRequest()
                            },
                            text = {
                                Text(
                                    text = stringResource(id = R.string.screen_about),
                                    modifier = Modifier.padding(end = 16.dp)
                                )
                            },
                            leadingIcon = {
                                Icon(
                                    imageVector = Icons.Outlined.Info,
                                    contentDescription = stringResource(id = R.string.screen_about),
                                    modifier = Modifier
                                        .padding(end = 8.dp)
                                        .padding(start = 16.dp)
                                )
                            }
                        )

                        DropdownMenuItem(
                            onClick = {
                                onLogoutClick()
                                onDismissRequest()
                            },
                            text = {
                                Text(
                                    text = stringResource(R.string.action_log_out),
                                    modifier = Modifier.padding(end = 16.dp)
                                )
                            },
                            leadingIcon = {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Outlined.Logout,
                                    contentDescription = stringResource(id = R.string.action_log_out),
                                    modifier = Modifier
                                        .padding(end = 8.dp)
                                        .padding(start = 16.dp)
                                )
                            }
                        )

                        HorizontalDivider(modifier = Modifier.padding(vertical = 8.dp))

                        CompositionLocalProvider(
                            LocalContentColor provides MaterialTheme.colorScheme.onSurfaceVariant
                        ) {
                            Text(
                                text = "${stringResource(id = R.string.app_name)} v${
                                    stringResource(
                                        id = R.string.version_name
                                    )
                                }(${
                                    stringResource(
                                        id = R.string.version_code
                                    )
                                })",
                                style = MaterialTheme.typography.labelSmall,
                                textAlign = TextAlign.Center,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 8.dp)
                            )
                        }
                    }
                }

                Spacer(
                    modifier = Modifier
                        .weight(1f)
                )
            }
        }
    }
}

@Preview
@Composable
fun SearchBarPreview() {
    NextcloudPasswordsTheme {
        SearchPillAppBar(
            searchQueryState = rememberTextFieldState(),
            searchBarState = rememberSearchBarState()
        )
    }
}

@Preview
@Composable
private fun PopupAppMenuPreview() {
    NextcloudPasswordsTheme {
        PopupAppMenu(
            username = "johndoe",
            serverAddress = "https://example.com",
            menuExpanded = true,
            userAvatar = { IconButton({}) { Icon(
                Icons.Default.AccountCircle,
                contentDescription = "",
            ) } },
            onDismissRequest = { },
            onTrashedPasswordsClick = { },
            onLogoutClick = { }
        )
    }
}