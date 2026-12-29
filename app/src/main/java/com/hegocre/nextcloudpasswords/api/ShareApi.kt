package com.hegocre.nextcloudpasswords.api

import com.hegocre.nextcloudpasswords.BuildConfig
import com.hegocre.nextcloudpasswords.data.share.DeletedShare
import com.hegocre.nextcloudpasswords.data.share.NewShare
import com.hegocre.nextcloudpasswords.data.share.RecipientsQuery
import com.hegocre.nextcloudpasswords.data.share.RecipientsQueryMatch
import com.hegocre.nextcloudpasswords.data.share.Share
import com.hegocre.nextcloudpasswords.data.share.UpdatedShare
import com.hegocre.nextcloudpasswords.utils.common.Error
import com.hegocre.nextcloudpasswords.utils.common.Result
import com.hegocre.nextcloudpasswords.utils.network.OkHttpRequest
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import java.net.SocketTimeoutException
import javax.net.ssl.SSLHandshakeException

class ShareApi private constructor(private var server: Server) {

    suspend fun list(
        sessionCode: String? = null,
    ): Result<List<Share>> {
        return try {
            val apiResponse = withContext(Dispatchers.IO) {
                OkHttpRequest.getInstance().get(
                    sUrl = server.url + LIST_URL,
                    sessionCode = sessionCode,
                    username = server.username,
                    password = server.password
                )
            }

            val code = apiResponse.code
            val body = withContext(Dispatchers.IO) { apiResponse.body.string() }
            withContext(Dispatchers.IO) {
                apiResponse.close()
            }

            if (code != 200) {
                if (code == 412) return Result.Error(Error.API_NO_SESSION)
                return Result.Error(Error.API_BAD_RESPONSE)
            }

            withContext(Dispatchers.Default) {
                Result.Success(Json.decodeFromString(body))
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

    suspend fun recipients(
        query: String,
        sessionCode: String? = null
    ): Result<List<RecipientsQueryMatch>> {
        val query = RecipientsQuery(
            search = query,
            limit = 5
        )

        return try {
            val apiResponse = withContext(Dispatchers.IO) {
                OkHttpRequest.getInstance().post(
                    sUrl = server.url + RECIPIENTS_URL,
                    sessionCode = sessionCode,
                    body = Json.encodeToString(query),
                    mediaType = OkHttpRequest.JSON,
                    username = server.username,
                    password = server.password
                )
            }

            val code = apiResponse.code
            val body = withContext(Dispatchers.IO) { apiResponse.body.string() }
            withContext(Dispatchers.IO) {
                apiResponse.close()
            }

            if (code != 200) {
                if (code == 412) return Result.Error(Error.API_NO_SESSION)
                return Result.Error(Error.API_BAD_RESPONSE)
            }

            withContext(Dispatchers.Default) {
                Result.Success(Json.decodeFromString(body))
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

    suspend fun create(
        newShare: NewShare,
        sessionCode: String? = null
    ): Result<Unit> {
        return try {
            val apiResponse = withContext(Dispatchers.IO) {
                OkHttpRequest.getInstance().post(
                    sUrl = server.url + CREATE_URL,
                    sessionCode = sessionCode,
                    body = Json.encodeToString(newShare),
                    mediaType = OkHttpRequest.JSON,
                    username = server.username,
                    password = server.password
                )
            }

            val code = apiResponse.code
            withContext(Dispatchers.IO) {
                apiResponse.close()
            }

            if (code != 201) {
                if (code == 412) return Result.Error(Error.API_NO_SESSION)
                return Result.Error(Error.API_BAD_RESPONSE)
            }

            Result.Success(Unit)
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

    suspend fun update(
        updatedShare: UpdatedShare,
        sessionCode: String? = null
    ): Result<Unit> {
        return try {
            val apiResponse = withContext(Dispatchers.IO) {
                OkHttpRequest.getInstance().patch(
                    sUrl = server.url + UPDATE_URL,
                    sessionCode = sessionCode,
                    body = Json.encodeToString(updatedShare),
                    mediaType = OkHttpRequest.JSON,
                    username = server.username,
                    password = server.password
                )
            }

            val code = apiResponse.code
            withContext(Dispatchers.IO) {
                apiResponse.close()
            }

            if (code != 200) {
                if (code == 412) return Result.Error(Error.API_NO_SESSION)
                return Result.Error(Error.API_BAD_RESPONSE)
            }

            Result.Success(Unit)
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

    suspend fun delete(
        deletedShare: DeletedShare,
        sessionCode: String? = null
    ): Result<Unit> {
        return try {
            val apiResponse = withContext(Dispatchers.IO) {
                OkHttpRequest.getInstance().delete(
                    sUrl = server.url + DELETE_URL,
                    sessionCode = sessionCode,
                    body = Json.encodeToString(deletedShare),
                    mediaType = OkHttpRequest.JSON,
                    username = server.username,
                    password = server.password
                )
            }

            val code = apiResponse.code
            withContext(Dispatchers.IO) {
                apiResponse.close()
            }

            if (code != 200) {
                if (code == 412) return Result.Error(Error.API_NO_SESSION)
                return Result.Error(Error.API_BAD_RESPONSE)
            }

            Result.Success(Unit)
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

    companion object {
        private const val LIST_URL = "/index.php/apps/passwords/api/1.0/share/list"
        private const val RECIPIENTS_URL = "/index.php/apps/passwords/api/1.0/share/recipients"
        private const val CREATE_URL = "/index.php/apps/passwords/api/1.0/share/create"
        private const val UPDATE_URL = "/index.php/apps/passwords/api/1.0/share/update"
        private const val DELETE_URL = "/index.php/apps/passwords/api/1.0/share/delete"

        private var instance: ShareApi? = null

        fun getInstance(server: Server): ShareApi {
            synchronized(this) {
                var tempInstance = instance

                if (tempInstance == null) {
                    tempInstance = ShareApi(server)
                    instance = tempInstance
                }

                return tempInstance
            }
        }
    }
}