package com.hegocre.nextcloudpasswords.ui.activities

import android.app.assist.AssistStructure
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.view.autofill.AutofillManager
import android.widget.Toast
import androidx.activity.compose.setContent
import androidx.activity.viewModels
import androidx.annotation.RequiresApi
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import coil3.ImageLoader
import coil3.SingletonImageLoader
import coil3.disk.DiskCache
import coil3.disk.directory
import coil3.network.okhttp.OkHttpNetworkFetcherFactory
import com.hegocre.nextcloudpasswords.BuildConfig
import com.hegocre.nextcloudpasswords.R
import com.hegocre.nextcloudpasswords.api.ApiController
import com.hegocre.nextcloudpasswords.data.user.UserController
import com.hegocre.nextcloudpasswords.services.autofill.AutofillHelper
import com.hegocre.nextcloudpasswords.services.autofill.NCPAutofillService
import com.hegocre.nextcloudpasswords.services.autofill.AssistStructureParser
import com.hegocre.nextcloudpasswords.ui.components.NCPAppLockWrapper
import com.hegocre.nextcloudpasswords.ui.components.NextcloudPasswordsApp
import com.hegocre.nextcloudpasswords.ui.viewmodels.PasswordsViewModel
import com.hegocre.nextcloudpasswords.utils.common.LogHelper
import com.hegocre.nextcloudpasswords.utils.network.OkHttpRequest
import com.hegocre.nextcloudpasswords.utils.common.enableEdgeToEdgeWithoutNavigationBarScrim
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import com.hegocre.nextcloudpasswords.services.autofill.AutofillData
import com.hegocre.nextcloudpasswords.services.autofill.PasswordAutofillData

class MainActivity : FragmentActivity() {
    val passwordsViewModel by viewModels<PasswordsViewModel>()

    override fun onCreate(savedInstanceState: Bundle?) {
        if (BuildConfig.DEBUG) LogHelper.getInstance()

        super.onCreate(savedInstanceState)

        if (!UserController.getInstance(this).isLoggedIn) {
            login()
            return
        }

        // Initialize OkHttp client with the previously selected client certificate if available, so it persists across app restarts.
        // Moved after login check to avoid unnecessary initialization if redirecting.
        OkHttpRequest.getInstance().initClient(this)

        val autofillData: AutofillData? = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            try {
                intent.setExtrasClassLoader(AutofillData::class.java.classLoader)

                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU)
                    intent.getParcelableExtra(
                        NCPAutofillService.AUTOFILL_DATA,
                        AutofillData::class.java
                    )
                else
                    @Suppress("DEPRECATION") intent.getParcelableExtra(NCPAutofillService.AUTOFILL_DATA)
            } catch (_: RuntimeException) {
                null
            }
        } else {
            null
        }

        val replyAutofill: ((String, String, String) -> Unit)? =
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O
            ) {     
                when (autofillData) {
                    is AutofillData.IsAutofill ->
                        { label: String, username: String, password: String ->
                            autofillReply(PasswordAutofillData(
                                id = null, 
                                label = label, 
                                username = username, 
                                password = password
                            ), autofillData.structures)
                        }
                    else -> null    
                }
            } else null


        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.STARTED) {
                passwordsViewModel.clientDeauthorized.collect { accountGeneration ->
                    if (accountGeneration != null) logOutRevokedAccount(accountGeneration)
                }
            }
        }

        SingletonImageLoader.setSafe {
            ImageLoader.Builder(this)
                .components {
                    add(
                        OkHttpRequest.CoilRateLimitFetcherFactory(
                            delegate = OkHttpNetworkFetcherFactory(callFactory = { OkHttpRequest.getInstance().iconClient }),
                            minIntervalMs = 250L
                        )
                    )
                }
                .diskCache {
                    DiskCache.Builder()
                        .directory(this.cacheDir.resolve("image_cache"))
                        .build()
                }.build()
        }

        enableEdgeToEdgeWithoutNavigationBarScrim()

        setContent {
            NCPAppLockWrapper {
                NextcloudPasswordsApp(
                    passwordsViewModel = passwordsViewModel,
                    onLogOut = { logOut() },
                    replyAutofill = replyAutofill,
                    autofillData = autofillData,
                )
            }
        }
    }

    private fun logOut() {
        val logOutJob = SupervisorJob()
        val logOutScope = CoroutineScope(Dispatchers.IO + logOutJob)
        logOutScope.launch {
            ApiController.getInstance(this@MainActivity).closeSession()
            UserController.getInstance(this@MainActivity).logOut()
            triggerRebirth()
        }
    }

    /**
     * Logs out only the account whose access has been revoked, and starts over with another one, or
     * with the login screen if there are no more accounts.
     */
    private suspend fun logOutRevokedAccount(accountGeneration: Int) {
        // Must not stop halfway if this screen is closed
        withContext(NonCancellable) {
            val server = UserController.getInstance(this@MainActivity)
                .logOutRevokedAccount(accountGeneration) ?: return@withContext
            Toast.makeText(
                this@MainActivity,
                "${server.username}: ${getString(R.string.client_deauthorized_toast)}",
                Toast.LENGTH_LONG
            ).show()
            triggerRebirth()
        }
    }

    private fun triggerRebirth() {
        val intent = packageManager.getLaunchIntentForPackage(packageName)
        val componentName = intent?.component
        val mainIntent = Intent.makeRestartActivityTask(componentName)
        startActivity(mainIntent)
        Runtime.getRuntime().exit(0)
    }

    private fun login() {
        val intent = Intent("com.hegocre.nextcloudpasswords.action.login")
            .setPackage(packageName)
        startActivity(intent)
        finish()
    }

    @RequiresApi(Build.VERSION_CODES.O)
    private fun autofillReply(
        password: PasswordAutofillData,
        structures: List<AssistStructure>
    ) {
        try {
            val dataset = AutofillHelper.buildDataset(
                this,
                AssistStructureParser(structures),
                null,
                password,
                null,
                false
            )

            val replyIntent = Intent().apply {
                putExtra(AutofillManager.EXTRA_AUTHENTICATION_RESULT, dataset)
            }

            setResult(RESULT_OK, replyIntent)
        } catch (_: IllegalStateException) {
            setResult(RESULT_CANCELED)
        }

        finish()
    }

    override fun onPause() {
        passwordsViewModel.onPause()
        super.onPause()
    }

    override fun onResume() {
        passwordsViewModel.onResume()
        super.onResume()
    }
}

