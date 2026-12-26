package com.hegocre.nextcloudpasswords.ui.components

import android.app.Activity
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.InputTransformation
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.input.TextObfuscationMode
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.foundation.text.input.setTextAndPlaceCursorAtEnd
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.QrCode
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material.icons.outlined.AccountCircle
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.ExposedDropdownMenu
import androidx.compose.material3.ExposedDropdownMenuAnchorType
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedSecureTextField
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TextFieldLabelPosition
import androidx.compose.material3.contentColorFor
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.toMutableStateList
import androidx.compose.ui.Alignment
import androidx.compose.ui.Alignment.Companion.CenterVertically
import androidx.compose.ui.Modifier
import androidx.compose.ui.autofill.ContentType
import androidx.compose.ui.autofill.contentType
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.core.text.isDigitsOnly
import com.hegocre.nextcloudpasswords.R
import com.hegocre.nextcloudpasswords.api.FoldersApi
import com.hegocre.nextcloudpasswords.api.Server
import com.hegocre.nextcloudpasswords.data.folder.Folder
import com.hegocre.nextcloudpasswords.data.otp.OTP
import com.hegocre.nextcloudpasswords.data.otp.OTP.Companion.isValidSecret
import com.hegocre.nextcloudpasswords.data.otp.OtpParseException
import com.hegocre.nextcloudpasswords.data.password.CustomField
import com.hegocre.nextcloudpasswords.data.password.RequestedPassword
import com.hegocre.nextcloudpasswords.data.share.DeletedShare
import com.hegocre.nextcloudpasswords.data.share.NewShare
import com.hegocre.nextcloudpasswords.data.share.RecipientsQueryMatch
import com.hegocre.nextcloudpasswords.data.share.Share
import com.hegocre.nextcloudpasswords.data.share.ShareUser
import com.hegocre.nextcloudpasswords.data.share.UpdatedShare
import com.hegocre.nextcloudpasswords.preferences.PreferencesManager
import com.hegocre.nextcloudpasswords.ui.activities.ScannerActivity
import com.hegocre.nextcloudpasswords.ui.components.common.OutlinedDateTextField
import com.hegocre.nextcloudpasswords.ui.components.common.OutlinedSecureTextFieldWithCaption
import com.hegocre.nextcloudpasswords.ui.components.common.RemoteIcon
import com.hegocre.nextcloudpasswords.ui.components.common.rememberDateTextFieldState
import com.hegocre.nextcloudpasswords.ui.theme.NextcloudPasswordsTheme
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.job
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.Calendar
import kotlin.time.Duration.Companion.milliseconds

@Composable
fun MasterPasswordDialog(
    masterPasswordTextState: TextFieldState,
    savePassword: Boolean,
    setSavePassword: (Boolean) -> Unit,
    onOkClick: () -> Unit,
    errorText: String = "",
    onDismissRequest: (() -> Unit)? = null
) {
    val requester = remember { FocusRequester() }

    var showPassword by rememberSaveable { mutableStateOf(false) }
    Dialog(
        onDismissRequest = { onDismissRequest?.invoke() },
    ) {
        Surface(
            color = MaterialTheme.colorScheme.surface,
            contentColor = contentColorFor(backgroundColor = MaterialTheme.colorScheme.surface),
            shape = MaterialTheme.shapes.extraLarge,
            tonalElevation = 6.dp
        ) {
            Column(modifier = Modifier.padding(24.dp)) {
                LaunchedEffect(key1 = Unit) {
                    coroutineContext.job.invokeOnCompletion {
                        if (it?.cause == null) {
                            requester.requestFocus()
                        }
                    }
                }

                OutlinedSecureTextFieldWithCaption(
                    state = masterPasswordTextState,
                    textObfuscationMode = if (showPassword) TextObfuscationMode.Visible
                    else TextObfuscationMode.System,
                    keyboardType = KeyboardType.Password,
                    label = stringResource(R.string.dialog_master_password_title),
                    trailingIcon = {
                        IconButton(onClick = { showPassword = !showPassword }) {
                            Icon(
                                imageVector = if (showPassword)
                                    Icons.Filled.VisibilityOff else Icons.Filled.Visibility,
                                contentDescription = stringResource(R.string.text_input_show_password_toggle)
                            )
                        }
                    },
                    errorText = errorText,
                    modifier = Modifier
                        .focusRequester(requester)
                        .contentType(ContentType.Password)
                )

                CompositionLocalProvider(
                    LocalContentColor provides MaterialTheme.colorScheme.onSurfaceVariant
                ) {
                    Row {
                        Checkbox(
                            checked = savePassword,
                            onCheckedChange = setSavePassword,
                            modifier = Modifier.align(CenterVertically)
                        )
                        Text(
                            text = stringResource(R.string.save_password),
                            modifier = Modifier
                                .align(CenterVertically)
                                .pointerInput(Unit) {
                                    detectTapGestures {
                                        setSavePassword(!savePassword)
                                    }
                                },
                            style = MaterialTheme.typography.bodySmall
                        )
                    }
                }

                TextButton(
                    onClick = onOkClick,
                    modifier = Modifier.align(Alignment.End)
                ) {
                    Text(text = stringResource(android.R.string.ok))
                }
            }
        }
    }
}

@Composable
fun ConfirmationDialog(
    title: String,
    text: String,
    confirmButtonText: String,
    cancelButtonText: String,
    onConfirmButton: () -> Unit,
    onDismissRequest: (() -> Unit)? = null
) {
    AlertDialog(
        onDismissRequest = { onDismissRequest?.invoke() },
        title = { Text(text = title) },
        text = { Text(text = text) },
        confirmButton = {
            TextButton(
                onClick = {
                    onConfirmButton()
                    onDismissRequest?.invoke()
                }
            ) {
                Text(text = confirmButtonText)
            }
        },
        dismissButton = {
            TextButton(onClick = { onDismissRequest?.invoke() }) {
                Text(text = cancelButtonText)
            }
        }
    )
}

@Composable
fun LogOutDialog(
    onDismissRequest: (() -> Unit)? = null,
    onConfirmButton: () -> Unit
) {
    ConfirmationDialog(
        title = stringResource(R.string.action_log_out),
        text = stringResource(R.string.dialog_log_out_text),
        confirmButtonText = stringResource(R.string.action_log_out),
        cancelButtonText = stringResource(id = android.R.string.cancel),
        onConfirmButton = onConfirmButton,
        onDismissRequest = onDismissRequest
    )
}

@Composable
fun DeleteElementDialog(
    onDismissRequest: (() -> Unit)? = null,
    onConfirmButton: () -> Unit
) {
    ConfirmationDialog(
        title = stringResource(R.string.action_delete),
        text = stringResource(R.string.dialog_delete_element_text),
        confirmButtonText = stringResource(R.string.action_delete),
        cancelButtonText = stringResource(id = android.R.string.cancel),
        onConfirmButton = onConfirmButton,
        onDismissRequest = onDismissRequest
    )
}

@Composable
fun RestoreElementDialog(
    onDismissRequest: (() -> Unit)? = null,
    onConfirmButton: () -> Unit
) {
    ConfirmationDialog(
        title = stringResource(R.string.action_restore),
        text = stringResource(R.string.dialog_restore_element_text),
        confirmButtonText = stringResource(R.string.action_restore),
        cancelButtonText = stringResource(id = android.R.string.cancel),
        onConfirmButton = onConfirmButton,
        onDismissRequest = onDismissRequest
    )
}

@Composable
fun PermanentlyDeleteElementDialog(
    onDismissRequest: (() -> Unit)? = null,
    onConfirmButton: () -> Unit
) {
    ConfirmationDialog(
        title = stringResource(R.string.action_delete),
        text = stringResource(R.string.dialog_permanently_delete_element_text),
        confirmButtonText = stringResource(R.string.action_delete),
        cancelButtonText = stringResource(id = android.R.string.cancel),
        onConfirmButton = onConfirmButton,
        onDismissRequest = onDismissRequest
    )
}

