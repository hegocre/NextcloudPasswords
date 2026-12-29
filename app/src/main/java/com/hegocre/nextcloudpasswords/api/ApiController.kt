package com.hegocre.nextcloudpasswords.api

import android.content.Context
import android.util.Log
import com.hegocre.nextcloudpasswords.api.encryption.CSEv1Keychain
import com.hegocre.nextcloudpasswords.api.exceptions.PWDv1ChallengeMasterKeyInvalidException
import com.hegocre.nextcloudpasswords.api.exceptions.PWDv1ChallengeMasterKeyNeededException
import com.hegocre.nextcloudpasswords.data.folder.DeletedFolder
import com.hegocre.nextcloudpasswords.data.folder.Folder
import com.hegocre.nextcloudpasswords.data.folder.NewFolder
import com.hegocre.nextcloudpasswords.data.folder.UpdatedFolder
import com.hegocre.nextcloudpasswords.data.password.DeletedPassword
import com.hegocre.nextcloudpasswords.data.password.NewPassword
import com.hegocre.nextcloudpasswords.data.password.Password
import com.hegocre.nextcloudpasswords.data.password.UpdatedPassword
import com.hegocre.nextcloudpasswords.data.serversettings.ServerSettings
import com.hegocre.nextcloudpasswords.data.user.UserController
import com.hegocre.nextcloudpasswords.utils.common.Error
import com.hegocre.nextcloudpasswords.utils.network.OkHttpRequest
import com.hegocre.nextcloudpasswords.preferences.PreferencesManager
import com.hegocre.nextcloudpasswords.utils.common.Result
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.seconds

/**
 * Class with methods used to interact with [the API](https://git.mdns.eu/nextcloud/passwords/-/wikis/Developers/Api)
 * classes. This is a Singleton class and will have only one instance.
 *
 * @param context Context of the application.
 */
class ApiController private constructor(private final val context: Context) {

    private val preferencesManager = PreferencesManager.getInstance(context)

    private val passwordsApi = PasswordsApi.getInstance(context)
    private val foldersApi = FoldersApi.getInstance(context)
    private val sessionApi = SessionApi.getInstance(context)
    private val serviceApi = ServiceApi.getInstance(context)
    private val settingsApi = SettingsApi.getInstance(context)

    private var sessionCode: String? = null
    private var sessionRenewedTime: Long? = null

    private var lastSuccessfulMasterPassword: String? = null

    private val _csEv1Keychain = MutableStateFlow<CSEv1Keychain?>(null)
    val csEv1Keychain: StateFlow<CSEv1Keychain?>
        get() = _csEv1Keychain.asStateFlow()

    val serverSettings = MutableStateFlow(
        preferencesManager.getServerSettings()
    )

    private val _sessionOpen = MutableStateFlow(false)
    val sessionOpen: StateFlow<Boolean>
        get() = _sessionOpen.asStateFlow()

    private var serverSettingsJob: Job? = null

    init {
        decryptCSEv1Keychain(
            preferencesManager.getCSEv1Keychain(),
            UserController.getInstance(context).getMasterPassword()
        )?.let {
            _csEv1Keychain.value = it
        }

        refreshServerSettings()
        OkHttpRequest.getInstance().allowInsecureRequests =
            preferencesManager.getSkipCertificateValidation()
    }

    /**
     * Requests the settings of the active server, retrying until they are received.
     */
    private fun refreshServerSettings() {
        serverSettingsJob?.cancel()
        serverSettingsJob = CoroutineScope(Dispatchers.IO).launch {
            var result = settingsApi.get()
            while (result !is Result.Success) {
                Log.e("ServerSettings", "Error getting server settings")
                delay(5000L.milliseconds)
                result = settingsApi.get()
            }
            Log.i("ServerSettings", "Got server settings")
            val settings = result.data
            serverSettings.value = settings
            preferencesManager.setServerSettings(settings)
            preferencesManager.setInstanceColor(settings.themeColorPrimary)
        }
    }

