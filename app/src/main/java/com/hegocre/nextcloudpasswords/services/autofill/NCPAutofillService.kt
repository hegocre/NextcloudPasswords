package com.hegocre.nextcloudpasswords.services.autofill

import android.annotation.SuppressLint
import android.content.pm.PackageManager
import android.os.Build
import android.os.CancellationSignal
import android.service.autofill.AutofillService
import android.service.autofill.FillCallback
import android.service.autofill.FillRequest
import android.service.autofill.FillResponse
import android.service.autofill.SaveCallback
import android.service.autofill.SaveRequest
import android.util.Log
import com.hegocre.nextcloudpasswords.api.ApiController
import com.hegocre.nextcloudpasswords.data.password.Password
import com.hegocre.nextcloudpasswords.data.password.PasswordController
import com.hegocre.nextcloudpasswords.data.user.UserController
import com.hegocre.nextcloudpasswords.data.user.UserException
import com.hegocre.nextcloudpasswords.preferences.PreferencesManager
import com.hegocre.nextcloudpasswords.utils.crypto.decryptPasswords
import com.hegocre.nextcloudpasswords.utils.security.AppLockHelper
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.flow.MutableStateFlow
import java.util.concurrent.CancellationException
import android.content.IntentSender
import androidx.annotation.RequiresApi
import com.hegocre.nextcloudpasswords.R

@RequiresApi(Build.VERSION_CODES.O)
class NCPAutofillService : AutofillService() {
    private val serviceJob = SupervisorJob()
    private val serviceScope = CoroutineScope(Dispatchers.Default + serviceJob)

    private val preferencesManager by lazy { PreferencesManager.getInstance(applicationContext) }
    private val apiController by lazy { ApiController.getInstance(applicationContext) }
    private val passwordController by lazy { PasswordController.getInstance(applicationContext) }
    private val userController by lazy { UserController.getInstance(applicationContext) }
    private val appLockHelper by lazy { AppLockHelper.getInstance(applicationContext) }

    private val hasAppLock by lazy { preferencesManager.getHasAppLock() }
    private val isLocked by lazy { appLockHelper.isLocked }
    
    val orderBy by lazy { preferencesManager.getOrderBy() }
    val strictUrlMatching by lazy { preferencesManager.getUseStrictUrlMatching() }
    val searchInCustomFields by lazy { preferencesManager.getSearchInCustomFields() }

    private lateinit var decryptedPasswordsState: StateFlow<ListDecryptionStateNonNullable<Password>>

    private var loginException: Throwable? = null
    
    override fun onCreate() {
        super.onCreate()

        try {
            decryptedPasswordsState = combine(
                passwordController.getPasswords(),
                apiController.csEv1Keychain
            ) { passwords, keychain ->
                passwords.decryptPasswords(keychain).let { decryptedPasswords ->
                    ListDecryptionStateNonNullable(decryptedPasswords, false, decryptedPasswords.size < passwords.size)
                }
            }
            .flowOn(Dispatchers.Default)
            .stateIn(
                scope = serviceScope, 
                started = SharingStarted.Lazily, 
                initialValue = ListDecryptionStateNonNullable(isLoading = true)
            )
        } catch(e: Throwable) {
            loginException = e
            decryptedPasswordsState = MutableStateFlow(ListDecryptionStateNonNullable(isLoading = false))
        }
    }

    override fun onDestroy() {
        super.onDestroy()
        serviceJob.cancel() 
    }

    @SuppressLint("RestrictedApi")
    override fun onFillRequest(
        request: FillRequest,
        cancellationSignal: CancellationSignal,
        callback: FillCallback
    ) {
        val job = serviceScope.launch {
            try {
                val requestPackage = request.fillContexts.lastOrNull()
                    ?.structure?.activityComponent?.packageName
                if (requestPackage != null &&
                    requestPackage in preferencesManager.getAutofillIgnoredPackages().first()
                ) {
                    Log.d(TAG, "Ignoring fill request from $requestPackage")
                    callback.onSuccess(null)
                    return@launch
                }

                val response = withContext(Dispatchers.Default) {
                    processFillRequest(request)
                }
                callback.onSuccess(response)
            } catch (e: CancellationException) {
                throw e 
            } catch (e: Throwable) {
                callback.onFailure("Error handling fill request: ${e.message}")
            }
        }

        cancellationSignal.setOnCancelListener {
            job.cancel()
        }
    }

