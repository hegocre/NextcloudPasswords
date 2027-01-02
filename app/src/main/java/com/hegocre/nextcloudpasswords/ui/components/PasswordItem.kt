package com.hegocre.nextcloudpasswords.ui.components

import android.content.ActivityNotFoundException
import android.webkit.URLUtil
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.AnimationVector1D
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandHorizontally
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkHorizontally
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.text.InlineTextContent
import androidx.compose.foundation.text.appendInlineContent
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Autorenew
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.Groups
import androidx.compose.material.icons.filled.RestoreFromTrash
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.twotone.AccountCircle
import androidx.compose.material.icons.twotone.AlternateEmail
import androidx.compose.material.icons.twotone.ContentCopy
import androidx.compose.material.icons.twotone.Info
import androidx.compose.material.icons.twotone.Link
import androidx.compose.material.icons.twotone.Password
import androidx.compose.material.icons.twotone.Shield
import androidx.compose.material.icons.twotone.Timelapse
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.SheetState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.adaptive.currentWindowAdaptiveInfoV2
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment.Companion.CenterVertically
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.Placeholder
import androidx.compose.ui.text.PlaceholderVerticalAlign
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavHostController
import com.hegocre.nextcloudpasswords.R
import com.hegocre.nextcloudpasswords.api.FoldersApi
import com.hegocre.nextcloudpasswords.api.encryption.CSEv1Keychain
import com.hegocre.nextcloudpasswords.data.password.CustomField
import com.hegocre.nextcloudpasswords.data.password.DeletedPassword
import com.hegocre.nextcloudpasswords.data.password.Password
import com.hegocre.nextcloudpasswords.data.password.UpdatedPassword
import com.hegocre.nextcloudpasswords.ui.NCPScreen
import com.hegocre.nextcloudpasswords.ui.components.markdown.MDDocument
import com.hegocre.nextcloudpasswords.ui.theme.NextcloudPasswordsTheme
import com.hegocre.nextcloudpasswords.ui.theme.favoriteColor
import com.hegocre.nextcloudpasswords.ui.viewmodels.PasswordsViewModel
import com.hegocre.nextcloudpasswords.data.otp.OTP
import com.hegocre.nextcloudpasswords.data.otp.OTP.Companion.formatOtp
import com.hegocre.nextcloudpasswords.data.share.Share
import com.hegocre.nextcloudpasswords.data.share.ShareUser
import com.hegocre.nextcloudpasswords.utils.common.copyToClipboard
import kotlinx.coroutines.async
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.serialization.json.Json
import org.commonmark.node.Document
import org.commonmark.parser.Parser
import kotlin.time.Duration.Companion.milliseconds

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PasswordDetailsHost(
    passwordsViewModel: PasswordsViewModel,
    keychain: CSEv1Keychain?,
    sessionOpen: Boolean,
    navController: NavHostController,
    currentScreen: NCPScreen,
    onDismiss: () -> Unit,
    modalSheetState: SheetState
) {
    val context = LocalContext.current

    val passwordsDecryptionState by passwordsViewModel.passwords.collectAsStateWithLifecycle()
    val folderDecryptionState by passwordsViewModel.folders.collectAsStateWithLifecycle()
    if (passwordsDecryptionState.isLoading || folderDecryptionState.isLoading) return

    val visiblePasswordId by passwordsViewModel.visiblePassword.collectAsStateWithLifecycle()
    val passwords = passwordsDecryptionState.decryptedList
    val folders = folderDecryptionState.decryptedList
    val shares by passwordsViewModel.shares.collectAsStateWithLifecycle()
    val serverSettings by passwordsViewModel.serverSettings.collectAsStateWithLifecycle()

    val foundPassword = remember(passwords, visiblePasswordId) {
        passwords.find { it.id == visiblePasswordId }
    }
    if (foundPassword == null) {
        LaunchedEffect(visiblePasswordId) {
            visiblePasswordId?.let { passwordsViewModel.clearVisiblePasswordIf(it) }
        }
    }

    val baseFolderName = stringResource(R.string.top_level_folder_name)
    val passwordFolderPath = remember(foundPassword, folders, baseFolderName) {
        mutableListOf<String>().apply {
            var nextFolderUuid = foundPassword?.folder ?: return@apply
            while (nextFolderUuid != FoldersApi.DEFAULT_FOLDER_UUID) {
                val nextFolder =
                    folders.find { it.id == nextFolderUuid }
                nextFolder?.label?.let {
                    add(it)
                }
                nextFolderUuid = nextFolder?.parent ?: FoldersApi.DEFAULT_FOLDER_UUID
            }
            add(baseFolderName)
        }
    }
    // Share info from the owner to this user
    val shareInfo = remember(shares, foundPassword) {
        foundPassword?.share?.let { shareId -> shares.find { share -> share.id == shareId } }
    }
    // Shares from this user to other users
    val passwordSharesList = remember(shares, foundPassword) {
        if (foundPassword?.shared == true)
            shares.filter { it.password == foundPassword.id && it.id != foundPassword.share }
        else listOf()
    }

    var showShareDialog by rememberSaveable(foundPassword?.id) { mutableStateOf(false) }
    var showRestorePasswordDialog by rememberSaveable(foundPassword?.id) { mutableStateOf(false) }
    var showPermanentlyDeletePasswordDialog by rememberSaveable(foundPassword?.id) { mutableStateOf(false) }

    val detailsPlacement = passwordDetailsPlacement(
        windowSizeClass = currentWindowAdaptiveInfoV2().windowSizeClass,
        currentScreen = currentScreen,
        hasVisiblePassword = visiblePasswordId != null,
    )

    val coroutineScope = rememberCoroutineScope()

    BackHandler(enabled = detailsPlacement == PasswordDetailsPlacement.SidePane) {
        onDismiss()
    }

    AnimatedVisibility(
        visible = detailsPlacement == PasswordDetailsPlacement.SidePane,
        enter = expandHorizontally() + fadeIn(),
        exit = shrinkHorizontally() + fadeOut()
    ) {
        PasswordDetailPane(onClose = onDismiss) { contentModifier ->
            if (foundPassword != null) {
                key(foundPassword.id) {
                    PasswordItemContent(
                        password = foundPassword,
                        passwordFolderPath = passwordFolderPath,
                        shareInfo = shareInfo,
                        serverSharingEnabled = serverSettings.serverSharingEnabled,
                        serverReSharingEnabled = serverSettings.serverResharingEnabled,
                        onSharePassword = if (sessionOpen) {
                            {
                                showShareDialog = true
                            }
                        } else null,
                        modifier = contentModifier,
                        onEditPassword = if (sessionOpen) {
                            {
                                onDismiss()
                                navController.navigate("${NCPScreen.PasswordEdit.name}/${foundPassword.id}")
                            }
                        } else null,
                        onDeletePassword = if (sessionOpen) {
                            {
                                showPermanentlyDeletePasswordDialog = true
                            }
                        } else null,
                        onRestorePassword = if (sessionOpen) {
                            {
                                showRestorePasswordDialog = true
                            }
                        } else null,
                        updatePassword = { updatedPassword, shouldEncrypt, onSuccess, onFailure ->
                            coroutineScope.launch {
                                val updatedPwd = updatedPassword.let {
                                    if (shouldEncrypt && keychain != null) {
                                        it.encrypt(keychain.current, keychain)
                                    } else it
                                }

                                if (passwordsViewModel.updatePassword(updatedPwd).await()) {
                                    onSuccess()
                                } else {
                                    onFailure()
                                }
                            }
                        }
                    )
                }
            }
        }
    }

    if (detailsPlacement == PasswordDetailsPlacement.BottomSheet) {
        ModalBottomSheet(
            onDismissRequest = onDismiss,
            contentWindowInsets = { WindowInsets.navigationBars },
            sheetState = modalSheetState
        ) {
            if (foundPassword != null) {
                key(foundPassword.id) {
                    PasswordItemContent(
                        password = foundPassword,
                        passwordFolderPath = passwordFolderPath,
                        shareInfo = shareInfo,
                        serverSharingEnabled = serverSettings.serverSharingEnabled,
                        serverReSharingEnabled = serverSettings.serverResharingEnabled,
                        onSharePassword = if (sessionOpen) {
                            {
                                showShareDialog = true
                            }
                        } else null,
                        onEditPassword = if (sessionOpen) {
                            {
                                coroutineScope.launch {
                                    modalSheetState.hide()
                                }.invokeOnCompletion {
                                    if (!modalSheetState.isVisible) {
                                        onDismiss()
                                    }
                                }
                                navController.navigate("${NCPScreen.PasswordEdit.name}/${foundPassword.id}")
                            }
                        } else null,
                        onDeletePassword = if (sessionOpen) {
                            {
                                showPermanentlyDeletePasswordDialog = true
                            }
                        } else null,
                        onRestorePassword = if (sessionOpen) {
                            {
                                showRestorePasswordDialog = true
                            }
                        } else null,
                        updatePassword = { updatedPassword, shouldEncrypt, onSuccess, onFailure ->
                            coroutineScope.launch {
                                val updatedPwd = updatedPassword.let {
                                    if (shouldEncrypt && keychain != null) {
                                        it.encrypt(keychain.current, keychain)
                                    } else it
                                }

                                if (passwordsViewModel.updatePassword(updatedPwd).await()) {
                                    onSuccess()
                                } else {
                                    onFailure()
                                }
                            }

                        },
                        modifier = Modifier.padding(bottom = 16.dp)
                    )
                }
            }
        }
    }

    if (foundPassword != null) {
        key (foundPassword.id) {
            if (showShareDialog) {
                SharePasswordDialog(
                    passwordId = foundPassword.id,
                    cseEnabled = foundPassword.cseType == "CSEv1r1",
                    passwordSharesList = passwordSharesList,
                    editableByDefault = serverSettings.sharingEditableDefault,
                    shareableByDefault = serverSettings.sharingResharingDefault,
                    serverResharingEnabled = serverSettings.serverResharingEnabled,
                    onCreateShare = { newShare ->
                        coroutineScope.async {
                            if (foundPassword.cseType == "CSEv1r1") {
                                //Disable password CSE
                                val updatedPassword = UpdatedPassword(
                                    id = foundPassword.id,
                                    revision = foundPassword.revision,
                                    password = foundPassword.password,
                                    label = foundPassword.label,
                                    username = foundPassword.username,
                                    url = foundPassword.url,
                                    notes = foundPassword.notes,
                                    customFields = foundPassword.customFields,
                                    hash = foundPassword.hash,
                                    cseType = "none",
                                    cseKey = "",
                                    folder = foundPassword.folder,
                                    edited = foundPassword.edited,
                                    hidden = foundPassword.hidden,
                                    favorite = foundPassword.favorite
                                )

                                passwordsViewModel.updatePasswordAndCreateShare(
                                    updatedPassword, newShare
                                ).await()
                            } else {
                                passwordsViewModel.createShare(newShare).await()
                            }
                        }
                    },
                    onUpdateShare = { updatedShare ->
                        passwordsViewModel.updateShare(updatedShare)
                    },
                    onDeleteShare = { deletedShare ->
                        passwordsViewModel.deleteShare(deletedShare)
                    },
                    getRecipients = { query ->
                        passwordsViewModel.shareRecipientsList(query)
                    },
                    getAvatarServiceRequest = {
                        passwordsViewModel.getAvatarServiceRequest(it)
                    },
                    onDismissRequest = {
                        showShareDialog = false
                    }
                )
            }

            if (showRestorePasswordDialog) {
                val restorePasswordErrorText = stringResource(R.string.error_could_not_restore_password)
                RestoreElementDialog (
                    onConfirmButton = {
                        showRestorePasswordDialog = false
                        coroutineScope.launch {
                            if (!passwordsViewModel.restorePassword(
                                    DeletedPassword(foundPassword.id, if (foundPassword.share != null) null else foundPassword.revision)
                                ).await()) {
                                Toast.makeText(context, restorePasswordErrorText, Toast.LENGTH_LONG).show()
                            } else {
                                onDismiss()
                            }
                        }
                    },
                    onDismissRequest = {
                        showRestorePasswordDialog = false
                    }
                )
            }

            if (showPermanentlyDeletePasswordDialog) {
                val deletePasswordErrorText = stringResource(R.string.error_could_not_delete_password)
                PermanentlyDeleteElementDialog(
                    onConfirmButton = {
                        showPermanentlyDeletePasswordDialog = false
                        coroutineScope.launch {
                            if (!passwordsViewModel.deletePassword(
                                    DeletedPassword(foundPassword.id, foundPassword.revision)
                                ).await()) {
                                Toast.makeText(context, deletePasswordErrorText, Toast.LENGTH_LONG).show()
                            } else {
                                onDismiss()
                            }
                        }
                    },
                    onDismissRequest = {
                        showPermanentlyDeletePasswordDialog = false
                    }
                )
            }
        }
    }
}