    private fun decryptCSEv1Keychain(
        encryptedData: String?,
        masterPassword: String?
    ): CSEv1Keychain? = try {
        encryptedData?.let { encryptedCSEv1Keychain ->
            masterPassword?.let { masterPassword ->
                val decryptedCsEv1KeychainJson = CSEv1Keychain.decryptJson(
                    encryptedCSEv1Keychain,
                    masterPassword
                )
                CSEv1Keychain.fromJson(decryptedCsEv1KeychainJson)
            }
        }
    } catch (_: Exception) {
        null
    }

    /**
     * Requests and opens a session via the [SessionApi] class.
     *
     * @param masterPassword Master password to request the session, if provided, and not needed
     * if no CSE used.
     * @param accountGeneration The [UserController.accountGeneration] the master password belongs to.
     * @return A boolean indicating if the session was successfully opened. Always false if the active
     * account changes in the meantime.
     * @throws PWDv1ChallengeMasterKeyNeededException If there is no master key provided, but one is
     * needed.
     * @throws PWDv1ChallengeMasterKeyInvalidException If a master key was provided, but is not valid.
     */
    @Throws(
        PWDv1ChallengeMasterKeyNeededException::class,
        PWDv1ChallengeMasterKeyInvalidException::class,
        OkHttpRequest.Companion.LocalNetworkAccessPermissionRequiredException::class
    )
    suspend fun openSession(
        masterPassword: String?,
        accountGeneration: Int = UserController.getInstance(context).accountGeneration
    ): Boolean = withContext(Dispatchers.Default) {
        val userController = UserController.getInstance(context)
        if (accountGeneration != userController.accountGeneration) return@withContext false
        val effectiveMasterPassword = masterPassword ?: lastSuccessfulMasterPassword

        decryptCSEv1Keychain(
            preferencesManager.getCSEv1Keychain(),
            effectiveMasterPassword
        )?.let {
            userController.runIfAccountUnchanged(accountGeneration) {
                _csEv1Keychain.value = it
            }
        }

        val requestResult = sessionApi.requestSession()
        if (accountGeneration != userController.accountGeneration) return@withContext false

        val secretResult = if (requestResult is Result.Success) {
            requestResult.data.solve(effectiveMasterPassword)
        } else {
            // Error opening session
            if (requestResult is Result.Error) {
                // Could not open session, try to use cached keychain
                preferencesManager.getCSEv1Keychain()?.let { cachedKeychain ->
                    if (effectiveMasterPassword == null) {
                        throw PWDv1ChallengeMasterKeyNeededException()
                    } else {
                        decryptCSEv1Keychain(cachedKeychain, effectiveMasterPassword)?.let {
                            userController.runIfAccountUnchanged(accountGeneration) {
                                _csEv1Keychain.value = it
                            }
                        } ?: throw PWDv1ChallengeMasterKeyInvalidException() // Could not decrypt
                    }
                }
                // If we get here, keychain was decrypted from cache, but session is still not open
                when (requestResult.code) {
                    Error.API_TIMEOUT -> Log.e(
                        "API Controller",
                        "Timeout requesting session, user ${getServer().username}"
                    )

                    Error.API_BAD_RESPONSE -> Log.e(
                        "API Controller",
                        "Bad response on session request, user ${getServer().username}"
                    )
                }
            }
            return@withContext false
        }

        val secret = if (secretResult is Result.Success) {
            secretResult.data
        } else {
            return@withContext if (secretResult is Result.Error && secretResult.code == Error.API_NO_CSE) {
                // No encryption, we need no session
                // Clear old keychain, if CSE was disabled
                userController.runIfAccountUnchanged(accountGeneration) {
                    preferencesManager.setCSEv1Keychain(null)
                    _sessionOpen.emit(true)
                }
            } else {
                // Error opening session
                false
            }
        }

        val openedSessionRequest = try {
            sessionApi.openSession(secret)
        } catch (e: PWDv1ChallengeMasterKeyInvalidException) {
            // Rejected for the previous account, which says nothing about the active one
            if (accountGeneration != userController.accountGeneration) return@withContext false
            throw e
        }
        if (accountGeneration != userController.accountGeneration) return@withContext false

        val (newSessionCode, encryptedKeychainJson) = if (openedSessionRequest is Result.Success) {
            openedSessionRequest.data
        } else {
            if (openedSessionRequest is Result.Error) {
                when (openedSessionRequest.code) {
                    Error.API_TIMEOUT -> Log.e(
                        "API Controller",
                        "Timeout opening session, user ${getServer().username}"
                    )

                    Error.API_BAD_RESPONSE -> Log.e(
                        "API Controller",
                        "Bad response on session open, user ${getServer().username}"
                    )
                }
            }
            return@withContext false
        }

        return@withContext userController.runIfAccountUnchanged(accountGeneration) {
            preferencesManager.setCSEv1Keychain(encryptedKeychainJson)

            encryptedKeychainJson.let {
                effectiveMasterPassword?.let { masterPassword ->
                    val keysJson = CSEv1Keychain.decryptJson(encryptedKeychainJson, masterPassword)
                    _csEv1Keychain.value = CSEv1Keychain.fromJson(keysJson)
                    lastSuccessfulMasterPassword = masterPassword
                }
            }
            sessionCode = newSessionCode
            sessionRenewedTime = System.currentTimeMillis()
            keepAlive() // Start keepAlive job

            _sessionOpen.emit(true)
        }
    }

