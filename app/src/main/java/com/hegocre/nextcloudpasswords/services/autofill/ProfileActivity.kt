package com.hegocre.nextcloudpasswords.services.autofill

import android.app.KeyguardManager
import android.content.Intent
import android.os.Bundle
import android.view.View
import android.view.WindowManager
import android.view.autofill.AutofillManager
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.annotation.RequiresApi
import androidx.biometric.BiometricManager.Authenticators
import androidx.biometric.BiometricPrompt
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.lifecycleScope
import com.hegocre.nextcloudpasswords.R
import com.hegocre.nextcloudpasswords.ui.theme.NextcloudPasswordsTheme
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.YearMonth
import java.util.UUID

@RequiresApi(30)
class ProfileActivity : FragmentActivity() {
    private val vault by lazy { ProfileVault(applicationContext) }
    private var unlocked by mutableStateOf(false)
    private var profiles by mutableStateOf(emptyList<LocalProfile>())
    private var editing by mutableStateOf<LocalProfile?>(null)
    private var busy by mutableStateOf(false)
    private var prompting = false
    private var form: ProfileForm? = null
    private var reviews: List<ProfileInput>? = null
    private var selected by mutableStateOf<ProfileInput?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
        window.decorView.importantForAutofill = View.IMPORTANT_FOR_AUTOFILL_NO_EXCLUDE_DESCENDANTS
        @Suppress("DEPRECATION")
        form = intent.getParcelableExtra("form")
        intent.getStringExtra(ProfileSave.REVIEW)?.let {
            reviews = ProfileSave.consume(it)
            if (reviews == null) {
                Toast.makeText(this, R.string.profile_expired, Toast.LENGTH_LONG).show()
                finish()
                return
            }
        }
        if (!getSystemService(KeyguardManager::class.java).isDeviceSecure) {
            Toast.makeText(this, R.string.profile_secure, Toast.LENGTH_LONG).show()
            finish()
            return
        }
        setContent {
            NextcloudPasswordsTheme {
                Surface(Modifier.fillMaxSize()) {
                    if (unlocked) Content()
                }
            }
        }
        confirm { load { vault.read() } }
    }

    private fun confirm(action: () -> Unit) {
        if (prompting) return
        prompting = true
        val prompt = BiometricPrompt(this, object : BiometricPrompt.AuthenticationCallback() {
            override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) {
                prompting = false
                action()
            }
            override fun onAuthenticationError(errorCode: Int, errString: CharSequence) {
                prompting = false
                if (!unlocked) finish()
            }
        })
        prompt.authenticate(BiometricPrompt.PromptInfo.Builder()
            .setTitle(getString(form?.title ?: R.string.profile_title))
            .setSubtitle(form?.host ?: reviews?.firstOrNull()?.source ?: getString(R.string.profile_local))
            .setAllowedAuthenticators(Authenticators.BIOMETRIC_STRONG or Authenticators.DEVICE_CREDENTIAL)
            .build())
    }

    private fun load(block: () -> List<LocalProfile>) {
        busy = true
        lifecycleScope.launch {
            try {
                profiles = withContext(Dispatchers.IO) { block() }
                if (editing != null && reviews != null) {
                    reviews = reviews?.filterNot { it === selected }
                    selected = null
                    if (reviews.orEmpty().none { input -> profiles.none(input::matches) }) {
                        Toast.makeText(this@ProfileActivity, R.string.profile_saved, Toast.LENGTH_SHORT).show()
                        finish()
                    }
                }
                editing = null
                unlocked = true
            } catch (e: Exception) {
                Toast.makeText(this@ProfileActivity, R.string.profile_error, Toast.LENGTH_LONG).show()
                if (!unlocked) finish()
            } finally { busy = false }
        }
    }

    override fun onStop() {
        super.onStop()
        if (!prompting) {
            unlocked = false
            profiles = emptyList()
            editing = null
            finish()
        }
    }

    private fun change(profile: LocalProfile, delete: Boolean = false) {
        confirm { load { vault.update(profile.id, if (delete) null else profile) } }
    }

    @Composable
    private fun Content() {
        val target = form
        val draft = editing
        BackHandler(enabled = draft != null) { editing = null }
        Column(Modifier.fillMaxSize().safeDrawingPadding().imePadding()
            .verticalScroll(rememberScrollState()).padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)) {
            TextButton(onClick = { if (draft == null) finish() else editing = null }) {
                Text(stringResource(android.R.string.cancel))
            }
            Text(stringResource(draft?.let { if (it.card) R.string.profile_card else R.string.profile_address }
                ?: target?.title ?: R.string.profile_title), style = MaterialTheme.typography.headlineSmall)
            if (target != null) {
                Text(target.host, style = MaterialTheme.typography.titleLarge,
                    color = MaterialTheme.colorScheme.primary)
            }
            Text(stringResource(R.string.profile_local), style = MaterialTheme.typography.bodyMedium)
            if (draft != null) {
                key(draft.id) { Editor(draft) }
                return@Column
            }
            reviews?.let { inputs ->
                val changed = inputs.filter { input -> profiles.none(input::matches) }
                if (changed.isEmpty()) Text(stringResource(R.string.profile_known))
                for (input in changed) {
                    Text(input.source, style = MaterialTheme.typography.titleMedium)
                    Text(input.fields.keys.joinToString(", ") { getString(it.labelId()) })
                    for (profile in input.candidates(profiles)) {
                        FilledTonalButton(onClick = {
                            selected = input
                            editing = input.draft(profile)
                        }, enabled = !busy, modifier = Modifier.fillMaxWidth()) {
                            Text(stringResource(R.string.profile_update, profile.title))
                        }
                    }
                    OutlinedButton(onClick = {
                        selected = input
                        editing = input.draft(null)
                    }, enabled = !busy && profiles.size < 64, modifier = Modifier.fillMaxWidth()) {
                        Text(stringResource(if (input.card) R.string.profile_add_card else R.string.profile_add_address))
                    }
                }
                return@Column
            }
            for (card in listOf(false, true)) {
                if (target != null && target.card != card) continue
                if (target == null) Text(stringResource(if (card) R.string.profile_card else R.string.profile_address),
                    style = MaterialTheme.typography.titleMedium)
                val items = profiles.filter { it.card == card }
                for (profile in items) {
                    val fields = target?.values(profile)?.map { it.first.field } ?: emptyList()
                    val valid = profile.valid(YearMonth.now())
                    FilledTonalButton(
                        onClick = {
                            if (target == null) editing = profile
                            else {
                                val data = Intent().putExtra(AutofillManager.EXTRA_AUTHENTICATION_RESULT,
                                    target.result(this@ProfileActivity, profile))
                                setResult(RESULT_OK, data)
                                finish()
                            }
                        },
                        enabled = !busy && (target == null || (valid && fields.isNotEmpty())),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(if (target == null) stringResource(R.string.profile_edit, profile.title)
                            else stringResource(R.string.profile_fill, profile.title))
                    }
                    if (!valid) Text(stringResource(R.string.profile_invalid), color = MaterialTheme.colorScheme.error)
                    if (target != null) {
                        val names = fields.distinct().map { stringResource(it.labelId()) }
                        Text(if (names.isEmpty()) stringResource(R.string.profile_empty) else names.joinToString(", "))
                    }
                }
                OutlinedButton(onClick = {
                    editing = LocalProfile(UUID.randomUUID().toString(), "", card, emptyMap())
                }, enabled = !busy && profiles.size < 64, modifier = Modifier.fillMaxWidth()) {
                    Text(stringResource(if (card) R.string.profile_add_card else R.string.profile_add_address))
                }
            }
        }
    }

    @Composable
    private fun Editor(draft: LocalProfile) {
        var label by remember { mutableStateOf(draft.label) }
        val fields = remember { draft.fields.toList().toMutableStateMap() }
        var invalid by remember { mutableStateOf(false) }
        var deleting by remember { mutableStateOf(false) }
        selected?.takeIf { reviews != null }?.let { input ->
            val old = profiles.find { it.id == draft.id }
            val changed = old?.let { input.changes(it) } ?: input.fields
            Text(input.source, style = MaterialTheme.typography.titleMedium)
            Text(stringResource(R.string.profile_check, changed.keys.joinToString(", ") { getString(it.labelId()) }))
            if (draft.card) Text(draft.title)
        }
        if (draft.card) Text(stringResource(R.string.profile_no_cvv))
        OutlinedTextField(label, { label = it.take(48) }, label = { Text(stringResource(R.string.profile_label)) },
            singleLine = true, modifier = Modifier.fillMaxWidth())
        for (f in ProfileAutofillField.editable.filter { it.card == draft.card }) {
            val pan = f == ProfileAutofillField.CARD_NUMBER
            val keyboard = when (f) {
                ProfileAutofillField.EMAIL -> KeyboardType.Email
                ProfileAutofillField.PHONE -> KeyboardType.Phone
                ProfileAutofillField.CARD_NUMBER -> KeyboardType.NumberPassword
                ProfileAutofillField.CARD_MONTH, ProfileAutofillField.CARD_YEAR -> KeyboardType.Number
                else -> KeyboardType.Text
            }
            OutlinedTextField(fields[f].orEmpty(), {
                fields[f] = when (f) {
                    ProfileAutofillField.CARD_NUMBER -> it.filter(Char::isDigit).take(19)
                    ProfileAutofillField.CARD_MONTH -> it.filter(Char::isDigit).take(2)
                    ProfileAutofillField.CARD_YEAR -> it.filter(Char::isDigit).take(4)
                    ProfileAutofillField.COUNTRY_CODE -> it.uppercase().take(2)
                    else -> it.take(160)
                }
            }, singleLine = true, modifier = Modifier.fillMaxWidth(),
                keyboardOptions = KeyboardOptions(keyboardType = keyboard, autoCorrectEnabled = false),
                visualTransformation = if (pan) PasswordVisualTransformation() else VisualTransformation.None,
                label = { Text(stringResource(f.labelId())) })
        }
        if (invalid) Text(stringResource(if (draft.card) R.string.profile_invalid else R.string.profile_incomplete),
            color = MaterialTheme.colorScheme.error)
        Button(onClick = {
            val values = fields.mapValues { (f, v) ->
                if (f == ProfileAutofillField.CARD_MONTH) v.padStart(2, '0') else v.trim()
            }.filterValues { it.isNotBlank() }
            val item = LocalProfile(draft.id, label.trim(), draft.card, values)
            invalid = !item.valid(YearMonth.now())
            if (!invalid) change(item)
        }, enabled = !busy, modifier = Modifier.fillMaxWidth()) {
            Text(stringResource(R.string.profile_save))
        }
        if (reviews == null && profiles.any { it.id == draft.id }) {
            TextButton(onClick = { deleting = true }, enabled = !busy) {
                Text(stringResource(R.string.profile_delete), color = MaterialTheme.colorScheme.error)
            }
        }
        if (deleting) AlertDialog(onDismissRequest = { deleting = false },
            title = { Text(stringResource(R.string.profile_confirm_delete, draft.title)) },
            confirmButton = { TextButton(onClick = { deleting = false; change(draft, true) }) {
                Text(stringResource(R.string.profile_delete))
            } }, dismissButton = { TextButton(onClick = { deleting = false }) {
                Text(stringResource(android.R.string.cancel))
            } })
    }
}