@Composable
fun DiscardChangesDialog(
    onDismissRequest: (() -> Unit)? = null,
    onConfirmButton: () -> Unit
) {
    AlertDialog(
        onDismissRequest = { onDismissRequest?.invoke() },
        title = { Text(text = stringResource(R.string.action_discard)) },
        text = { Text(text = stringResource(R.string.dialog_discard_changes_text)) },
        confirmButton = {
            TextButton(
                onClick = {
                    onConfirmButton()
                    onDismissRequest?.invoke()
                }
            ) {
                Text(text = stringResource(R.string.action_discard))
            }
        },
        dismissButton = {
            TextButton(onClick = { onDismissRequest?.invoke() }) {
                Text(text = stringResource(id = android.R.string.cancel))
            }
        }
    )
}

@Composable
fun AddCustomFieldDialog(
    onAddClick: (String, String) -> Unit,
    onDismissRequest: (() -> Unit)? = null
) {
    val types = mapOf(
        CustomField.TYPE_TEXT to stringResource(id = R.string.custom_field_type_text),
        CustomField.TYPE_EMAIL to stringResource(id = R.string.custom_field_type_email),
        CustomField.TYPE_URL to stringResource(id = R.string.custom_field_type_url),
        CustomField.TYPE_SECRET to stringResource(id = R.string.custom_field_type_secret)
    )

    val typeState = rememberTextFieldState(CustomField.TYPE_TEXT)
    val labelState = rememberTextFieldState()

    var typeMenuExpanded by remember { mutableStateOf(false) }

    var showEmptyError by rememberSaveable {
        mutableStateOf(false)
    }

    Dialog(
        onDismissRequest = { onDismissRequest?.invoke() },
    ) {
        Surface(
            color = MaterialTheme.colorScheme.surface,
            contentColor = contentColorFor(backgroundColor = MaterialTheme.colorScheme.surface),
            shape = MaterialTheme.shapes.extraLarge,
            tonalElevation = 6.dp,
        ) {
            Column(modifier = Modifier.padding(all = 24.dp)) {
                Text(
                    text = stringResource(id = R.string.action_add_custom_field),
                    style = MaterialTheme.typography.headlineSmall,
                    modifier = Modifier.padding(bottom = 16.dp)
                )

                Column(
                    modifier = Modifier
                        .weight(1f, fill = false)
                        .verticalScroll(
                            rememberScrollState()
                        )
                ) {
                    ExposedDropdownMenuBox(
                        expanded = typeMenuExpanded,
                        onExpandedChange = { typeMenuExpanded = !typeMenuExpanded }
                    ) {
                        OutlinedTextField(
                            modifier = Modifier.menuAnchor(ExposedDropdownMenuAnchorType.PrimaryNotEditable),
                            state = typeState,
                            outputTransformation = {
                                replace(0, length, types[typeState.text.toString()] ?: "")
                            },
                            readOnly = true,
                            trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = typeMenuExpanded) },
                            label = { Text(text = stringResource(id = R.string.custom_field_type)) },
                            colors = OutlinedTextFieldDefaults.tonalColors().copy(
                                cursorColor = Color.Transparent,
                                focusedContainerColor = Color.Transparent,
                                unfocusedContainerColor = Color.Transparent
                            ),
                            shape = OutlinedTextFieldDefaults.roundedShape,
                            labelPosition = TextFieldLabelPosition.Inside()
                        )

                        ExposedDropdownMenu(
                            expanded = typeMenuExpanded,
                            onDismissRequest = { typeMenuExpanded = false }
                        ) {
                            types.forEach { type ->
                                DropdownMenuItem(
                                    text = { Text(text = type.value) },
                                    onClick = {
                                        typeState.setTextAndPlaceCursorAtEnd(type.key)
                                        typeMenuExpanded = false
                                    },
                                    contentPadding = ExposedDropdownMenuDefaults.ItemContentPadding
                                )
                            }
                        }
                    }

                    OutlinedTextField(
                        modifier = Modifier.padding(bottom = 16.dp, top = 8.dp),
                        state = labelState,
                        lineLimits = TextFieldLineLimits.SingleLine,
                        label = { Text(text = stringResource(id = R.string.custom_field_label)) },
                        isError = showEmptyError && labelState.text.isBlank(),
                        supportingText = if (showEmptyError && labelState.text.isBlank()) {
                            {
                                Text(text = stringResource(id = R.string.error_field_cannot_be_empty))
                            }
                        } else null,
                        colors = OutlinedTextFieldDefaults.tonalColors().copy(
                            focusedContainerColor = Color.Transparent,
                            unfocusedContainerColor = Color.Transparent
                        ),
                        shape = OutlinedTextFieldDefaults.roundedShape,
                        labelPosition = TextFieldLabelPosition.Inside()
                    )
                }


                TextButton(
                    onClick = {
                        if (labelState.text.isBlank()) {
                            showEmptyError = true
                        } else {
                            onAddClick(typeState.text.toString(), labelState.text.toString())
                        }
                    },
                    modifier = Modifier
                        .align(Alignment.End)
                        .padding(horizontal = 0.dp)
                ) {
                    Text(text = stringResource(android.R.string.ok))
                }
            }
        }
    }
}

