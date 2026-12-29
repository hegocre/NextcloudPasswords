package com.hegocre.nextcloudpasswords.data.passkey

import android.app.KeyguardManager
import android.content.Intent
import android.os.Bundle
import android.util.Base64
import android.util.Log
import androidx.activity.ComponentActivity
import androidx.activity.result.contract.ActivityResultContracts
import androidx.annotation.RequiresApi
import androidx.credentials.*
import androidx.credentials.provider.PendingIntentHandler
import androidx.lifecycle.lifecycleScope
import com.hegocre.nextcloudpasswords.utils.common.Result
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import org.json.JSONObject

@RequiresApi(34)
class PasskeyActivity : ComponentActivity() {
    private val verification = registerForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { result ->
        if (result.resultCode == RESULT_OK) complete() else finish()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (savedInstanceState != null) return
        val confirmation = getSystemService(KeyguardManager::class.java)
            .createConfirmDeviceCredentialIntent("Nextcloud Passkeys", null)
        if (confirmation == null) finish() else verification.launch(confirmation)
    }

    private fun complete() {
        lifecycleScope.launch {
            try {
                val result = Intent()
                when (intent.action) {
                    "create" -> register(result)
                    "get" -> authenticate(result)
                    else -> error("Unsupported operation")
                }
                setResult(RESULT_OK, result)
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (e: Exception) {
                Log.w(
                    PASSKEY_LOG_TAG,
                    "PasskeyActivity failed err=${e.javaClass.simpleName}"
                )
                setResult(RESULT_CANCELED)
            } finally {
                finish()
            }
        }
    }

    private suspend fun register(result: Intent) {
        val request = checkNotNull(PendingIntentHandler.retrieveProviderCreateCredentialRequest(intent))
        val options = request.callingRequest as CreatePublicKeyCredentialRequest
        check(if (request.callingAppInfo.isOriginPopulated()) options.clientDataHash?.size == 32 else options.clientDataHash == null)
        val json = JSONObject(options.requestJson)
        val requestedRp = json.getJSONObject("rp").optString("id").takeIf { it.isNotBlank() }
        val params = json.getJSONArray("pubKeyCredParams")
        val supported = (0 until params.length()).mapNotNull {
            val param = params.getJSONObject(it)
            if (param.getString("type") == "public-key") param.getInt("alg") else null
        }
        val selectedAlg = when {
            PasskeyMaterial.ALGORITHM_ES256 in supported -> PasskeyMaterial.ALGORITHM_ES256
            PasskeyMaterial.ALGORITHM_EDDSA in supported -> PasskeyMaterial.ALGORITHM_EDDSA
            else -> error("No supported algorithm in pubKeyCredParams")
        }
        check(json.optString("attestation", "none") == "none")
        val (origin, rp) = PasskeyEnvironment.resolveOriginAndRp(this, request.callingAppInfo, requestedRp)
        val store = passkeyStore(this, createFolder = true)
        check(availablePasskeys(this, rp).none {
            matchesCredential(json, "excludeCredentials", it.credentialId, false)
        })
        val user = json.getJSONObject("user")
        val registered = PasskeyAuthenticator.register(
            rp,
            user.getString("name"),
            user.getString("id"),
            clientData("create", json, origin, options.clientDataHash),
            selectedAlg,
            request = json,
        )
        check(store.save(registered.material) is Result.Success)
        Log.i(PASSKEY_LOG_TAG, "Registered passkey alg=$selectedAlg")
        PendingIntentHandler.setCreateCredentialResponse(
            result, CreatePublicKeyCredentialResponse(registered.response.toString())
        )
    }

    private suspend fun authenticate(result: Intent) {
        val request = checkNotNull(PendingIntentHandler.retrieveProviderGetCredentialRequest(intent))
        val id = checkNotNull(intent.getStringExtra("credentialId"))
        val options = request.credentialOptions.filterIsInstance<GetPublicKeyCredentialOption>().single()
        check(if (request.callingAppInfo.isOriginPopulated()) options.clientDataHash?.size == 32 else options.clientDataHash == null)
        val json = JSONObject(options.requestJson)
        val requestedRp = json.optString("rpId").takeIf { it.isNotBlank() }
        val (origin, rp) = PasskeyEnvironment.resolveOriginAndRp(this, request.callingAppInfo, requestedRp)
        check(matchesCredential(json, "allowCredentials", id, true))
        val credential = availablePasskeys(this, rp).single { it.credentialId == id }
        val response = PasskeyAuthenticator.authenticate(
            credential,
            rp,
            clientData("get", json, origin, options.clientDataHash),
            options.clientDataHash,
            request = json,
        )
        Log.i(PASSKEY_LOG_TAG, "Authenticated passkey alg=${credential.algorithm}")
        PendingIntentHandler.setGetCredentialResponse(
            result, GetCredentialResponse(PublicKeyCredential(response.toString()))
        )
    }
}

private val challengeEncoding = Regex("(?:[A-Za-z0-9_-]+|[A-Za-z0-9+/]+)={0,2}")

/** Native callers pass encoded bytes. WebAuthn requires the unpadded base64url
 * representation of those bytes in the signed CollectedClientData. */
internal fun clientData(operation: String, options: JSONObject, origin: String, hash: ByteArray?): ByteArray {
    if (hash != null) return "{}".encodeToByteArray() // Verified browsers supply their own hash.
    require(operation == "create" || operation == "get")
    val raw = options.get("challenge")
    require(raw is String && challengeEncoding.matches(raw))
    if ('=' in raw) require(raw.length % 4 == 0)
    val url = raw.replace('+', '-').replace('/', '_').trimEnd('=')
    val flags = Base64.URL_SAFE or Base64.NO_PADDING or Base64.NO_WRAP
    val canonical = Base64.encodeToString(Base64.decode(url, flags), flags)
    require(canonical == url)
    return JSONObject().put("type", "webauthn.$operation")
        .put("challenge", canonical)
        .put("origin", origin).put("crossOrigin", false).toString().encodeToByteArray()
}
