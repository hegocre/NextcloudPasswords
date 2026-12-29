package com.hegocre.nextcloudpasswords.services.autofill

import android.app.AlertDialog
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.os.SystemClock
import android.service.autofill.Dataset
import android.service.autofill.FillResponse
import android.view.WindowManager
import android.view.autofill.AutofillId
import android.view.autofill.AutofillManager
import android.widget.inline.InlinePresentationSpec
import android.widget.Toast
import androidx.annotation.RequiresApi
import androidx.biometric.BiometricManager.Authenticators
import androidx.biometric.BiometricPrompt
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.lifecycleScope
import com.hegocre.nextcloudpasswords.R
import com.hegocre.nextcloudpasswords.api.ApiController
import com.hegocre.nextcloudpasswords.data.password.PasswordController
import com.hegocre.nextcloudpasswords.data.user.UserController
import com.hegocre.nextcloudpasswords.preferences.PreferencesManager
import com.hegocre.nextcloudpasswords.utils.crypto.decryptPasswords
import com.hegocre.nextcloudpasswords.utils.security.AppLockHelper
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import java.util.UUID

@RequiresApi(30)
class OtpFillActivity : FragmentActivity() {
    private var showing = false
    private var biometricAt: Long? = null

    companion object {
        fun offer(context: Context, pkg: String, id: AutofillId, spec: InlinePresentationSpec?): FillResponse {
            val launch = Intent(context, OtpFillActivity::class.java).setAction(UUID.randomUUID().toString())
                .putExtra("target", id).putExtra("destination", pkg)
            val pending = PendingIntent.getActivity(context, 0, launch,
                PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_ONE_SHOT)
            return FillResponse.Builder().addDataset(dataset(context, id, spec, null)
                .setAuthentication(pending.intentSender).build()).build()
        }

        private fun dataset(context: Context, id: AutofillId, spec: InlinePresentationSpec?, code: String?) =
            Dataset.Builder().apply {
                val label = context.getString(R.string.otp_fill_choose)
                with(AutofillHelper) {
                    if (spec == null) addAutofillValue(context, id, label, code)
                    else addInlineAutofillValue(context, id, spec, label, code)
                }
            }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
        setResult(RESULT_CANCELED)
        @Suppress("DEPRECATION")
        val id = intent.getParcelableExtra<AutofillId>("target") ?: return finish()
        val pkg = intent.getStringExtra("destination") ?: return finish()
        val prompt = BiometricPrompt(this, object : BiometricPrompt.AuthenticationCallback() {
            override fun onAuthenticationError(errorCode: Int, errString: CharSequence) = finish()
            override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) {
                if (result.authenticationType == BiometricPrompt.AUTHENTICATION_RESULT_TYPE_BIOMETRIC) {
                    biometricAt = SystemClock.elapsedRealtime()
                }
                lifecycleScope.launch { choose(pkg, id) }
            }
        })
        if (savedInstanceState != null) return finish()
        lifecycleScope.launch {
            val prefs = PreferencesManager.getInstance(applicationContext)
            if (!UserController.getInstance(applicationContext).isLoggedIn) {
                return@launch stopWith(R.string.otp_fill_sign_in)
            }
            val locked = prefs.getHasAppLock().first() && AppLockHelper.getInstance(applicationContext).isLocked.value
            val info = BiometricPrompt.PromptInfo.Builder().setTitle(getString(R.string.otp_fill_choose))
                .setSubtitle(pkg)
            if (locked) {
                if (!prefs.getHasBiometricAppLock().first()) return@launch stopWith(R.string.otp_fill_locked)
                info.setAllowedAuthenticators(Authenticators.BIOMETRIC_STRONG)
                    .setNegativeButtonText(getString(android.R.string.cancel))
            } else {
                info.setAllowedAuthenticators(Authenticators.BIOMETRIC_STRONG or Authenticators.DEVICE_CREDENTIAL)
            }
            if (!isFinishing && !isDestroyed) prompt.authenticate(info.build())
        }
    }

    private suspend fun unlocked(): Boolean {
        val prefs = PreferencesManager.getInstance(applicationContext)
        return otpAccessAllowed(
            loggedIn = UserController.getInstance(applicationContext).isLoggedIn,
            locked = prefs.getHasAppLock().first() && AppLockHelper.getInstance(applicationContext).isLocked.value,
            biometricEnabled = prefs.getHasBiometricAppLock().first(),
            biometricAge = biometricAt?.let { SystemClock.elapsedRealtime() - it }
        )
    }

    private fun stopWith(message: Int) {
        Toast.makeText(this, message, Toast.LENGTH_LONG).show()
        finish()
    }

    private suspend fun choose(pkg: String, id: AutofillId) {
        if (!unlocked()) return stopWith(R.string.otp_fill_locked)
        val api = ApiController.getInstance(applicationContext)
        val keys = api.csEv1Keychain.value
        val entries = PasswordController.getInstance(applicationContext).getPasswords().first()
            .decryptPasswords(keys).filter {
                !it.hidden && !it.trashed && !it.shared && it.share == null && it.otpConfig()?.type == "totp"
            }.sortedBy { it.label.lowercase() }
        if (entries.isEmpty()) return stopWith(R.string.otp_fill_empty)
        if (isFinishing || isDestroyed) return
        showing = true
        AlertDialog.Builder(this).setTitle(getString(R.string.otp_fill_target, pkg))
            .setItems(entries.map { it.label + " · " + it.username }.toTypedArray()) { _, index ->
                lifecycleScope.launch {
                    if (!unlocked() || keys !== api.csEv1Keychain.value) return@launch stopWith(R.string.otp_fill_expired)
                    val (code, expiry) = entries[index].getOTP()
                    if (code != null && expiry != null && expiry > System.currentTimeMillis()) {
                        val data = dataset(this@OtpFillActivity, id, null, code).build()
                        setResult(RESULT_OK, Intent().putExtra(AutofillManager.EXTRA_AUTHENTICATION_RESULT, data))
                    }
                    finish()
                }
            }.setNegativeButton(android.R.string.cancel) { _, _ -> finish() }
            .setOnCancelListener { finish() }.create().apply {
                window?.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
                show()
            }
    }

    override fun onStop() {
        biometricAt = null
        if (showing) finish()
        super.onStop()
    }
}

// A fresh strong biometric authorizes only this chooser. Never unlock the whole vault.
internal fun otpAccessAllowed(loggedIn: Boolean, locked: Boolean, biometricEnabled: Boolean, biometricAge: Long?) =
    loggedIn && (!locked || (biometricEnabled && biometricAge != null && biometricAge in 0L until 60_000L))
