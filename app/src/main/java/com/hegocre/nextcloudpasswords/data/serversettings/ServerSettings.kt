package com.hegocre.nextcloudpasswords.data.serversettings

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.descriptors.elementNames
import kotlinx.serialization.json.Json
import kotlinx.serialization.serializer

@Serializable
data class ServerSettings(
    @SerialName(value = "user.password.security.hash")
    val passwordSecurityHash: Int = 40,
    @SerialName(value = "user.encryption.cse")
    val encryptionCse: Int = 0,
    @SerialName(value = "user.session.lifetime")
    val sessionLifetime: Int = 600,
    @SerialName(value = "server.theme.color.primary")
    val themeColorPrimary: String = "#745bca",
    @SerialName(value = "user.sharing.editable")
    val sharingEditableDefault: Boolean = true,
    @SerialName(value = "user.sharing.resharing")
    val sharingResharingDefault: Boolean = true,
    @SerialName(value = "server.sharing.enabled")
    val serverSharingEnabled: Boolean = true,
    @SerialName(value = "server.sharing.resharing")
    val serverResharingEnabled: Boolean = true,
) {
    companion object {
        fun getRequestBody(): String {
            val names = serializer<ServerSettings>().descriptor.elementNames.toList()
            return Json.encodeToString(names)
        }
    }
}