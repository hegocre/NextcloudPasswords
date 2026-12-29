package com.hegocre.nextcloudpasswords.data.passkey

import android.content.Context
import android.os.Build
import java.net.URI
import androidx.credentials.provider.CallingAppInfo
import android.util.Base64
import androidx.annotation.RequiresApi
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import java.security.MessageDigest
import java.util.concurrent.TimeUnit

/** Verifies native Android callers using the platform-provided signing certificate. */
@RequiresApi(Build.VERSION_CODES.UPSIDE_DOWN_CAKE)
internal object NativePasskeyCaller {
    private val domain = Regex(
        "(?=.{1,253}$)(?:[a-z0-9](?:[a-z0-9-]{0,61}[a-z0-9])?\\.)+" +
            "(?:[a-z](?:[a-z0-9-]{0,61}[a-z0-9])?)"
    )
    private val client = OkHttpClient.Builder()
        .callTimeout(8, TimeUnit.SECONDS)
        .followRedirects(false)
        .build()

    suspend fun verifiedOrigin(context: Context, caller: CallingAppInfo, relyingPartyId: String): String =
        resolveOriginAndRp(context, caller, relyingPartyId).first

    suspend fun resolveOriginAndRp(
        context: Context,
        caller: CallingAppInfo,
        requestedRpId: String?,
    ): Pair<String, String> =
        withContext(Dispatchers.IO) {
            if (caller.isOriginPopulated()) {
                // Source: Android Credential Provider guide's Google Password Manager allowlist.
                val allowlist = context.assets.open("passkey_browsers.json").bufferedReader().use {
                    it.readText()
                }
                val origin = requireNotNull(caller.getOrigin(allowlist))
                return@withContext browserOriginAndRp(origin, requestedRpId)
            }
            val rp = requestedRpId?.trim()?.lowercase(java.util.Locale.ROOT)
                ?.takeIf { it.isNotEmpty() } ?: throw IllegalArgumentException("Missing relying party")
            require(domain.matches(rp)) { "Invalid relying party" }
            val certificate = requireNotNull(caller.signingInfo.apkContentsSigners.singleOrNull())
            val digest = MessageDigest.getInstance("SHA-256").digest(certificate.toByteArray())
            val fingerprint = digest.joinToString(":") { "%02X".format(it) }
            val url = "https://digitalassetlinks.googleapis.com/v1/assetlinks:check"
                .toHttpUrl().newBuilder()
                .addQueryParameter("source.web.site", "https://$rp")
                .addQueryParameter("relation", "delegate_permission/common.get_login_creds")
                .addQueryParameter("target.androidApp.packageName", caller.packageName)
                .addQueryParameter("target.androidApp.certificate.sha256Fingerprint", fingerprint)
                .build()
            client.newCall(Request.Builder().url(url).build()).execute().use { response ->
                check(response.isSuccessful)
                check(JSONObject(response.peekBody(16_384).string()).optBoolean("linked")) {
                    "App is not linked to the relying party"
                }
            }
            val origin = "android:apk-key-hash:" + Base64.encodeToString(
                digest, Base64.NO_PADDING or Base64.NO_WRAP or Base64.URL_SAFE
            )
            origin to rp
        }

    /** Chromium can serialize a bare web origin as an HTTPS URL ending in '/'. */
    internal fun browserOriginAndRp(origin: String, requestedRpId: String?): Pair<String, String> {
        val uri = URI(origin)
        val host = requireNotNull(uri.host) { "Missing host" }.lowercase(java.util.Locale.ROOT)
        require(uri.scheme == "https" && uri.rawUserInfo == null &&
            (uri.rawPath.isNullOrEmpty() || uri.rawPath == "/") &&
            uri.rawQuery == null && uri.rawFragment == null &&
            (uri.port == -1 || uri.port in 1..65535)) { "Invalid web origin" }
        val rp = requestedRpId?.trim()?.lowercase(java.util.Locale.ROOT)
            ?.takeIf { it.isNotEmpty() } ?: host
        require(domain.matches(rp) && domain.matches(host)) { "Invalid relying party" }
        require("https://$rp".toHttpUrl().topPrivateDomain() != null) { "Public suffix" }
        require(host == rp || host.endsWith(".$rp")) { "Origin and RP do not match" }
        val port = if (uri.port == -1 || uri.port == 443) "" else ":${uri.port}"
        return "https://$host$port" to rp
    }
}
