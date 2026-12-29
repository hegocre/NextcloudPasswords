package com.hegocre.nextcloudpasswords.preferences

import android.content.SharedPreferences
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.preferencesOf
import com.hegocre.nextcloudpasswords.data.password.RequestedPassword
import com.hegocre.nextcloudpasswords.data.serversettings.ServerSettings
import com.hegocre.nextcloudpasswords.preferences.PreferencesManager.Companion.PreferenceKeys
import com.hegocre.nextcloudpasswords.ui.NCPScreen
import com.hegocre.nextcloudpasswords.ui.theme.NCPTheme
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.IOException

class PreferencesManagerTest {
    private fun createManager(
        dataStore: DataStore<Preferences> = FakePreferencesDataStore(),
        encryptedPrefs: SharedPreferences = FakeSharedPreferences(),
        isDynamicColorSupported: Boolean = true
    ): PreferencesManager = PreferencesManager(
        sharedPreferences = dataStore,
        _encryptedSharedPrefs = encryptedPrefs,
        isDynamicColorSupported = isDynamicColorSupported
    )

    @Test
    fun emptyPreferences_dynamicColorSupported_emitsDefaultsWithDynamicColorOn() = runBlocking {
        val result = themePreferencesFlow(
            preferencesData = flowOf(emptyPreferences()),
            isDynamicColorSupported = true
        ).first()

        assertEquals(
            ThemePreferences(
                appTheme = NCPTheme.SYSTEM,
                useInstanceColor = false,
                instanceColor = "#745bca",
                useSystemDynamicColor = true
            ),
            result
        )
    }

    @Test
    fun emptyPreferences_dynamicColorUnsupported_emitsDefaultsWithDynamicColorOff() = runBlocking {
        val result = themePreferencesFlow(
            preferencesData = flowOf(emptyPreferences()),
            isDynamicColorSupported = false
        ).first()

        assertEquals(
            ThemePreferences(
                appTheme = NCPTheme.SYSTEM,
                useInstanceColor = false,
                instanceColor = "#745bca",
                useSystemDynamicColor = false
            ),
            result
        )
    }

    @Test
    fun explicitPreferences_emitsStoredValues() = runBlocking {
        val prefs = preferencesOf(
            PreferenceKeys.APP_THEME to NCPTheme.AMOLED,
            PreferenceKeys.USE_NEXTCLOUD_INSTANCE_COLOR to true,
            PreferenceKeys.INSTANCE_COLOR to "#0082c9",
            PreferenceKeys.USE_SYSTEM_DYNAMIC_COLOR to false
        )

        val result = themePreferencesFlow(
            preferencesData = flowOf(prefs),
            isDynamicColorSupported = true
        ).first()

        assertEquals(
            ThemePreferences(
                appTheme = NCPTheme.AMOLED,
                useInstanceColor = true,
                instanceColor = "#0082c9",
                useSystemDynamicColor = false
            ),
            result
        )
    }

    @Test
    fun instanceColorEnabledWithoutDynamicColorFlag_disablesDynamicColor() = runBlocking {
        val prefs = preferencesOf(
            PreferenceKeys.USE_NEXTCLOUD_INSTANCE_COLOR to true
        )

        val result = themePreferencesFlow(
            preferencesData = flowOf(prefs),
            isDynamicColorSupported = true
        ).first()

        assertEquals(
            ThemePreferences(
                appTheme = NCPTheme.SYSTEM,
                useInstanceColor = true,
                instanceColor = "#745bca",
                useSystemDynamicColor = false
            ),
            result
        )
    }