@Composable
fun EditOtpDialog(
    onSaveClick: (OTP) -> Unit,
    onDeleteClick: () -> Unit,
    onDismissRequest: (() -> Unit)? = null,
    currentOtp: OTP = OTP(secret = "")
) {
    val types = mapOf(
        OTP.Companion.Type.TOTP to stringResource(R.string.otp_type_totp),
        OTP.Companion.Type.HOTP to stringResource(R.string.otp_type_hotp)
    )

    val algorithms = mapOf(
        OTP.Companion.Algorithm.SHA1 to "${OTP.Companion.Algorithm.SHA1.uppercase()} (${stringResource(R.string.value_default)})",
        OTP.Companion.Algorithm.SHA256 to OTP.Companion.Algorithm.SHA256.uppercase(),
        OTP.Companion.Algorithm.SHA512 to OTP.Companion.Algorithm.SHA512.uppercase()
    )

    val secretState = rememberTextFieldState(initialText = currentOtp.secret)
    val typeState = rememberTextFieldState(currentOtp.type)
    val algorithmState = rememberTextFieldState(currentOtp.algorithm)
    val digitsState = rememberTextFieldState(currentOtp.digits.toString())
    val counterState = rememberTextFieldState(currentOtp.counter.toString())
    val periodState = rememberTextFieldState(currentOtp.period.toString())
    val issuerState = rememberTextFieldState(currentOtp.issuer ?: "")
    val accountNameState = rememberTextFieldState(currentOtp.accountName ?: "")


    var typeMenuExpanded by remember { mutableStateOf(false) }
    var algorithmMenuExpanded by remember { mutableStateOf(false) }

    var showInputErrors by rememberSaveable {
        mutableStateOf(false)
    }

    Dialog(
        onDismissRequest = { onDismissRequest?.invoke() },
    ) {
        Surface(
            color = MaterialTheme.colorScheme.surface,
            contentColor = contentColorFor(backgroundColor = MaterialTheme.colorScheme.surface),
            shape = MaterialTheme.shapes.extraLarge,
            tonalElevation = 6.dp,
        ) {
            Column(modifier = Modifier.padding(all = 24.dp)) {
                Row (modifier = Modifier.padding(bottom = 8.dp), verticalAlignment = CenterVertically) {
                    val context = LocalContext.current
                    val resources = LocalResources.current

                    val scanQrCodeLauncher = rememberLauncherForActivityResult(
                        contract = ActivityResultContracts.StartActivityForResult()
                    ) { result ->
                        when (result.resultCode) {
                            Activity.RESULT_OK -> {
                                val otpUri = result.data?.getStringExtra("SCAN_RESULT")
                                if (otpUri != null) {
                                    try {
                                        val otp = OTP.fromUrl(otpUri)
                                        secretState.setTextAndPlaceCursorAtEnd(otp.secret)
                                        typeState.setTextAndPlaceCursorAtEnd(otp.type)
                                        algorithmState.setTextAndPlaceCursorAtEnd(otp.algorithm)
                                        digitsState.setTextAndPlaceCursorAtEnd(otp.digits.toString())
                                        counterState.setTextAndPlaceCursorAtEnd(otp.counter.toString())
                                        periodState.setTextAndPlaceCursorAtEnd(otp.period.toString())
                                        issuerState.setTextAndPlaceCursorAtEnd(otp.issuer ?: "")
                                        accountNameState.setTextAndPlaceCursorAtEnd(otp.accountName ?: "")
                                    } catch (e: OtpParseException) {
                                        Toast.makeText(context, resources.getString(e.stringResId), Toast.LENGTH_LONG).show()
                                    }
                                }
                            }
                            Activity.RESULT_CANCELED -> {
                                val scannerException = result.data?.getStringExtra("EXCEPTION")
                                if (scannerException != null) {
                                    Toast.makeText(context, scannerException, Toast.LENGTH_LONG).show()
                                }
                            }
                        }
                    }

                    Text(
                        text = stringResource(R.string.otp_title),
                        style = MaterialTheme.typography.headlineSmall
                    )

                    IconButton(
                        onClick = {
                            scanQrCodeLauncher.launch(Intent(context, ScannerActivity::class.java))
                        }
                    ) {
                        Icon(
                            imageVector = Icons.Default.QrCode,
                            contentDescription = stringResource(R.string.scan_qr_code)
                        )
                    }
                }

                Column(
                    modifier = Modifier
                        .weight(1f, fill = false)
                        .verticalScroll(
                            rememberScrollState()
                        )
                ) {
                    var showSecret by rememberSaveable { mutableStateOf(false) }
                    OutlinedSecureTextField(
                        state = secretState,
                        textStyle = LocalTextStyle.current.copy(fontFamily = FontFamily(Font(R.font.dejavu_sans_mono))),
                        label = { Text(text = stringResource(R.string.otp_secret)) },
                        isError = showInputErrors && !secretState.text.toString().isValidSecret(),
                        supportingText = if (showInputErrors && secretState.text.isBlank()) {
                            {
                                Text(text = stringResource(id = R.string.error_field_cannot_be_empty))
                            }
                        } else if (showInputErrors && !secretState.text.toString().isValidSecret()) {
                            {
                                Text(text = stringResource(R.string.error_invalid_secret))
                            }
                        } else null,
                        textObfuscationMode = if (showSecret) TextObfuscationMode.Visible else TextObfuscationMode.System,
                        trailingIcon = {
                            IconButton(onClick = { showSecret = !showSecret }) {
                                Icon(
                                    imageVector = if (showSecret)
                                        Icons.Filled.VisibilityOff else Icons.Filled.Visibility,
                                    contentDescription = stringResource(R.string.text_input_show_secret_toggle)
                                )
                            }
                        },
                        colors = OutlinedTextFieldDefaults.tonalColors().copy(
                            focusedContainerColor = Color.Transparent,
                            unfocusedContainerColor = Color.Transparent
                        ),
                        shape = OutlinedTextFieldDefaults.roundedShape,
                        labelPosition = TextFieldLabelPosition.Inside()
                    )

                    var showAdvancedOptions by rememberSaveable { mutableStateOf(false) }

                    Row (modifier = Modifier
                        .padding(top = 16.dp, bottom = 8.dp)
                        .clickable(onClick = { showAdvancedOptions = !showAdvancedOptions })
                    ) {
                        Text(text = stringResource(R.string.show_advanced_options))

                        Icon(
                            imageVector = if (showAdvancedOptions) Icons.Default.KeyboardArrowUp else Icons.Default.KeyboardArrowDown,
                            contentDescription = stringResource(R.string.toggle_advanced_options)
                        )
                    }

                    if (showAdvancedOptions) {
                        ExposedDropdownMenuBox(
                            expanded = typeMenuExpanded,
                            onExpandedChange = { typeMenuExpanded = !typeMenuExpanded },
                            modifier = Modifier.padding(bottom = 0.dp, top = 16.dp)
                        ) {
                            OutlinedTextField(
                                modifier = Modifier.menuAnchor(ExposedDropdownMenuAnchorType.PrimaryNotEditable),
                                state = typeState,
                                outputTransformation = {
                                    replace(0, length, types[typeState.text.toString()] ?: "")
                                },
                                readOnly = true,
                                trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = typeMenuExpanded) },
                                label = { Text(text = stringResource(R.string.otp_type)) },
                                colors = OutlinedTextFieldDefaults.tonalColors().copy(
                                    cursorColor = Color.Transparent,
                                    focusedContainerColor = Color.Transparent,
                                    unfocusedContainerColor = Color.Transparent
                                ),
                                shape = OutlinedTextFieldDefaults.roundedShape,
                                labelPosition = TextFieldLabelPosition.Inside()
                            )

                            ExposedDropdownMenu(
                                expanded = typeMenuExpanded,
                                onDismissRequest = { typeMenuExpanded = false }
                            ) {
                                types.forEach { type ->
                                    DropdownMenuItem(
                                        text = { Text(text = type.value) },
                                        onClick = {
                                            typeState.setTextAndPlaceCursorAtEnd(type.key)
                                            typeMenuExpanded = false
                                        },
                                        contentPadding = ExposedDropdownMenuDefaults.ItemContentPadding
                                    )
                                }
                            }
                        }

                        ExposedDropdownMenuBox(
                            expanded = algorithmMenuExpanded,
                            onExpandedChange = { algorithmMenuExpanded = !algorithmMenuExpanded },
                            modifier = Modifier.padding(bottom = 0.dp, top = 16.dp)
                        ) {
                            OutlinedTextField(
                                modifier = Modifier.menuAnchor(ExposedDropdownMenuAnchorType.PrimaryNotEditable),
                                state = algorithmState,
                                outputTransformation = {
                                    replace(0, length, algorithms[algorithmState.text.toString()] ?: "")
                                },
                                readOnly = true,
                                trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = algorithmMenuExpanded) },
                                label = { Text(text = stringResource(R.string.otp_algorithm)) },
                                colors = OutlinedTextFieldDefaults.tonalColors().copy(
                                    cursorColor = Color.Transparent,
                                    focusedContainerColor = Color.Transparent,
                                    unfocusedContainerColor = Color.Transparent
                                ),
                                shape = OutlinedTextFieldDefaults.roundedShape,
                                labelPosition = TextFieldLabelPosition.Inside()
                            )

                            ExposedDropdownMenu(
                                expanded = algorithmMenuExpanded,
                                onDismissRequest = { algorithmMenuExpanded = false }
                            ) {
                                algorithms.forEach { algorithm ->
                                    DropdownMenuItem(
                                        text = { Text(text = algorithm.value) },
                                        onClick = {
                                            algorithmState.setTextAndPlaceCursorAtEnd(algorithm.key)
                                            algorithmMenuExpanded = false
                                        },
                                        contentPadding = ExposedDropdownMenuDefaults.ItemContentPadding
                                    )
                                }
                            }
                        }

                        OutlinedTextField(
                            modifier = Modifier.padding(bottom = 0.dp, top = 16.dp),
                            state = digitsState,
                            inputTransformation = {
                                if (!(asCharSequence().isDigitsOnly() || asCharSequence().isEmpty())) {
                                    revertAllChanges()
                                }
                            },
                            lineLimits = TextFieldLineLimits.SingleLine,
                            label = { Text(text = stringResource(R.string.otp_digits)) },
                            placeholder = { Text(text = "6") },
                            keyboardOptions = KeyboardOptions.Default.copy(keyboardType = KeyboardType.Number),
                            isError = showInputErrors && (digitsState.text.toString().toIntOrNull() ?: 6) !in 6..9,
                            supportingText = if (showInputErrors && (digitsState.text.toString().toIntOrNull() ?: 6) !in 6..9) {
                                {
                                    Text(text = stringResource(id = R.string.otp_invalid_digit_range_error))
                                }
                            } else null,
                            colors = OutlinedTextFieldDefaults.tonalColors().copy(
                                focusedContainerColor = Color.Transparent,
                                unfocusedContainerColor = Color.Transparent
                            ),
                            shape = OutlinedTextFieldDefaults.roundedShape,
                            labelPosition = TextFieldLabelPosition.Inside()
                        )

                        if (typeState.text == OTP.Companion.Type.HOTP) {
                            OutlinedTextField(
                                modifier = Modifier.padding(bottom = 8.dp, top = 16.dp),
                                state = counterState,
                                inputTransformation = {
                                    if (!(asCharSequence().isDigitsOnly() || asCharSequence().isEmpty())) {
                                        revertAllChanges()
                                    }
                                },
                                lineLimits = TextFieldLineLimits.SingleLine,
                                label = { Text(text = stringResource(R.string.otp_counter)) },
                                placeholder = { Text(text = "0") },
                                keyboardOptions = KeyboardOptions.Default.copy(keyboardType = KeyboardType.Number),
                                isError = showInputErrors && (counterState.text.toString().toLongOrNull() ?: 30L) < 0,
                                supportingText = if (showInputErrors && (counterState.text.toString().toLongOrNull() ?: 30L) < 0) {
                                    {
                                        Text(text = stringResource(id = R.string.otp_invalid_counter_error))
                                    }
                                } else null,
                                colors = OutlinedTextFieldDefaults.tonalColors().copy(
                                    focusedContainerColor = Color.Transparent,
                                    unfocusedContainerColor = Color.Transparent
                                ),
                                shape = OutlinedTextFieldDefaults.roundedShape,
                                labelPosition = TextFieldLabelPosition.Inside()
                            )
                        }

                        if (typeState.text == OTP.Companion.Type.TOTP) {
                            OutlinedTextField(
                                modifier = Modifier.padding(bottom = 8.dp, top = 16.dp),
                                state = periodState,
                                inputTransformation = {
                                    if (!(asCharSequence().isDigitsOnly() || asCharSequence().isEmpty())) {
                                        revertAllChanges()
                                    }
                                },
                                lineLimits = TextFieldLineLimits.SingleLine,
                                label = { Text(text = stringResource(R.string.otp_period)) },
                                placeholder = { Text(text = "30") },
                                keyboardOptions = KeyboardOptions.Default.copy(keyboardType = KeyboardType.Number),
                                isError = showInputErrors && (periodState.text.toString().toIntOrNull() ?: 30) < 1,
                                supportingText = if (showInputErrors && (periodState.text.toString().toIntOrNull() ?: 30) < 1) {
                                    {
                                        Text(text = stringResource(id = R.string.otp_invalid_period_error))
                                    }
                                } else null,
                                colors = OutlinedTextFieldDefaults.tonalColors().copy(
                                    focusedContainerColor = Color.Transparent,
                                    unfocusedContainerColor = Color.Transparent
                                ),
                                shape = OutlinedTextFieldDefaults.roundedShape,
                                labelPosition = TextFieldLabelPosition.Inside()
                            )
                        }
                    }
                }


                Row (modifier = Modifier
                    .align(Alignment.End)
                    .padding(top = 8.dp)) {
                    TextButton(
                        onClick = onDeleteClick,
                        modifier = Modifier.padding(end = 8.dp)
                    ) {
                        Text(text = stringResource(R.string.action_delete))
                    }

                    TextButton(
                        onClick = {
                            if (!secretState.text.toString().isValidSecret() ||
                                (digitsState.text.toString().toIntOrNull() ?: 6) !in 6..9 ||
                                (typeState.text == OTP.Companion.Type.TOTP && (periodState.text.toString().toIntOrNull() ?: 30) < 1) ||
                                (typeState.text == OTP.Companion.Type.HOTP && (counterState.text.toString().toLongOrNull() ?: 30L) < 0)
                            ) {
                                showInputErrors = true
                            } else {
                                onSaveClick(
                                    OTP(secretState.text.toString(),
                                        typeState.text.toString(),
                                        algorithmState.text.toString(),
                                        digitsState.text.toString().toIntOrNull() ?: 6,
                                        counterState.text.toString().toLongOrNull() ?: 0L,
                                        periodState.text.toString().toIntOrNull() ?: 30,
                                        issuerState.text.toString().ifBlank { null },
                                        accountNameState.text.toString().ifBlank { null }
                                    )
                                )
                            }
                        },
                    ) {
                        Text(text = stringResource(android.R.string.ok))
                    }
                }
            }
        }
    }
}