    /**
     *
     */
    private suspend fun <T> executeWithSessionRetry(
        block: suspend (sessionCode: String?) -> Result<T>
    ): Result<T> {
        if (!_sessionOpen.value) {
            val reopened = openSession(lastSuccessfulMasterPassword)
            if (!reopened) return Result.Error(Error.API_NO_SESSION)
        }

        val result = block(sessionCode)

        if (result is Result.Error && result.code == Error.API_NO_SESSION) {
            val reopened = openSession(lastSuccessfulMasterPassword)
            if (reopened) {
                return block(sessionCode)
            }
        }

        return result
    }

    /**
     * Sends a request to the api to keep the session alive. For this to be called, a session
     * needs to be open.
     *
     * @param sessionCode The session code of the current session.
     * @return A boolean indicating if the request was successful.
     */
    suspend fun keepAlive(sessionCode: String): Boolean {
        val keepAliveRequest = withContext(Dispatchers.IO) {
            sessionApi.keepAlive(sessionCode)
        }
        if (keepAliveRequest) {
            sessionRenewedTime = System.currentTimeMillis()
            return true
        } else {
            return false
        }
    }

    /**
     * Sends a request to the api to keep the session alive, or schedules the request if not due.
     * For this to be called, a session needs to be open.
     *
     * @return A boolean indicating if the request was successful.
     */
    suspend fun keepAlive(): Boolean {
        val sessionCode = this.sessionCode
        val sessionRenewedTime = this.sessionRenewedTime

        if (!sessionOpen.value) return false
        if (sessionRenewedTime == null || sessionCode == null) return true //No session

        val sessionLifetime = serverSettings.value.sessionLifetime.toLong() * 1000
        val sessionExpirationTime = sessionRenewedTime + sessionLifetime

        val currentTime = System.currentTimeMillis()
        if (currentTime > sessionExpirationTime) return false //Already expired
        else if (sessionExpirationTime - currentTime < 30000) {
            //Renew due in 30 seconds
            return keepAlive(sessionCode)
        }
        else {
            //Not due to renew. Schedule
            val delayUntilRenew = (sessionExpirationTime - 30000L) - currentTime
            scheduleForegroundKeepAlive(delayUntilRenew)
            return true
        }
    }

    private var foregroundKeepAliveJob: Job? = null

    /**
     * Schedules a keepalive request
     */
    fun scheduleForegroundKeepAlive(keepAliveDelay: Long) {
        cancelForegroundKeepAlive()
        foregroundKeepAliveJob = CoroutineScope(Dispatchers.IO).launch {
            delay(keepAliveDelay.milliseconds)
            var success = keepAlive()

            var retryCount = 0

            while(!success && retryCount < 3) {
                delay(5.seconds)
                success = keepAlive()
                retryCount++
            }

            if (!success) {
                // Session expired during active use, attempt re-open
                val reopened = try {
                    openSession(lastSuccessfulMasterPassword)
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    // Shown to the user when the session is opened again from the app
                    Log.e("API Controller", "Error reopening session", e)
                    false
                }
                if (!reopened) {
                    _sessionOpen.emit(false)
                }
            }
        }
    }

