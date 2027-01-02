package com.hegocre.nextcloudpasswords.ui.components

import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.input.setTextAndPlaceCursorAtEnd
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.SheetState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavHostController
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.navArgument
import com.hegocre.nextcloudpasswords.R
import com.hegocre.nextcloudpasswords.api.FoldersApi
import com.hegocre.nextcloudpasswords.data.folder.DeletedFolder
import com.hegocre.nextcloudpasswords.data.folder.Folder
import com.hegocre.nextcloudpasswords.data.folder.NewFolder
import com.hegocre.nextcloudpasswords.data.folder.UpdatedFolder
import com.hegocre.nextcloudpasswords.data.password.CustomField
import com.hegocre.nextcloudpasswords.data.password.DeletedPassword
import com.hegocre.nextcloudpasswords.data.password.NewPassword
import com.hegocre.nextcloudpasswords.data.password.Password
import com.hegocre.nextcloudpasswords.data.password.UpdatedPassword
import com.hegocre.nextcloudpasswords.ui.NCPScreen
import com.hegocre.nextcloudpasswords.ui.viewmodels.PasswordsViewModel
import com.hegocre.nextcloudpasswords.preferences.PreferencesManager
import com.hegocre.nextcloudpasswords.utils.crypto.encryptValue
import com.hegocre.nextcloudpasswords.utils.crypto.sha1Hash
import com.hegocre.nextcloudpasswords.services.autofill.AutofillData
import com.hegocre.nextcloudpasswords.ui.components.common.FullScreenLoadingIndicator
import com.hegocre.nextcloudpasswords.ui.components.common.PullToRefreshBody
import com.hegocre.nextcloudpasswords.utils.common.copyToClipboard
import com.hegocre.nextcloudpasswords.utils.security.AppLockHelper
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.serialization.json.Json