    @Test
    fun unrelatedPreferenceChange_doesNotEmitDuplicateThemeOrInvokeOnUpdate() = runBlocking {
        val first = preferencesOf(
            PreferenceKeys.APP_THEME to NCPTheme.DARK,
            PreferenceKeys.SHOW_ICONS to false
        )
        val unrelatedChange = preferencesOf(
            PreferenceKeys.APP_THEME to NCPTheme.DARK,
            PreferenceKeys.SHOW_ICONS to true
        )
        val themeChange = preferencesOf(
            PreferenceKeys.APP_THEME to NCPTheme.LIGHT,
            PreferenceKeys.SHOW_ICONS to true
        )
        val cachedUpdates = mutableListOf<ThemePreferences>()

        val emissions = themePreferencesFlow(
            preferencesData = flowOf(first, unrelatedChange, themeChange),
            isDynamicColorSupported = true,
            onUpdate = { cachedUpdates.add(it) }
        ).toList()

        val expected = listOf(
            ThemePreferences(
                appTheme = NCPTheme.DARK,
                useInstanceColor = false,
                instanceColor = "#745bca",
                useSystemDynamicColor = true
            ),
            ThemePreferences(
                appTheme = NCPTheme.LIGHT,
                useInstanceColor = false,
                instanceColor = "#745bca",
                useSystemDynamicColor = true
            )
        )
        assertEquals(expected, emissions)
        assertEquals(expected, cachedUpdates)
    }

    @Test
    fun changingEachThemeField_emitsNewValueAndUpdatesCache() = runBlocking {
        val base = preferencesOf(
            PreferenceKeys.APP_THEME to NCPTheme.SYSTEM,
            PreferenceKeys.USE_NEXTCLOUD_INSTANCE_COLOR to false,
            PreferenceKeys.INSTANCE_COLOR to "#745bca",
            PreferenceKeys.USE_SYSTEM_DYNAMIC_COLOR to false
        )
        val changeTheme = preferencesOf(
            PreferenceKeys.APP_THEME to NCPTheme.AMOLED,
            PreferenceKeys.USE_NEXTCLOUD_INSTANCE_COLOR to false,
            PreferenceKeys.INSTANCE_COLOR to "#745bca",
            PreferenceKeys.USE_SYSTEM_DYNAMIC_COLOR to false
        )
        val changeInstanceColor = preferencesOf(
            PreferenceKeys.APP_THEME to NCPTheme.AMOLED,
            PreferenceKeys.USE_NEXTCLOUD_INSTANCE_COLOR to false,
            PreferenceKeys.INSTANCE_COLOR to "#123456",
            PreferenceKeys.USE_SYSTEM_DYNAMIC_COLOR to false
        )
        val changeUseInstanceColor = preferencesOf(
            PreferenceKeys.APP_THEME to NCPTheme.AMOLED,
            PreferenceKeys.USE_NEXTCLOUD_INSTANCE_COLOR to true,
            PreferenceKeys.INSTANCE_COLOR to "#123456",
            PreferenceKeys.USE_SYSTEM_DYNAMIC_COLOR to false
        )
        val changeUseDynamicColor = preferencesOf(
            PreferenceKeys.APP_THEME to NCPTheme.AMOLED,
            PreferenceKeys.USE_NEXTCLOUD_INSTANCE_COLOR to true,
            PreferenceKeys.INSTANCE_COLOR to "#123456",
            PreferenceKeys.USE_SYSTEM_DYNAMIC_COLOR to true
        )
        val cachedUpdates = mutableListOf<ThemePreferences>()

        val emissions = themePreferencesFlow(
            preferencesData = flowOf(
                base,
                changeTheme,
                changeInstanceColor,
                changeUseInstanceColor,
                changeUseDynamicColor
            ),
            isDynamicColorSupported = true,
            onUpdate = { cachedUpdates.add(it) }
        ).toList()

        assertEquals(5, emissions.size)
        assertEquals(emissions, cachedUpdates)
        assertEquals(
            ThemePreferences(
                appTheme = NCPTheme.AMOLED,
                useInstanceColor = true,
                instanceColor = "#123456",
                useSystemDynamicColor = true
            ),
            cachedUpdates.last()
        )
    }