    fun cancelForegroundKeepAlive() {
        foregroundKeepAliveJob?.cancel()
        foregroundKeepAliveJob = null
    }

    /**
     * Closes the current session and deletes the saved keychain from the app storage.
     *
     * @return A boolean indicating if the session was successfully closed.
     */
    suspend fun closeSession(): Boolean {
        cancelForegroundKeepAlive()
        sessionRenewedTime = null
        lastSuccessfulMasterPassword = null
        return if (sessionCode == null || sessionCode?.let { code -> sessionApi.closeSession(code) } == true) {
            _sessionOpen.emit(false)
            preferencesManager.setCSEv1Keychain(null)
            true
        } else {
            // Session was not closed, some error happened
            false
        }
    }

    /**
     * Discards everything that belongs to the previous account, both in memory and in the app
     * storage. Needs to be called after a different server has been made active.
     *
     * @param previousServer The server that was active before, where the session will be closed, or
     * null to not close it.
     */
    fun resetSession(previousServer: Server?) {
        cancelForegroundKeepAlive()

        val previousSessionCode = sessionCode
        sessionCode = null
        sessionRenewedTime = null
        lastSuccessfulMasterPassword = null
        _sessionOpen.value = false
        _csEv1Keychain.value = null
        serverSettings.value = ServerSettings()

        preferencesManager.setCSEv1Keychain(null)
        preferencesManager.setServerSettings(null)

        if (previousServer != null && previousSessionCode != null) {
            // Not awaited, so that switching accounts does not depend on the previous server
            CoroutineScope(Dispatchers.IO).launch {
                sessionApi.closeSession(previousSessionCode, previousServer)
            }
        }

        // May have been changed when logging in to the new server
        OkHttpRequest.getInstance().allowInsecureRequests =
            preferencesManager.getSkipCertificateValidation()
        refreshServerSettings()
    }

    /**
     * Gets a list of the user passwords via the [PasswordsApi] class. This can only be called when a
     * session is open, otherwise an error is thrown.
     *
     * @return A result with the list of passwords if success, or an error code otherwise.
     */
    suspend fun listPasswords(): Result<List<Password>> = executeWithSessionRetry { code ->
        passwordsApi.list(code)
    }

    /**
     * Gets a list of the user trashed passwords via the [PasswordsApi] class. This can only be
     * called when a session is open, otherwise an error is thrown.
     *
     * @return A result with the list of trashed passwords if success, or an error code otherwise.
     */
    suspend fun listTrashedPasswords(): Result<List<Password>> = executeWithSessionRetry { code ->
        passwordsApi.listTrashed(code)
    }

    /**
     * Gets a list of the user folders via the [FoldersApi] class. This can only be called when a session
     * is open, otherwise an error is thrown.
     *
     * @return A result with the list of folders if success, or an error code otherwise.
     */
    suspend fun listFolders(): Result<List<Folder>> = executeWithSessionRetry { code ->
        foldersApi.list(code)
    }

    /**
     * Creates a new password via the [PasswordsApi] class. This can only be called when a
     * session is open, otherwise an error is thrown.
     *
     * @param newPassword [NewPassword] object to be created.
     * @return A boolean stating whether the password was successfully created.
     */
    suspend fun createPassword(newPassword: NewPassword): Boolean {
        val result = executeWithSessionRetry { code ->
            passwordsApi.create(newPassword, code)
        }
        return result is Result.Success
    }

    /**
     * Updates an existing password via the [PasswordsApi] class. This can only be called when a
     * session is open, otherwise an error is thrown.
     *
     * @param updatedPassword [UpdatedPassword] object to be updated.
     * @return A boolean stating whether the password was successfully updated.
     */
    suspend fun updatePassword(updatedPassword: UpdatedPassword): Boolean {
        val result = executeWithSessionRetry { code ->
            passwordsApi.update(updatedPassword, code)
        }
        return result is Result.Success
    }