@ExperimentalMaterial3Api
@Composable
fun NCPNavHost(
    navController: NavHostController,
    passwordsViewModel: PasswordsViewModel,
    autofillData: AutofillData?,
    setVisiblePassword: (passwordId: String) -> Unit,
    createPassword: (newPassword: NewPassword, onSuccess: () -> Unit, onFailure: () -> Unit) -> Unit,
    updatePassword: (updatedPassword: UpdatedPassword, shouldEncrypt: Boolean, onSuccess: () -> Unit, onFailure: () -> Unit) -> Unit,
    deletePassword: (deletedPassword: DeletedPassword, onSuccess: () -> Unit, onFailure: () -> Unit) -> Unit,
    modifier: Modifier = Modifier,
    replyAutofill: ((label: String, username: String, password: String) -> Unit)? = null,
    modalSheetState: SheetState? = null,
    searchVisibility: Boolean? = null,
    closeSearch: (() -> Unit)? = null,
) {
    val context = LocalContext.current
    val coroutineScope = rememberCoroutineScope()

    val preferencesManager = remember(context) { PreferencesManager.getInstance(context) }

    val passwordsDecryptionState by passwordsViewModel.passwords.collectAsStateWithLifecycle()
    val passwords = passwordsDecryptionState.decryptedList
    val foldersDecryptionState by passwordsViewModel.folders.collectAsStateWithLifecycle()
    val folders = foldersDecryptionState.decryptedList
    val passwordCounts by passwordsViewModel.passwordCounts.collectAsStateWithLifecycle()
    val vaultLists by passwordsViewModel.vaultLists.collectAsStateWithLifecycle()
    val keychain by passwordsViewModel.csEv1Keychain.collectAsStateWithLifecycle()
    val isRefreshing by passwordsViewModel.isRefreshing.collectAsStateWithLifecycle()
    val isUpdating by passwordsViewModel.isUpdating.collectAsStateWithLifecycle()
    val serverSettings by passwordsViewModel.serverSettings.collectAsStateWithLifecycle()
    val sessionOpen by passwordsViewModel.sessionOpen.collectAsStateWithLifecycle()

    val filteredPasswordList = vaultLists.passwords
    val filteredFavoritePasswords = vaultLists.favorites
    val filteredOtpPasswords = vaultLists.otp
    val trashedPasswordList = vaultLists.trashed
    val filteredFolderList = vaultLists.folders

    val baseFolderName = stringResource(R.string.top_level_folder_name)
    val onPasswordClick: (Password) -> Unit = remember(
        autofillData,
        replyAutofill,
        sessionOpen,
        folders,
        baseFolderName,
        setVisiblePassword,
        navController
    ) {
        { password ->
            when (autofillData) {
                is AutofillData.ChoosePwd if replyAutofill != null -> {
                    if (preferencesManager.getCopyOTPOnAutofill()) {
                        val otp = password.getOTP()
                        if (otp.second != null) {
                            otp.first?.let { otpCode ->
                                context.copyToClipboard(otpCode, isSensitive = true)
                            }
                        }
                    }
                    replyAutofill(password.label, password.username, password.password)
                }

                is AutofillData.Save, is AutofillData.SaveAutofill -> {
                    if (sessionOpen && password.editable)
                        navController.navigate("${NCPScreen.PasswordEdit.name}/${password.id}")
                }

                else -> {
                    setVisiblePassword(password.id)
                }
            }
        }
    }

    val onFolderClick: (Folder) -> Unit = remember(navController) {
        { folder ->
            navController.navigate("${NCPScreen.Folders.name}/${folder.id}")
        }
    }

    var userStartDestination by rememberSaveable { mutableStateOf<String?>(null) }
    LaunchedEffect(Unit) {
        if (userStartDestination == null) {
            userStartDestination = preferencesManager.getStartScreen().first()
        }
    }
    val loadedStartDestination = userStartDestination

    if (loadedStartDestination == null) {
        FullScreenLoadingIndicator()
        return
    }

    val startDestination = remember(autofillData, loadedStartDestination) {
        if (autofillData != null) NCPScreen.Passwords.name else loadedStartDestination
    }

    val shouldShowIcon by preferencesManager.getShowIcons()
        .collectAsStateWithLifecycle(initialValue = false, context = Dispatchers.IO)
    
    NavHost(
        navController = navController,
        startDestination = startDestination,
        modifier = modifier,
        enterTransition = { fadeIn(animationSpec = tween(300)) },
        exitTransition = { fadeOut(animationSpec = tween(300)) },
        predictivePopEnterTransition = { fadeIn(animationSpec = tween(300)) },
        predictivePopExitTransition = { fadeOut(animationSpec = tween(300)) },
    ) {
        when (autofillData) {
            is AutofillData.FromId -> {
                composable(NCPScreen.Passwords.name) {
                    NCPNavHostComposable(
                        modalSheetState = modalSheetState,
                        searchVisibility = searchVisibility,
                        closeSearch = closeSearch
                    ) {
                        when {
                            vaultLists.isLoading -> {
                                FullScreenLoadingIndicator()
                            }
                            else -> {
                                PullToRefreshBody(
                                    isRefreshing = isRefreshing,
                                    onRefresh = { passwordsViewModel.sync() },
                                ) {
                                    if (filteredPasswordList.isEmpty()) {
                                        if (vaultLists.isSearching) NoResultsText() else NoContentText()
                                    } else if (replyAutofill != null) {
                                        // Reply to the autofill right away without showing any UI
                                        filteredPasswordList
                                            .firstOrNull { it.id == autofillData.id }
                                            ?.let {
                                                AutofillReplyEffect(
                                                    awaitUnlocked = {
                                                        AppLockHelper.getInstance(context)
                                                            .awaitUnlocked()
                                                    }
                                                ) {
                                                    if (preferencesManager.getCopyOTPOnAutofill()
                                                    ) {
                                                        val otp = it.getOTP()
                                                        if (otp.second != null) {
                                                            otp.first?.let { otpCode ->
                                                                context.copyToClipboard(
                                                                    otpCode,
                                                                    isSensitive = true
                                                                )
                                                            }
                                                        }
                                                    }
                                                    replyAutofill(
                                                        it.label,
                                                        it.username,
                                                        it.password
                                                    )
                                                }
                                            }
                                            ?: NoContentText()
                                    } else {
                                        NoContentText() // autofill not supported
                                    }
                                }
                            }
                        }
                    }
                }
            }
            else -> {
                composable(NCPScreen.Passwords.name) {
                    NCPNavHostComposable(
                        modalSheetState = modalSheetState,
                        searchVisibility = searchVisibility,
                        closeSearch = closeSearch
                    ) {
                        when {
                            vaultLists.isLoading -> {
                                FullScreenLoadingIndicator()
                            }
                            else -> {
                                PullToRefreshBody(
                                    isRefreshing = isRefreshing,
                                    onRefresh = { passwordsViewModel.sync() },
                                ) {
                                    var hasNavigated by rememberSaveable { mutableStateOf(false) }
                                    var hasShownToast by rememberSaveable { mutableStateOf(false) }
                                    if (filteredPasswordList.isEmpty()) {
                                        if (!hasNavigated && sessionOpen && autofillData != null && autofillData.isSave()) {
                                            LaunchedEffect(Unit) {
                                                hasNavigated = true
                                                navController.navigate("${NCPScreen.PasswordEdit.name}/")
                                            }
                                        }
                                        if (vaultLists.isSearching) NoResultsText() else NoContentText()
                                    } else {
                                        if (!hasShownToast && autofillData?.isSave() == true) {
                                            LaunchedEffect(Unit) {
                                                hasShownToast = true
                                                Toast.makeText(
                                                    context,
                                                    R.string.select_password_to_update_toast,
                                                    Toast.LENGTH_LONG
                                                ).show()
                                            }
                                        }
                                        MixedLazyColumn(
                                            passwords = filteredPasswordList,
                                            onPasswordClick = onPasswordClick,
                                            onPasswordLongClick = {
                                                if (sessionOpen && (autofillData == null || autofillData.isSave()) && it.editable)
                                                    navController.navigate("${NCPScreen.PasswordEdit.name}/${it.id}")
                                            },
                                            shouldShowIcon = shouldShowIcon,
                                            getFaviconServiceRequest = {
                                                passwordsViewModel.getFaviconServiceRequest(
                                                    it
                                                )
                                            },
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                composable(NCPScreen.Favorites.name) {
                    NCPNavHostComposable(
                        modalSheetState = modalSheetState,
                        searchVisibility = searchVisibility,
                        closeSearch = closeSearch
                    ) {
                        when {
                            vaultLists.isLoading -> {
                                FullScreenLoadingIndicator()
                            }
                            else -> {
                                PullToRefreshBody(
                                    isRefreshing = isRefreshing,
                                    onRefresh = { passwordsViewModel.sync() },
                                ) {
                                    if (filteredFavoritePasswords.isEmpty()) {
                                        if (vaultLists.isSearching)
                                            NoResultsText { navController.navigate(NCPScreen.Passwords.name) }
                                        else
                                            NoContentText()
                                    } else {
                                        MixedLazyColumn(
                                            passwords = filteredFavoritePasswords,
                                            onPasswordClick = onPasswordClick,
                                            onPasswordLongClick = {
                                                if (sessionOpen && (autofillData == null || autofillData.isSave()) && it.editable)
                                                    navController.navigate("${NCPScreen.PasswordEdit.name}/${it.id}")
                                            },
                                            shouldShowIcon = shouldShowIcon,
                                            getFaviconServiceRequest = {
                                                passwordsViewModel.getFaviconServiceRequest(
                                                    it
                                                )
                                            },
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                composable(NCPScreen.Folders.name) {
                    NCPNavHostComposable(
                        modalSheetState = modalSheetState,
                        searchVisibility = searchVisibility,
                        closeSearch = closeSearch
                    ) {
                        val filteredPasswordsParentFolder = remember(filteredPasswordList) {
                            filteredPasswordList.filter {
                                it.folder == FoldersApi.DEFAULT_FOLDER_UUID
                            }
                        }
                        val filteredFoldersParentFolder = remember(filteredFolderList) {
                            filteredFolderList.filter {
                                it.parent == FoldersApi.DEFAULT_FOLDER_UUID
                            }
                        }
                        when {
                            vaultLists.isLoading -> {
                                FullScreenLoadingIndicator()
                            }
                            else -> {
                                PullToRefreshBody(
                                    isRefreshing = isRefreshing,
                                    onRefresh = { passwordsViewModel.sync() },
                                ) {
                                    if (filteredFoldersParentFolder.isEmpty() && filteredPasswordsParentFolder.isEmpty()) {
                                        if (vaultLists.isSearching)
                                            NoResultsText { navController.navigate(NCPScreen.Passwords.name) }
                                        else
                                            NoContentText()
                                    } else {
                                        MixedLazyColumn(
                                            passwords = filteredPasswordsParentFolder,
                                            folders = filteredFoldersParentFolder,
                                            folderPasswordCounts = passwordCounts.folderCounts,
                                            onPasswordClick = onPasswordClick,
                                            onPasswordLongClick = {
                                                if (sessionOpen && (autofillData == null || autofillData.isSave()) && it.editable)
                                                    navController.navigate("${NCPScreen.PasswordEdit.name}/${it.id}")
                                            },
                                            onFolderClick = onFolderClick,
                                            onFolderLongClick = {
                                                if (sessionOpen && (autofillData == null || autofillData.isSave()))
                                                    navController.navigate("${NCPScreen.FolderEdit.name}/${it.id}")
                                            },
                                            shouldShowIcon = shouldShowIcon,
                                            getFaviconServiceRequest = {
                                                passwordsViewModel.getFaviconServiceRequest(
                                                    it
                                                )
                                            },
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                composable(NCPScreen.OTP.name) {
                    NCPNavHostComposable(
                        modalSheetState = modalSheetState,
                        searchVisibility = searchVisibility,
                        closeSearch = closeSearch
                    ) {
                        when {
                            vaultLists.isLoading -> {
                                FullScreenLoadingIndicator()
                            }
                            else -> {
                                PullToRefreshBody(
                                    isRefreshing = isRefreshing,
                                    onRefresh = { passwordsViewModel.sync() },
                                ) {
                                    if (filteredOtpPasswords.isEmpty()) {
                                        if (vaultLists.isSearching)
                                            NoResultsText { navController.navigate(NCPScreen.Passwords.name) }
                                        else
                                            NoContentText()
                                    } else {
                                        OTPLazyColumn(
                                            passwords = filteredOtpPasswords,
                                            onPasswordLongClick = {
                                                if (sessionOpen && (autofillData == null || autofillData.isSave()) && it.editable)
                                                    navController.navigate("${NCPScreen.PasswordEdit.name}/${it.id}")
                                            },
                                            shouldShowIcon = shouldShowIcon,
                                            getFaviconServiceRequest = {
                                                passwordsViewModel.getFaviconServiceRequest(
                                                    it
                                                )
                                            },
                                            updatePassword = updatePassword
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                composable(
                    route = "${NCPScreen.Folders.name}/{folder_uuid}",
                    arguments = listOf(
                        navArgument("folder_uuid") {
                            type = NavType.StringType
                        }
                    )
                ) { entry ->
                    val folderUuid =
                        entry.arguments?.getString("folder_uuid") ?: FoldersApi.DEFAULT_FOLDER_UUID
                    val filteredPasswordsSelectedFolder = remember(filteredPasswordList) {
                        filteredPasswordList.filter {
                            it.folder == folderUuid
                        }
                    }
                    val filteredFoldersSelectedFolder = remember(filteredFolderList) {
                        filteredFolderList.filter {
                            it.parent == folderUuid
                        }
                    }
                    NCPNavHostComposable(
                        modalSheetState = modalSheetState,
                        searchVisibility = searchVisibility,
                        closeSearch = closeSearch
                    ) {
                        when {
                            vaultLists.isLoading -> {
                                FullScreenLoadingIndicator()
                            }
                            else -> {
                                PullToRefreshBody(
                                    isRefreshing = isRefreshing,
                                    onRefresh = { passwordsViewModel.sync() },
                                ) {
                                    if (filteredFoldersSelectedFolder.isEmpty() && filteredPasswordsSelectedFolder.isEmpty()) {
                                        if (vaultLists.isSearching)
                                            NoResultsText { navController.navigate(NCPScreen.Passwords.name) }
                                        else
                                            NoContentText()
                                    } else {
                                        MixedLazyColumn(
                                            passwords = filteredPasswordsSelectedFolder,
                                            folders = filteredFoldersSelectedFolder,
                                            folderPasswordCounts = passwordCounts.folderCounts,
                                            onPasswordClick = onPasswordClick,
                                            onPasswordLongClick = {
                                                if (sessionOpen && (autofillData == null || autofillData.isSave()) && it.editable)
                                                    navController.navigate("${NCPScreen.PasswordEdit.name}/${it.id}")
                                            },
                                            onFolderClick = onFolderClick,
                                            onFolderLongClick = {
                                                if (sessionOpen && (autofillData == null || autofillData.isSave()))
                                                    navController.navigate("${NCPScreen.FolderEdit.name}/${it.id}")
                                            },
                                            shouldShowIcon = shouldShowIcon,
                                            getFaviconServiceRequest = {
                                                passwordsViewModel.getFaviconServiceRequest(
                                                    it
                                                )
                                            },
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                composable(
                    route = "${NCPScreen.PasswordEdit.name}/{password_uuid}",
                    arguments = listOf(
                        navArgument("password_uuid") {
                            type = NavType.StringType
                        }
                    )
                ) { entry ->
                    BackHandler(enabled = isUpdating) {
                        // Block back gesture when updating to avoid data loss
                        return@BackHandler
                    }

                    val passwordUuid = entry.arguments?.getString("password_uuid")
                    val selectedPassword = remember(passwords, passwordUuid) {
                        if (passwordUuid == "none") {
                            null
                        } else {
                            passwords.firstOrNull {
                                it.id == passwordUuid
                            }
                        }
                    }
                    NCPNavHostComposable(
                        modalSheetState = modalSheetState,
                        searchVisibility = searchVisibility,
                        closeSearch = closeSearch
                    ) {
                        when {
                            vaultLists.isLoading -> {
                                FullScreenLoadingIndicator()
                            }
                            else -> {
                                val editablePasswordState = rememberSaveable(
                                    selectedPassword,
                                    saver = EditablePasswordState.Saver
                                ) {
                                    EditablePasswordState(
                                        originalPassword = selectedPassword,
                                        defaultFolder = navController.previousBackStackEntry?.arguments?.getString("folder_uuid")
                                            ?: FoldersApi.DEFAULT_FOLDER_UUID
                                    ).apply {
                                        when (autofillData) {
                                            is AutofillData.IsSave -> {
                                                if (selectedPassword == null) {
                                                    label.setTextAndPlaceCursorAtEnd(autofillData.saveData.label)
                                                    username.setTextAndPlaceCursorAtEnd(autofillData.saveData.username)
                                                    password.setTextAndPlaceCursorAtEnd(autofillData.saveData.password)
                                                    url.setTextAndPlaceCursorAtEnd(autofillData.saveData.url)
                                                } else {
                                                    // prioritize existing label and url fields
                                                    label.setTextAndPlaceCursorAtEnd(
                                                        label.text.toString()
                                                            .ifBlank { autofillData.saveData.label })
                                                    url.setTextAndPlaceCursorAtEnd(
                                                        url.text.toString()
                                                            .ifBlank { autofillData.saveData.url })
                                                    // prioritize new username and password fields
                                                    username.setTextAndPlaceCursorAtEnd(autofillData.saveData.username.ifBlank { username.text.toString() })
                                                    password.setTextAndPlaceCursorAtEnd(autofillData.saveData.password.ifBlank { password.text.toString() })
                                                }
                                            }

                                            is AutofillData.ChoosePwd -> {
                                                if (selectedPassword == null) {
                                                    label.setTextAndPlaceCursorAtEnd(autofillData.searchHint)
                                                    url.setTextAndPlaceCursorAtEnd(autofillData.searchHint)
                                                }
                                            }

                                            else -> {}
                                        }
                                    }
                                }

                                EditablePasswordView(
                                    editablePasswordState = editablePasswordState,
                                    folders = folders,
                                    onSavePassword = {
                                        val customFields =
                                            Json.encodeToString(
                                                editablePasswordState.customFields
                                                .map {
                                                    CustomField(
                                                        it.second,
                                                        it.first,
                                                        it.third.text.toString()
                                                    )
                                                }.toList()
                                            )

                                        if (selectedPassword == null) { // New password
                                            val newPassword = NewPassword(
                                                password = editablePasswordState.password.text.toString(),
                                                label = editablePasswordState.label.text.toString(),
                                                username = editablePasswordState.username.text.toString(),
                                                url = editablePasswordState.url.text.toString(),
                                                notes = editablePasswordState.notes.text.toString(),
                                                customFields = customFields,
                                                hash = editablePasswordState.password.text.toString()
                                                    .sha1Hash()
                                                    .take(serverSettings.passwordSecurityHash),
                                                cseType = "none",
                                                cseKey = "",
                                                folder = editablePasswordState.folder.text.toString(),
                                                edited = 0,
                                                hidden = false,
                                                favorite = editablePasswordState.favorite
                                            )

                                            createPassword(
                                                newPassword,
                                                {
                                                    if (editablePasswordState.replyAutofill && replyAutofill != null) {
                                                        replyAutofill(
                                                            editablePasswordState.label.text.toString(),
                                                            editablePasswordState.username.text.toString(),
                                                            editablePasswordState.password.text.toString()
                                                        )
                                                    } else {
                                                        navController.navigateUp()
                                                    }
                                                },
                                                {
                                                    Toast.makeText(
                                                        context,
                                                        R.string.error_password_saving_failed,
                                                        Toast.LENGTH_LONG
                                                    ).show()
                                                }
                                            )
                                        } else {
                                            val updatedPassword = UpdatedPassword(
                                                id = selectedPassword.id,
                                                revision = selectedPassword.revision,
                                                password = editablePasswordState.password.text.toString(),
                                                label = editablePasswordState.label.text.toString(),
                                                username = editablePasswordState.username.text.toString(),
                                                url = editablePasswordState.url.text.toString(),
                                                notes = editablePasswordState.notes.text.toString(),
                                                customFields = customFields,
                                                hash = editablePasswordState.password.text.toString()
                                                    .sha1Hash()
                                                    .take(serverSettings.passwordSecurityHash),
                                                cseType = "none",
                                                cseKey = "",
                                                folder = editablePasswordState.folder.text.toString(),
                                                edited = if (editablePasswordState.password.text.toString() == selectedPassword.password) selectedPassword.edited else 0,
                                                hidden = selectedPassword.hidden,
                                                favorite = editablePasswordState.favorite
                                            )

                                            updatePassword(
                                                updatedPassword,
                                                selectedPassword.cseType == "CSEv1r1",
                                                {
                                                    if (editablePasswordState.replyAutofill && replyAutofill != null) {
                                                        replyAutofill(
                                                            editablePasswordState.label.text.toString(),
                                                            editablePasswordState.username.text.toString(),
                                                            editablePasswordState.password.text.toString()
                                                        )
                                                    } else {
                                                        navController.navigateUp()
                                                    }
                                                },
                                                {
                                                    Toast.makeText(
                                                        context,
                                                        R.string.error_password_saving_failed,
                                                        Toast.LENGTH_LONG
                                                    ).show()
                                                }
                                            )
                                        }
                                    },
                                    onDeletePassword = if (selectedPassword == null) null
                                    else {
                                        {
                                            val deletedPassword = DeletedPassword(
                                                id = selectedPassword.id,
                                                revision = selectedPassword.revision
                                            )
                                            deletePassword(
                                                deletedPassword,
                                                {
                                                    navController.navigateUp()
                                                },
                                                {
                                                    Toast.makeText(
                                                        context,
                                                        R.string.error_password_deleting_failed,
                                                        Toast.LENGTH_LONG
                                                    ).show()
                                                }
                                            )
                                        }
                                    },
                                    isUpdating = isUpdating,
                                    autofillData = autofillData,
                                    onGeneratePassword = { strength, includeDigits, includeSymbols ->
                                        passwordsViewModel.generatePassword(strength, includeDigits, includeSymbols)
                                    }
                                )
                            }
                        }
                    }
                }

                composable(
                    route = "${NCPScreen.FolderEdit.name}/{folder_uuid}",
                    arguments = listOf(
                        navArgument("folder_uuid") {
                            type = NavType.StringType
                        }
                    )
                ) { entry ->
                    BackHandler(enabled = isUpdating) {
                        // Block back gesture when updating to avoid data loss
                        return@BackHandler
                    }

                    val folderUuid = entry.arguments?.getString("folder_uuid")
                    val selectedFolder = remember(folders, folderUuid) {
                        if (folderUuid == "none") {
                            null
                        } else {
                            folders.firstOrNull {
                                it.id == folderUuid
                            }
                        }
                    }
                    NCPNavHostComposable(
                        modalSheetState = modalSheetState,
                        searchVisibility = searchVisibility,
                        closeSearch = closeSearch
                    ) {
                        when {
                            vaultLists.isLoading -> {
                                FullScreenLoadingIndicator()
                            }
                            else -> {
                                val editableFolderState =
                                    rememberEditableFolderState(
                                        folder = selectedFolder,
                                        defaultParent = navController.previousBackStackEntry?.arguments?.getString("folder_uuid")
                                            ?: FoldersApi.DEFAULT_FOLDER_UUID
                                    )

                                EditableFolderView(
                                    editableFolderState = editableFolderState,
                                    folders = folders,
                                    onSaveFolder = {
                                        if (selectedFolder == null) {
                                            val newFolder = keychain?.let {
                                                NewFolder(
                                                    label = editableFolderState.label.text.toString()
                                                        .encryptValue(
                                                            it.current,
                                                            it
                                                        ),
                                                    cseType = "CSEv1r1",
                                                    cseKey = it.current,
                                                    parent = editableFolderState.parent.text.toString(),
                                                    edited = 0,
                                                    hidden = false,
                                                    favorite = editableFolderState.favorite
                                                )
                                            } ?: NewFolder(
                                                label = editableFolderState.label.text.toString(),
                                                cseType = "none",
                                                cseKey = "",
                                                parent = editableFolderState.parent.text.toString(),
                                                edited = 0,
                                                hidden = false,
                                                favorite = editableFolderState.favorite
                                            )
                                            coroutineScope.launch {
                                                if (passwordsViewModel.createFolder(newFolder)
                                                        .await()
                                                ) {
                                                    navController.navigateUp()
                                                } else {
                                                    Toast.makeText(
                                                        context,
                                                        R.string.error_folder_saving_failed,
                                                        Toast.LENGTH_LONG
                                                    ).show()
                                                }
                                            }
                                        } else {
                                            val updatedFolder = keychain?.let {
                                                UpdatedFolder(
                                                    id = selectedFolder.id,
                                                    revision = selectedFolder.revision,
                                                    label = editableFolderState.label.text.toString()
                                                        .encryptValue(
                                                            it.current,
                                                            it
                                                        ),
                                                    cseType = "CSEv1r1",
                                                    cseKey = it.current,
                                                    parent = editableFolderState.parent.text.toString(),
                                                    edited = if (editableFolderState.label.text == selectedFolder.label) selectedFolder.edited else 0,
                                                    hidden = selectedFolder.hidden,
                                                    favorite = editableFolderState.favorite
                                                )
                                            } ?: UpdatedFolder(
                                                id = selectedFolder.id,
                                                revision = selectedFolder.revision,
                                                label = editableFolderState.label.text.toString(),
                                                cseType = "none",
                                                cseKey = "",
                                                parent = editableFolderState.parent.text.toString(),
                                                edited = if (editableFolderState.label.text == selectedFolder.label) selectedFolder.edited else 0,
                                                hidden = selectedFolder.hidden,
                                                favorite = editableFolderState.favorite
                                            )
                                            coroutineScope.launch {
                                                if (passwordsViewModel.updateFolder(updatedFolder)
                                                        .await()
                                                ) {
                                                    navController.navigateUp()
                                                } else {
                                                    Toast.makeText(
                                                        context,
                                                        R.string.error_folder_saving_failed,
                                                        Toast.LENGTH_LONG
                                                    ).show()
                                                }
                                            }
                                        }
                                    },
                                    onDeleteFolder = if (selectedFolder == null) null
                                    else {
                                        {
                                            val deletedFolder = DeletedFolder(
                                                id = selectedFolder.id,
                                                revision = selectedFolder.revision
                                            )
                                            coroutineScope.launch {
                                                if (passwordsViewModel.deleteFolder(deletedFolder)
                                                        .await()
                                                ) {
                                                    navController.navigateUp()
                                                } else {
                                                    Toast.makeText(
                                                        context,
                                                        R.string.error_folder_deleting_failed,
                                                        Toast.LENGTH_LONG
                                                    ).show()
                                                }
                                            }
                                        }
                                    },
                                    isUpdating = isUpdating,
                                )
                            }
                        }
                    }
                }

                composable(NCPScreen.TrashedPasswords.name) {
                    NCPNavHostComposable(
                        modalSheetState = modalSheetState,
                        searchVisibility = searchVisibility,
                        closeSearch = closeSearch
                    ) {
                        when {
                            vaultLists.isLoading -> {
                                FullScreenLoadingIndicator()
                            }
                            else -> {
                                PullToRefreshBody(
                                    isRefreshing = isRefreshing,
                                    onRefresh = { passwordsViewModel.sync() },
                                ) {
                                    if (trashedPasswordList.isEmpty()) {
                                        NoContentText()
                                    } else {
                                        MixedLazyColumn(
                                            passwords = trashedPasswordList,
                                            onPasswordClick = onPasswordClick,
                                            shouldShowIcon = shouldShowIcon,
                                            getFaviconServiceRequest = {
                                                passwordsViewModel.getFaviconServiceRequest(
                                                    it
                                                )
                                            },
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun NoContentText() {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp), contentAlignment = Alignment.Center
    ) {
        Text(text = stringResource(id = R.string.empty_list_no_content_here))
    }
}

@Composable
fun NoResultsText(
    onButtonPress: (() -> Unit)? = null
) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp), contentAlignment = Alignment.Center
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(text = stringResource(id = R.string.empty_list_no_results_found))
            if (onButtonPress != null) {
                Spacer(modifier = Modifier.height(16.dp))
                Button(onClick = onButtonPress) {
                    Text(text = stringResource(id = R.string.action_search_everywhere))
                }
            }
        }
    }
}

@ExperimentalMaterial3Api
@Composable
fun NCPNavHostComposable(
    modifier: Modifier = Modifier,
    modalSheetState: SheetState? = null,
    searchVisibility: Boolean? = null,
    closeSearch: (() -> Unit)? = null,
    content: @Composable () -> Unit = { }
) {
    BackHandler(enabled = searchVisibility == true) {
        closeSearch?.invoke()
    }
    val scope = rememberCoroutineScope()
    BackHandler(enabled = modalSheetState?.isVisible ?: false) {
        scope.launch {
            modalSheetState?.hide()
        }
    }
    Box(modifier = modifier) {
        content()
    }
}