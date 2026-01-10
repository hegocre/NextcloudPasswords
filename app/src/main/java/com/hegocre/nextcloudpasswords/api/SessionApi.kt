package com.hegocre.nextcloudpasswords.api

import android.content.Context
import com.hegocre.nextcloudpasswords.BuildConfig
import com.hegocre.nextcloudpasswords.api.encryption.PWDv1Challenge
import com.hegocre.nextcloudpasswords.api.exceptions.ClientDeauthorizedException
import com.hegocre.nextcloudpasswords.api.exceptions.PWDv1ChallengeMasterKeyInvalidException
import com.hegocre.nextcloudpasswords.data.user.UserController
import com.hegocre.nextcloudpasswords.utils.common.Error
import com.hegocre.nextcloudpasswords.utils.network.OkHttpRequest
import com.hegocre.nextcloudpasswords.utils.common.Result
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.net.SocketTimeoutException
import javax.net.ssl.SSLHandshakeException

/**
 * Class with methods used to interact with the
 * [Session API](https://git.mdns.eu/nextcloud/passwords/-/wikis/Developers/Api/Session-Api).
 * This is a Singleton class and will have only one instance.
 *
 * @param context The [Context] where the requests will be made.
 */
class SessionApi private constructor(private var context: Context) {

    /**
     * Sends a request to the api to open a session. If the user uses client-side encryption,
     * it returns a challenge with 3 salts. If no CSE used, the challenge is empty.
     *
     * @return Result with the [PWDv1Challenge] if success, or with an error code otherwise.
     */
    suspend fun requestSession(): Result<PWDv1Challenge> {
        return try {
            val apiResponse = try {
                withContext(Dispatchers.IO) {
                    OkHttpRequest.getInstance().get(
                        sUrl = getServer().url + REQUEST_URL,
                        username = getServer().username,
                        password = getServer().password
                    )
                }
            } catch (e: SSLHandshakeException) {
                if (BuildConfig.DEBUG) {
                    e.printStackTrace()
                }
                return Result.Error(Error.SSL_HANDSHAKE_EXCEPTION)
            } catch (e: OkHttpRequest.Companion.LocalNetworkAccessPermissionRequiredException) {
                throw e
            } catch (e: Exception) {
                if (BuildConfig.DEBUG) {
                    e.printStackTrace()
                }
                return Result.Error(0)
            }

            val code = apiResponse.code
            val body = withContext(Dispatchers.IO) { apiResponse.body.string() }

            withContext(Dispatchers.IO) {
                apiResponse.close()
            }

            if (code == 403 || code == 401)
                throw ClientDeauthorizedException()

            if (code == 200) {
                Result.Success(PWDv1Challenge.fromJson(body))
            } else Result.Error(Error.API_BAD_RESPONSE)

        } catch (e: OkHttpRequest.Companion.LocalNetworkAccessPermissionRequiredException) {
            throw e
        } catch (e: SocketTimeoutException) {
            if (BuildConfig.DEBUG) {
                e.printStackTrace()
            }
            Result.Error(Error.API_TIMEOUT)
        }
    }

