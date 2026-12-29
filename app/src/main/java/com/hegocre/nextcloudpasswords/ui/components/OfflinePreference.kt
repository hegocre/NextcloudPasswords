package com.hegocre.nextcloudpasswords.ui.components

import android.widget.Toast
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import com.hegocre.nextcloudpasswords.R
import com.hegocre.nextcloudpasswords.data.password.OfflineChange
import com.hegocre.nextcloudpasswords.data.password.OfflineVault
import com.hegocre.nextcloudpasswords.preferences.PreferencesManager
import com.hegocre.nextcloudpasswords.ui.viewmodels.PasswordsViewModel
import kotlinx.coroutines.launch

@Composable
internal fun OfflinePreference() {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val prefs = PreferencesManager.getInstance(context)
    val enabled by remember(prefs) { prefs.offlineEnabled() }.collectAsState(false)
    SwitchPreference(
        checked = enabled,
        onCheckedChange = { value ->
            scope.launch {
                if (!OfflineVault.get(context).enable(value))
                    Toast.makeText(context, R.string.offline_wait, Toast.LENGTH_LONG).show()
            }
        },
        title = { Text(stringResource(R.string.offline_title)) },
        subtitle = { Text(stringResource(R.string.offline_info)) }
    )
}

@Composable
internal fun ReviewChange(vm: PasswordsViewModel, change: OfflineChange, dismiss: () -> Unit) {
    val rows by vm.passwords.collectAsState()
    val label = rows.decryptedList.firstOrNull { it.id == change.value.id }?.label ?: return
    var discard by remember(change) { mutableStateOf(false) }
    val copy = change.op == OfflineChange.Operation.UPDATE || change.op == OfflineChange.Operation.CREATE
    AlertDialog(
        onDismissRequest = dismiss,
        title = { Text(stringResource(R.string.offline_review)) },
        text = { Text(stringResource(when {
            discard -> R.string.offline_discard_question
            change.op == OfflineChange.Operation.CREATE -> R.string.offline_uncertain
            else -> R.string.offline_conflict
        }, label)) },
        confirmButton = {
            TextButton(onClick = {
                if (!copy && !discard) discard = true
                else { vm.resolve(change, !discard); dismiss() }
            }) { Text(stringResource(if (discard || !copy) R.string.offline_discard else R.string.offline_copy)) }
        },
        dismissButton = {
            TextButton(onClick = {
                if (discard || !copy) dismiss() else discard = true
            }) { Text(stringResource(if (discard || !copy) android.R.string.cancel else R.string.offline_discard)) }
        }
    )
}
