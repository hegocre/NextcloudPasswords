package com.hegocre.nextcloudpasswords.data.password

import android.content.Context
import androidx.room.withTransaction
import com.hegocre.nextcloudpasswords.preferences.PreferencesManager
import com.hegocre.nextcloudpasswords.data.password.OfflineChange.Operation
import com.hegocre.nextcloudpasswords.data.password.OfflineChange.Action
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import com.hegocre.nextcloudpasswords.api.ApiController
import com.hegocre.nextcloudpasswords.databases.AppDatabase
import com.hegocre.nextcloudpasswords.utils.common.Result
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.withContext

/**
 * Class used to manage the passwords cache and make requests to the [ApiController] password methods.
 * This is a Singleton class and will have only one instance.
 *
 * @param context Context of the application
 */
class PasswordController private constructor(context: Context) {
    private val passwordDatabase = AppDatabase.getInstance(context)
    private val apiController = ApiController.getInstance(context)

    private val vault = OfflineVault.get(context)
    private val prefs = PreferencesManager.getInstance(context)
    private val app = context.applicationContext

    fun getPasswords(): Flow<List<Password>> = combine(
        passwordDatabase.passwordDao.fetchAllPasswords(), vault.changes, vault::overlay
    )

    internal suspend fun save(input: NewPassword): Boolean {
        if (!prefs.offlineEnabled().first()) return apiController.createPassword(input)
        val change = OfflineChange.create(input)
        vault.change(change.value.id) { change }
        vault.schedule()
        return true
    }

    internal suspend fun save(input: UpdatedPassword): Boolean {
        if (!prefs.offlineEnabled().first()) return apiController.updatePassword(input)
        val row = getPasswords().first().singleOrNull { it.id == input.id } ?: return false
        if (row.shared || row.share != null) return apiController.updatePassword(input)
        vault.change(input.id) { prior -> OfflineChange.edit(prior, prior?.value ?: row, input) }
        vault.schedule()
        return true
    }

    internal suspend fun trash(input: DeletedPassword, restore: Boolean): Boolean {
        val row = getPasswords().first().singleOrNull { it.id == input.id } ?: return false
        if (!prefs.offlineEnabled().first() || row.shared || row.share != null ||
            (!restore && row.trashed)) {
            if (vault.changes.value.any { it.value.id == input.id }) return false
            return if (restore) apiController.restorePassword(input) else apiController.deletePassword(input)
        }
        check(row.revision == input.revision && row.trashed == restore && row.editable)
        vault.change(input.id) { prior ->
            check(prior?.attempted != true && prior?.conflict != true)
            when (prior?.op) {
                Operation.CREATE, Operation.TRASH, Operation.RESTORE -> null
                Operation.UPDATE -> error("Sync the edit before deleting")
                null -> OfflineChange(if (restore) Operation.RESTORE else Operation.TRASH,
                    row.copy(trashed = !restore))
            }
        }
        vault.schedule()
        return true
    }

    internal suspend fun resolve(item: OfflineChange, keepCopy: Boolean) {
        vault.change(item.value.id) { current ->
            check(current == item && item.conflict)
            if (keepCopy) OfflineChange.create(item.createBody()) else null
        }
        vault.schedule()
    }

    private suspend fun fetch(): List<Password>? {
        val active = apiController.listPasswords() as? Result.Success ?: return null
        val trash = apiController.listTrashedPasswords() as? Result.Success ?: return null
        return active.data + trash.data
    }

    private suspend fun upload(change: OfflineChange): Boolean = with(change) {
        val deletion = DeletedPassword(value.id, value.revision)
        when (op) {
            Operation.CREATE -> apiController.createPassword(createBody())
            Operation.UPDATE -> apiController.updatePassword(updateBody())
            Operation.TRASH -> apiController.deletePassword(deletion)
            Operation.RESTORE -> apiController.restorePassword(deletion)
        }
    }

    /** Serialize foreground refreshes, background replay and logout. Never purge on partial reads. */
    suspend fun syncPasswords() = withContext(Dispatchers.IO) {
        syncLock.withLock {
            if (!app.hasConnection()) {
                vault.unreachable.value = true
                return@withLock
            }
            val remote = fetch() ?: run {
                vault.unreachable.value = true
                return@withLock
            }
            vault.unreachable.value = false
            val pending = vault.changes.value.filterNot { it.conflict }
            val sent = mutableSetOf<String>()
            for (entry in pending) {
                if (entry.next(remote) != Action.SEND) continue
                val value = entry.value
                val keys = apiController.csEv1Keychain.value
                if ((value.cseType != "none" && keys?.keys?.containsKey(value.cseKey) != true) ||
                    (value.cseType == "none" && (keys != null || apiController.serverSettings.value.encryptionCse != 0))) {
                    vault.change(value.id) { if (it == entry) it.copy(conflict = true) else it }
                    continue
                }
                var claimed = false
                vault.change(value.id) {
                    if (it != entry) it else {
                        claimed = true
                        entry.copy(attempted = true)
                    }
                }
                if (!claimed) continue
                sent.add(value.id)
                if (!upload(entry)) break
            }
            val latest = if (sent.isEmpty()) remote else fetch() ?: run {
                vault.unreachable.value = true
                return@withLock
            }
            passwordDatabase.withTransaction {
                val dao = passwordDatabase.passwordDao
                val obsolete = dao.fetchAllPasswordsId().toHashSet()
                for (password in latest) {
                    if (dao.getPasswordRevision(password.id) != password.revision) dao.insertPassword(password)
                    obsolete.remove(password.id)
                }
                for (id in obsolete) dao.deletePassword(id)
            }
            // Commit the refreshed Room snapshot before removing any pending local value.
            for (entry in pending) {
                val id = entry.value.id
                val expected = if (id in sent) entry.copy(attempted = true) else entry
                val action = expected.next(latest)
                if (action == Action.SEND) continue
                vault.change(id) { actual ->
                    if (actual != expected) actual
                    else if (action == Action.APPLIED) null else actual.copy(conflict = true)
                }
            }
        }
    }

    companion object {
        internal val syncLock = Mutex()
        private var instance: PasswordController? = null

        /**
         * Get the instance of the [PasswordController], and create it if null.
         *
         * @param context Context of the application.
         * @return The instance of the controller.
         */
        fun getInstance(context: Context): PasswordController {
            synchronized(this) {
                var tempInstance = instance

                if (tempInstance == null) {
                    tempInstance = PasswordController(context)
                    instance = tempInstance
                }

                return tempInstance
            }
        }
    }
}