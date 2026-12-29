package com.hegocre.nextcloudpasswords.data.user

import android.content.Context
import androidx.room.withTransaction
import com.hegocre.nextcloudpasswords.api.ApiController
import com.hegocre.nextcloudpasswords.api.Server
import com.hegocre.nextcloudpasswords.databases.AppDatabase
import com.hegocre.nextcloudpasswords.preferences.PreferencesManager
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json

/**
 * Class used to manage to log in and log out, as well as providing the current server to the API
 * Controller. This is a Singleton class and will have only one instance.
 *
 * @param context Context of the application.
 */
class UserController private constructor(context: Context) {
    private val applicationContext = context.applicationContext
    private val _preferencesManager = PreferencesManager.getInstance(context)
    private val database = AppDatabase.getInstance(context)

    private val servers = mutableSetOf<Server>()

    // Held while the active account changes, and while data belonging to it is stored
    private val accountMutex = Mutex()

    /**
     * Changes every time another account becomes active or the user logs out. Read it before
     * requesting data, and store the result with [runIfAccountUnchanged].
     */
    @Volatile
    var accountGeneration = 0
        private set

    fun init() {
        val propertyVal = _preferencesManager.getServers()
        if (propertyVal != null) {
            this.servers.addAll(unmarshal(propertyVal))
        } else {
            // Logged in with a version that only supported a single account
            _preferencesManager.getLegacyLogin()?.let { (url, username, password) ->
                this.servers.add(Server(url, username, password).apply { logIn() })
                _preferencesManager.replaceLegacyLogin(marshal(this.servers))
            }
        }
        _preferencesManager.migrateLegacyMasterPassword(servers.find { it.isLoggedIn() })
    }

    val isLoggedIn: Boolean
        get() = getServers().find { it.isLoggedIn() } != null

    /**
     * Method to store the server URl and credentials on the storage.
     *
     * @param server The URL of the server to log in
     * @param username The username used to authenticate on the server.
     * @param password The password used to authenticate on the server.
     */
    suspend fun logIn(server: String, username: String, password: String) {
        val newServer = Server(server, username, password)
        this.servers.add(newServer)
        setActiveServer(newServer)
    }

    private fun updateServers(servers: Set<Server>) {
        _preferencesManager.setServers(marshal(servers))
    }

    fun getServers() : Set<Server> {
        return this.servers;
    }

    fun removeServer(server: Server) {
        this.servers.remove(server)
        updateServers(this.servers)
        // The same account may have been added twice, with different app passwords
        if (servers.none { it.url == server.url && it.username == server.username }) {
            _preferencesManager.setMasterPassword(server, null)
        }
    }

    /**
     * Returns the saved master password of the active account.
     *
     * @return The master password, or null if it is not saved or there is no active account.
     */
    fun getMasterPassword(): String? =
        servers.find { it.isLoggedIn() }?.let { _preferencesManager.getMasterPassword(it) }

    /**
     * Saves the master password of the active account.
     *
     * @param masterPassword The master password, or null to delete the saved one.
     */
    fun setMasterPassword(masterPassword: String?) {
        servers.find { it.isLoggedIn() }?.let {
            _preferencesManager.setMasterPassword(it, masterPassword)
        }
    }

    private suspend fun clearAllDB() {
        database.withTransaction {
            database.passwordDao.deleteDatabase()
            database.folderDao.deleteDatabase()
        }
    }

    /**
     * Runs a block that stores data of the active account, unless the account has changed since the
     * data was requested. The account can't change while the block is running, so the block must not
     * switch accounts or log out itself.
     *
     * @param generation The value of [accountGeneration] before the data was requested.
     * @param block The block storing the data.
     * @return A boolean indicating if the block was run.
     */
    suspend fun runIfAccountUnchanged(generation: Int, block: suspend () -> Unit): Boolean =
        accountMutex.withLock {
            if (generation != accountGeneration) return@withLock false
            block()
            true
        }

    /**
     * Method to delete the server credentials from the storage, as well as clearing the saved master
     * passwords and keychain if present.
     *
     */
    suspend fun logOut() {
        withContext(NonCancellable) {
            accountMutex.withLock { deleteAllAccounts() }
        }
    }

    // Needs to be called with the mutex held
    private suspend fun deleteAllAccounts() {
        clearAllDB()
        _preferencesManager.clear()
        // Last, as the screens still need the server until the app is restarted
        servers.clear()
        accountGeneration++
    }

    /**
     * Deletes the active account after its server has revoked the access, and makes one of the
     * remaining accounts active. If there are none, everything is deleted as in [logOut].
     *
     * @param generation The value of [accountGeneration] before the request that was rejected.
     * @return The deleted account, or null if nothing was deleted because the active account has
     * changed in the meantime.
     */
    suspend fun logOutRevokedAccount(generation: Int): Server? = withContext(NonCancellable) {
        accountMutex.withLock {
            val revokedServer = servers.find { it.isLoggedIn() }
            if (revokedServer == null || generation != accountGeneration) return@withLock null

            val nextServer = servers.find { it != revokedServer }
            if (nextServer == null) {
                deleteAllAccounts()
            } else {
                // The session can't be closed anymore, as the server rejects the credentials
                switchServer(nextServer, sessionServer = null)
                removeServer(revokedServer)
            }
            revokedServer
        }
    }

    /**
     * Returns the current logged in server stored on the device.
     *
     * @return The [Server] with the current URL and credentials.
     * @throws UserException If there are no credentials stored.
     */
    @Throws(UserException::class)
    fun getServer(): Server {
        val loggedInServer = servers.find { it.isLoggedIn() }
        // Check if a logged-in server was found
        if (loggedInServer != null) {
            return loggedInServer
        } else {
            // If no server has loggedIn = true, or if the servers list itself might be empty
            // and you consider that an exceptional case for this method.
            throw UserException("No logged-in server found.")
        }
    }

    /**
     * Makes a stored server the active one, discarding the session and cached data of the previous
     * one. Does nothing if the server is already active.
     *
     * @param serverToActivate The server to activate.
     */
    suspend fun setActiveServer(serverToActivate: Server) {
        // Must not stop halfway if the calling screen is closed
        withContext(NonCancellable) {
            accountMutex.withLock {
                val previousServer = servers.find { it.isLoggedIn() }
                if (previousServer == serverToActivate) return@withLock

                switchServer(serverToActivate, sessionServer = previousServer)
            }
        }
    }

    // Needs to be called with the mutex held
    private suspend fun switchServer(serverToActivate: Server, sessionServer: Server?) {
        servers.forEach {
            if (it == serverToActivate) it.logIn() else it.logOut()
        }
        // Only after the server has changed, so that no request to the previous server can be
        // mistaken for one of the new account
        accountGeneration++
        ApiController.getInstance(applicationContext).resetSession(sessionServer)
        clearAllDB()
        updateServers(servers)
    }

    fun marshal(configs: Set<Server>): String {
        return Json.encodeToString(configs)
    }

    fun unmarshal(propertyVal: String): Set<Server>  {
        return Json.decodeFromString(propertyVal)
    }

    companion object {
        private var instance: UserController? = null

        /**
         * Get the instance of the [UserController], and create it if null.
         *
         * @param context Context of the application.
         * @return The instance of the controller.
         */
        fun getInstance(context: Context): UserController {
            synchronized(this) {
                var tempInstance = instance

                if (tempInstance == null) {
                    tempInstance = UserController(context)
                    tempInstance.init()
                    instance = tempInstance
                }

                return tempInstance
            }
        }
    }
}
