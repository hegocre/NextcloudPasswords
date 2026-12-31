package com.hegocre.nextcloudpasswords.ui.viewmodels

import android.app.Application
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.Build
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.application
import androidx.lifecycle.viewModelScope
import com.hegocre.nextcloudpasswords.api.ApiController
import com.hegocre.nextcloudpasswords.api.Server
import com.hegocre.nextcloudpasswords.api.encryption.CSEv1Keychain
import com.hegocre.nextcloudpasswords.api.exceptions.ClientDeauthorizedException
import com.hegocre.nextcloudpasswords.api.exceptions.PWDv1ChallengeMasterKeyInvalidException
import com.hegocre.nextcloudpasswords.api.exceptions.PWDv1ChallengeMasterKeyNeededException
import com.hegocre.nextcloudpasswords.api.exceptions.PWDv1ChallengePasswordException
import com.hegocre.nextcloudpasswords.data.folder.DeletedFolder
import com.hegocre.nextcloudpasswords.data.folder.Folder
import com.hegocre.nextcloudpasswords.data.folder.FolderController
import com.hegocre.nextcloudpasswords.data.folder.NewFolder
import com.hegocre.nextcloudpasswords.data.folder.UpdatedFolder
import com.hegocre.nextcloudpasswords.data.password.DeletedPassword
import com.hegocre.nextcloudpasswords.data.password.NewPassword
import com.hegocre.nextcloudpasswords.data.password.Password
import com.hegocre.nextcloudpasswords.data.password.PasswordController
import com.hegocre.nextcloudpasswords.data.password.UpdatedPassword
import com.hegocre.nextcloudpasswords.data.serversettings.ServerSettings
import com.hegocre.nextcloudpasswords.data.share.DeletedShare
import com.hegocre.nextcloudpasswords.data.share.NewShare
import com.hegocre.nextcloudpasswords.data.share.RecipientsQueryMatch
import com.hegocre.nextcloudpasswords.data.share.Share
import com.hegocre.nextcloudpasswords.data.share.ShareController
import com.hegocre.nextcloudpasswords.data.share.UpdatedShare
import com.hegocre.nextcloudpasswords.data.user.UserController
import com.hegocre.nextcloudpasswords.utils.security.AppLockHelper
import com.hegocre.nextcloudpasswords.utils.crypto.ListDecryptionState
import com.hegocre.nextcloudpasswords.utils.network.OkHttpRequest
import com.hegocre.nextcloudpasswords.preferences.PreferencesManager
import com.hegocre.nextcloudpasswords.utils.network.extractDomain
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class PasswordsViewModel(application: Application) : AndroidViewModel(application) {
    private val preferencesManager = PreferencesManager.getInstance(application)

    private var masterPassword = MutableStateFlow(preferencesManager.getMasterPassword())

    private val _isRefreshing = MutableStateFlow(false)
    val isRefreshing: StateFlow<Boolean>
        get() = _isRefreshing.asStateFlow()


    private val _isUpdating = MutableStateFlow(false)
    val isUpdating: StateFlow<Boolean>
        get() = _isUpdating.asStateFlow()

    private val _needsMasterPassword = MutableStateFlow(false)
    val needsMasterPassword: StateFlow<Boolean>
        get() = _needsMasterPassword.asStateFlow()

    private val _masterPasswordInvalid = MutableStateFlow(false)
    val masterPasswordInvalid: StateFlow<Boolean>
        get() = _masterPasswordInvalid.asStateFlow()

    private val _clientDeauthorized = MutableStateFlow(false)
    val clientDeauthorized: StateFlow<Boolean>
        get() = _clientDeauthorized.asStateFlow()

    private val apiController = ApiController.getInstance(application)

    val sessionOpen: StateFlow<Boolean>
        get() = apiController.sessionOpen

    private val _showSessionOpenError = MutableStateFlow(false)
    val showSessionOpenError: StateFlow<Boolean>
        get() = _showSessionOpenError.asStateFlow()

    private val _showLocalNetworkAccessDialog = MutableStateFlow(false)
    val showLocalNetworkAccessDialog: StateFlow<Boolean>
        get() = _showLocalNetworkAccessDialog.asStateFlow()

    val csEv1Keychain: StateFlow<CSEv1Keychain?>
        get() = apiController.csEv1Keychain

    val serverSettings: StateFlow<ServerSettings>
        get() = apiController.serverSettings

    val server
        get() = UserController.getInstance(getApplication()).getServer()

    private val searchQuery = MutableStateFlow("")

    private data class ListOptions(
        val orderBy: String = PreferencesManager.ORDER_BY_TITLE_ASCENDING,
        val searchByUsername: Boolean = true,
        val strictUrlMatching: Boolean = true,
        val searchInCustomFields: Boolean = false
    )

    private fun ListOptions.passwordComparator(): Comparator<Password> = when (orderBy) {
        PreferencesManager.ORDER_BY_TITLE_DESCENDING -> compareByDescending { it.label.lowercase() }
        PreferencesManager.ORDER_BY_DATE_ASCENDING -> compareBy { it.edited }
        PreferencesManager.ORDER_BY_DATE_DESCENDING -> compareByDescending { it.edited }
        else -> compareBy { it.label.lowercase() }
    }

    private fun ListOptions.folderComparator(): Comparator<Folder> = when (orderBy) {
        PreferencesManager.ORDER_BY_TITLE_DESCENDING -> compareByDescending { it.label.lowercase() }
        PreferencesManager.ORDER_BY_DATE_ASCENDING -> compareBy { it.edited }
        PreferencesManager.ORDER_BY_DATE_DESCENDING -> compareByDescending { it.edited }
        else -> compareBy { it.label.lowercase() }
    }

    private val listOptions: Flow<ListOptions> = combine(
        preferencesManager.getOrderBy(),
        preferencesManager.getSearchByUsername(),
        preferencesManager.getUseStrictUrlMatching(),
        preferencesManager.getSearchInCustomFields()
    ) { orderBy, searchByUsername, strictUrlMatching, searchInCustomFields ->
        ListOptions(orderBy, searchByUsername, strictUrlMatching, searchInCustomFields)
    }

    val passwords: StateFlow<ListDecryptionState<Password>> = combine(
        PasswordController.getInstance(getApplication()).getPasswords(),
        csEv1Keychain,
    ) { encryptedPasswords, key ->
        val list = withContext(Dispatchers.Default) {
            encryptedPasswords.mapNotNull { item ->
                item.decrypt(key)
            }
        }
        ListDecryptionState(
            decryptedList = list, isLoading = false
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = ListDecryptionState(isLoading = true)
    )

    val folders: StateFlow<ListDecryptionState<Folder>> = combine(
        FolderController.getInstance(getApplication()).getFolders(),
        csEv1Keychain,
    ) { encryptedFolders, key ->
        val list = withContext(Dispatchers.Default) {
            encryptedFolders.mapNotNull { item ->
                item.decrypt(key)
            }
        }
        ListDecryptionState(
            decryptedList = list, isLoading = false
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = ListDecryptionState(isLoading = true)
    )

    val shares: StateFlow<List<Share>> = ShareController.getInstance(getApplication()).getShares()
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000),
            initialValue = listOf()
        )

    data class VaultLists(
        val passwords: List<Password> = emptyList(),
        val favorites: List<Password> = emptyList(),
        val otp: List<Password> = emptyList(),
        val trashed: List<Password> = emptyList(),
        val folders: List<Folder> = emptyList(),
        val isSearching: Boolean = false,
        val isLoading: Boolean = true
    )

    val vaultLists: StateFlow<VaultLists> = combine(
        passwords,
        folders,
        searchQuery,
        listOptions
    ) { passwords, folders, query, options ->
        val visiblePasswords = passwords.decryptedList.filter { !it.trashed && !it.hidden }
        val matchedPasswords = visiblePasswords.filter {
            it.matches(query, options.strictUrlMatching, options.searchInCustomFields)
                    || (options.searchByUsername && it.username.contains(query, ignoreCase = true))
        }
        val sortedPasswords = matchedPasswords.sortedWith(options.passwordComparator())
        val visibleFolders = folders.decryptedList.filter {
            !it.trashed && !it.hidden && it.label.contains(query, ignoreCase = true)
        }
        val sortedFolders = visibleFolders.sortedWith(options.folderComparator())
        VaultLists(
            passwords = sortedPasswords,
            favorites = sortedPasswords.filter { it.favorite },
            otp = sortedPasswords.filter { it.getOTP().first != null }
                .sortedBy { "${it.label.lowercase()}${it.username.lowercase()}" },
            trashed = passwords.decryptedList.filter { it.trashed && !it.hidden }.sortedWith(options.passwordComparator()),
            folders = sortedFolders,
            isSearching = query.isNotBlank(),
            isLoading = passwords.isLoading || folders.isLoading
        )
    }
        .flowOn(Dispatchers.Default)
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000),
            initialValue = VaultLists()
        )

    data class PasswordCounts(
        val total: Int? = null,
        val favorites: Int? = null,
        val otp: Int? = null,
        val folderCounts: Map<String, Int>? = null,
    )

    val passwordCounts: StateFlow<PasswordCounts> = passwords
        .map { state ->
            if (state.isLoading) PasswordCounts()
            else withContext(Dispatchers.Default) {
                calculatePasswordCounts(state.decryptedList)
            }
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), PasswordCounts())

    private val _visiblePassword = MutableStateFlow<String?>(null)
    val visiblePassword
        get() = _visiblePassword.asStateFlow()

    val screenOffReceiver: BroadcastReceiver

    init {
        val screenLockFilter = IntentFilter().apply {
            addAction(Intent.ACTION_SCREEN_OFF)
        }
        screenOffReceiver = object : BroadcastReceiver() {
            override fun onReceive(context: Context?, intent: Intent?) {
                if (context != null && intent != null) {
                    val action = intent.action
                    if (screenLockFilter.matchAction(action)) {
                        AppLockHelper.getInstance(context).enableLock()
                    }
                }
            }
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            application.registerReceiver(
                screenOffReceiver,
                screenLockFilter,
                Context.RECEIVER_NOT_EXPORTED
            )
        } else {
            application.registerReceiver(screenOffReceiver, screenLockFilter)
        }

        openSession(masterPassword.value)
    }

    private fun openSession(password: String?) {
        viewModelScope.launch {
            _isRefreshing.emit(true)
            try {
                apiController.clearSession()
                if (apiController.openSession(password)) {
                    sync()
                    _showSessionOpenError.emit(true)
                    return@launch
                }
                _showSessionOpenError.emit(true)
            } catch (_: PWDv1ChallengeMasterKeyNeededException) {
                _needsMasterPassword.emit(true)
            } catch (_: ClientDeauthorizedException) {
                _clientDeauthorized.value = true
            } catch (_: OkHttpRequest.Companion.LocalNetworkAccessPermissionRequiredException) {
                _showLocalNetworkAccessDialog.emit(true)
                _showSessionOpenError.emit(true)
            } catch (e: CancellationException) {
                throw e                       // never convert cancellation into "false"
            }
            catch (ex: Exception) {
                when (ex) {
                    is PWDv1ChallengeMasterKeyInvalidException, is PWDv1ChallengePasswordException -> {
                        _needsMasterPassword.emit(true)
                        _masterPasswordInvalid.emit(true)
                        masterPassword.value = null
                        preferencesManager.setMasterPassword(null)
                    }
                    else -> {
                        _showSessionOpenError.emit(true)
                        ex.printStackTrace()
                    }
                }
            }
            _isRefreshing.emit(false)
        }
    }

    fun setMasterPassword(password: String, save: Boolean = false) {
        openSession(password)
        masterPassword.value = password
        viewModelScope.launch {
            _needsMasterPassword.emit(false)
            _masterPasswordInvalid.emit(false)
        }
        if (save)
            preferencesManager.setMasterPassword(password)
    }

    fun sync() {
        if (sessionOpen.value) {
            viewModelScope.launch {
                _isRefreshing.emit(true)
                try {
                    coroutineScope {
                        launch { PasswordController.getInstance(getApplication()).syncPasswords() }
                        launch { FolderController.getInstance(getApplication()).syncFolders() }
                        launch { ShareController.getInstance(getApplication()).syncShares() }
                    }
                } finally {
                    _isRefreshing.emit(false)
                }
            }
        } else {
            openSession(masterPassword.value)
        }
    }

    fun setSearchQuery(query: String) {
        searchQuery.value = query
    }

    fun setVisiblePassword(passwordId: String) {
        _visiblePassword.value = passwordId
    }

    fun clearVisiblePassword() {
        _visiblePassword.value = null
    }

    fun clearVisiblePasswordIf(passwordId: String) {
        _visiblePassword.compareAndSet(passwordId, null)
    }

    fun createPassword(newPassword: NewPassword): Deferred<Boolean> {
        return viewModelScope.async {
            _isUpdating.value = true
            try {
                if (!apiController.createPassword(newPassword)) {
                    _isUpdating.value = false
                    return@async false
                }
            } catch (e: CancellationException) {
                throw e                       // never convert cancellation into "false"
            } catch (_: Exception) {
                return@async false
            } finally {
                _isUpdating.value = false
            }
            sync()
            true
        }
    }

    fun updatePassword(updatedPassword: UpdatedPassword): Deferred<Boolean> {
        return viewModelScope.async {
            _isUpdating.value = true
            try {
                if (!apiController.updatePassword(updatedPassword)) {
                    _isUpdating.value = false
                    return@async false
                }
            } catch (e: CancellationException) {
                throw e                       // never convert cancellation into "false"
            } catch (_: Exception) {
                return@async false
            } finally {
                _isUpdating.value = false
            }
            sync()
            true
        }
    }

    fun deletePassword(deletedPassword: DeletedPassword): Deferred<Boolean> {
        return viewModelScope.async {
            _isRefreshing.emit(true)
            _isUpdating.value = true
            try {
                if (!apiController.deletePassword(deletedPassword)) {
                    _isUpdating.value = false
                    _isRefreshing.emit(false)
                    return@async false
                }
            } catch (e: CancellationException) {
                throw e                       // never convert cancellation into "false"
            } catch (_: Exception) {
                _isRefreshing.emit(false)
                return@async false
            } finally {
                _isUpdating.value = false
            }
            sync()
            true
        }
    }

    fun restorePassword(deletedPassword: DeletedPassword): Deferred<Boolean> {
        return viewModelScope.async {
            _isRefreshing.emit(true)
            _isUpdating.value = true
            try {
                if (!apiController.restorePassword(deletedPassword)) {
                    _isUpdating.value = false
                    _isRefreshing.emit(false)
                    return@async false
                }
            } catch (e: CancellationException) {
                throw e                       // never convert cancellation into "false"
            } catch (_: Exception) {
                _isRefreshing.emit(false)
                return@async false
            } finally {
                _isUpdating.value = false
            }
            sync()
            true
        }
    }

    fun generatePassword(
        strength: Int, includeDigits: Boolean, includeSymbols: Boolean
    ): Deferred<String?> {
        return viewModelScope.async {
            return@async try {
                apiController.generatePassword(strength, includeDigits, includeSymbols)
            } catch (e: CancellationException) {
                throw e                       // never convert cancellation into "false"
            } catch (_: Exception) {
                null
            }
        }
    }

    fun shareRecipientsList(query: String): Deferred<List<RecipientsQueryMatch>?> {
        return viewModelScope.async {
            return@async try {
                apiController.shareRecipientsList(query)
            } catch (e: CancellationException) {
                throw e                       // never convert cancellation into "false"
            } catch (_: Exception) {
                null
            }
        }
    }

    fun createFolder(newFolder: NewFolder): Deferred<Boolean> {
        return viewModelScope.async {
            _isUpdating.value = true
            try {
                if (!apiController.createFolder(newFolder)) {
                    _isUpdating.value = false
                    return@async false
                }
            } catch (e: CancellationException) {
                throw e                       // never convert cancellation into "false"
            } catch (_: Exception) {
                return@async false
            } finally {
                _isUpdating.value = false
            }
            sync()
            true
        }
    }

    fun updateFolder(updatedFolder: UpdatedFolder): Deferred<Boolean> {
        return viewModelScope.async {
            _isUpdating.value = true
            try {
                if (!apiController.updateFolder(updatedFolder)) {
                    _isUpdating.value = false
                    return@async false
                }
            } catch (e: CancellationException) {
                throw e                       // never convert cancellation into "false"
            } catch (_: Exception) {
                return@async false
            } finally {
                _isUpdating.value = false
            }
            sync()
            true
        }
    }

    fun deleteFolder(deletedFolder: DeletedFolder): Deferred<Boolean> {
        return viewModelScope.async {
            _isUpdating.value = true
            try {
                if (!apiController.deleteFolder(deletedFolder)) {
                    _isUpdating.value = false
                    return@async false
                }
            } catch (e: CancellationException) {
                throw e                       // never convert cancellation into "false"
            } catch (_: Exception) {
                return@async false
            } finally {
                _isUpdating.value = false
            }
            sync()
            true
        }
    }

    fun createShare(newShare: NewShare): Deferred<Boolean> {
        return viewModelScope.async {
            _isUpdating.value = true
            try {
                if (!apiController.createShare(newShare)) {
                    _isUpdating.value = false
                    return@async false
                }
            } catch (e: CancellationException) {
                throw e                       // never convert cancellation into "false"
            } catch (_: Exception) {
                return@async false
            } finally {
                _isUpdating.value = false
            }
            sync()
            true
        }
    }

    fun updatePasswordAndCreateShare(updatedPassword: UpdatedPassword, newShare: NewShare): Deferred<Boolean> {
        return viewModelScope.async {
            _isUpdating.value = true
            try {
                if (!apiController.updatePassword(updatedPassword)) {
                    _isUpdating.value = false
                    return@async false
                }
                if (!apiController.createShare(newShare)) {
                    _isUpdating.value = false
                    sync() //Prevent stale state if second step fails
                    return@async false
                }
            } catch (e: CancellationException) {
                throw e                       // never convert cancellation into "false"
            } catch (_: Exception) {
                return@async false
            } finally {
                _isUpdating.value = false
            }
            sync()
            true
        }
    }

    fun updateShare(updatedShare: UpdatedShare): Deferred<Boolean> {
        return viewModelScope.async {
            _isUpdating.value = true
            try {
                if (!apiController.updateShare(updatedShare)) {
                    _isUpdating.value = false
                    return@async false
                }
            } catch (e: CancellationException) {
                throw e                       // never convert cancellation into "false"
            } catch (_: Exception) {
                return@async false
            } finally {
                _isUpdating.value = false
            }
            sync()
            true
        }
    }

    fun deleteShare(deletedShare: DeletedShare): Deferred<Boolean> {
        return viewModelScope.async {
            _isUpdating.value = true
            try {
                if (!apiController.deleteShare(deletedShare)) {
                    _isUpdating.value = false
                    return@async false
                }
            } catch (e: CancellationException) {
                throw e                       // never convert cancellation into "false"
            } catch (_: Exception) {
                return@async false
            } finally {
                _isUpdating.value = false
            }
            sync()
            true
        }
    }

    fun getFaviconServiceRequest(url: String): Pair<String, Server> {
        val domain = extractDomain(url)
        return apiController.getFaviconServiceRequest(domain)
    }

    fun getAvatarServiceRequest(username: String? = null): Pair<String, Server> {
        return apiController.getAvatarServiceRequest(username)
    }

    fun dismissLocalNetworkAccessDialog() {
        viewModelScope.launch {
            _showLocalNetworkAccessDialog.emit(false)
        }
    }

    fun onResume() {
        viewModelScope.launch {
            try {
                if (!apiController.keepAlive()) {
                    openSession(masterPassword.value)
                }
            } catch (e: CancellationException) {
                throw e                       // never convert cancellation into "false"
            } catch (ex: Exception) {
                _showSessionOpenError.emit(true)
                ex.printStackTrace()
            }
        }
    }

    fun onPause() {
        apiController.cancelForegroundKeepAlive()
    }

    override fun onCleared() {
        try {
            application.unregisterReceiver(screenOffReceiver)
        } catch (_: IllegalArgumentException) { }
    }

    companion object {
        fun calculatePasswordCounts(passwords: List<Password>): PasswordCounts {
            val visible = passwords.asSequence()
                .filter { !it.hidden && !it.trashed }

            val list = visible.toList()
            return PasswordCounts(
                total = list.size,
                favorites = list.count { it.favorite },
                otp = list.count { it.getOTP().first != null },
                folderCounts = list.groupingBy { it.folder }.eachCount(),
            )
        }
    }
}