    /**
     * Deletes an existing password via the [PasswordsApi] class. If the password is already
     * in the trash, it is permanently deleted. This can only be called when a session is
     * open, otherwise an error is thrown.
     *
     * @param deletedPassword [DeletedPassword] object to be deleted.
     * @return A boolean stating whether the password was successfully deleted.
     */
    suspend fun deletePassword(deletedPassword: DeletedPassword): Boolean {
        val result = executeWithSessionRetry { code ->
            passwordsApi.delete(deletedPassword, code)
        }
        return result is Result.Success
    }

    /**
     * Restores a trashed password via the [PasswordsApi] class. This can only be called when a
     * session is open, otherwise an error is thrown.
     *
     * @param deletedPassword [DeletedPassword] object to be restored.
     * @return A boolean stating whether the password was successfully restored.
     */
    suspend fun restorePassword(deletedPassword: DeletedPassword): Boolean {
        val result = executeWithSessionRetry { code ->
            passwordsApi.restore(deletedPassword, code)
        }
        return result is Result.Success
    }

    /**
     * Generates a random password using user's settings. This can only be called when a
     * session is open, otherwise an error is thrown.
     *
     * @return A string with the generated password, or null if there was an error.
     */
    suspend fun generatePassword(
        strength: Int,
        includeDigits: Boolean,
        includeSymbols: Boolean
    ): String? {
        val result = executeWithSessionRetry { code ->
            serviceApi.password(strength, includeDigits, includeSymbols, code)
        }
        return if (result is Result.Success) result.data else null
    }

    /**
     * Creates a new folder via the [FoldersApi] class. This can only be called when a
     * session is open, otherwise an error is thrown.
     *
     * @param newFolder [NewFolder] object to be created.
     * @return A boolean stating whether the folder was successfully created.
     */
    suspend fun createFolder(newFolder: NewFolder): Boolean {
        val result = executeWithSessionRetry { code ->
            foldersApi.create(newFolder, code)
        }
        return result is Result.Success
    }

    /**
     * Updates an existing folder via the [FoldersApi] class. This can only be called when a
     * session is open, otherwise an error is thrown.
     *
     * @param updatedFolder [UpdatedFolder] object to be updated.
     * @return A boolean stating whether the folder was successfully updated.
     */
    suspend fun updateFolder(updatedFolder: UpdatedFolder): Boolean {
        val result = executeWithSessionRetry { code ->
            foldersApi.update(updatedFolder, code)
        }
        return result is Result.Success
    }

    /**
     * Deletes an existing folder via the [FoldersApi] class. This can only be called when a
     * session is open, otherwise an error is thrown.
     *
     * @param deletedFolder [DeletedFolder] object to be deleted.
     * @return A boolean stating whether the folder was successfully deleted.
     */
    suspend fun deleteFolder(deletedFolder: DeletedFolder): Boolean {
        val result = executeWithSessionRetry { code ->
            foldersApi.delete(deletedFolder, code)
        }
        return result is Result.Success
    }

    fun getServer() = UserController.getInstance(context).getServer()

    fun getFaviconServiceRequest(url: String): Pair<String, Server> =
        Pair(serviceApi.getFaviconUrl(url), getServer())

    fun getAvatarServiceRequest(): Pair<String, Server> =
        Pair(serviceApi.getAvatarUrl(), getServer())

    fun getAvatarServiceUrl(server: Server) = serviceApi.getAvatarUrl(server)


    companion object {
        private var instance: ApiController? = null

        /**
         * Get the instance of the [ApiController], and create it if null.
         *
         * @param context Context of the application.
         * @return The instance of the controller.
         */
        fun getInstance(context: Context): ApiController {
            synchronized(this) {
                var tempInstance = instance

                if (tempInstance == null) {
                    tempInstance = ApiController(context)
                    instance = tempInstance
                }

                return tempInstance
            }
        }
    }

}

