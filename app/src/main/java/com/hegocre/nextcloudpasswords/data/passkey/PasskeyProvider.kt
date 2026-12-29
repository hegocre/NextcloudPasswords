package com.hegocre.nextcloudpasswords.data.passkey

import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.CancellationSignal
import android.os.OutcomeReceiver
import android.util.Log
import androidx.annotation.RequiresApi
import androidx.credentials.exceptions.ClearCredentialException
import androidx.credentials.provider.*
import com.hegocre.nextcloudpasswords.BuildConfig
import com.hegocre.nextcloudpasswords.api.ApiController
import com.hegocre.nextcloudpasswords.data.folder.NewFolder
import com.hegocre.nextcloudpasswords.data.password.Password
import com.hegocre.nextcloudpasswords.data.password.PasswordController
import com.hegocre.nextcloudpasswords.utils.common.Result
import com.hegocre.nextcloudpasswords.utils.crypto.encryptValue
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import org.json.JSONObject
import java.util.UUID

internal const val PASSKEY_LOG_TAG = "NextcloudPasskeys"

@RequiresApi(34)
class PasskeyProvider : CredentialProviderService() {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)

    override fun onBeginCreateCredentialRequest(
        request: BeginCreateCredentialRequest,
        cancellationSignal: CancellationSignal,
        callback: OutcomeReceiver<BeginCreateCredentialResponse, androidx.credentials.exceptions.CreateCredentialException>,
    ) {
        val entries = if (request is BeginCreatePublicKeyCredentialRequest) {
            listOf(CreateEntry("Nextcloud Passkeys", pending("create")))
        } else emptyList()
        if (!cancellationSignal.isCanceled) callback.onResult(BeginCreateCredentialResponse(entries))
    }

    override fun onBeginGetCredentialRequest(
        request: BeginGetCredentialRequest,
        cancellationSignal: CancellationSignal,
        callback: OutcomeReceiver<BeginGetCredentialResponse, androidx.credentials.exceptions.GetCredentialException>,
    ) {
        val job = scope.launch {
            val caller = request.callingAppInfo
            val entries = try {
                val verifiedCaller = requireNotNull(caller) { "Missing callingAppInfo" }
                request.beginGetCredentialOptions.filterIsInstance<BeginGetPublicKeyCredentialOption>()
                    .flatMap { option ->
                        val json = JSONObject(option.requestJson)
                        val requestedRp = json.optString("rpId").takeIf { it.isNotBlank() }
                        val (_, rp) = PasskeyEnvironment.resolveOriginAndRp(
                            this@PasskeyProvider, verifiedCaller, requestedRp
                        )
                        val available = availablePasskeys(this@PasskeyProvider, rp)
                        val matching = available.filter {
                            matchesCredential(json, "allowCredentials", it.credentialId, true)
                        }
                        Log.i(
                            PASSKEY_LOG_TAG,
                            "onBeginGet available=${available.size} matched=${matching.size}"
                        )
                        matching.map { passkey ->
                            PublicKeyCredentialEntry(
                                context = this@PasskeyProvider,
                                username = passkey.userName.ifBlank { passkey.relyingPartyId },
                                pendingIntent = pending("get", passkey.credentialId),
                                beginGetPublicKeyCredentialOption = option,
                            )
                        }
                    }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (e: Exception) {
                Log.w(
                    PASSKEY_LOG_TAG,
                    "onBeginGet failed err=${e.javaClass.simpleName}"
                )
                emptyList()
            }
            if (!cancellationSignal.isCanceled) {
                callback.onResult(BeginGetCredentialResponse(credentialEntries = entries))
            }
        }
        cancellationSignal.setOnCancelListener { job.cancel() }
    }

    override fun onClearCredentialStateRequest(
        request: ProviderClearCredentialStateRequest,
        cancellationSignal: CancellationSignal,
        callback: OutcomeReceiver<Void?, ClearCredentialException>,
    ) {
        if (!cancellationSignal.isCanceled) callback.onResult(null)
    }

    override fun onDestroy() {
        scope.cancel()
        super.onDestroy()
    }

    private fun pending(operation: String, credentialId: String? = null): PendingIntent {
        val intent = Intent(this, PasskeyActivity::class.java)
            .setAction(operation)
            .setData(Uri.parse("nextcloud-passkeys://request/${UUID.randomUUID()}"))
            .putExtra("credentialId", credentialId)
        return PendingIntent.getActivity(
            this, 0, intent, PendingIntent.FLAG_MUTABLE or PendingIntent.FLAG_ONE_SHOT
        )
    }
}

@RequiresApi(34)
internal object PasskeyEnvironment {
    // In-process test fixtures are never accepted in release builds.
    var testStore: PasskeyStore? = null
    var testOrigin: ((CallingAppInfo, String) -> String)? = null

    suspend fun origin(context: Context, caller: CallingAppInfo, rp: String): String =
        resolveOriginAndRp(context, caller, rp).first

    suspend fun resolveOriginAndRp(
        context: Context,
        caller: CallingAppInfo,
        requestedRpId: String?,
    ): Pair<String, String> {
        if (BuildConfig.DEBUG) {
            testOrigin?.let { mock ->
                val rp = requireNotNull(requestedRpId?.takeIf { it.isNotBlank() }) {
                    "Missing relying party"
                }
                return mock(caller, rp) to rp
            }
        }
        return NativePasskeyCaller.resolveOriginAndRp(context, caller, requestedRpId)
    }
}