private fun ProfileAutofillField.labelId() = when (this) {
    ProfileAutofillField.NAME -> R.string.profile_name
    ProfileAutofillField.GIVEN_NAME -> R.string.profile_given_name
    ProfileAutofillField.FAMILY_NAME -> R.string.profile_family_name
    ProfileAutofillField.ORGANIZATION -> R.string.profile_organization
    ProfileAutofillField.EMAIL -> R.string.profile_email
    ProfileAutofillField.PHONE -> R.string.profile_phone
    ProfileAutofillField.STREET_ADDRESS -> R.string.profile_street_address
    ProfileAutofillField.ADDRESS_LINE_ONE -> R.string.profile_address_line_one
    ProfileAutofillField.ADDRESS_LINE_TWO -> R.string.profile_address_line_two
    ProfileAutofillField.CITY -> R.string.profile_city
    ProfileAutofillField.REGION -> R.string.profile_region
    ProfileAutofillField.POSTAL_CODE -> R.string.profile_postal_code
    ProfileAutofillField.COUNTRY -> R.string.profile_country
    ProfileAutofillField.COUNTRY_CODE -> R.string.profile_country_code
    ProfileAutofillField.CARDHOLDER -> R.string.profile_cardholder
    ProfileAutofillField.CARD_NUMBER -> R.string.profile_card_number
    ProfileAutofillField.CARD_EXPIRY -> R.string.profile_card_expiry
    ProfileAutofillField.CARD_MONTH -> R.string.profile_card_month
    ProfileAutofillField.CARD_YEAR -> R.string.profile_card_year
}
