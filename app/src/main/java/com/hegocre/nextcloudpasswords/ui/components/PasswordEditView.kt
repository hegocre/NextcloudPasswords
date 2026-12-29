package com.hegocre.nextcloudpasswords.ui.components

import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.LocalOnBackPressedDispatcherOwner
import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.add
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsBottomHeight
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.input.TextObfuscationMode
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.foundation.text.input.setTextAndPlaceCursorAtEnd
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Casino
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedSecureTextField
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextFieldLabelPosition
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.toMutableStateList
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.hegocre.nextcloudpasswords.R
import com.hegocre.nextcloudpasswords.api.FoldersApi
import com.hegocre.nextcloudpasswords.data.folder.Folder
import com.hegocre.nextcloudpasswords.data.password.CustomField
import com.hegocre.nextcloudpasswords.data.password.Password
import com.hegocre.nextcloudpasswords.ui.theme.NextcloudPasswordsTheme
import com.hegocre.nextcloudpasswords.ui.theme.favoriteColor
import com.hegocre.nextcloudpasswords.utils.common.isValidEmail
import com.hegocre.nextcloudpasswords.utils.common.isValidURL
import com.hegocre.nextcloudpasswords.services.autofill.AutofillData
import com.hegocre.nextcloudpasswords.data.otp.OTP
import com.hegocre.nextcloudpasswords.ui.components.common.OutlinedClickableTextField
import com.hegocre.nextcloudpasswords.ui.components.common.readableFormWidth
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.android.awaitFrame
import kotlinx.coroutines.launch
import kotlinx.serialization.json.Json

class EditablePasswordState(
    originalPassword: Password?,
    defaultFolder: String = FoldersApi.DEFAULT_FOLDER_UUID
) {
    val password = TextFieldState(originalPassword?.password ?: "")
    var label = TextFieldState(originalPassword?.label ?: "")
    var username = TextFieldState(originalPassword?.username ?: "")
    var url = TextFieldState(originalPassword?.url ?: "")
    var notes = TextFieldState(originalPassword?.notes ?: "")
    var folder = TextFieldState(originalPassword?.folder ?: defaultFolder)
    var customFields =
        if (originalPassword?.customFields?.isBlank() == true) mutableStateListOf() else
        Json.decodeFromString<List<CustomField>>(originalPassword?.customFields ?: "[]")
            .map { Triple(it.type, it.label, TextFieldState(it.value)) }
            .toMutableStateList()
    var favorite by mutableStateOf(originalPassword?.favorite ?: false)
    var replyAutofill = false
    private var originalValues = editableValues()

    private fun editableValues(): List<String> = listOf(
        password.text.toString(), label.text.toString(), username.text.toString(),
        url.text.toString(), notes.text.toString(), folder.text.toString(),
        Json.encodeToString(customFields.map { CustomField(it.second, it.first, it.third.text.toString()) }
            .toList()), favorite.toString()
    )

    fun hasChanges(): Boolean = editableValues() != originalValues

    fun isValid(): Boolean {
        if (label.text.isBlank())
            return false
        if (password.text.isBlank())
            return false
        if (!url.text.toString().isValidURL())
            return false
        for ((_, type, value) in customFields) {
            when (type) {
                CustomField.TYPE_URL -> {
                    if (!value.text.toString().isValidURL())
                        return false
                }

                CustomField.TYPE_EMAIL -> {
                    if (!value.text.toString().isValidEmail())
                        return false
                }
            }
        }
        return true
    }

    companion object {
        val Saver: Saver<EditablePasswordState, *> = listSaver(
            save = {
                it.editableValues() + it.replyAutofill.toString() + it.originalValues
            },
            restore = {
                EditablePasswordState(null).apply {
                    password.setTextAndPlaceCursorAtEnd(it[0])
                    label.setTextAndPlaceCursorAtEnd(it[1])
                    username.setTextAndPlaceCursorAtEnd(it[2])
                    url.setTextAndPlaceCursorAtEnd(it[3])
                    notes.setTextAndPlaceCursorAtEnd(it[4])
                    folder.setTextAndPlaceCursorAtEnd(it[5])
                    customFields = Json.decodeFromString<List<CustomField>>(it[6])
                        .map { customField -> Triple(customField.type, customField.label,
                            TextFieldState(customField.value)) }.toMutableStateList()
                    favorite = it[7].toBooleanStrictOrNull() ?: false
                    replyAutofill = it[8].toBooleanStrictOrNull() ?: false
                    originalValues = it.subList(9, it.size)
                }
            }
        )
    }
}

