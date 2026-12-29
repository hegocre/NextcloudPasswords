package com.hegocre.nextcloudpasswords.api

import android.content.Context
import com.hegocre.nextcloudpasswords.BuildConfig
import com.hegocre.nextcloudpasswords.data.serversettings.ServerSettings
import com.hegocre.nextcloudpasswords.data.user.UserController
import com.hegocre.nextcloudpasswords.utils.common.Error
import com.hegocre.nextcloudpasswords.utils.network.OkHttpRequest
import com.hegocre.nextcloudpasswords.utils.common.Result
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import java.net.SocketTimeoutException
import javax.net.ssl.SSLHandshakeException

class SettingsApi private constructor(private val context: Context) {

    /**
     * Sends a request to the api to obtain required user settings. No session is required to send this request.
     *
     * @return A result with the [ServerSettings] object if success, and an error code otherwise.
     */
    suspend fun get(): Result<ServerSettings> {
        return try {
            val apiResponse = withContext(Dispatchers.IO) {
                OkHttpRequest.getInstance().post(
                    sUrl = getServer().url + GET_URL,
                    body = ServerSettings.getRequestBody(),
                    mediaType = OkHttpRequest.JSON,
                    username = getServer().username,
                    password = getServer().password,
                )
            }

            val code = apiResponse.code
            val body = withContext(Dispatchers.IO) { apiResponse.body.string() }

            withContext(Dispatchers.IO) {
                apiResponse.close()
            }

            if (code == 200) {
                Result.Success(Json.decodeFromString(body))
            } else {
                Result.Error(Error.API_BAD_RESPONSE)
            }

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

    fun getServer() = UserController.getInstance(context).getServer()

    companion object {
        private const val GET_URL = "/index.php/apps/passwords/api/1.0/settings/get"

        private var instance: SettingsApi? = null

        /**
         * Get the instance of the [ServiceApi], and create it if null.
         *
         * @param context The [Context] where the requests will be made.
         * @return The instance of the api.
         */
        fun getInstance(context: Context): SettingsApi {
            synchronized(this) {
                var tempInstance = instance

                if (tempInstance == null) {
                    tempInstance = SettingsApi(context)
                    instance = tempInstance
                }

                return tempInstance
            }
        }
    }
}