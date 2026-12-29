package com.hegocre.nextcloudpasswords.ui.components

import android.widget.Toast
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.SecureFlagPolicy
import com.hegocre.nextcloudpasswords.R
import com.hegocre.nextcloudpasswords.api.ApiController
import com.hegocre.nextcloudpasswords.api.FoldersApi
import com.hegocre.nextcloudpasswords.data.password.*
import com.hegocre.nextcloudpasswords.utils.common.Result
import com.hegocre.nextcloudpasswords.utils.common.copyToClipboard
import java.text.DateFormat
import java.util.Date
import kotlinx.coroutines.*

@Composable
internal fun FieldHistoryButton(
    password: Password, folders: Map<String, String>, canEdit: Boolean,
    update: (UpdatedPassword, Boolean, () -> Unit, () -> Unit) -> Unit
) {
    var open by remember(password.id) { mutableStateOf(false) }
    IconButton(onClick = { open = true }) {
        Icon(Icons.Default.History, stringResource(R.string.history_title))
    }
    if (!open) return
    val context = LocalContext.current
    val api = remember { ApiController.getInstance(context) }
    var attempt by remember { mutableIntStateOf(0) }
    var history by remember(password, attempt) { mutableStateOf<FieldHistory?>(null) }
    var failed by remember(password, attempt) { mutableStateOf(false) }
    var saving by remember { mutableStateOf(false) }
    LaunchedEffect(password, attempt) {
        try {
            history = withContext(Dispatchers.IO) {
                val drafts = emptyList<Password>()
                val remote = try {
                    if (password.revision.isBlank()) null
                    else (api.revisionHistory(password.id) as? Result.Success)?.let { parseRevisions(password, it.data) }
                } catch (e: CancellationException) {
                    throw e
                } catch (_: Exception) { null }
                check(remote != null || drafts.isNotEmpty())
                fieldHistory(password, remote, api.csEv1Keychain.value, drafts)
            }
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) { failed = true }
    }
    key(password, attempt) {
        HistoryDialog(history, folders, failed, saving,
            canEdit && password.editable && !password.trashed && !password.shared && password.share == null,
            retry = { attempt++ }, close = { open = false }
        ) { field, past ->
            val encrypted = password.cseType == "CSEv1r1"
            val keys = api.csEv1Keychain.value
            val change = runCatching {
                check(password.cseType == "none" || (encrypted && keys != null && keys.current in keys.keys))
                password.restoreField(field, past, api.serverSettings.value.passwordSecurityHash)
            }.getOrNull()
            val error = {
                saving = false
                Toast.makeText(context, R.string.history_failed, Toast.LENGTH_LONG).show()
            }
            if (change == null) error() else {
                saving = true
                update(change, encrypted, {
                    saving = false
                    open = false
                    Toast.makeText(context, R.string.history_saved, Toast.LENGTH_SHORT).show()
                }, error)
            }
        }
    }
}

@Composable
private fun HistoryField.title(): String = when (kind) {
    HistoryKind.CUSTOM -> label.ifBlank { stringResource(R.string.custom_field_label) } +
        if (occurrence == 0) "" else " (${occurrence + 1})"
    HistoryKind.LABEL -> stringResource(R.string.password_folder_attr_label)
    HistoryKind.PASSWORD -> stringResource(R.string.password_attr_password)
    HistoryKind.USERNAME -> stringResource(R.string.password_attr_username)
    HistoryKind.URL -> stringResource(R.string.password_attr_url)
    HistoryKind.NOTES -> stringResource(R.string.password_attr_notes)
    HistoryKind.FOLDER -> stringResource(R.string.folder)
    HistoryKind.FAVORITE -> stringResource(R.string.password_attr_favorite)
}