    @Test
    fun preferencesManager_themeSettersAndCache_updateEndToEnd() = runBlocking {
        val manager = createManager(isDynamicColorSupported = true)
        assertNull(manager.cachedThemePreferences)

        val initial = manager.getThemePreferences().first()
        assertEquals(initial, manager.cachedThemePreferences)
        assertEquals(NCPTheme.SYSTEM, initial.appTheme)
        assertTrue(initial.useSystemDynamicColor)

        manager.setAppTheme(NCPTheme.AMOLED)
        manager.setInstanceColor("#0082c9")
        manager.setUseInstanceColor(true)
        manager.setUseSystemDynamicColor(false)

        val updated = manager.getThemePreferences().first()
        val expected = ThemePreferences(
            appTheme = NCPTheme.AMOLED,
            useInstanceColor = true,
            instanceColor = "#0082c9",
            useSystemDynamicColor = false
        )
        assertEquals(expected, updated)
        assertEquals(expected, manager.cachedThemePreferences)
        assertEquals(NCPTheme.AMOLED, manager.getAppTheme().first())
        assertTrue(manager.getUseInstanceColor().first())
        assertFalse(manager.getUseSystemDynamicColor().first())
    }

    @Test
    fun preferencesManager_useSystemDynamicColor_respectsSupportFlag() = runBlocking {
        val unsupportedManager = createManager(isDynamicColorSupported = false)
        assertFalse(unsupportedManager.getUseSystemDynamicColor().first())
        assertFalse(unsupportedManager.getThemePreferences().first().useSystemDynamicColor)

        val supportedManager = createManager(isDynamicColorSupported = true)
        assertTrue(supportedManager.getUseSystemDynamicColor().first())
        supportedManager.setUseInstanceColor(true)
        assertFalse(supportedManager.getUseSystemDynamicColor().first())
        supportedManager.setUseSystemDynamicColor(true)
        assertTrue(supportedManager.getUseSystemDynamicColor().first())
    }

    @Test
    fun preferencesManager_dataStoreBooleanStringAndSetPreferences_defaultsAndRoundTrip() =
        runBlocking {
            val manager = createManager()

            assertFalse(manager.getHasAppLock().first())
            assertFalse(manager.getHasBiometricAppLock().first())
            assertFalse(manager.getShowIcons().first())
            assertEquals(PreferencesManager.ORDER_BY_TITLE_ASCENDING, manager.getOrderBy().first())
            assertEquals(NCPScreen.Passwords.name, manager.getStartScreen().first())
            assertFalse(manager.getShowOTPTab().first())
            assertTrue(manager.getSearchByUsername().first())
            assertTrue(manager.getUseStrictUrlMatching().first())
            assertEquals(emptySet<String>(), manager.getAutofillIgnoredPackages().first())

            manager.setHasAppLock(true)
            manager.setHasBiometricAppLock(true)
            manager.setShowIcons(true)
            manager.setOrderBy(PreferencesManager.ORDER_BY_DATE_DESCENDING)
            manager.setStartScreen(NCPScreen.Favorites.name)
            manager.setShowOTPTab(true)
            manager.setSearchByUsername(false)
            manager.setUseStrictUrlMatching(false)
            val ignored = setOf("com.example.one", "com.example.two")
            manager.setAutofillIgnoredPackages(ignored)

            assertTrue(manager.getHasAppLock().first())
            assertTrue(manager.getHasBiometricAppLock().first())
            assertTrue(manager.getShowIcons().first())
            assertEquals(PreferencesManager.ORDER_BY_DATE_DESCENDING, manager.getOrderBy().first())
            assertEquals(NCPScreen.Favorites.name, manager.getStartScreen().first())
            assertTrue(manager.getShowOTPTab().first())
            assertFalse(manager.getSearchByUsername().first())
            assertFalse(manager.getUseStrictUrlMatching().first())
            assertEquals(ignored, manager.getAutofillIgnoredPackages().first())
        }

    @Test
    fun preferencesManager_dataStoreIOException_fallsBackToDefaults() = runBlocking {
        val manager = createManager(
            dataStore = FakePreferencesDataStore(readException = IOException("disk read failed")),
            isDynamicColorSupported = true
        )

        assertEquals(NCPTheme.SYSTEM, manager.getAppTheme().first())
        assertEquals(
            ThemePreferences(
                appTheme = NCPTheme.SYSTEM,
                useInstanceColor = false,
                instanceColor = "#745bca",
                useSystemDynamicColor = true
            ),
            manager.getThemePreferences().first()
        )
        assertFalse(manager.getShowIcons().first())
    }

    @Test(expected = IllegalStateException::class)
    fun preferencesManager_dataStoreNonIOException_isRethrown() = runBlocking {
        val manager = createManager(
            dataStore = FakePreferencesDataStore(readException = IllegalStateException("boom"))
        )

        manager.getAppTheme().first()
        Unit
    }