@Composable
fun SelectFolderDialog(
    folders: List<Folder>,
    currentFolder: String,
    onSelectClick: (String) -> Unit,
    onDismissRequest: (() -> Unit)? = null
) {
    val (selectedFolderId, setSelectedFolderId) = remember { mutableStateOf(currentFolder) }
    val filteredFolders = remember(folders, selectedFolderId) {
        folders.filter {
            it.parent == selectedFolderId
        }
    }
    val selectedFolder = remember(folders, selectedFolderId) {
        folders.firstOrNull { it.id == selectedFolderId }
    }
    val parentFolder = remember(selectedFolder) {
        folders.firstOrNull { it.id == selectedFolder?.parent }
    }

    Dialog(
        onDismissRequest = { onDismissRequest?.invoke() },
    ) {
        Surface(
            color = MaterialTheme.colorScheme.surface,
            contentColor = contentColorFor(backgroundColor = MaterialTheme.colorScheme.surface),
            shape = MaterialTheme.shapes.extraLarge,
            tonalElevation = 6.dp,
        ) {
            Column(modifier = Modifier.padding(vertical = 24.dp)) {
                Text(
                    text = if (selectedFolderId == FoldersApi.DEFAULT_FOLDER_UUID) {
                        stringResource(id = R.string.top_level_folder_name)
                    } else {
                        selectedFolder?.label ?: stringResource(id = R.string.top_level_folder_name)
                    },
                    style = MaterialTheme.typography.headlineSmall,
                    modifier = Modifier
                        .padding(bottom = 16.dp)
                        .padding(horizontal = 24.dp)
                )

                Column(
                    modifier = Modifier
                        .weight(1f, fill = false)
                ) {
                    LazyColumn(
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        if (selectedFolderId != FoldersApi.DEFAULT_FOLDER_UUID) {
                            item(key = "parent_${parentFolder?.id ?: FoldersApi.DEFAULT_FOLDER_UUID}") {
                                ListItem(
                                    leadingContent = {
                                        Image(
                                            imageVector = Icons.Filled.Folder,
                                            contentDescription = stringResource(R.string.content_description_folder_icon),
                                            colorFilter = ColorFilter.tint(
                                                MaterialTheme.colorScheme.onSurfaceVariant
                                            ),
                                            modifier = Modifier
                                                .size(45.dp)
                                                .padding(8.dp)
                                        )
                                    },
                                    content = {
                                        Text(text = "..")
                                    },
                                    modifier = Modifier.clickable {
                                        setSelectedFolderId(
                                            parentFolder?.id ?: FoldersApi.DEFAULT_FOLDER_UUID
                                        )
                                    },
                                    colors = ListItemDefaults.colors()
                                        .copy(
                                            containerColor = Color.Transparent,
                                            draggedContainerColor = ListItemDefaults.colors().draggedContainerColor
                                        )
                                )
                            }
                        }

                        items(items = filteredFolders, key = { folder -> folder.id }) { folder ->
                            FolderRow(
                                folder = folder,
                                onFolderClick = {
                                    setSelectedFolderId(folder.id)
                                },
                                modifier = Modifier,
                                containerColor = Color.Transparent
                            )
                        }
                    }
                }

                TextButton(
                    onClick = {
                        onSelectClick(selectedFolderId)
                    },
                    modifier = Modifier
                        .align(Alignment.End)
                        .padding(horizontal = 24.dp)
                ) {
                    Text(text = stringResource(R.string.action_select))
                }
            }
        }
    }
}

