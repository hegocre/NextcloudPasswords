package com.hegocre.nextcloudpasswords.data.serversettings

import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Test

/** Unit tests for the pure-JVM [ServerSettings] model and its request body. */
class ServerSettingsTest {

    @Test
    fun defaults_matchServerFallbackValues() {
        val settings = ServerSettings()

        assertEquals(40, settings.passwordSecurityHash)
        assertEquals(0, settings.encryptionCse)
        assertEquals(600, settings.sessionLifetime)
        assertEquals("#745bca", settings.themeColorPrimary)
    }

    @Test
    fun getRequestBody_listsEverySettingKeyInDeclarationOrder() {
        assertEquals(
            """["user.password.security.hash","user.encryption.cse","user.session.lifetime","server.theme.color.primary","user.sharing.editable","user.sharing.resharing","server.sharing.enabled","server.sharing.resharing"]""",
            ServerSettings.getRequestBody()
        )
    }

    @Test
    fun decode_fullPayloadMapsAllSettings() {
        val settings = Json.decodeFromString<ServerSettings>(
            """
            {
                "user.password.security.hash": 52,
                "user.encryption.cse": 1,
                "user.session.lifetime": 3600,
                "server.theme.color.primary": "#123456"
            }
            """.trimIndent()
        )

        assertEquals(52, settings.passwordSecurityHash)
        assertEquals(1, settings.encryptionCse)
        assertEquals(3600, settings.sessionLifetime)
        assertEquals("#123456", settings.themeColorPrimary)
    }

    @Test
    fun decode_emptyPayloadFallsBackToDefaults() {
        assertEquals(Json.decodeFromString<ServerSettings>("{}"), ServerSettings())
    }

    @Test
    fun decode_partialPayloadKeepsDefaultsForMissingSettings() {
        val settings = Json.decodeFromString<ServerSettings>(
            """{"user.session.lifetime":42}"""
        )

        assertEquals(42, settings.sessionLifetime)
        assertEquals(ServerSettings().passwordSecurityHash, settings.passwordSecurityHash)
        assertEquals(ServerSettings().themeColorPrimary, settings.themeColorPrimary)
    }
}