internal class PasskeyCseRequiredException : IllegalStateException("Client-side encryption is required for the Passkeys folder")

private val importLock = Mutex()

@RequiresApi(34)
internal suspend fun passkeyStore(context: Context, createFolder: Boolean = false): PasskeyStore {
    if (BuildConfig.DEBUG) PasskeyEnvironment.testStore?.let { return it }
    return openPasskeyStore(context, createFolder = createFolder)
}

@RequiresApi(34)
internal suspend fun availablePasskeys(context: Context, relyingPartyId: String): List<PasskeyMaterial> {
    if (BuildConfig.DEBUG) PasskeyEnvironment.testStore?.let {
        return (it.list(relyingPartyId) as? Result.Success)?.data.orEmpty()
    }
    val controller = ApiController.getInstance(context)
    val keychain = controller.csEv1Keychain.value
    val cachedEntries = try {
        withContext(Dispatchers.IO) {
            PasswordController.getInstance(context).getPasswords().first()
        }
    } catch (cancelled: CancellationException) {
        throw cancelled
    } catch (e: Exception) {
        Log.w(PASSKEY_LOG_TAG, "Room cache read failed: ${e.javaClass.simpleName}")
        emptyList()
    }
    var candidates = extractKeePassCandidates(cachedEntries, keychain, relyingPartyId)
    if (candidates.isEmpty()) {
        val fetched = try {
            withTimeoutOrNull(4_000L) {
                (controller.listPasswords() as? Result.Success)?.data
            }
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (e: Exception) {
            Log.w(PASSKEY_LOG_TAG, "Network password list failed: ${e.javaClass.simpleName}")
            null
        }
        if (fetched != null) {
            candidates = extractKeePassCandidates(fetched, controller.csEv1Keychain.value, relyingPartyId)
        }
    }
    val activeKeychain = controller.csEv1Keychain.value
    val synced = if (activeKeychain != null && controller.sessionOpen.value) {
        try {
            (openPasskeyStore(context, createFolder = false).list(relyingPartyId)
                as? Result.Success)?.data.orEmpty()
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (e: Exception) {
            Log.w(PASSKEY_LOG_TAG, "Synced passkey list failed: ${e.javaClass.simpleName}")
            emptyList()
        }
    } else emptyList()
    return (synced + candidates).groupBy { it.credentialId }.values.mapNotNull { matches ->
        val first = matches.first()
        first.takeIf { matches.all { it.privateKeyPkcs8 == first.privateKeyPkcs8 &&
            it.userHandle == first.userHandle && it.backupEligible == first.backupEligible &&
            it.algorithm == first.algorithm && it.prfSecret == first.prfSecret } }
    }
}

private suspend fun extractKeePassCandidates(
    entries: List<Password>,
    keychain: com.hegocre.nextcloudpasswords.api.encryption.CSEv1Keychain?,
    relyingPartyId: String,
): List<PasskeyMaterial> = entries.mapNotNull { record ->
    if (record.trashed || record.hidden || record.shared || record.share != null) {
        return@mapNotNull null
    }
    try {
        val notes = record.decrypt(keychain)?.notes ?: return@mapNotNull null
        KeePassPasskey.findForRelyingParty(notes, relyingPartyId)
    } catch (cancelled: CancellationException) {
        throw cancelled
    } catch (e: Exception) {
        Log.w(
            PASSKEY_LOG_TAG,
            "Skipped KPEX entry: ${e.javaClass.simpleName}"
        )
        null
    }
}

internal suspend fun importKeePassNote(context: Context, notes: String): Result<Unit> =
    importLock.withLock {
        val material = KeePassPasskey.read(notes)
        openPasskeyStore(context, createFolder = true).importMaterial(material)
    }

private suspend fun openPasskeyStore(context: Context, createFolder: Boolean): PasskeySync {
    val controller = ApiController.getInstance(context)
    val keychain = controller.csEv1Keychain.value ?: throw PasskeyCseRequiredException()
    check(controller.sessionOpen.value)
    check(keychain.current.isNotBlank() && keychain.keys.containsKey(keychain.current))
    val root = UUID(0, 0).toString()
    suspend fun findFolder(): UUID? {
        val folders = (controller.listFolders() as? Result.Success)?.data ?: error("No folders")
        val matching = folders.mapNotNull { it.decrypt(keychain) }
            .filter { it.label == "Passkeys" && !it.trashed && it.parent == root }
        check(matching.size <= 1)
        return matching.singleOrNull()?.let { UUID.fromString(it.id) }
    }
    var folderId = findFolder()
    if (folderId == null && createFolder) {
        check(controller.createFolder(NewFolder(
            label = "Passkeys".encryptValue(keychain.current, keychain),
            parent = root,
            cseType = "CSEv1r1",
            cseKey = keychain.current,
            edited = (System.currentTimeMillis() / 1000).toInt(),
            hidden = false,
            favorite = false,
        )))
        folderId = findFolder()
    }
    return checkNotNull(controller.unlockedPasskeySync(checkNotNull(folderId)))
}

internal fun matchesCredential(
    options: JSONObject, field: String, id: String, emptyMatches: Boolean,
): Boolean {
    val list = options.optJSONArray(field) ?: return emptyMatches
    if (list.length() == 0) return emptyMatches
    val normalizedId = id.trimEnd('=')
    return (0 until list.length()).any {
        val descriptor = list.getJSONObject(it)
        descriptor.getString("type") == "public-key" &&
            descriptor.getString("id").trimEnd('=') == normalizedId
    }
}