@Composable
fun InputPasscodeDialog(
    title: String,
    onInputPasscode: (String) -> Unit,
    onDismissRequest: (() -> Unit)? = null
) {
    val requester = remember { FocusRequester() }

    var showPasscode by rememberSaveable { mutableStateOf(false) }
    val passcodeTextStatus = rememberTextFieldState()

    var showEmptyError by rememberSaveable {
        mutableStateOf(false)
    }

    Dialog(
        onDismissRequest = { onDismissRequest?.invoke() },
    ) {
        Surface(
            color = MaterialTheme.colorScheme.surface,
            contentColor = contentColorFor(backgroundColor = MaterialTheme.colorScheme.surface),
            shape = MaterialTheme.shapes.extraLarge,
            tonalElevation = 6.dp,
        ) {
            Column(modifier = Modifier.padding(all = 24.dp)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.headlineSmall,
                    modifier = Modifier.padding(bottom = 16.dp)
                )

                LaunchedEffect(key1 = Unit) {
                    coroutineContext.job.invokeOnCompletion {
                        if (it?.cause == null) {
                            requester.requestFocus()
                        }
                    }
                }

                OutlinedSecureTextField(
                    modifier = Modifier
                        .padding(bottom = 16.dp, top = 8.dp)
                        .focusRequester(requester),
                    state = passcodeTextStatus,
                    label = { Text(text = stringResource(id = R.string.passcode)) },
                    isError = showEmptyError && passcodeTextStatus.text.isBlank(),
                    keyboardOptions = KeyboardOptions.Default.copy(keyboardType = KeyboardType.Number),
                    trailingIcon = {
                        IconButton(onClick = { showPasscode = !showPasscode }) {
                            Icon(
                                imageVector = if (showPasscode)
                                    Icons.Filled.VisibilityOff else Icons.Filled.Visibility,
                                contentDescription = stringResource(R.string.text_input_show_password_toggle)
                            )
                        }
                    },
                    textObfuscationMode = if (showPasscode) TextObfuscationMode.Visible
                        else TextObfuscationMode.System,
                    inputTransformation = InputTransformation {
                        if (length > 16 || !(asCharSequence().isDigitsOnly() || asCharSequence().isEmpty())) {
                            revertAllChanges()
                        }
                    },
                    colors = OutlinedTextFieldDefaults.tonalColors().copy(
                        focusedContainerColor = Color.Transparent,
                        unfocusedContainerColor = Color.Transparent
                    ),
                    shape = OutlinedTextFieldDefaults.roundedShape,
                    labelPosition = TextFieldLabelPosition.Inside()
                )


                TextButton(
                    onClick = {
                        // Not parsed as Int: a code may have 16 digits, and the field only takes digits
                        if (passcodeTextStatus.text.length < 4) {
                            showEmptyError = true
                        } else {
                            onInputPasscode(passcodeTextStatus.text.toString())
                        }
                    },
                    modifier = Modifier
                        .align(Alignment.End)
                        .padding(horizontal = 0.dp)
                ) {
                    Text(text = stringResource(android.R.string.ok))
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun IgnoredAppsDialog(
    ignoredPackages: Set<String>,
    onConfirm: (Set<String>) -> Unit,
    onDismissRequest: () -> Unit
) {
    val context = LocalContext.current
    var selected by remember { mutableStateOf(ignoredPackages) }
    val queryState = rememberTextFieldState()
    // Pairs of (package name, label), ignored packages first, then alphabetical by label
    var apps by remember { mutableStateOf<List<Pair<String, String>>?>(null) }

    LaunchedEffect(Unit) {
        apps = withContext(Dispatchers.IO) {
            val packageManager = context.packageManager
            val launcherIntent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
            val resolveInfos = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU)
                packageManager.queryIntentActivities(
                    launcherIntent,
                    PackageManager.ResolveInfoFlags.of(0L)
                )
            else
                packageManager.queryIntentActivities(launcherIntent, 0)

            val installed = resolveInfos
                .distinctBy { it.activityInfo.packageName }
                .filter { it.activityInfo.packageName != context.packageName }
                .associate {
                    it.activityInfo.packageName to it.loadLabel(packageManager).toString()
                }
            // Keep ignored apps that are no longer installed, so they can be removed
            val uninstalled = ignoredPackages
                .filter { it !in installed }
                .associateWith { it }

            (installed + uninstalled).toList().sortedWith(
                compareBy<Pair<String, String>> { it.first !in ignoredPackages }
                    .thenBy { it.second.lowercase() }
            )
        }
    }

    Dialog(
        onDismissRequest = onDismissRequest,
    ) {
        Surface(
            color = MaterialTheme.colorScheme.surface,
            contentColor = contentColorFor(backgroundColor = MaterialTheme.colorScheme.surface),
            shape = MaterialTheme.shapes.extraLarge,
            tonalElevation = 6.dp,
        ) {
            Column(modifier = Modifier.padding(vertical = 24.dp)) {
                Text(
                    text = stringResource(R.string.ignored_apps_preference_title),
                    style = MaterialTheme.typography.headlineSmall,
                    modifier = Modifier
                        .padding(bottom = 16.dp)
                        .padding(horizontal = 24.dp)
                )

                OutlinedTextField(
                    state = queryState,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 24.dp),
                    lineLimits = TextFieldLineLimits.SingleLine,
                    label = { Text(text = stringResource(R.string.search_apps)) },
                    colors = OutlinedTextFieldDefaults.tonalColors().copy(
                        focusedContainerColor = Color.Transparent,
                        unfocusedContainerColor = Color.Transparent
                    ),
                    shape = OutlinedTextFieldDefaults.roundedShape,
                    labelPosition = TextFieldLabelPosition.Inside()
                )

                val query = queryState.text.toString()
                val visibleApps = apps?.filter {
                    it.second.contains(query, ignoreCase = true) ||
                            it.first.contains(query, ignoreCase = true)
                }
                if (visibleApps == null) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 24.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        LoadingIndicator()
                    }
                } else {
                    LazyColumn(
                        modifier = Modifier
                            .weight(1f, fill = false)
                            .padding(top = 16.dp, start = 16.dp, end = 16.dp)
                            .heightIn(max = 400.dp)
                    ) {
                        items(items = visibleApps, key = { it.first }) { (packageName, label) ->
                            val isSelected = packageName in selected
                            Row(
                                verticalAlignment = CenterVertically,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable {
                                        selected =
                                            if (isSelected) selected - packageName
                                            else selected + packageName
                                    }
                                    .padding(vertical = 4.dp, horizontal = 12.dp)
                            ) {
                                Checkbox(checked = isSelected, onCheckedChange = null)
                                Column(modifier = Modifier.padding(start = 16.dp)) {
                                    Text(text = label, style = MaterialTheme.typography.bodyLarge)
                                    Text(
                                        text = packageName,
                                        style = MaterialTheme.typography.bodySmall
                                    )
                                }
                            }
                        }
                    }
                }

                Row(
                    horizontalArrangement = Arrangement.End,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 16.dp)
                        .padding(horizontal = 24.dp)
                ) {
                    TextButton(onClick = onDismissRequest) {
                        Text(text = stringResource(android.R.string.cancel))
                    }
                    TextButton(
                        onClick = {
                            onConfirm(selected)
                            onDismissRequest()
                        }
                    ) {
                        Text(text = stringResource(android.R.string.ok))
                    }
                }
            }
        }
    }
}