@Composable
internal fun HistoryDialog(
    history: FieldHistory?, folders: Map<String, String>, failed: Boolean,
    saving: Boolean, editable: Boolean, retry: () -> Unit, close: () -> Unit,
    secure: DialogProperties = DialogProperties(securePolicy = SecureFlagPolicy.SecureOn),
    restore: (HistoryField, PastValue) -> Unit
) {
    val context = LocalContext.current
    var selected by remember { mutableStateOf<HistoryField?>(null) }
    var confirm by remember { mutableStateOf<Pair<HistoryField, PastValue>?>(null) }
    val back = { if (!saving) { if (selected == null) close() else selected = null } }
    AlertDialog(
        properties = secure, onDismissRequest = back,
        title = { Text(selected?.title() ?: stringResource(R.string.history_title)) },
        text = {
            Column {
                when {
                    failed -> Text(stringResource(R.string.history_unavailable))
                    saving || history == null -> CircularProgressIndicator()
                    else -> {
                        if (history.incomplete) Text(stringResource(R.string.history_partial))
                        if (history.stale) Text(stringResource(R.string.history_stale))
                        if (history.localOnly) Text(stringResource(R.string.history_local))
                        if (history.changes.isEmpty()) Text(stringResource(R.string.history_empty))
                        val field = selected
                        if (field == null) {
                            LazyColumn {
                                history.changes.forEach { (name, values) ->
                                    item {
                                        Row(Modifier.fillMaxWidth().clickable { selected = name }
                                            .padding(vertical = 14.dp), verticalAlignment = Alignment.CenterVertically) {
                                            Text(name.title(), Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
                                            Text(values.size.toString())
                                            Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, null)
                                        }
                                        HorizontalDivider()
                                    }
                                }
                            }
                        } else LazyColumn {
                            itemsIndexed(history.changes[field].orEmpty()) { _, value ->
                                val folder = field.kind == HistoryKind.FOLDER
                                val mask = field.kind in listOf(HistoryKind.PASSWORD, HistoryKind.NOTES, HistoryKind.CUSTOM)
                                var visible by remember(value) { mutableStateOf(!mask) }
                                val display = when {
                                    !visible -> "••••••••"
                                    folder && value.text == FoldersApi.DEFAULT_FOLDER_UUID -> stringResource(R.string.top_level_folder_name)
                                    folder -> folders[value.text] ?: stringResource(R.string.history_folder_missing)
                                    field.kind == HistoryKind.FAVORITE -> stringResource(if (value.text == "true") R.string.history_yes else R.string.history_no)
                                    value.text.isBlank() -> stringResource(R.string.history_blank)
                                    else -> value.text
                                }
                                Text(DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT)
                                    .format(Date(value.timestamp * 1000L)), Modifier.padding(top = 12.dp),
                                    style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
                                Text(display, Modifier.padding(vertical = 6.dp), style = MaterialTheme.typography.bodyLarge)
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    if (mask) IconButton(onClick = { visible = !visible }) {
                                        Icon(if (visible) Icons.Default.VisibilityOff else Icons.Default.Visibility,
                                            stringResource(if (visible) R.string.history_hide else R.string.history_show))
                                    }
                                    if (!folder && field.kind != HistoryKind.FAVORITE && value.text.isNotEmpty()) {
                                        IconButton(onClick = { context.copyToClipboard(value.text, isSensitive = true) }) {
                                            Icon(Icons.Default.ContentCopy, stringResource(R.string.history_copy))
                                        }
                                    }
                                    Spacer(Modifier.weight(1f))
                                    if (editable && !history.stale && (!folder || value.text in folders ||
                                        value.text == FoldersApi.DEFAULT_FOLDER_UUID)) {
                                        TextButton(onClick = { confirm = field to value }) { Text(stringResource(R.string.history_use)) }
                                    }
                                }
                                HorizontalDivider()
                            }
                        }
                    }
                }
            }
        },
        confirmButton = { TextButton(enabled = !saving, onClick = back) {
            Text(stringResource(if (selected == null) R.string.history_close else R.string.history_back))
        } },
        dismissButton = { if (failed || history?.localOnly == true) TextButton(onClick = retry) {
            Text(stringResource(R.string.history_retry))
        } }
    )
    confirm?.let { (field, value) ->
        AlertDialog(properties = secure, onDismissRequest = { confirm = null },
            title = { Text(stringResource(R.string.history_question, field.title())) },
            text = { Text(stringResource(R.string.history_explain)) },
            confirmButton = { TextButton(onClick = { confirm = null; restore(field, value) }) {
                Text(stringResource(R.string.history_use))
            } },
            dismissButton = { TextButton(onClick = { confirm = null }) { Text(stringResource(android.R.string.cancel)) } })
    }
}