@Composable
fun rememberEditablePasswordState(password: Password? = null): EditablePasswordState =
    rememberSaveable(password, saver = EditablePasswordState.Saver) {
        EditablePasswordState(password)
    }

@Composable
fun EditablePasswordView(
    editablePasswordState: EditablePasswordState,
    folders: List<Folder>,
    isUpdating: Boolean,
    autofillData: AutofillData?,
    onGeneratePassword: ((Int, Boolean, Boolean) -> Deferred<String?>)?,
    onSavePassword: () -> Unit,
    onDeletePassword: (() -> Unit)? = null
) {
    val coroutineScope = rememberCoroutineScope()
    val context = LocalContext.current
    val onBackPressedDispatcher = LocalOnBackPressedDispatcherOwner.current?.onBackPressedDispatcher

    var showDeleteDialog by rememberSaveable {
        mutableStateOf(false)
    }
    var showAddCustomFieldDialog by rememberSaveable {
        mutableStateOf(false)
    }
    var showFolderDialog by rememberSaveable {
        mutableStateOf(false)
    }
    var showOtpDialog by rememberSaveable {
        mutableStateOf(false)
    }
    var showFieldErrors by rememberSaveable {
        mutableStateOf(false)
    }
    var showDiscardDialog by rememberSaveable {
        mutableStateOf(false)
    }
    var confirmedDiscard by rememberSaveable {
        mutableStateOf(false)
    }

    val hasChanges by remember(editablePasswordState) { derivedStateOf { editablePasswordState.hasChanges() } }
    BackHandler(enabled = hasChanges && !confirmedDiscard) {
        showDiscardDialog = true
    }

    if (showDiscardDialog) {
        DiscardChangesDialog(
            onConfirmButton = {
                confirmedDiscard = true
                showDiscardDialog = false
                coroutineScope.launch {
                    awaitFrame()
                    onBackPressedDispatcher?.onBackPressed()
                    confirmedDiscard = false
                }
            },
            onDismissRequest = {
                showDiscardDialog = false
            }
        )
    }

    val emptyOtpState = rememberTextFieldState()
    val otpState by remember(editablePasswordState) {
        derivedStateOf {
            editablePasswordState.customFields.firstOrNull {
                it.second == OTP.CUSTOM_FIELD_LABEL
            }?.third ?: emptyOtpState
        }
    }
    val currentOtp by remember (otpState) {
        derivedStateOf {
            otpState.text.toString().takeIf { it.isNotBlank() }?.let { otpJSON ->
                runCatching { Json.decodeFromString<OTP>(otpJSON) }.getOrNull()
            }
        }
    }

    LazyColumn(modifier = Modifier.readableFormWidth()) {
        item(key = "top_spacer") { Spacer(modifier = Modifier.width(16.dp)) }

        item(key = "favorite_button") {
            val contentColor by animateColorAsState(
                targetValue = if (editablePasswordState.favorite)
                    MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurface.copy(
                    alpha = 0.80f
                ),
                label = "favoriteContentColor"
            )
            val containerColor by animateColorAsState(
                targetValue = if (editablePasswordState.favorite)
                    MaterialTheme.colorScheme.favoriteColor.copy(alpha = 0.3f) else MaterialTheme.colorScheme.onSurface.copy(
                    alpha = 0.12f
                ),
                label = "favoriteContentColor"
            )
            Button(
                onClick = { editablePasswordState.favorite = !editablePasswordState.favorite },
                modifier = Modifier
                    .padding(bottom = 16.dp)
                    .padding(horizontal = 16.dp),
                colors = ButtonDefaults.filledTonalButtonColors(
                    contentColor = contentColor,
                    containerColor = containerColor
                ),
            ) {
                Icon(
                    imageVector = Icons.Default.Star,
                    contentDescription = stringResource(id = R.string.password_attr_favorite)
                )
                Text(
                    text = stringResource(id = R.string.password_attr_favorite),
                    modifier = Modifier.padding(horizontal = 8.dp)
                )
            }
        }

        item(key = "password_label") {
            OutlinedTextField(
                state = editablePasswordState.label,
                label = { Text(text = stringResource(id = R.string.password_folder_attr_label)) },
                lineLimits = TextFieldLineLimits.SingleLine,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 16.dp)
                    .padding(horizontal = 16.dp),
                isError = showFieldErrors && editablePasswordState.label.text.isBlank(),
                supportingText = if (showFieldErrors && editablePasswordState.label.text.isBlank()) {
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

        item(key = "password_username") {
            OutlinedTextField(
                state = editablePasswordState.username,
                label = { Text(text = stringResource(id = R.string.password_attr_username)) },
                lineLimits = TextFieldLineLimits.SingleLine,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 16.dp)
                    .padding(horizontal = 16.dp),
                colors = OutlinedTextFieldDefaults.tonalColors().copy(
                    focusedContainerColor = Color.Transparent,
                    unfocusedContainerColor = Color.Transparent
                ),
                shape = OutlinedTextFieldDefaults.roundedShape,
                labelPosition = TextFieldLabelPosition.Inside()
            )
        }


        item(key = "password_password") {
            var showPassword by rememberSaveable {
                mutableStateOf(false)
            }

            var showGenerateDialog by remember {
                mutableStateOf(false)
            }

            var isGenerating by rememberSaveable {
                mutableStateOf(false)
            }

            OutlinedSecureTextField(
                state  = editablePasswordState.password,
                textStyle = LocalTextStyle.current.copy(fontFamily = FontFamily(Font(R.font.dejavu_sans_mono))),
                label = { Text(text = stringResource(id = R.string.password_attr_password)) },
                trailingIcon = {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        if (isGenerating) {
                            CircularProgressIndicator(
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                strokeWidth = 2.dp,
                                modifier = Modifier.size(20.dp)
                            )
                        }

                        IconButton(onClick = { showPassword = !showPassword }) {
                            Icon(
                                imageVector = if (showPassword)
                                    Icons.Filled.VisibilityOff else Icons.Filled.Visibility,
                                contentDescription = stringResource(R.string.text_input_show_password_toggle)
                            )
                        }

                        if (onGeneratePassword != null) {
                            IconButton(onClick = {
                                showGenerateDialog = true
                            }) {
                                Icon(
                                    imageVector = Icons.Default.Casino,
                                    contentDescription = stringResource(id = R.string.action_generate_password)
                                )
                            }
                        }

                    }
                },
                keyboardOptions = KeyboardOptions.Default.copy(keyboardType = KeyboardType.Password),
                textObfuscationMode = if (showPassword) TextObfuscationMode.Visible else TextObfuscationMode.System,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 16.dp)
                    .padding(horizontal = 16.dp),
                isError = showFieldErrors && editablePasswordState.password.text.isBlank(),
                supportingText = if (showFieldErrors && editablePasswordState.password.text.isBlank()) {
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

            if (showGenerateDialog) {
                PasswordGenerationDialog(
                    onGenerate = { strength, includeDigits, includeSymbols ->
                        if (onGeneratePassword != null) {
                            coroutineScope.launch {
                                isGenerating = true
                                val generatedPassword = onGeneratePassword(
                                    strength, includeDigits, includeSymbols
                                ).await()
                                if (generatedPassword == null) {
                                    Toast.makeText(
                                        context,
                                        R.string.error_could_not_generate_password,
                                        Toast.LENGTH_LONG
                                    ).show()
                                } else {
                                    editablePasswordState.password.setTextAndPlaceCursorAtEnd(generatedPassword)
                                }
                                isGenerating = false
                            }
                            showGenerateDialog = false
                        }
                    },
                    onDismissRequest = {
                        showGenerateDialog = false
                    }
                )
            }
        }

        item (key = "password_otp") {
            OutlinedClickableTextField(
                state = otpState,
                label = stringResource(R.string.otp_title),
                onClick = {
                    showOtpDialog = true
                },
                outputTransformation = {
                    replace(
                        0, length,
                        '\u2022'.toString().repeat(currentOtp?.secret?.length ?: 0)
                    )
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 16.dp)
                    .padding(horizontal = 16.dp),
                textStyle = LocalTextStyle.current.copy(fontFamily = FontFamily(Font(R.font.dejavu_sans_mono))),
            )
        }

        item(key = "password_url") {
            OutlinedTextField(
                state = editablePasswordState.url,
                label = { Text(text = stringResource(id = R.string.password_attr_url)) },
                lineLimits = TextFieldLineLimits.SingleLine,
                keyboardOptions = KeyboardOptions.Default.copy(keyboardType = KeyboardType.Uri),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 16.dp)
                    .padding(horizontal = 16.dp),
                isError = showFieldErrors && !editablePasswordState.url.text.toString().isValidURL(),
                supportingText = if (showFieldErrors && !editablePasswordState.url.text.toString().isValidURL()) {
                    {
                        Text(text = stringResource(id = R.string.error_enter_valid_url))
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

        item(key = "password_folder") {
            val topLevelFolderLabel = stringResource(R.string.top_level_folder_name)
            OutlinedClickableTextField(
                state = editablePasswordState.folder,
                outputTransformation = {
                    val label =
                        if (editablePasswordState.folder.text == FoldersApi.DEFAULT_FOLDER_UUID) {
                            topLevelFolderLabel
                        } else {
                            folders.firstOrNull { it.id == editablePasswordState.folder.text }?.label
                                ?: topLevelFolderLabel
                        }
                    replace(0, length, label)
                },
                label = stringResource(id = R.string.folder),
                onClick = {
                    showFolderDialog = true
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 16.dp)
                    .padding(horizontal = 16.dp)
            )
        }

        items(
            items = editablePasswordState.customFields.withIndex().filterNot { it.value.second == OTP.CUSTOM_FIELD_LABEL },
            key = { field -> "${field.index}_password_custom_${field.value.second}" }) { (index, customField) ->

            if (customField.first == CustomField.TYPE_SECRET) {
                var showValue by rememberSaveable { mutableStateOf(false) }

                OutlinedSecureTextField(
                    state = customField.third,
                    label = { Text(text = customField.second) },
                    textStyle = LocalTextStyle.current.copy(fontFamily = FontFamily(Font(R.font.dejavu_sans_mono))),
                    trailingIcon = {
                        Row {
                            IconButton(onClick = { showValue = !showValue }) {
                                Icon(
                                    imageVector = if (showValue)
                                        Icons.Filled.VisibilityOff else Icons.Filled.Visibility,
                                    contentDescription = stringResource(R.string.text_input_show_password_toggle)
                                )
                            }
                            IconButton(onClick = { editablePasswordState.customFields.removeAt(index) }) {
                                Icon(
                                    imageVector = Icons.Default.Delete,
                                    contentDescription = stringResource(R.string.action_delete)
                                )
                            }
                        }
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(bottom = 16.dp)
                        .padding(horizontal = 16.dp),
                    textObfuscationMode = if (showValue) TextObfuscationMode.Visible else TextObfuscationMode.System,
                    colors = OutlinedTextFieldDefaults.tonalColors().copy(
                        focusedContainerColor = Color.Transparent,
                        unfocusedContainerColor = Color.Transparent
                    ),
                    shape = OutlinedTextFieldDefaults.roundedShape,
                    labelPosition = TextFieldLabelPosition.Inside()
                )
            } else {
                OutlinedTextField(
                    state = customField.third,
                    label = { Text(text = customField.second) },
                    lineLimits = TextFieldLineLimits.SingleLine,
                    trailingIcon = {
                        Row {
                            IconButton(onClick = { editablePasswordState.customFields.removeAt(index) }) {
                                Icon(
                                    imageVector = Icons.Default.Delete,
                                    contentDescription = stringResource(R.string.action_delete)
                                )
                            }
                        }
                    },
                    keyboardOptions = KeyboardOptions.Default.copy(
                        keyboardType = when (customField.first) {
                            CustomField.TYPE_EMAIL -> KeyboardType.Email
                            CustomField.TYPE_URL -> KeyboardType.Uri
                            else -> KeyboardType.Text
                        }
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(bottom = 16.dp)
                        .padding(horizontal = 16.dp),
                    isError = when (customField.first) {
                        CustomField.TYPE_URL -> showFieldErrors && !customField.third.text.toString().isValidURL()
                        CustomField.TYPE_EMAIL -> showFieldErrors && !customField.third.text.toString().isValidEmail()
                        else -> false
                    },
                    supportingText = when (customField.first) {
                        CustomField.TYPE_URL -> {
                            if (showFieldErrors && !customField.third.text.toString().isValidURL()) {
                                {
                                    Text(text = stringResource(id = R.string.error_enter_valid_url))
                                }
                            } else null
                        }

                        CustomField.TYPE_EMAIL -> {
                            if (showFieldErrors && !customField.third.text.toString().isValidEmail()) {
                                {
                                    Text(text = stringResource(id = R.string.error_enter_valid_email))
                                }
                            } else null
                        }

                        else -> null
                    },
                    colors = OutlinedTextFieldDefaults.tonalColors().copy(
                        focusedContainerColor = Color.Transparent,
                        unfocusedContainerColor = Color.Transparent
                    ),
                    shape = OutlinedTextFieldDefaults.roundedShape,
                    labelPosition = TextFieldLabelPosition.Inside()
                )
            }

        }

        item(key = "password_notes") {
            OutlinedTextField(
                state = editablePasswordState.notes,
                label = { Text(text = stringResource(id = R.string.password_attr_notes)) },
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 24.dp)
                    .padding(horizontal = 16.dp),
                colors = OutlinedTextFieldDefaults.tonalColors().copy(
                    focusedContainerColor = Color.Transparent,
                    unfocusedContainerColor = Color.Transparent
                ),
                shape = OutlinedTextFieldDefaults.roundedShape,
                labelPosition = TextFieldLabelPosition.Inside()
            )
        }

        item(key = "custom_field_add") {
            Button(
                onClick = { showAddCustomFieldDialog = true },
                content = {
                    Text(text = stringResource(id = R.string.action_add_custom_field))
                },
                colors = ButtonDefaults.filledTonalButtonColors(),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 8.dp)
                    .padding(horizontal = 16.dp)
            )
        }

        item(key = "password_save") {
            Button(
                onClick = {
                    if (!editablePasswordState.isValid()) {
                        showFieldErrors = true
                    } else {
                        onSavePassword()
                    }
                },
                content = {
                    if (isUpdating) {
                        CircularProgressIndicator(
                            color = MaterialTheme.colorScheme.primary,
                            strokeWidth = 2.dp,
                            modifier = Modifier.size(16.dp)
                        )
                    } else {
                        Text(text = stringResource(id = R.string.action_save))
                    }
                },
                enabled = !isUpdating,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp)
            )
        }

        if (autofillData != null && autofillData.isAutofill()) {
            item(key = "password_save_autofill") {
                Button(
                    onClick = {
                        if (!editablePasswordState.isValid()) {
                            showFieldErrors = true
                        } else {
                            editablePasswordState.replyAutofill = true
                            onSavePassword()
                        }
                    },
                    content = {
                        if (isUpdating) {
                            CircularProgressIndicator(
                                color = MaterialTheme.colorScheme.primary,
                                strokeWidth = 2.dp,
                                modifier = Modifier.size(16.dp)
                            )
                        } else {
                            Text(text = stringResource(id = R.string.action_save_autofill))
                        }
                    },
                    enabled = !isUpdating,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 8.dp)
                        .padding(horizontal = 16.dp)
                )
            }
        }

        if (onDeletePassword != null) {
            item(key = "password_delete") {
                if (!isUpdating) {
                    Button(
                        onClick = { showDeleteDialog = true },
                        colors = ButtonDefaults.outlinedButtonColors(
                            contentColor = MaterialTheme.colorScheme.error
                        ),
                        content = {
                            Text(text = stringResource(id = R.string.action_delete_password))
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 8.dp)
                            .padding(horizontal = 16.dp)
                    )
                }
            }
        }

        item(key = "bottom_spacer") {
            Spacer(
                modifier = Modifier
                    .windowInsetsBottomHeight(WindowInsets.ime.add(WindowInsets.navigationBars))
                    .padding(bottom = 16.dp)
            )
        }

    }

    if (showDeleteDialog) {
        DeleteElementDialog(
            onConfirmButton = {
                showDeleteDialog = false
                onDeletePassword?.invoke()
            },
            onDismissRequest = {
                showDeleteDialog = false
            }
        )
    }

    if (showAddCustomFieldDialog) {
        AddCustomFieldDialog(
            onAddClick = { type, label ->
                editablePasswordState.customFields.add(
                    Triple(type, label, TextFieldState())
                )
                showAddCustomFieldDialog = false
            },
            onDismissRequest = {
                showAddCustomFieldDialog = false
            }
        )
    }

    if (showFolderDialog) {
        SelectFolderDialog(
            folders = folders,
            currentFolder = editablePasswordState.folder.text.toString(),
            onSelectClick = { folder ->
                editablePasswordState.folder.setTextAndPlaceCursorAtEnd(folder)
                showFolderDialog = false
            },
            onDismissRequest = {
                showFolderDialog = false
            }
        )
    }

    if (showOtpDialog) {
        EditOtpDialog(
            currentOtp = currentOtp ?: OTP(""),
            onDismissRequest = {
                showOtpDialog = false
            },
            onSaveClick = { otp ->
                val json = Json { explicitNulls = false }
                val newOtpField = Triple(
                    CustomField.TYPE_DATA,
                    OTP.CUSTOM_FIELD_LABEL,
                    TextFieldState(json.encodeToString(otp))
                )
                val index = editablePasswordState.customFields.indexOfFirst { it.second == OTP.CUSTOM_FIELD_LABEL }
                if (index != -1) {
                    editablePasswordState.customFields[index].third.setTextAndPlaceCursorAtEnd(json.encodeToString(otp))
                } else {
                    editablePasswordState.customFields.add(newOtpField)
                }

                showOtpDialog = false
            },
            onDeleteClick = {
                val index = editablePasswordState.customFields.indexOfFirst { it.second == OTP.CUSTOM_FIELD_LABEL }
                if (index != -1) {
                    editablePasswordState.customFields.removeAt(index)
                }
                showOtpDialog = false
            }
        )
    }
}

@Preview
@Composable
fun PasswordEditPreview() {
    NextcloudPasswordsTheme {
        Surface {
            EditablePasswordView(
                editablePasswordState = rememberEditablePasswordState().apply {
                    customFields.add(
                        Triple(
                            CustomField.TYPE_TEXT,
                            "Custom field 1",
                            TextFieldState()
                        )
                    )
                    customFields.add(
                        Triple(
                            CustomField.TYPE_SECRET,
                            "Custom field 2",
                            TextFieldState()
                        )
                    )
                },
                folders = listOf(),
                isUpdating = false,
                autofillData = null,
                onSavePassword = { },
                onDeletePassword = { },
                onGeneratePassword = null
            )
        }
    }
}