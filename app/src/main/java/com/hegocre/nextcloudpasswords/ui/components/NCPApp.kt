package com.hegocre.nextcloudpasswords.ui.components

import android.Manifest
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.exclude
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.text.input.clearText
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.foundation.text.input.setTextAndPlaceCursorAtEnd
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.ScaffoldDefaults
import androidx.compose.material3.SearchBarValue
import androidx.compose.material3.SheetValue
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.rememberBottomSheetState
import androidx.compose.material3.rememberSearchBarState
import androidx.compose.material3.rememberTopAppBarState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.hegocre.nextcloudpasswords.R
import com.hegocre.nextcloudpasswords.api.FoldersApi
import com.hegocre.nextcloudpasswords.ui.NCPScreen
import com.hegocre.nextcloudpasswords.ui.theme.NextcloudPasswordsTheme
import com.hegocre.nextcloudpasswords.ui.viewmodels.PasswordsViewModel
import com.hegocre.nextcloudpasswords.services.autofill.AutofillData
import com.hegocre.nextcloudpasswords.preferences.PreferencesManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.launch
import kotlin.time.Duration.Companion.milliseconds

@OptIn(ExperimentalMaterial3Api::class, FlowPreview::class)
@Composable
fun NextcloudPasswordsApp(
    passwordsViewModel: PasswordsViewModel,
    onLogOut: () -> Unit,
    autofillData: AutofillData?,
    replyAutofill: ((String, String, String) -> Unit)? = null
) {
    val coroutineScope = rememberCoroutineScope()
    val context = LocalContext.current

    val showOTPTab by PreferencesManager.getInstance(context).getShowOTPTab()
        .collectAsState(false, context = Dispatchers.IO)

    val navController = rememberNavController()
    val backstackEntry = navController.currentBackStackEntryAsState()
    val currentScreen = NCPScreen.fromRoute(
        backstackEntry.value?.destination?.route
    )

    val keychain by passwordsViewModel.csEv1Keychain.collectAsState()
    val serverSettings by passwordsViewModel.serverSettings.collectAsState()

    val modalSheetState = rememberBottomSheetState(
        initialValue = SheetValue.Hidden,
        enabledValues = setOf(SheetValue.Hidden, SheetValue.Expanded)
    )

    val needsMasterPassword by passwordsViewModel.needsMasterPassword.collectAsState()
    val masterPasswordInvalid by passwordsViewModel.masterPasswordInvalid.collectAsState()

    val sessionOpen by passwordsViewModel.sessionOpen.collectAsState()
    val offlineEnabled by passwordsViewModel.offlineEnabled.collectAsState()
    val connected by passwordsViewModel.connected.collectAsState()
    val unreachable by passwordsViewModel.vault.unreachable.collectAsState()
    val pending by passwordsViewModel.vault.changes.collectAsState()
    val review = pending.firstOrNull { it.conflict }
    var reviewing by remember { mutableStateOf(false) }
    val online = connected && !unreachable && sessionOpen
    val canWrite = online || (offlineEnabled && (keychain != null ||
        (serverSettings.encryptionCse == 0 && PreferencesManager.getInstance(context).getCSEv1Keychain() == null)))
    val showSessionOpenError by passwordsViewModel.showSessionOpenError.collectAsState()
    val isRefreshing by passwordsViewModel.isRefreshing.collectAsState()

    var showLogOutDialog by rememberSaveable { mutableStateOf(false) }

    val showLocalNetworkAccessDialog by passwordsViewModel.showLocalNetworkAccessDialog.collectAsState()
    val localNetworkPermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { isGranted ->
        if (isGranted) {
            passwordsViewModel.sync()
        }
    }

    val keyboardController = LocalSoftwareKeyboardController.current

    val searchBarState = rememberSearchBarState(
        if (autofillData != null && autofillData is AutofillData.ChoosePwd)
            SearchBarValue.Expanded else SearchBarValue.Collapsed
    )
    val searchQueryState = rememberTextFieldState(
        when (autofillData) {
            is AutofillData.ChoosePwd -> autofillData.searchHint
            is AutofillData.SaveAutofill -> autofillData.searchHint
            is AutofillData.Save -> autofillData.searchHint
            else -> ""
        }
    )
    LaunchedEffect(searchQueryState) {
        snapshotFlow { searchQueryState.text.toString() }
            .debounce { (if (it.isEmpty()) 0L else 150L).milliseconds }
            .collect(passwordsViewModel::setSearchQuery)
    }

    val server = remember {
        passwordsViewModel.server
    }

    NextcloudPasswordsTheme {
        val topBarState = rememberTopAppBarState()
        // The search field stays in place while typing, as hiding it would hide the focused input
        val scrollBehavior = TopAppBarDefaults.enterAlwaysScrollBehavior(
            state = topBarState,
            canScroll = { searchBarState.currentValue != SearchBarValue.Expanded }
        )
        LaunchedEffect(currentScreen) { topBarState.heightOffset = 0f }

        val isListScreen =
            currentScreen != NCPScreen.PasswordEdit && currentScreen != NCPScreen.FolderEdit
        val screenBackgroundColor = if (isListScreen) MaterialTheme.colorScheme.surfaceContainer
        else MaterialTheme.colorScheme.surface

        val addElementButton: @Composable (menuBelowButton: Boolean) -> Unit = remember(currentScreen, online, canWrite, autofillData) {
            { menuBelowButton ->
                AnimatedVisibility(
                    visible = currentScreen != NCPScreen.PasswordEdit &&
                            currentScreen != NCPScreen.FolderEdit && canWrite
                            && currentScreen != NCPScreen.TrashedPasswords,
                    enter = scaleIn(),
                    exit = scaleOut(),
                ) {
                    AddElementButton(
                        onPasswordAdd = {
                            passwordsViewModel.clearVisiblePassword()
                            navController.navigate("${NCPScreen.PasswordEdit.name}/none")
                        },
                        onFolderAdd = if (!online || autofillData is AutofillData.IsSave) null else {
                            {
                                passwordsViewModel.clearVisiblePassword()
                                navController.navigate("${NCPScreen.FolderEdit.name}/none")
                            }
                        },
                        menuBelowButton = menuBelowButton,
                        modifier = if (menuBelowButton) Modifier else Modifier.windowInsetsPadding(
                            WindowInsets.navigationBars.only(WindowInsetsSides.Bottom)
                        )
                    )
                }
            }
        }

        NCPNavigationSuite(
            allScreens = remember (showOTPTab) { NCPScreen.entries.filter {
                !it.hidden && !(it.name == NCPScreen.OTP.name && !showOTPTab)
            } },
            currentScreen = currentScreen,
            onScreenSelected = { screen -> navController.navigateToTopLevelScreen(screen) },
            showNavigation = (autofillData == null || autofillData is AutofillData.ChoosePwd)
                    && currentScreen != NCPScreen.PasswordEdit
                    && currentScreen != NCPScreen.FolderEdit
                    && currentScreen != NCPScreen.TrashedPasswords,
            containerColor = screenBackgroundColor,
            primaryAction = { addElementButton(true) }
        ) { showsNavigationRail ->
            // The detail pane sits next to the Scaffold, so that the top bar only spans the list
            Row {
                Scaffold(
                    modifier = Modifier
                        .weight(1f)
                        .nestedScroll(scrollBehavior.nestedScrollConnection)
                        .imePadding(),
                    containerColor = screenBackgroundColor,
                    // Lists scroll under the navigation bar and end with room for it themselves
                    contentWindowInsets = if (isListScreen) {
                        ScaffoldDefaults.contentWindowInsets
                            .exclude(WindowInsets.navigationBars.only(WindowInsetsSides.Bottom))
                    } else ScaffoldDefaults.contentWindowInsets,
                    topBar = {
                        if (autofillData == null || autofillData is AutofillData.ChoosePwd) {
                            if (currentScreen != NCPScreen.PasswordEdit && currentScreen != NCPScreen.FolderEdit && currentScreen != NCPScreen.TrashedPasswords) {
                                val passwordCounts by passwordsViewModel.passwordCounts.collectAsState()
                                val currentFolderId = backstackEntry.value?.arguments?.getString("folder_uuid")
                                    ?: FoldersApi.DEFAULT_FOLDER_UUID
                                val folders by passwordsViewModel.folders.collectAsState()
                                val currentFolder = remember(currentFolderId, folders.decryptedList) {
                                    folders.decryptedList.find { it.id == currentFolderId }
                                }
                                NCPSearchTopBar(
                                    username = server.username,
                                    serverAddress = server.url,
                                    searchPlaceholder = when (currentScreen) {
                                        NCPScreen.Passwords -> searchPlaceholder(
                                            passwordCount = passwordCounts.total ?: 0
                                        )
                                        NCPScreen.Favorites -> searchPlaceholder(
                                            passwordCount = passwordCounts.favorites ?: 0,
                                            label = stringResource(NCPScreen.Favorites.title)
                                        )
                                        NCPScreen.Folders -> searchPlaceholder(
                                            passwordCount = passwordCounts.folderCounts?.get(currentFolderId) ?: 0,
                                            label = currentFolder?.takeIf { it.id != FoldersApi.DEFAULT_FOLDER_UUID }
                                                ?.label ?: stringResource(NCPScreen.Folders.title)
                                        )
                                        NCPScreen.OTP -> searchPlaceholder(passwordCounts.otp)
                                    },
                                    getAvatarServiceRequest = { passwordsViewModel.getAvatarServiceRequest() },
                                    searchQueryState = searchQueryState,
                                    autofillData = autofillData,
                                    searchBarState = searchBarState,
                                    onTrashedPasswordsClick = {
                                        navController.navigate(NCPScreen.TrashedPasswords.name)
                                    },
                                    onLogoutClick = {
                                        if (pending.isEmpty()) showLogOutDialog = true
                                        else android.widget.Toast.makeText(context, R.string.offline_wait, android.widget.Toast.LENGTH_LONG).show()
                                    },
                                    scrollBehavior = scrollBehavior,
                                )
                            } else {
                                TopAppBar(
                                    title = { Text(text = stringResource(id = currentScreen.title)) },
                                    colors = TopAppBarDefaults.topAppBarColors(containerColor = screenBackgroundColor),
                                    navigationIcon = {
                                        IconButton(onClick = { navController.navigateUp() }) {
                                            Icon(
                                                imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                                                contentDescription = stringResource(id = R.string.navigation_back)
                                            )
                                        }
                                    }
                                )
                            }
                        }
                    },
                    bottomBar = {
                        if (autofillData == null || autofillData is AutofillData.ChoosePwd) {
                            AnimatedVisibility(visible = !connected || unreachable || pending.isNotEmpty() ||
                                (!sessionOpen && showSessionOpenError && !isRefreshing)) {
                                Surface(
                                    color = MaterialTheme.colorScheme.errorContainer,
                                    modifier = Modifier.clickable {
                                        if (review != null) reviewing = true else passwordsViewModel.sync()
                                    }
                                ) {
                                    Text(
                                        text = when {
                                            review != null -> stringResource(R.string.offline_review)
                                            !connected || unreachable -> stringResource(R.string.offline_status, pending.size)
                                            pending.isNotEmpty() -> stringResource(R.string.offline_pending, pending.size)
                                            else -> stringResource(R.string.error_cannot_connect_to_server)
                                        },
                                        style = MaterialTheme.typography.bodySmall,
                                        textAlign = TextAlign.Center,
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(16.dp)
                                    )
                                }
                            }
                        }
                    },
                    floatingActionButton = {
                        if (!showsNavigationRail) addElementButton(false)
                    }
                ) { innerPadding ->
                    NCPNavHost(
                        modifier = Modifier.padding(innerPadding),
                        navController = navController,
                        passwordsViewModel = passwordsViewModel,
                        autofillData = autofillData,
                        modalSheetState = modalSheetState,
                        setVisiblePassword = { password ->
                            passwordsViewModel.setVisiblePassword(password)
                            keyboardController?.hide()
                        },
                        replyAutofill = replyAutofill,
                        createPassword = { newPassword, onSuccess, onFailure ->
                            coroutineScope.launch {
                                val newPwd = newPassword.let {
                                    val currentKeychain = keychain
                                    if (currentKeychain != null) {
                                        it.encrypt(currentKeychain.current, currentKeychain)
                                    } else it
                                }

                                if (passwordsViewModel.createPassword(newPwd).await()) {
                                    onSuccess()
                                } else {
                                    onFailure()
                                }
                            }
                        },
                        updatePassword = { updatedPassword, shouldEncrypt, onSuccess, onFailure ->
                            coroutineScope.launch {
                                val updatedPwd = updatedPassword.let {
                                    val currentKeychain = keychain
                                    if (shouldEncrypt && currentKeychain != null) {
                                        it.encrypt(currentKeychain.current, currentKeychain)
                                    } else it
                                }

                                if (passwordsViewModel.updatePassword(updatedPwd).await()) {
                                    onSuccess()
                                } else {
                                    onFailure()
                                }
                            }
                        },
                        deletePassword = { deletedPassword, onSuccess, onFailure ->
                            coroutineScope.launch {
                                if (passwordsViewModel.deletePassword(deletedPassword).await()) {
                                    onSuccess()
                                } else {
                                    onFailure()
                                }
                            }
                        },
                        searchVisibility = searchBarState.currentValue == SearchBarValue.Expanded,
                        closeSearch = {
                            searchQueryState.clearText()
                            coroutineScope.launch {
                                searchBarState.animateToCollapsed()
                            }
                        },
                    )

                    if (reviewing && review != null) ReviewChange(passwordsViewModel, review) { reviewing = false }
                    if (showLogOutDialog) {
                        LogOutDialog(
                            onDismissRequest = { showLogOutDialog = false },
                            onConfirmButton = onLogOut
                        )
                    }

                    if (needsMasterPassword) {
                        val masterPasswordTextState = rememberTextFieldState()
                        val (savePassword, setSavePassword) = rememberSaveable {
                            mutableStateOf(false)
                        }
                        MasterPasswordDialog(
                            masterPasswordTextState = masterPasswordTextState,
                            savePassword = savePassword,
                            setSavePassword = setSavePassword,
                            onOkClick = {
                                passwordsViewModel.setMasterPassword(masterPasswordTextState.text.toString(), savePassword)
                                masterPasswordTextState.setTextAndPlaceCursorAtEnd("")
                            },
                            errorText = if (masterPasswordInvalid) stringResource(R.string.error_invalid_password) else "",
                            onDismissRequest = { }
                        )
                    }

                    if (showLocalNetworkAccessDialog) {
                        AlertDialog(
                            onDismissRequest = {
                                passwordsViewModel.dismissLocalNetworkAccessDialog()
                            },
                            confirmButton = {
                                TextButton(
                                    onClick = {
                                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.CINNAMON_BUN) {
                                            localNetworkPermissionLauncher.launch(Manifest.permission.ACCESS_LOCAL_NETWORK)
                                        }
                                        passwordsViewModel.dismissLocalNetworkAccessDialog()
                                    }
                                ) {
                                    Text(text = stringResource(id = R.string.grant_permission))
                                }
                            },
                            dismissButton = {
                                TextButton(
                                    onClick = {
                                        passwordsViewModel.dismissLocalNetworkAccessDialog()
                                    }
                                ) {
                                    Text(text = stringResource(id = android.R.string.cancel))
                                }
                            },
                            title = { Text(stringResource(id = R.string.permission_required)) },
                            text = { Text(text = stringResource(id = R.string.dialog_local_network_permission_message)) }
                        )
                    }
                }

                PasswordDetailsHost(
                    passwordsViewModel = passwordsViewModel,
                    keychain = keychain,
                    sessionOpen = canWrite,
                    navController = navController,
                    currentScreen = currentScreen,
                    onDismiss = { passwordsViewModel.clearVisiblePassword() },
                    modalSheetState = modalSheetState
                )
            }
        }
    }
}