@Composable
fun PasswordItemContent(
    password: Password,
    passwordFolderPath: List<String>,
    shareInfo: Share?,
    serverSharingEnabled: Boolean,
    serverReSharingEnabled: Boolean,
    onEditPassword: (() -> Unit)?,
    onDeletePassword: (() -> Unit)?,
    onRestorePassword: (() -> Unit)?,
    onSharePassword: (() -> Unit)?,
    updatePassword: (updatedPassword: UpdatedPassword, shouldEncrypt: Boolean, onSuccess: () -> Unit, onFailure: () -> Unit) -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val copiedText = stringResource(R.string.copied)

    val uriHandler = LocalUriHandler.current

    val folderPath = remember(passwordFolderPath) {
        buildAnnotatedString {
            appendInlineContent("folder")
            append(" ")
            passwordFolderPath.reversed().forEachIndexed { index, folderName ->
                if (index != 0) append(" /")
                append(" $folderName")
            }
        }
    }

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

    Column(modifier = modifier) {
        Row(
            modifier = Modifier
                .padding(bottom = 4.dp)
                .padding(horizontal = 16.dp),
            verticalAlignment = CenterVertically
        ) {
            val passwordTitleInlineContent = mapOf(
                Pair(
                    "favorite",
                    InlineTextContent(
                        placeholder = Placeholder(
                            width = MaterialTheme.typography.headlineMedium.fontSize,
                            height = MaterialTheme.typography.headlineMedium.fontSize,
                            placeholderVerticalAlign = PlaceholderVerticalAlign.Center
                        )
                    ) {
                        Icon(
                            imageVector = Icons.Default.Star,
                            contentDescription = stringResource(
                                id = R.string.password_attr_favorite
                            ),
                            tint = MaterialTheme.colorScheme.favoriteColor
                        )
                    }
                ),
                Pair(
                    "shared",
                    InlineTextContent(
                        placeholder = Placeholder(
                            width = MaterialTheme.typography.headlineMedium.fontSize,
                            height = MaterialTheme.typography.headlineMedium.fontSize,
                            placeholderVerticalAlign = PlaceholderVerticalAlign.Center
                        )
                    ) {
                        Icon(
                            imageVector = Icons.Default.Groups,
                            contentDescription = stringResource(
                                id = R.string.password_attr_shared
                            ),
                        )
                    }
                )
            )
            Text(
                text = buildAnnotatedString {
                    append(password.label)
                    if (password.favorite) {
                        append(" ")
                        appendInlineContent("favorite")
                    }
                    if (password.shared) {
                        append(" ")
                        appendInlineContent("shared")
                    }
                },
                inlineContent = passwordTitleInlineContent,
                style = MaterialTheme.typography.headlineMedium,
                modifier = Modifier
                    .padding(bottom = 2.dp)
                    .weight(1f)
            )
            if (password.trashed) {
                onRestorePassword?.let { onRestorePassword ->
                    IconButton(onClick = onRestorePassword) {
                        Icon(
                            imageVector = Icons.Default.RestoreFromTrash,
                            contentDescription = stringResource(id = R.string.restore_password),
                        )
                    }
                }

                onDeletePassword?.let { onDeletePassword ->
                    IconButton(onClick = onDeletePassword) {
                        Icon(
                            imageVector = Icons.Default.Delete,
                            contentDescription = stringResource(id = R.string.permanently_delete_password),
                        )
                    }
                }
            } else {
                if (serverSharingEnabled && !password.hidden) {
                    if ((password.share != null && shareInfo?.shareable == true && serverReSharingEnabled) ||
                        (password.share == null)) {
                        onSharePassword?.let {
                            IconButton(onClick = it) {
                                Icon(
                                    imageVector = Icons.Default.Share,
                                    contentDescription = stringResource(id = R.string.action_share_password),
                                )
                            }
                        }
                    }
                }
                if (password.editable) {
                    onEditPassword?.let {
                        IconButton(onClick = it) {
                            Icon(
                                imageVector = Icons.Default.Edit,
                                contentDescription = stringResource(id = R.string.action_edit_password),
                            )
                        }
                    }
                } else {
                    onDeletePassword?.let { onDeletePassword ->
                        IconButton(onClick = onDeletePassword) {
                            Icon(
                                imageVector = Icons.Default.Delete,
                                contentDescription = stringResource(id = R.string.permanently_delete_password),
                            )
                        }
                    }
                }
            }
        }
        LazyColumn {
            item(key = "${password.id}_path") {
                val folderInlineContent = mapOf(
                    Pair(
                        "folder",
                        InlineTextContent(
                            placeholder = Placeholder(
                                width = LocalTextStyle.current.fontSize,
                                height = LocalTextStyle.current.fontSize,
                                placeholderVerticalAlign = PlaceholderVerticalAlign.Center
                            )
                        ) {
                            Icon(
                                imageVector = Icons.Default.Folder,
                                contentDescription = stringResource(
                                    id = R.string.folder
                                ),
                                tint = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    )
                )
                Text(
                    text = folderPath,
                    inlineContent = folderInlineContent,
                    modifier = Modifier
                        .padding(bottom = 16.dp)
                        .padding(horizontal = 16.dp)
                )
            }

            if (password.share != null) {
                item(key = "${password.id}_shareInfo") {
                    Surface(
                        modifier = Modifier.fillParentMaxWidth()
                            .padding(horizontal = 16.dp)
                            .padding(bottom = 8.dp),
                        shape = MaterialTheme.shapes.medium,
                        color = MaterialTheme.colorScheme.surfaceVariant
                    ) {
                        Text(
                            text = stringResource(
                                R.string.password_shared_by,
                                shareInfo?.owner?.name ?: stringResource(R.string.password_shared_null_placeholder)),
                            modifier = Modifier.padding(all = 12.dp),
                            style = MaterialTheme.typography.bodySmall.copy(fontSize = 13.sp)
                        )
                    }
                }
            }

            if (password.username.isNotBlank()) {
                item(key = "${password.id}_username") {
                    val usernameLabel = stringResource(id = R.string.password_attr_username)

                    PasswordTextField(
                        text = password.username,
                        label = usernameLabel,
                        icon = {
                            Icon(
                                imageVector = Icons.TwoTone.AccountCircle,
                                contentDescription = stringResource(id = R.string.password_attr_username)
                            )
                        },
                        trailingIcon = {
                            IconButton(onClick = {
                                context.copyToClipboard(password.username)
                                Toast.makeText(
                                    context,
                                    String.format(copiedText, usernameLabel),
                                    Toast.LENGTH_SHORT
                                ).show()
                            }) {
                                Icon(
                                    imageVector = Icons.TwoTone.ContentCopy,
                                    contentDescription = stringResource(id = R.string.action_copy_value)
                                )
                            }
                        }
                    )
                }
            }

            item(key = "${password.id}_password") {
                var showPassword by rememberSaveable { mutableStateOf(false) }

                val passwordLabel = stringResource(id = R.string.password_attr_password)

                PasswordTextField(
                    text = if (showPassword) password.password else '\u2022'.toString().repeat(password.password.length),
                    label = passwordLabel,
                    icon = {
                        Icon(
                            imageVector = Icons.TwoTone.Password,
                            contentDescription = stringResource(id = R.string.password_attr_password)
                        )
                    },
                    trailingIcon = {
                        IconButton(onClick = {
                            context.copyToClipboard(password.password, isSensitive = true)
                            Toast.makeText(
                                context,
                                String.format(copiedText, passwordLabel),
                                Toast.LENGTH_SHORT
                            ).show()
                        }) {
                            Icon(
                                imageVector = Icons.TwoTone.ContentCopy,
                                contentDescription = stringResource(id = R.string.action_copy_value)
                            )
                        }
                    },
                    onClickText = { showPassword = !showPassword },
                    fontFamily = FontFamily(Font(R.font.dejavu_sans_mono))
                )
            }

            val customFieldOtp = customFields.find { it.label == OTP.CUSTOM_FIELD_LABEL }
            customFieldOtp?.let { otpField ->
                item(key = "${password.id}_otp") {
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

                            val resources = LocalResources.current

                            PasswordOtpField(
                                otp = code,
                                label = stringResource(R.string.otp_title),
                                progress = progress,
                                isSyncing = waitingForNewRevision,
                                onGenerateNext = if (!waitingForNewRevision && currentOtp.second == null && otpNotNull.type == OTP.Companion.Type.HOTP) {
                                    {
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
                                    }
                                } else null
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

            if (password.url.isNotBlank()) {
                item(key = "${password.id}_url") {
                    val urlLabel = stringResource(id = R.string.password_attr_url)

                    PasswordTextField(
                        text = password.url,
                        label = urlLabel,
                        icon = {
                            Icon(
                                imageVector = Icons.TwoTone.Link,
                                contentDescription = stringResource(id = R.string.password_attr_url)
                            )
                        },
                        trailingIcon = {
                            IconButton(onClick = {
                                context.copyToClipboard(password.url)
                                Toast.makeText(
                                    context,
                                    String.format(copiedText, urlLabel),
                                    Toast.LENGTH_SHORT
                                ).show()
                            }) {
                                Icon(
                                    imageVector = Icons.TwoTone.ContentCopy,
                                    contentDescription = stringResource(id = R.string.action_copy_value)
                                )
                            }
                        },
                        onClickText = if (URLUtil.isValidUrl(password.url)) {
                            {
                                try {
                                    uriHandler.openUri(password.url)
                                } catch (_: ActivityNotFoundException) {
                                    Toast.makeText(
                                        context,
                                        R.string.error_could_not_open_url,
                                        Toast.LENGTH_LONG
                                    ).show()
                                }
                            }
                        } else if (URLUtil.isValidUrl("https://${password.url}")) {
                            {
                                try {
                                    uriHandler.openUri("https://${password.url}")
                                } catch (_: ActivityNotFoundException) {
                                    Toast.makeText(
                                        context,
                                        R.string.error_could_not_open_url,
                                        Toast.LENGTH_LONG
                                    ).show()
                                }
                            }
                        } else null
                    )
                }
            }

            val customFieldsNoOtp = customFields.filterNot { it.label == OTP.CUSTOM_FIELD_LABEL }
            if (customFieldsNoOtp.isNotEmpty()) {
                itemsIndexed(
                    items = customFieldsNoOtp,
                    key = { index, field -> "${index}_${password.id}_${field.label}" }) {_, customField ->
                    when (customField.type) {
                        CustomField.TYPE_TEXT, CustomField.TYPE_EMAIL -> {
                            PasswordTextField(
                                text = customField.value,
                                label = customField.label,
                                icon = {
                                    if (customField.type == CustomField.TYPE_TEXT) {
                                        Icon(
                                            imageVector = Icons.TwoTone.Info,
                                            contentDescription = stringResource(id = R.string.custom_field_type_text)
                                        )
                                    } else {
                                        Icon(
                                            imageVector = Icons.TwoTone.AlternateEmail,
                                            contentDescription = stringResource(id = R.string.custom_field_type_email)
                                        )
                                    }
                                },
                                trailingIcon = {
                                    IconButton(onClick = {
                                        context.copyToClipboard(customField.value, isSensitive = customField.isSensitive)
                                        Toast.makeText(
                                            context,
                                            String.format(copiedText, customField.label),
                                            Toast.LENGTH_SHORT
                                        ).show()
                                    }) {
                                        Icon(
                                            imageVector = Icons.TwoTone.ContentCopy,
                                            contentDescription = stringResource(id = R.string.action_copy_value)
                                        )
                                    }
                                }
                            )
                        }

                        CustomField.TYPE_SECRET -> {
                            var showSecret by rememberSaveable { mutableStateOf(false) }

                            PasswordTextField(
                                text = if (showSecret) customField.value else
                                    '\u2022'.toString().repeat(customField.value.length),
                                label = customField.label,
                                icon = {
                                    Icon(
                                        imageVector = Icons.TwoTone.Shield,
                                        contentDescription = stringResource(id = R.string.custom_field_type_secret)
                                    )
                                },
                                trailingIcon = {
                                    IconButton(onClick = {
                                        context.copyToClipboard(customField.value, isSensitive = customField.isSensitive)
                                        Toast.makeText(
                                            context,
                                            String.format(copiedText, customField.label),
                                            Toast.LENGTH_SHORT
                                        ).show()
                                    }) {
                                        Icon(
                                            imageVector = Icons.TwoTone.ContentCopy,
                                            contentDescription = stringResource(id = R.string.action_copy_value)
                                        )
                                    }
                                },

                                onClickText = { showSecret = !showSecret },
                                fontFamily = FontFamily(Font(R.font.dejavu_sans_mono))
                            )
                        }

                        CustomField.TYPE_URL -> {
                            PasswordTextField(
                                text = customField.value,
                                label = customField.label,
                                icon = {
                                    Icon(
                                        imageVector = Icons.TwoTone.Link,
                                        contentDescription = stringResource(id = R.string.password_attr_url)
                                    )
                                },
                                trailingIcon = {
                                    IconButton(onClick = {
                                        context.copyToClipboard(customField.value, isSensitive = customField.isSensitive)
                                        Toast.makeText(
                                            context,
                                            String.format(copiedText, customField.label),
                                            Toast.LENGTH_SHORT
                                        ).show()
                                    }) {
                                        Icon(
                                            imageVector = Icons.TwoTone.ContentCopy,
                                            contentDescription = stringResource(id = R.string.action_copy_value)
                                        )
                                    }
                                },
                                onClickText = if (URLUtil.isValidUrl(customField.value)) {
                                    {
                                        try {
                                            uriHandler.openUri(customField.value)
                                        } catch (_: ActivityNotFoundException) {
                                            Toast.makeText(
                                                context,
                                                R.string.error_could_not_open_url,
                                                Toast.LENGTH_LONG
                                            ).show()
                                        }
                                    }
                                } else if (URLUtil.isValidUrl("https://${customField.value}")) {
                                    {
                                        try {
                                            uriHandler.openUri("https://${customField.value}")
                                        } catch (_: ActivityNotFoundException) {
                                            Toast.makeText(
                                                context,
                                                R.string.error_could_not_open_url,
                                                Toast.LENGTH_LONG
                                            ).show()
                                        }
                                    }
                                } else null
                            )
                        }
                    }
                }
            }

            if (password.notes.isNotBlank()) {
                item(key = "${password.id}_notes") {
                    val notesLabel = stringResource(id = R.string.password_attr_notes)

                    PasswordMarkdownField(
                        markdown = password.notes.replace("\n", "\n\n"),
                        modifier = Modifier
                            .padding(top = 8.dp)
                            .padding(horizontal = 4.dp),
                        label = notesLabel
                    )
                }
            }
        }
    }
}

@Composable
fun PasswordTextField(
    text: String,
    label: String,
    modifier: Modifier = Modifier,
    icon: @Composable () -> Unit = {},
    trailingIcon: @Composable () -> Unit = {},
    onClickText: (() -> Unit)? = null,
    maxLines: Int? = null,
    fontFamily: FontFamily? = null,
) {
    ListItem(
        content = {
            Text(
                text = text,
                maxLines = maxLines ?: Int.MAX_VALUE,
                overflow = TextOverflow.Ellipsis,
                fontFamily = fontFamily,
                modifier = Modifier
                    .clickable(
                        enabled = onClickText != null,
                        onClick = onClickText ?: {}
                    ),
            )
        },
        overlineContent = {
            Text(
                text = label.uppercase(),
                maxLines = 1
            )
        },
        leadingContent = icon,
        trailingContent = trailingIcon,
        colors = ListItemDefaults.colors(containerColor = Color.Transparent),
        modifier = modifier
    )
}

@Composable
fun PasswordOtpField(
    otp: String,
    label: String,
    progress: Animatable<Float, AnimationVector1D>?,
    onGenerateNext: (() -> Unit)?,
    modifier: Modifier = Modifier,
    isSyncing: Boolean = false,
    onClickText: (() -> Unit)? = null,
    fontFamily: FontFamily? = null,
) {
    ListItem(
        content = {
            Text(
                text = otp.formatOtp(),
                maxLines = 1,
                fontFamily = fontFamily,
                modifier = Modifier
                    .clickable(
                        enabled = onClickText != null,
                        onClick = onClickText ?: {}
                    ),
            )
        },
        overlineContent = {
            Text(
                text = label.uppercase(),
                maxLines = 1
            )
        },
        leadingContent = {
            Icon(
                imageVector = Icons.TwoTone.Timelapse,
                contentDescription = stringResource(R.string.otp_title)
            )
        },
        trailingContent = {
            Row {
                if (isSyncing) {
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
                    onGenerateNext?.let { onGenerateNext ->
                        IconButton(onClick = onGenerateNext) {
                            Icon(
                                imageVector = Icons.Default.Autorenew,
                                contentDescription = stringResource(id = R.string.generate_next_otp_hotp)
                            )
                        }
                    }
                }

                progress?.let {
                    CircularProgressIndicator(
                        progress = { it.value },
                        modifier = Modifier
                            .scale(scaleX = -1f, scaleY = 1f)
                            .align(CenterVertically)
                            .padding(end = 16.dp)
                            .width(20.dp)
                            .height(20.dp),
                        trackColor = Color.Transparent,
                        strokeWidth = 3.dp
                    )
                }

                val context = LocalContext.current
                val copiedText = stringResource(R.string.copied)
                val otpTitle = stringResource(R.string.otp_title)

                IconButton(modifier = Modifier.padding(start = 8.dp), onClick = {
                    context.copyToClipboard(otp, isSensitive = true)
                    Toast.makeText(
                        context,
                        String.format(copiedText, otpTitle),
                        Toast.LENGTH_SHORT
                    ).show()
                }) {
                    Icon(
                        imageVector = Icons.TwoTone.ContentCopy,
                        contentDescription = stringResource(id = R.string.action_copy_value)
                    )
                }
            }
        },
        colors = ListItemDefaults.colors(containerColor = Color.Transparent),
        modifier = modifier
    )
}

@Composable
fun PasswordMarkdownField(
    markdown: String,
    modifier: Modifier = Modifier,
    label: String = "",
) {
    val root = remember(markdown) {
        Parser.builder().build().parse(markdown) as Document
    }
    Column(modifier = modifier.padding(horizontal = 16.dp)) {
        if (label.isNotBlank()) {
            Text(
                text = label.uppercase(),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        SelectionContainer {
            Column {
                MDDocument(root)
            }
        }
    }
}

@Preview
@Composable
fun PasswordItemPreview() {
    NextcloudPasswordsTheme {
        Surface {
            PasswordItemContent(
                password = Password(
                    id = "",
                    label = "Nextcloud with a really long label",
                    username = "john_doe",
                    password = "secret_value",
                    url = "https://nextcloud.com/",
                    notes = "# This is a note\n\nIt is very important that this is read by all __means__\n\n" +
                            "## Subsection \n\n This is also important.\n\n" +
                            "## Another subsection\n\n### Even deeper\n\n Some text\nSome more text",
                    customFields = "[{\"label\":\"client.ios.otp\",\"type\":\"data\",\"value\":\"{\\\"secret\\\": \\\"hello\\\"}\"}]",
                    status = 0,
                    statusCode = "GOOD",
                    hash = "",
                    folder = "",
                    revision = "",
                    share = "share-share-share",
                    shared = true,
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
                passwordFolderPath = listOf("Second", "Home"),
                shareInfo = Share(
                    id = "share-share-share",
                    created = 0,
                    updated = 0,
                    expires = null,
                    editable = true,
                    shareable = true,
                    updatePending = false,
                    password = "",
                    owner = ShareUser("admin", "Admin"),
                    receiver = ShareUser("admin2", "Admin2"),
                    client = ""
                ),
                serverSharingEnabled = true,
                serverReSharingEnabled = true,
                onSharePassword = {},
                onEditPassword = {},
                modifier = Modifier.padding(bottom = 16.dp),
                updatePassword = { _, _, _, _ -> },
                onDeletePassword = { },
                onRestorePassword = { }
            )
        }
    }
}