    override fun onSaveRequest(request: SaveRequest, callback: SaveCallback) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            serviceScope.launch {
                try {
                    if (Build.VERSION.SDK_INT >= 30 && request.clientState?.containsKey(ProfileSave.IDS) == true) {
                        val pkg = request.fillContexts.lastOrNull()?.structure?.activityComponent?.packageName
                        val review = if (pkg != null && preferencesManager.getOfferCredentialSaving() &&
                            pkg !in preferencesManager.getAutofillIgnoredPackages().first())
                            ProfileSave.review(this@NCPAutofillService, request) else null
                        if (review != null) callback.onSuccess(review) else callback.onSuccess()
                        return@launch
                    }
                    val intent: IntentSender? = withContext(Dispatchers.Default) {
                        processSaveRequest(request)
                    }
                    if (intent != null) callback.onSuccess(intent)
                    else callback.onFailure("Unable to complete Save Request")
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Throwable) {
                    callback.onFailure("Error handling save request")
                }
            }
        } else {
            callback.onFailure("Saving not supported on android < 9.0")
        }
    }

    private suspend fun processFillRequest(request: FillRequest): FillResponse? {
        Log.d(TAG, "Processing fill request with ${request.fillContexts.size} contexts")
        if (request.fillContexts.isEmpty())
            return null

        val helper = AssistStructureParser(listOf(request.fillContexts.last().structure))
        val delayedHelper = AssistStructureParser(request.fillContexts.map { it.structure })

        // Do not autofill this application
        if (helper.packageName == packageName) return null

        val forms = if (Build.VERSION.SDK_INT >= 30)
            ProfileForm.collect(this, helper.structures.single()) else emptyList()
        val builder = FillResponse.Builder()
        val profileSave = forms.isNotEmpty() && helper.passwordAutofillData.isEmpty()
        if (Build.VERSION.SDK_INT >= 30 && forms.isNotEmpty()) {
            val spec = if (preferencesManager.getUseInlineAutofill())
                request.inlineSuggestionsRequest?.inlinePresentationSpecs?.firstOrNull() else null
            forms.forEach { builder.addDataset(it.suggestion(this, spec)) }
            if (profileSave && preferencesManager.getOfferCredentialSaving())
                ProfileSave.attach(this, builder, forms)
            // Do not propose logins for a checkout just because it has an email or phone.
            if (loginException != null || !userController.isLoggedIn ||
                (profileSave && (helper.usernameAutofillData.isEmpty() ||
                    forms.any { form -> form.targets.any { it.field != ProfileAutofillField.EMAIL } })))
                return builder.build()
        }
        if (helper.usernameAutofillData.isEmpty() && helper.passwordAutofillData.isEmpty()) {
            Log.e(TAG, "No username or password fields detected, cannot autofill")
            return null
        }

        loginException?.let { throw it }
        // Check Login Status
        try {
            userController.getServer()
        } catch (_: UserException) {
            throw IllegalStateException("User not logged in, cannot autofill")
        }

        // Determine Search Hint
        val searchHint = helper.webDomain ?: getAppLabel(helper.packageName)

        Log.d(TAG, "Search hint determined: $searchHint")

        // wait for passwords to be decrypted, then filter by search hint and sort them
        val currentState = decryptedPasswordsState.first { !it.isLoading }

        val filteredList = currentState.decryptedList.filter {
            !it.hidden && !it.trashed && it.matches(searchHint, strictUrlMatching.first(), searchInCustomFields.first())
        }.let { list ->
            when (orderBy.first()) {
                PreferencesManager.ORDER_BY_TITLE_DESCENDING -> list.sortedByDescending { it.label.lowercase() }
                PreferencesManager.ORDER_BY_DATE_ASCENDING -> list.sortedBy { it.edited }
                PreferencesManager.ORDER_BY_DATE_DESCENDING -> list.sortedByDescending { it.edited }
                else -> list.sortedBy { it.label.lowercase() }
            }
        }

        // must go to the main app only if there are no passwords to show, and some were not decrypted
        val needsAppForMasterPassword = filteredList.isEmpty() && currentState.notAllDecrypted

        Log.d(TAG, "Passwords filtered and sorted")

        val needsAuth = hasAppLock.first() && isLocked.value

        // use username from any of the past contexts as candidate for saving
        val candidateUsername = delayedHelper.usernameAutofillContent.firstOrNull { !it.isNullOrBlank() }

        return buildFillResponse(
            filteredList,
            helper,
            request,
            searchHint,
            needsAuth,
            needsAppForMasterPassword,
            candidateUsername, builder, profileSave
        )
    }

    private fun buildFillResponse(
        passwords: List<Password>,
        helper: AssistStructureParser,
        request: FillRequest,
        searchHint: String,
        needsAuth: Boolean,
        needsAppForMasterPassword: Boolean,
        candidateUsername: String?,
        builder: FillResponse.Builder, profileSave: Boolean
    ): FillResponse {
        Log.d(TAG, "Building FillResponse, needsAuth: $needsAuth")

        val useInline = preferencesManager.getUseInlineAutofill()
        
        val inlinePresentationSpec = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R && useInline) {
            request.inlineSuggestionsRequest?.inlinePresentationSpecs?.firstOrNull()
        } else null

        if (!needsAppForMasterPassword) {
            // Add one Dataset for each password
            for ((idx, password) in passwords.withIndex()) {
                val copyOtp = PreferencesManager.getInstance(this).getCopyOTPOnAutofill()
                // Only copy when it is TOTP
                val hasTOTP = copyOtp && password.getOTP().let { it.first != null && it.second != null }

                builder.addDataset(
                    AutofillHelper.buildDataset(
                        applicationContext,
                        helper,
                        inlinePresentationSpec,
                        PasswordAutofillData(
                            id = password.id,
                            label = "${password.label} - ${password.username}", 
                            username = password.username, 
                            password = password.password
                        ),
                        null,
                        needsAuth || hasTOTP,
                        idx
                    )
                )
            }

            Log.d(TAG, "Using Inline suggestions: ${inlinePresentationSpec != null}")

            Log.d(TAG, "Datasets added to FillResponse")

            // Button to create a new password in the app and autofill it
            if (passwords.isEmpty()) {
                val saveData = SaveData(
                    label = searchHint,
                    username = candidateUsername ?: "",
                    password = "",
                    url = searchHint
                )
                builder.addDataset(
                        AutofillHelper.buildDataset(
                            applicationContext,
                            helper,
                            inlinePresentationSpec,
                            PasswordAutofillData(
                                label = applicationContext.getString(R.string.new_password), 
                                id = null, 
                                username = null, 
                                password = null
                            ),
                            AutofillHelper.buildIntent(
                                applicationContext, 
                                1002, 
                                AutofillData.SaveAutofill(searchHint, saveData, helper.structures)
                            ),
                            false
                        )
                    )
                }

            Log.d(TAG, "Button to create new password added to FillResponse")
        }

        // Option to conclude the autofill in the app
        builder.addDataset(
            AutofillHelper.buildDataset(
                applicationContext,
                helper,
                inlinePresentationSpec,
                PasswordAutofillData(
                    label = applicationContext.getString(R.string.more), 
                    id = null, 
                    username = null, 
                    password = null
                ),
                AutofillHelper.buildIntent(
                    applicationContext, 
                    1003, 
                    AutofillData.ChoosePwd(searchHint, helper.structures)
                ),
                false
            )
        )

        Log.d(TAG, "Button to conclude in app added to FillResponse")
        
        // set Save Info, with an optional bundle if delaying the save
        if (!profileSave && Build.VERSION.SDK_INT >= Build.VERSION_CODES.P && PreferencesManager.getInstance(this).getOfferCredentialSaving()) {
            AutofillHelper.buildSaveInfo(helper, searchHint)?.let { pair ->
                builder.setSaveInfo(pair.first) 
                pair.second?.let { bundle ->
                    builder.setClientState(bundle)
                    Log.d(TAG, "SaveInfo set in FillResponse, delaying the save")
                } ?: Log.d(TAG, "SaveInfo set in FillResponse")
            }
        }

        return builder.build()
    }

    private suspend fun processSaveRequest(request: SaveRequest): IntentSender? {
        Log.d(TAG, "Processing save request with ${request.fillContexts.size} contexts")

        if (request.fillContexts.isEmpty())
            return null
            
        val helper = AssistStructureParser(listOf(request.fillContexts.last().structure))
        val delayedHelper = AssistStructureParser(request.fillContexts.map { it.structure })

        // Do not autofill this application
        if (helper.packageName == packageName) return null

        // Determine Search Hint
        val searchHint = helper.webDomain ?: getAppLabel(helper.packageName)

        // Get the most recent username and password among the past contexts
        val username: String = delayedHelper.usernameAutofillContent.firstOrNull { !it.isNullOrBlank() } ?: ""
        val password: String = delayedHelper.passwordAutofillContent.firstOrNull { !it.isNullOrBlank() } ?: ""
        
        if (password.isBlank()) {
            throw IllegalArgumentException("Blank password, cannot save")
        }

        // Check Login Status
        try {
            userController.getServer()
        } catch (_: UserException) {
            throw IllegalStateException("User not logged in, cannot save")
        }

        // Ensure Session is open
        if (!apiController.sessionOpen.value && !apiController.openSession(preferencesManager.getMasterPassword())) {
            throw IllegalStateException("Session is not open and cannot be opened, cannot save")
        }

        return AutofillHelper.buildIntent(
            applicationContext, 
            1004, 
            AutofillData.Save(searchHint, SaveData(searchHint, username, password, searchHint))
        )
    }

    private suspend fun getAppLabel(packageName: String): String = withContext(Dispatchers.IO) {
        try {
            val app = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU)
                packageManager.getApplicationInfo(
                    packageName,
                    PackageManager.ApplicationInfoFlags.of(PackageManager.GET_META_DATA.toLong())
                )
            else
                packageManager.getApplicationInfo(packageName, PackageManager.GET_META_DATA)

            packageManager.getApplicationLabel(app).toString()
        } catch (_: PackageManager.NameNotFoundException) {
            ""
        }
    }

    companion object {
        const val TAG = "NCPAutofillService"
        const val AUTOFILL_DATA = "autofill_data"
    }
}