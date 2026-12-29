package com.hegocre.nextcloudpasswords.data.password

import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import androidx.work.*
import com.hegocre.nextcloudpasswords.data.user.UserController
import com.hegocre.nextcloudpasswords.preferences.PreferencesManager
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

internal fun Context.hasConnection(): Boolean {
    val cm = getSystemService(ConnectivityManager::class.java)
    return cm.getNetworkCapabilities(cm.activeNetwork)
        ?.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) == true
}

internal fun Context.connectionEvents() = callbackFlow {
    val cm = getSystemService(ConnectivityManager::class.java)
    val callback = object : ConnectivityManager.NetworkCallback() {
        override fun onAvailable(network: Network) { trySend(hasConnection()) }
        override fun onLost(network: Network) { trySend(hasConnection()) }
        override fun onCapabilitiesChanged(network: Network, caps: NetworkCapabilities) {
            trySend(hasConnection())
        }
    }
    cm.registerDefaultNetworkCallback(callback)
    trySend(hasConnection())
    awaitClose { cm.unregisterNetworkCallback(callback) }
}.distinctUntilChanged()

/** One encrypted journal per login. It is cleared together with account credentials. */
internal class OfflineVault private constructor(private val context: Context) {
    private val prefs = PreferencesManager.getInstance(context)
    private val lock = Mutex()
    private val journal = MutableStateFlow(Json.decodeFromString<List<OfflineChange>>(prefs.offlineJournal()))
    val changes = journal.asStateFlow()
    val unreachable = MutableStateFlow(false)

    fun overlay(rows: List<Password>, changes: List<OfflineChange>): List<Password> {
        if (changes.isEmpty()) return rows
        val merged = rows.associateByTo(linkedMapOf()) { it.id }
        for (change in changes) merged[change.value.id] = change.value
        return merged.values.toList()
    }

    suspend fun enable(value: Boolean): Boolean = lock.withLock {
        if (!value && journal.value.isNotEmpty()) return@withLock false
        prefs.setOfflineEnabled(value)
        true
    }

    // Never hold the journal lock over a network call.
    suspend fun change(id: String, transform: suspend (OfflineChange?) -> OfflineChange?) = lock.withLock {
        check(prefs.offlineEnabled().first())
        val old = journal.value.singleOrNull { it.value.id == id }
        val replacement = transform(old)
        val next = journal.value.filterNot { it.value.id == id } + listOfNotNull(replacement)
        if (next != journal.value) {
            check(prefs.writeOfflineJournal(Json.encodeToString(next)))
            journal.value = next
        }
    }

    fun schedule() {
        if (changes.value.none { !it.conflict }) return
        val request = OneTimeWorkRequestBuilder<PasswordUploadWorker>()
            .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
            .build()
        WorkManager.getInstance(context).enqueueUniqueWork(
            WORK, ExistingWorkPolicy.APPEND_OR_REPLACE, request
        )
    }

    suspend fun clearForLogout() = lock.withLock {
        WorkManager.getInstance(context).cancelUniqueWork(WORK)
        prefs.clear()
        journal.value = emptyList()
    }

    companion object {
        private const val WORK = "password-journal-upload"
        @Volatile private var instance: OfflineVault? = null
        fun get(context: Context): OfflineVault = instance ?: synchronized(this) {
            instance ?: OfflineVault(context.applicationContext).also { instance = it }
        }
    }
}

class PasswordUploadWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        if (!UserController.getInstance(applicationContext).isLoggedIn) return Result.success()
        val vault = OfflineVault.get(applicationContext)
        if (vault.changes.value.none { !it.conflict }) return Result.success()
        return try {
            PasswordController.getInstance(applicationContext).syncPasswords()
            if (vault.changes.value.any { !it.conflict }) Result.retry() else Result.success()
        } catch (e: CancellationException) {
            throw e
        } catch (_: com.hegocre.nextcloudpasswords.api.exceptions.PWDv1ChallengeMasterKeyNeededException) {
            // A non-remembered master password must be entered in the foreground.
            Result.success()
        } catch (_: com.hegocre.nextcloudpasswords.api.exceptions.ClientDeauthorizedException) {
            Result.success()
        } catch (_: Exception) {
            Result.retry()
        }
    }
}