    @Test
    fun preferencesManager_encryptedStringAndBooleanPreferences_defaultsAndRoundTrip() {
        val manager = createManager()

        assertNull(manager.getAppLockPasscode())
        assertNull(manager.getLoggedInServer())
        assertNull(manager.getLoggedInUser())
        assertNull(manager.getLoggedInPassword())
        assertNull(manager.getMasterPassword())
        assertNull(manager.getClientCertAlias())
        assertNull(manager.getCSEv1Keychain())
        assertFalse(manager.getSkipCertificateValidation())
        assertFalse(manager.getUseInlineAutofill())
        assertFalse(manager.getCopyOTPOnAutofill())
        assertTrue(manager.getOfferCredentialSaving())
        assertEquals(
            "${RequestedPassword.STRENGTH_STANDARD};true;true",
            manager.getPasswordGenerationOptions()
        )

        assertTrue(manager.setAppLockPasscode("1234"))
        assertTrue(manager.setLoggedInServer("https://example.com"))
        assertTrue(manager.setLoggedInUser("alice"))
        assertTrue(manager.setLoggedInPassword("secret"))
        assertTrue(manager.setMasterPassword("master"))
        assertTrue(manager.setClientCertAlias("cert-alias"))
        assertTrue(manager.setCSEv1Keychain("keychain-json"))
        assertTrue(manager.setSkipCertificateValidation(true))
        assertTrue(manager.setUseInlineAutofill(true))
        assertTrue(manager.setCopyOTPOnAutofill(true))
        assertTrue(manager.setOfferCredentialSaving(false))
        assertTrue(manager.setPasswordGenerationOptions("3;false;true"))

        assertEquals("1234", manager.getAppLockPasscode())
        assertEquals("https://example.com", manager.getLoggedInServer())
        assertEquals("alice", manager.getLoggedInUser())
        assertEquals("secret", manager.getLoggedInPassword())
        assertEquals("master", manager.getMasterPassword())
        assertEquals("cert-alias", manager.getClientCertAlias())
        assertEquals("keychain-json", manager.getCSEv1Keychain())
        assertTrue(manager.getSkipCertificateValidation())
        assertTrue(manager.getUseInlineAutofill())
        assertTrue(manager.getCopyOTPOnAutofill())
        assertFalse(manager.getOfferCredentialSaving())
        assertEquals("3;false;true", manager.getPasswordGenerationOptions())

        assertTrue(manager.setPasswordGenerationOptions(null))
        assertEquals(
            "${RequestedPassword.STRENGTH_STANDARD};true;true",
            manager.getPasswordGenerationOptions()
        )
    }

    @Test
    fun preferencesManager_serverSettings_roundTripsAndHandlesNullOrCorruptJson() {
        val prefs = FakeSharedPreferences()
        val manager = createManager(encryptedPrefs = prefs)

        assertEquals(ServerSettings(), manager.getServerSettings())

        val custom = ServerSettings(
            passwordSecurityHash = 100,
            encryptionCse = 1,
            sessionLifetime = 1200,
            themeColorPrimary = "#112233",
            sharingEditableDefault = false,
            sharingResharingDefault = false,
            serverSharingEnabled = true,
            serverResharingEnabled = false
        )
        assertTrue(manager.setServerSettings(custom))
        assertEquals(custom, manager.getServerSettings())

        assertTrue(manager.setServerSettings(null))
        assertEquals(ServerSettings(), manager.getServerSettings())

        prefs.edit().putString("SERVER_SETTINGS", "{not-valid-json").commit()
        assertEquals(ServerSettings(), manager.getServerSettings())
    }