@Composable
fun ListPreferenceDialog(
    title: (@Composable () -> Unit),
    options: Map<String, String>,
    selectedOption: String,
    onSelectOption: (String) -> Unit,
    onDismissRequest: (() -> Unit)? = null
) {
    Dialog(
        onDismissRequest = { onDismissRequest?.invoke() },
    ) {
        Surface(
            color = MaterialTheme.colorScheme.surface,
            contentColor = contentColorFor(backgroundColor = MaterialTheme.colorScheme.surface),
            shape = MaterialTheme.shapes.extraLarge,
            tonalElevation = 6.dp,
        ) {
            Column(modifier = Modifier.padding(vertical = 24.dp)) {
                Box(
                    modifier = Modifier
                        .padding(bottom = 16.dp)
                        .padding(horizontal = 24.dp)
                ) {
                    CompositionLocalProvider(
                        LocalTextStyle provides MaterialTheme.typography.headlineSmall
                    ) {
                        title()
                    }
                }

                LazyColumn(
                    modifier = Modifier
                        .weight(1f, fill = false)
                        .fillMaxWidth()
                ) {
                    items(items = options.keys.toList(), key = { it }) { option ->
                        Row(
                            verticalAlignment = CenterVertically,
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    onSelectOption(option)
                                }
                                .padding(vertical = 4.dp, horizontal = 12.dp)
                        ) {
                            RadioButton(
                                selected = option == selectedOption,
                                onClick = { onSelectOption(option) }
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(text = options.getOrDefault(option, ""))
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun PasswordGenerationDialog(
    onGenerate: (Int, Boolean, Boolean) -> Unit,
    onDismissRequest: (() -> Unit)? = null
) {
    val strengthValues = mapOf(
        RequestedPassword.STRENGTH_ULTRA to stringResource(id = R.string.password_strength_ultra),
        RequestedPassword.STRENGTH_HIGH to stringResource(id = R.string.password_strength_high),
        RequestedPassword.STRENGTH_MEDIUM to stringResource(id = R.string.password_strength_medium),
        RequestedPassword.STRENGTH_STANDARD to stringResource(id = R.string.password_strength_standard),
        RequestedPassword.STRENGTH_LOW to stringResource(id = R.string.password_strength_low)
    )

    val strengthState = rememberTextFieldState(RequestedPassword.STRENGTH_STANDARD.toString())
    val (includeDigits, setIncludeDigits) = remember { mutableStateOf(true) }
    val (includeSymbols, setIncludeSymbols) = remember { mutableStateOf(true) }

    val context = LocalContext.current
    LaunchedEffect(Unit) {
        val lastValues = PreferencesManager.getInstance(context)
            .getPasswordGenerationOptions()?.split(";") ?: listOf()
        lastValues.getOrNull(0)?.toIntOrNull()?.let {
            strengthState.setTextAndPlaceCursorAtEnd(it.toString())
        }
        lastValues.getOrNull(1)?.toBooleanStrictOrNull()?.let {
            setIncludeDigits(it)
        }
        lastValues.getOrNull(2)?.toBooleanStrictOrNull()?.let {
            setIncludeSymbols(it)
        }
    }

    var typeMenuExpanded by remember { mutableStateOf(false) }

    Dialog(
        onDismissRequest = { onDismissRequest?.invoke() },
    ) {
        Surface(
            color = MaterialTheme.colorScheme.surface,
            contentColor = contentColorFor(backgroundColor = MaterialTheme.colorScheme.surface),
            shape = MaterialTheme.shapes.extraLarge,
            tonalElevation = 6.dp,
        ) {
            Column(modifier = Modifier.padding(vertical = 24.dp)) {
                Box(
                    modifier = Modifier
                        .padding(bottom = 16.dp)
                        .padding(horizontal = 24.dp)
                ) {
                    Text(
                        text = stringResource(id = R.string.action_generate_password),
                        style = MaterialTheme.typography.headlineSmall
                    )
                }

                Column(
                    modifier = Modifier
                        .weight(1f, fill = false)
                        .fillMaxWidth()
                ) {
                    ExposedDropdownMenuBox(
                        expanded = typeMenuExpanded,
                        onExpandedChange = { typeMenuExpanded = !typeMenuExpanded },
                        modifier = Modifier
                            .padding(horizontal = 24.dp)
                            .padding(bottom = 8.dp)
                    ) {
                        OutlinedTextField(
                            modifier = Modifier.menuAnchor(ExposedDropdownMenuAnchorType.PrimaryNotEditable),
                            state = strengthState,
                            outputTransformation = {
                                replace(0, length, strengthValues[strengthState.text.toString().toInt()] ?: "")
                            },
                            readOnly = true,
                            trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = typeMenuExpanded) },
                            label = { Text(text = stringResource(id = R.string.password_generation_strength)) },
                            colors = OutlinedTextFieldDefaults.tonalColors().copy(
                                cursorColor = Color.Transparent,
                                focusedContainerColor = Color.Transparent,
                                unfocusedContainerColor = Color.Transparent
                            ),
                            shape = OutlinedTextFieldDefaults.roundedShape,
                            labelPosition = TextFieldLabelPosition.Inside()
                        )

                        ExposedDropdownMenu(
                            expanded = typeMenuExpanded,
                            onDismissRequest = { typeMenuExpanded = false }
                        ) {
                            strengthValues.forEach { strengthValue ->
                                DropdownMenuItem(
                                    text = { Text(text = strengthValue.value) },
                                    onClick = {
                                        strengthState.setTextAndPlaceCursorAtEnd(strengthValue.key.toString())
                                        typeMenuExpanded = false
                                    },
                                    contentPadding = ExposedDropdownMenuDefaults.ItemContentPadding
                                )
                            }
                        }
                    }

                    Row(
                        verticalAlignment = CenterVertically,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable {
                                setIncludeDigits(!includeDigits)
                            }
                            .padding(vertical = 4.dp, horizontal = 12.dp)
                    ) {
                        Checkbox(
                            checked = includeDigits,
                            onCheckedChange = setIncludeDigits
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(text = stringResource(id = R.string.password_generation_include_numbers))
                    }

                    Row(
                        verticalAlignment = CenterVertically,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable {
                                setIncludeSymbols(!includeSymbols)
                            }
                            .padding(vertical = 4.dp, horizontal = 12.dp)
                    ) {
                        Checkbox(
                            checked = includeSymbols,
                            onCheckedChange = setIncludeSymbols
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(text = stringResource(id = R.string.password_generation_include_special_characters))
                    }
                }

                val coroutineScope = rememberCoroutineScope()
                TextButton(
                    onClick = {
                        onGenerate(
                            strengthState.text.toString().toIntOrNull() ?: RequestedPassword.STRENGTH_STANDARD,
                            includeDigits,
                            includeSymbols)
                        coroutineScope.launch(Dispatchers.IO) {
                            PreferencesManager.getInstance(context).setPasswordGenerationOptions(
                                "${strengthState.text.toString().toIntOrNull() ?: RequestedPassword.STRENGTH_STANDARD};$includeDigits;$includeSymbols"
                            )
                        }
                    },
                    modifier = Modifier
                        .align(Alignment.End)
                        .padding(horizontal = 24.dp)
                ) {
                    Text(text = stringResource(android.R.string.ok))
                }
            }
        }
    }
}

@OptIn(FlowPreview::class)
@Composable
fun SharePasswordDialog(
    passwordId: String,
    cseEnabled: Boolean,
    passwordSharesList: List<Share>,
    editableByDefault: Boolean,
    shareableByDefault: Boolean,
    serverResharingEnabled: Boolean,
    onCreateShare: (NewShare) -> Deferred<Boolean>,
    onUpdateShare: (UpdatedShare) -> Deferred<Boolean>,
    onDeleteShare: (DeletedShare) -> Deferred<Boolean>,
    getRecipients: (query: String) -> Deferred<List<RecipientsQueryMatch>?>,
    getAvatarServiceRequest: ((String) -> Pair<String, Server>)? = null,
    onDismissRequest: (() -> Unit)? = null,
) {
    val coroutineScope = rememberCoroutineScope()
    val context = LocalContext.current
    val resources = LocalResources.current

    var editingShare by rememberSaveable { mutableStateOf<Share?>(null) }
    var creatingShare by rememberSaveable { mutableStateOf<RecipientsQueryMatch?>(null) }
    var deletingShare by rememberSaveable { mutableStateOf<Share?>(null) }

    var isUpdating by remember { mutableStateOf(false) }

    Dialog(
        onDismissRequest = { onDismissRequest?.invoke() },
    ) {
        Surface(
            color = MaterialTheme.colorScheme.surface,
            contentColor = contentColorFor(backgroundColor = MaterialTheme.colorScheme.surface),
            shape = MaterialTheme.shapes.extraLarge,
            tonalElevation = 6.dp,
        ) {
            Column(modifier = Modifier.padding(vertical = 24.dp)) {
                Box(
                    modifier = Modifier
                        .padding(bottom = 16.dp)
                        .padding(horizontal = 24.dp)
                ) {
                    if (editingShare == null && creatingShare == null && deletingShare == null) {
                        Text(
                            text = stringResource(id = R.string.action_share_password),
                            style = MaterialTheme.typography.headlineSmall
                        )
                    } else {
                        editingShare?.let { share ->
                            Text(
                                text = stringResource(
                                    R.string.title_edit_share_with,
                                    share.receiver.name
                                ),
                                style = MaterialTheme.typography.headlineSmall
                            )
                        }
                        creatingShare?.let { share ->
                            Text(
                                text = stringResource(
                                    R.string.title_create_share_with,
                                    share.name),
                                style = MaterialTheme.typography.headlineSmall
                            )
                        }
                        deletingShare?.let { share ->
                            Text(
                                text = stringResource(
                                    R.string.title_delete_share_with,
                                    share.receiver.name
                                ),
                                style = MaterialTheme.typography.headlineSmall
                            )
                        }
                    }
                }

                Column (modifier = Modifier.fillMaxWidth()) {
                    val candidatesList = rememberSaveable(
                        saver = listSaver(
                            save = { it.toList() },
                            restore = { it.toMutableStateList() }
                        )
                    ) { mutableStateListOf<RecipientsQueryMatch>() }
                    val currentShares by rememberUpdatedState(passwordSharesList)
                    val filteredCandidatesList by remember {
                        derivedStateOf {
                            val existingReceiverIds = currentShares.map { it.receiver.id }.toSet()
                            candidatesList.filter { it.id !in existingReceiverIds }
                        }
                    }
                    val addRecipientTextState = rememberTextFieldState()

                    var isLoadingSearchCandidates by remember { mutableStateOf(false) }
                    val candidatesEmpty by remember { derivedStateOf { filteredCandidatesList.isEmpty() } }
                    val isSearching by remember { derivedStateOf { addRecipientTextState.text.isNotBlank() } }
                    var menuExpanded by remember { mutableStateOf(false) }

                    if (editingShare == null && creatingShare == null && deletingShare == null) {
                        LaunchedEffect(addRecipientTextState) {
                            snapshotFlow { addRecipientTextState.text.toString() }.debounce(500L.milliseconds).collectLatest { username ->
                                if (username.isNotBlank()) {
                                    isLoadingSearchCandidates = true
                                    val recipients = getRecipients(username).await()
                                    candidatesList.clear()
                                    if (recipients?.isNotEmpty() == true) {
                                        candidatesList.addAll(recipients)
                                    }
                                    isLoadingSearchCandidates = false
                                    menuExpanded = true
                                } else {
                                    candidatesList.clear()
                                    isLoadingSearchCandidates = false
                                    menuExpanded = false
                                }
                            }
                        }

                        val showDropdown = menuExpanded && isSearching && ((candidatesEmpty && !isLoadingSearchCandidates) || (!candidatesEmpty))

                        ExposedDropdownMenuBox(
                            expanded = showDropdown,
                            onExpandedChange = { expanded ->
                                if (isSearching) {
                                    menuExpanded = expanded
                                }
                            },
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(bottom = 8.dp)
                                .padding(horizontal = 24.dp)
                        ) {
                            OutlinedTextField(
                                state = addRecipientTextState,
                                placeholder = { Text(stringResource(R.string.action_share_add_recipients)) },
                                lineLimits = TextFieldLineLimits.SingleLine,
                                modifier = Modifier
                                    .menuAnchor(ExposedDropdownMenuAnchorType.PrimaryEditable)
                                    .onFocusChanged { focusState ->
                                        if (focusState.isFocused && isSearching) {
                                            menuExpanded = true
                                        }
                                    },
                                trailingIcon = {
                                    if (isLoadingSearchCandidates) {
                                        CircularProgressIndicator(modifier = Modifier.size(24.dp))
                                    }
                                },
                                colors = OutlinedTextFieldDefaults.tonalColors().copy(
                                    focusedContainerColor = Color.Transparent,
                                    unfocusedContainerColor = Color.Transparent
                                ),
                                shape = OutlinedTextFieldDefaults.roundedShape,
                                labelPosition = TextFieldLabelPosition.Inside()
                            )

                            ExposedDropdownMenu(
                                expanded = showDropdown,
                                onDismissRequest = {
                                    menuExpanded = false
                                }
                            ) {
                                if (candidatesEmpty) {
                                    ListItem(
                                        content = {
                                            Text(stringResource(R.string.empty_list_no_results_found))
                                        },
                                        colors = ListItemDefaults.colors(
                                            containerColor = Color.Transparent,
                                        ),
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(horizontal = 12.dp)
                                    )
                                } else {
                                    filteredCandidatesList.forEach { candidate ->
                                        Box(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .clickable {
                                                    creatingShare = candidate
                                                    menuExpanded = false
                                                }
                                        ) {
                                            Row(verticalAlignment = CenterVertically) {
                                                getAvatarServiceRequest?.let { getAvatarServiceRequest ->
                                                    val (url, server) = getAvatarServiceRequest(candidate.id)

                                                    RemoteIcon(
                                                        url = url,
                                                        server = server,
                                                        placeholder = Icons.Outlined.AccountCircle,
                                                        contentDescription = "",
                                                        modifier = Modifier
                                                            .padding(horizontal = 10.dp)
                                                            .size(32.dp)
                                                            .clip(CircleShape)
                                                    )
                                                }

                                                Column(modifier = Modifier.padding(vertical = 8.dp)) {
                                                    Text(text = candidate.name, fontWeight = FontWeight.SemiBold)
                                                    Text(candidate.id)
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }

                        if (passwordSharesList.isEmpty()) {
                            Icon(
                                imageVector = Icons.Default.Share,
                                contentDescription = null,
                                modifier = Modifier
                                    .size(64.dp)
                                    .align(Alignment.CenterHorizontally)
                                    .alpha(0.7f)
                                    .padding(top = 16.dp)
                            )
                            Text(
                                text = stringResource(R.string.password_item_not_shared),
                                modifier = Modifier
                                    .padding(vertical = 16.dp, horizontal = 24.dp)
                                    .align(Alignment.CenterHorizontally),
                                color = LocalContentColor.current.copy(alpha = 0.7f)
                            )
                        } else {
                            LazyColumn(modifier = Modifier.padding(vertical = 8.dp)) {
                                items(passwordSharesList, key = { it.id }) { shareItem ->
                                    ListItem(
                                        content = {
                                            Text(shareItem.receiver.name)
                                        },
                                        supportingContent = {
                                            Text(shareItem.receiver.id)
                                        },
                                        leadingContent = {
                                            getAvatarServiceRequest?.let { getAvatarServiceRequest ->
                                                val (url, server) = getAvatarServiceRequest(shareItem.receiver.id)

                                                RemoteIcon(
                                                    url = url,
                                                    server = server,
                                                    placeholder = Icons.Outlined.AccountCircle,
                                                    contentDescription = "",
                                                    modifier = Modifier.padding(horizontal = 10.dp)
                                                        .size(32.dp)
                                                        .clip(CircleShape)
                                                )
                                            }
                                        },
                                        trailingContent = {
                                            IconButton(onClick = { deletingShare = shareItem }) {
                                                Icon(
                                                    imageVector = Icons.Default.Delete,
                                                    contentDescription = stringResource(R.string.action_delete_share)
                                                )
                                            }
                                        },
                                        colors = ListItemDefaults.colors(
                                            containerColor = Color.Transparent,
                                        ),
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clickable(
                                                onClick = {
                                                    editingShare = shareItem
                                                }
                                            )
                                            .padding(horizontal = 12.dp)
                                    )
                                }
                            }
                        }
                    } else {
                        editingShare?.let { share ->
                            BackHandler {
                                if (!isUpdating) {
                                    editingShare = null
                                }
                            }

                            val (editable, setEditable) = rememberSaveable { mutableStateOf(share.editable) }
                            val (shareable, setShareable) = rememberSaveable { mutableStateOf(share.shareable) }
                            val expiryDateState = rememberDateTextFieldState(
                                initialDateMillis = share.expires?.let { it * 1000L },
                                minDateMillis = remember {
                                    Calendar.getInstance().apply {
                                        set(Calendar.HOUR_OF_DAY, 0)
                                        set(Calendar.MINUTE, 0)
                                        set(Calendar.SECOND, 0)
                                        set(Calendar.MILLISECOND, 0)
                                    }.timeInMillis
                                }
                            )

                            Column(modifier = Modifier.padding(horizontal = 18.dp)) {
                                OutlinedDateTextField(
                                    state = expiryDateState,
                                    label = stringResource(R.string.share_option_expiration_date),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 6.dp)
                                        .padding(bottom = 8.dp)
                                )

                                Row(verticalAlignment = CenterVertically) {
                                    Checkbox(
                                        checked = editable,
                                        onCheckedChange = setEditable
                                    )
                                    Text(stringResource(R.string.share_option_can_edit))
                                }

                                if (serverResharingEnabled) {
                                    Row(verticalAlignment = CenterVertically) {
                                        Checkbox(
                                            checked = shareable,
                                            onCheckedChange = setShareable
                                        )
                                        Text(stringResource(R.string.share_option_can_reshare))
                                    }
                                }
                            }

                            if (isUpdating) {
                                CircularProgressIndicator(
                                    Modifier
                                        .align(Alignment.End)
                                        .padding(horizontal = 24.dp)
                                        .size(12.dp)
                                )
                            } else {
                                TextButton(
                                    enabled = expiryDateState.isValid,
                                    onClick = {
                                        isUpdating = true
                                        coroutineScope.launch {
                                            val updated = onUpdateShare(UpdatedShare(
                                                id = share.id,
                                                editable = editable,
                                                shareable = shareable,
                                                expires = expiryDateState.selectedDateMillis?.let { it / 1000L }
                                            )).await()
                                            isUpdating = false
                                            if (updated) {
                                                editingShare = null
                                            } else {
                                                Toast.makeText(context,
                                                    resources.getString(R.string.error_could_not_update_share), Toast.LENGTH_LONG).show()
                                            }
                                        }
                                    },
                                    modifier = Modifier
                                        .align(Alignment.End)
                                        .padding(horizontal = 24.dp)
                                ) {
                                    Text(text = stringResource(R.string.action_edit_share))
                                }
                            }

                        }

                        creatingShare?.let { shareRecipient ->
                            BackHandler {
                                if (!isUpdating) {
                                    creatingShare = null
                                }
                            }

                            val (editable, setEditable) = rememberSaveable { mutableStateOf(editableByDefault) }
                            val (shareable, setShareable) = rememberSaveable { mutableStateOf(shareableByDefault && serverResharingEnabled) }
                            val expiryDateState = rememberDateTextFieldState(
                                minDateMillis = remember {
                                    Calendar.getInstance().apply {
                                        set(Calendar.HOUR_OF_DAY, 0)
                                        set(Calendar.MINUTE, 0)
                                        set(Calendar.SECOND, 0)
                                        set(Calendar.MILLISECOND, 0)
                                    }.timeInMillis
                                }
                            )

                            if (cseEnabled) {
                                Surface(
                                    modifier = Modifier
                                        .padding(horizontal = 24.dp, vertical = 16.dp)
                                        .padding(bottom = 8.dp),
                                    shape = MaterialTheme.shapes.small,
                                    color = MaterialTheme.colorScheme.errorContainer
                                ) {
                                    Text(
                                        text = stringResource(R.string.share_password_end_to_end_will_be_disabled),
                                        modifier = Modifier.padding(all = 12.dp),
                                        style = MaterialTheme.typography.bodySmall.copy(fontSize = 13.sp)
                                    )
                                }
                            }

                            Column(modifier = Modifier.padding(horizontal = 18.dp)) {
                                OutlinedDateTextField(
                                    state = expiryDateState,
                                    label = stringResource(R.string.share_option_expiration_date),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 6.dp)
                                        .padding(bottom = 8.dp)
                                )

                                Row(verticalAlignment = CenterVertically) {
                                    Checkbox(
                                        checked = editable,
                                        onCheckedChange = setEditable
                                    )
                                    Text(stringResource(R.string.share_option_can_edit))
                                }

                                if (serverResharingEnabled) {
                                    Row(verticalAlignment = CenterVertically) {
                                        Checkbox(
                                            checked = shareable,
                                            onCheckedChange = setShareable
                                        )
                                        Text(stringResource(R.string.share_option_can_reshare))
                                    }
                                }
                            }

                            if (isUpdating) {
                                CircularProgressIndicator(
                                    Modifier
                                        .align(Alignment.End)
                                        .padding(horizontal = 24.dp)
                                        .size(12.dp)
                                )
                            } else {
                                TextButton(
                                    enabled = expiryDateState.isValid,
                                    onClick = {
                                        isUpdating = true
                                        coroutineScope.launch {
                                            val created = onCreateShare(NewShare(
                                                password = passwordId,
                                                receiver = shareRecipient.id,
                                                editable = editable,
                                                shareable = shareable,
                                                expires = expiryDateState.selectedDateMillis?.let { it / 1000 },
                                                type = shareRecipient.type
                                            )).await()
                                            isUpdating = false
                                            if (created) {
                                                creatingShare = null
                                            } else {
                                                Toast.makeText(context,
                                                    resources.getString(R.string.error_could_not_create_share), Toast.LENGTH_LONG).show()
                                            }
                                        }
                                    },
                                    modifier = Modifier
                                        .align(Alignment.End)
                                        .padding(horizontal = 24.dp)
                                ) {
                                    Text(text = stringResource(R.string.action_create_share))
                                }
                            }
                        }

                        deletingShare?.let { share ->
                            BackHandler {
                                if (!isUpdating) {
                                    deletingShare = null
                                }
                            }

                            Column(modifier = Modifier.padding(horizontal = 24.dp)) {
                                Text(
                                    stringResource(
                                        R.string.message_delete_share_with,
                                        share.receiver.name
                                    ))
                            }

                            if (isUpdating) {
                                CircularProgressIndicator(
                                    Modifier
                                        .align(Alignment.End)
                                        .padding(horizontal = 24.dp)
                                        .size(12.dp)
                                )
                            } else {
                                TextButton(
                                    onClick = {
                                        isUpdating = true
                                        coroutineScope.launch {
                                            val deleted = onDeleteShare(DeletedShare(share.id)).await()
                                            isUpdating = false
                                            if (deleted) {
                                                deletingShare = null
                                            } else {
                                                Toast.makeText(context,
                                                    resources.getString(R.string.error_could_not_delete_share), Toast.LENGTH_LONG).show()
                                            }
                                        }
                                    },
                                    modifier = Modifier
                                        .align(Alignment.End)
                                        .padding(horizontal = 24.dp)
                                ) {
                                    Text(text = stringResource(R.string.action_delete_share))
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Preview
@Composable
fun MasterPasswordDialogPreview() {
    NextcloudPasswordsTheme {
        MasterPasswordDialog(
            masterPasswordTextState = rememberTextFieldState(),
            savePassword = false,
            setSavePassword = {},
            onOkClick = {}
        )
    }
}

@Preview
@Composable
fun LogOutDialogPreview() {
    NextcloudPasswordsTheme {
        LogOutDialog {

        }
    }
}

@Preview
@Composable
fun DeleteDialogPreview() {
    NextcloudPasswordsTheme {
        DeleteElementDialog {

        }
    }
}

@Preview
@Composable
fun AddFieldDialogPreview() {
    NextcloudPasswordsTheme {
        AddCustomFieldDialog(onAddClick = { _, _ -> })
    }
}

@Preview
@Composable
fun InputPasscodePreview() {
    NextcloudPasswordsTheme {
        InputPasscodeDialog(title = "Input passcode", onInputPasscode = {})
    }
}

@Preview
@Composable
fun ListPreferenceDialogPreview() {
    NextcloudPasswordsTheme {
        ListPreferenceDialog(
            title = { Text("Language") },
            options = mapOf(
                "ES" to "Spanish",
                "EN" to "English",
                "CA" to "Catalan"
            ),
            selectedOption = "CA",
            onSelectOption = {}
        )
    }
}

@Preview
@Composable
fun GeneratePasswordDialogPreview() {
    NextcloudPasswordsTheme {
        PasswordGenerationDialog(onGenerate = { _, _, _ -> })
    }
}

@Preview
@Composable
fun EditOtpDialogPreview() {
    NextcloudPasswordsTheme {
        EditOtpDialog(onSaveClick = {}, onDeleteClick = {})
    }
}

@Preview
@Composable
private fun SharePasswordDialogPreview() {
    val coroutineScope = rememberCoroutineScope()
    NextcloudPasswordsTheme {
        SharePasswordDialog(
            passwordId = "pass-word-id",
            cseEnabled = true,
            passwordSharesList = listOf(
                Share(
                    id = "share-share-share1",
                    created = 0,
                    updated = 0,
                    expires = null,
                    editable = true,
                    shareable = true,
                    updatePending = false,
                    password = "",
                    owner = ShareUser("you", "You"),
                    receiver = ShareUser("user1", "User 1"),
                    client = ""
                ),
                Share(
                    id = "share-share-share2",
                    created = 0,
                    updated = 0,
                    expires = null,
                    editable = true,
                    shareable = true,
                    updatePending = false,
                    password = "",
                    owner = ShareUser("you", "You"),
                    receiver = ShareUser("user2", "User 2"),
                    client = ""
                ),
            ),
            getRecipients = { _ -> coroutineScope.async { return@async listOf() } },
            editableByDefault = false,
            shareableByDefault = false,
            serverResharingEnabled = true,
            getAvatarServiceRequest = { _ ->
                return@SharePasswordDialog Pair(
                    "",
                    Server("", "", "")
                )
            },
            onDismissRequest = {},
            onCreateShare = { _ -> coroutineScope.async { return@async true } },
            onUpdateShare = { _ -> coroutineScope.async { return@async true } },
            onDeleteShare = { _ -> coroutineScope.async { return@async true } }
        )
    }
}