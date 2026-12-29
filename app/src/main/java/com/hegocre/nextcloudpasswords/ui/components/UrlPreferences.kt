package com.hegocre.nextcloudpasswords.ui.components

import androidx.compose.runtime.*
import androidx.compose.material3.Text
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import com.hegocre.nextcloudpasswords.R
import com.hegocre.nextcloudpasswords.data.password.UrlMode
import com.hegocre.nextcloudpasswords.preferences.PreferencesManager
import kotlinx.coroutines.launch

@Composable
internal fun UrlPreferences(id: String? = null) {
    val prefs = PreferencesManager.getInstance(LocalContext.current)
    val policy by remember(prefs) { prefs.urlPolicy() }.collectAsState(null)
    val current = policy ?: return
    val scope = rememberCoroutineScope()
    val choices = linkedMapOf<String, String>()
    if (id != null) choices[""] = stringResource(R.string.url_default)
    choices[UrlMode.HOST.name] = stringResource(R.string.url_host)
    choices[UrlMode.DOMAIN.name] = stringResource(R.string.url_domain)
    choices[UrlMode.SUBDOMAINS.name] = stringResource(R.string.url_children)
    choices[UrlMode.EXACT.name] = stringResource(R.string.url_exact)
    choices[UrlMode.PREFIX.name] = stringResource(R.string.url_prefix)
    choices[UrlMode.NEVER.name] = stringResource(R.string.url_never)
    choices[UrlMode.WWW.name] = stringResource(R.string.url_www)
    ListPreference(
        items = choices,
        selectedItem = if (id == null) current.default.name else current.overrides[id]?.name.orEmpty(),
        onItemSelected = { scope.launch { prefs.setUrlMode(id, it) } },
        title = { Text(stringResource(if (id == null) R.string.url_mode else R.string.url_entry)) }
    )
}