    @Test
    fun preferencesManager_clear_wipesDataStoreAndEncryptedPreferences() = runBlocking {
        val encryptedPrefs = FakeSharedPreferences(commitResult = true)
        val manager = createManager(encryptedPrefs = encryptedPrefs)

        manager.setAppTheme(NCPTheme.DARK)
        manager.getThemePreferences().first()
        assertNotNull(manager.cachedThemePreferences)
        manager.setShowIcons(true)
        manager.setLoggedInUser("alice")
        manager.setServerSettings(ServerSettings(sessionLifetime = 999))
        manager.setSkipCertificateValidation(true)

        assertTrue(manager.clear())

        assertNull(manager.cachedThemePreferences)
        assertEquals(NCPTheme.SYSTEM, manager.getAppTheme().first())
        assertFalse(manager.getShowIcons().first())
        assertNull(manager.getLoggedInUser())
        assertEquals(ServerSettings(), manager.getServerSettings())
        assertFalse(manager.getSkipCertificateValidation())

        val failingManager = createManager(encryptedPrefs = FakeSharedPreferences(commitResult = false))
        assertFalse(failingManager.clear())
    }

    private class FakePreferencesDataStore(
        initial: Preferences = emptyPreferences(),
        private val readException: Throwable? = null
    ) : DataStore<Preferences> {
        private val state = MutableStateFlow(initial)

        override val data: Flow<Preferences>
            get() = readException?.let { throwable ->
                flow { throw throwable }
            } ?: state

        override suspend fun updateData(transform: suspend (t: Preferences) -> Preferences): Preferences {
            val updated = transform(state.value)
            state.value = updated
            return updated
        }
    }

    private class FakeSharedPreferences(
        private val commitResult: Boolean = true
    ) : SharedPreferences {
        private val values = mutableMapOf<String, Any?>()

        override fun getAll(): MutableMap<String, *> = values.toMutableMap()

        override fun getString(key: String?, defValue: String?): String? =
            (values[key] as? String) ?: defValue

        override fun getStringSet(key: String?, defValues: MutableSet<String>?): MutableSet<String>? =
            @Suppress("UNCHECKED_CAST")
            (values[key] as? Set<String>)?.toMutableSet() ?: defValues

        override fun getInt(key: String?, defValue: Int): Int = (values[key] as? Int) ?: defValue

        override fun getLong(key: String?, defValue: Long): Long =
            (values[key] as? Long) ?: defValue

        override fun getFloat(key: String?, defValue: Float): Float =
            (values[key] as? Float) ?: defValue

        override fun getBoolean(key: String?, defValue: Boolean): Boolean =
            (values[key] as? Boolean) ?: defValue

        override fun contains(key: String?): Boolean = values.containsKey(key)

        override fun edit(): SharedPreferences.Editor = FakeEditor()

        override fun registerOnSharedPreferenceChangeListener(
            listener: SharedPreferences.OnSharedPreferenceChangeListener?
        ) = Unit

        override fun unregisterOnSharedPreferenceChangeListener(
            listener: SharedPreferences.OnSharedPreferenceChangeListener?
        ) = Unit

        private inner class FakeEditor : SharedPreferences.Editor {
            private val pending = mutableMapOf<String, Any?>()
            private var clearAll = false

            override fun putString(key: String?, value: String?): SharedPreferences.Editor = apply {
                if (key != null) pending[key] = value
            }

            override fun putStringSet(
                key: String?,
                values: MutableSet<String>?
            ): SharedPreferences.Editor = apply {
                if (key != null) pending[key] = values?.toSet()
            }

            override fun putInt(key: String?, value: Int): SharedPreferences.Editor = apply {
                if (key != null) pending[key] = value
            }

            override fun putLong(key: String?, value: Long): SharedPreferences.Editor = apply {
                if (key != null) pending[key] = value
            }

            override fun putFloat(key: String?, value: Float): SharedPreferences.Editor = apply {
                if (key != null) pending[key] = value
            }

            override fun putBoolean(key: String?, value: Boolean): SharedPreferences.Editor = apply {
                if (key != null) pending[key] = value
            }

            override fun remove(key: String?): SharedPreferences.Editor = apply {
                if (key != null) pending[key] = null
            }

            override fun clear(): SharedPreferences.Editor = apply {
                clearAll = true
            }

            override fun commit(): Boolean {
                apply()
                return commitResult
            }

            override fun apply() {
                if (clearAll) {
                    values.clear()
                    clearAll = false
                }
                for ((key, value) in pending) {
                    if (value == null) values.remove(key) else values[key] = value
                }
                pending.clear()
            }
        }
    }
}