    /**
     * Sends a request to the Session API to open a session. This only needs to be called if the user
     * uses CSE encryption.
     *
     * @param solvedChallenge The solved PWDv1Challenge via [libsodium](https://doc.libsodium.org/)
     * using the master password.
     * @return Result with a pair with the session code and the encrypted keychain JSON if success,
     * or an error code otherwise.
     * @throws PWDv1ChallengeMasterKeyInvalidException If a master key was provided, but is not valid.
     * @throws ClientDeauthorizedException If too many incorrect attempts were made and
     * the client has been deauthorized.
     */
    suspend fun openSession(solvedChallenge: String): Result<Pair<String, String>> {
        val jsonChallenge = JSONObject()
            .put("challenge", solvedChallenge)
            .toString()

        return try {
            val apiResponse = withContext(Dispatchers.IO) {
                OkHttpRequest.getInstance().post(
                    sUrl = getServer().url + OPEN_URL,
                    body = jsonChallenge,
                    mediaType = OkHttpRequest.JSON,
                    username = getServer().username,
                    password = getServer().password
                )
            }

            val body = withContext(Dispatchers.IO) { apiResponse.body.string() }
            val code = apiResponse.code

            val xSessionCode = apiResponse.header("x-api-session", null)

            withContext(Dispatchers.IO) {
                apiResponse.close()
            }

            if (code == 401)
                throw PWDv1ChallengeMasterKeyInvalidException()

            if (code == 403)
                throw ClientDeauthorizedException()

            if (xSessionCode == null || code != 200)
                return Result.Error(Error.API_BAD_RESPONSE)

            Result.Success(Pair(xSessionCode, body))
        } catch (e: PWDv1ChallengeMasterKeyInvalidException) {
            throw e
        } catch (e: ClientDeauthorizedException) {
            throw e
        } catch (e: SocketTimeoutException) {
            if (BuildConfig.DEBUG) {
                e.printStackTrace()
            }
            Result.Error(Error.API_TIMEOUT)
        } catch (e: SSLHandshakeException) {
            if (BuildConfig.DEBUG) {
                e.printStackTrace()
            }
            Result.Error(Error.SSL_HANDSHAKE_EXCEPTION)
        } catch (e: Exception) {
            if (BuildConfig.DEBUG) {
                e.printStackTrace()
            }
            Result.Error(Error.UNKNOWN)
        }
    }

    /**
     * Sends a request to the api to keep the session alive. For this to be called, a session
     * needs to be open.
     *
     * @param sessionCode The session code of the current session.
     * @return A boolean indicating if the request was successful.
     */
    suspend fun keepAlive(sessionCode: String): Boolean {
        return try {
            val apiResponse = withContext(Dispatchers.IO) {
                OkHttpRequest.getInstance().get(
                    sUrl = getServer().url + KEEPALIVE_URL,
                    sessionCode = sessionCode,
                    username = getServer().username,
                    password = getServer().password
                )
            }

            val code = apiResponse.code
            withContext(Dispatchers.IO) {
                apiResponse.close()
            }

            code == 200
        } catch (e: Exception) {
            if (BuildConfig.DEBUG) {
                e.printStackTrace()
            }
            false
        }
    }

    /**
     * Sends a request to the api to close the current session. For this to be called, a session
     * needs to be open.
     *
     * @param sessionCode The session code of the current session.
     * @param server The [Server] the session belongs to, or null to use the active one.
     * @return A boolean indicating if the request was successful.
     */
    suspend fun closeSession(sessionCode: String, server: Server? = null): Boolean {
        return try {
            val sessionServer = server ?: getServer()
            val apiResponse = withContext(Dispatchers.IO) {
                OkHttpRequest.getInstance().get(
                    sUrl = sessionServer.url + CLOSE_URL,
                    sessionCode = sessionCode,
                    username = sessionServer.username,
                    password = sessionServer.password
                )
            }

            val code = apiResponse.code
            withContext(Dispatchers.IO) {
                apiResponse.close()
            }

            code == 200
        } catch (e: Exception) {
            if (BuildConfig.DEBUG) {
                e.printStackTrace()
            }
            false
        }
    }

    fun getServer() = UserController.getInstance(context).getServer()

    companion object {
        private const val REQUEST_URL = "/index.php/apps/passwords/api/1.0/session/request"
        private const val OPEN_URL = "/index.php/apps/passwords/api/1.0/session/open"
        private const val CLOSE_URL = "/index.php/apps/passwords/api/1.0/session/close"
        private const val KEEPALIVE_URL = "/index.php/apps/passwords/api/1.0/session/keepalive"

        private var instance: SessionApi? = null

        /**
         * Get the instance of the [SessionApi], and create it if null.
         *
         * @param context The [Context] where the requests will be made.
         * @return The instance of the api.
         */
        fun getInstance(context: Context): SessionApi {
            synchronized(this) {
                var tempInstance = instance

                if (tempInstance == null) {
                    tempInstance = SessionApi(context)
                    instance = tempInstance
                }

                return tempInstance
            }
        }
    }
}