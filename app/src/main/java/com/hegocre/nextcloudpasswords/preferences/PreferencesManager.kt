package com.hegocre.nextcloudpasswords.preferences

import com.hegocre.nextcloudpasswords.data.password.UrlMode
import com.hegocre.nextcloudpasswords.data.password.UrlPolicy
import android.content.Context
import android.content.SharedPreferences
import android.os.Build
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.hegocre.nextcloudpasswords.data.password.RequestedPassword
import com.hegocre.nextcloudpasswords.data.serversettings.ServerSettings
import com.hegocre.nextcloudpasswords.ui.NCPScreen
import com.hegocre.nextcloudpasswords.ui.theme.NCPTheme
import dev.spght.encryptedprefs.EncryptedSharedPreferences
import dev.spght.encryptedprefs.MasterKey
import dev.spght.encryptedprefs.MasterKeys
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import kotlinx.serialization.json.Json
import java.io.IOException

class PreferencesManager private constructor(context: Context) {
    private val Context._sharedPreferences by preferencesDataStore(name = "preferences")
    private val sharedPreferences = context._sharedPreferences

    private var makingSharedPrefsAttempts = 0

    private fun makeEncryptedSharedPrefs(context: Context): SharedPreferences {
        val masterKeyAlias = MasterKeys.getOrCreate(MasterKeys.AES256_GCM_SPEC)
        return EncryptedSharedPreferences.create(
            context,
            "${context.packageName}_encrypted_preferences",
            MasterKey(context, masterKeyAlias),
            EncryptedSharedPreferences.PrefKeyEncryptionScheme.AES256_SIV,
            EncryptedSharedPreferences.PrefValueEncryptionScheme.AES256_GCM
        )
    }

    private val _encryptedSharedPrefs = context.let {
        try {
            makingSharedPrefsAttempts += 1
            makeEncryptedSharedPrefs(it)
        } catch (e: Exception) {
            if (makingSharedPrefsAttempts > 1) throw e

            it.getSharedPreferences(
                "${context.packageName}_encrypted_preferences",
                Context.MODE_PRIVATE
            ).edit().clear().apply()

            makeEncryptedSharedPrefs(it)
        }
    }

    suspend fun clear(): Boolean {
        sharedPreferences.edit {
            it.clear()
        }
        return _encryptedSharedPrefs.edit().clear().commit()
    }

    fun getHasAppLock(): Flow<Boolean> = getPreference(PreferenceKeys.HAS_APP_LOCK, false)
    suspend fun setHasAppLock(value: Boolean) = setPreference(PreferenceKeys.HAS_APP_LOCK, value)

    fun getHasBiometricAppLock(): Flow<Boolean> =
        getPreference(PreferenceKeys.HAS_BIOMETRIC_APP_LOCK, false)

    suspend fun setHasBiometricAppLock(value: Boolean) =
        setPreference(PreferenceKeys.HAS_BIOMETRIC_APP_LOCK, value)

    fun getAppLockPasscode(): String? = _encryptedSharedPrefs.getString("APP_LOCK_PASSCODE", null)
    fun setAppLockPasscode(value: String?): Boolean =
        _encryptedSharedPrefs.edit().putString("APP_LOCK_PASSCODE", value).commit()

    fun getLoggedInServer(): String? = _encryptedSharedPrefs.getString("LOGGED_IN_SERVER", null)
    fun setLoggedInServer(value: String?): Boolean =
        _encryptedSharedPrefs.edit().putString("LOGGED_IN_SERVER", value).commit()

    fun getLoggedInUser(): String? = _encryptedSharedPrefs.getString("LOGGED_IN_USER", null)
    fun setLoggedInUser(value: String?): Boolean =
        _encryptedSharedPrefs.edit().putString("LOGGED_IN_USER", value).commit()

    fun getLoggedInPassword(): String? = _encryptedSharedPrefs.getString("LOGGED_IN_PASSWORD", null)
    fun setLoggedInPassword(value: String?): Boolean =
        _encryptedSharedPrefs.edit().putString("LOGGED_IN_PASSWORD", value).commit()

    fun getMasterPassword(): String? = _encryptedSharedPrefs.getString("MASTER_KEY", null)
    fun setMasterPassword(value: String?): Boolean =
        _encryptedSharedPrefs.edit().putString("MASTER_KEY", value).commit()

    fun getClientCertAlias(): String? = _encryptedSharedPrefs.getString("CLIENT_CERT_ALIAS", null)
    fun setClientCertAlias(value: String?): Boolean =
        _encryptedSharedPrefs.edit().putString("CLIENT_CERT_ALIAS", value).commit()

    fun getCSEv1Keychain(): String? = _encryptedSharedPrefs.getString("CSE_V1_KEYCHAIN", null)
    fun setCSEv1Keychain(value: String?): Boolean =
        _encryptedSharedPrefs.edit().putString("CSE_V1_KEYCHAIN", value).commit()

    fun getServerSettings(): ServerSettings = try {
        _encryptedSharedPrefs.getString("SERVER_SETTINGS", null)?.let {
            Json.decodeFromString(it)
        } ?: ServerSettings()
    } catch (_: Exception) {
        ServerSettings()
    }

    fun setServerSettings(value: ServerSettings?): Boolean =
        _encryptedSharedPrefs.edit().putString("SERVER_SETTINGS", value?.let {
            Json.encodeToString(it)
        }).commit()

    fun getSkipCertificateValidation(): Boolean =
        _encryptedSharedPrefs.getBoolean("SKIP_CERTIFICATE_VALIDATION", false)

    fun setSkipCertificateValidation(value: Boolean): Boolean =
        _encryptedSharedPrefs.edit().putBoolean("SKIP_CERTIFICATE_VALIDATION", value).commit()

    fun getUseInlineAutofill(): Boolean =
        _encryptedSharedPrefs.getBoolean("USE_INLINE_AUTOFILL", false)

    fun setUseInlineAutofill(value: Boolean): Boolean =
        _encryptedSharedPrefs.edit().putBoolean("USE_INLINE_AUTOFILL", value).commit()

    fun getCopyOTPOnAutofill(): Boolean =
        _encryptedSharedPrefs.getBoolean("COPY_OTP_ON_AUTOFILL", false)

    fun setCopyOTPOnAutofill(value: Boolean): Boolean =
        _encryptedSharedPrefs.edit().putBoolean("COPY_OTP_ON_AUTOFILL", value).commit()

    fun getOfferCredentialSaving(): Boolean =
        _encryptedSharedPrefs.getBoolean("OFFER_CREDENTIAL_SAVING", true)

    fun setOfferCredentialSaving(value: Boolean): Boolean =
        _encryptedSharedPrefs.edit().putBoolean("OFFER_CREDENTIAL_SAVING", value).commit()

    fun getPasswordGenerationOptions(): String? =
        _encryptedSharedPrefs.getString(
            "PASSWORD_GENERATION_OPTIONS",
            "${RequestedPassword.STRENGTH_STANDARD};true;true"
        )

    fun setPasswordGenerationOptions(value: String?): Boolean =
        _encryptedSharedPrefs.edit().putString("PASSWORD_GENERATION_OPTIONS", value).commit()

    fun getShowIcons(): Flow<Boolean> = getPreference(PreferenceKeys.SHOW_ICONS, false)
    suspend fun setShowIcons(value: Boolean) = setPreference(PreferenceKeys.SHOW_ICONS, value)

    fun getOrderBy(): Flow<String> = getPreference(PreferenceKeys.ORDER_BY, ORDER_BY_TITLE_ASCENDING)
    suspend fun setOrderBy(value: String) = setPreference(PreferenceKeys.ORDER_BY, value)

    fun getStartScreen(): Flow<String> =
        getPreference(PreferenceKeys.START_SCREEN, NCPScreen.Passwords.name)

    suspend fun setStartScreen(value: String) = setPreference(PreferenceKeys.START_SCREEN, value)

    fun getShowOTPTab(): Flow<Boolean> = getPreference(PreferenceKeys.SHOW_OTP_TAB, false)
    suspend fun setShowOTPTab(value: Boolean) = setPreference(PreferenceKeys.SHOW_OTP_TAB, value)

    fun getAppTheme(): Flow<String> = getPreference(PreferenceKeys.APP_THEME, NCPTheme.SYSTEM)
    suspend fun setAppTheme(value: String) = setPreference(PreferenceKeys.APP_THEME, value)

    fun getInstanceColor(): Flow<String> = getPreference(PreferenceKeys.INSTANCE_COLOR, "#745bca")
    suspend fun setInstanceColor(value: String) =
        setPreference(PreferenceKeys.INSTANCE_COLOR, value)

    fun getUseInstanceColor(): Flow<Boolean> =
        getPreference(PreferenceKeys.USE_NEXTCLOUD_INSTANCE_COLOR, false)

    suspend fun setUseInstanceColor(value: Boolean) =
        setPreference(PreferenceKeys.USE_NEXTCLOUD_INSTANCE_COLOR, value)

    fun getUseSystemDynamicColor(): Flow<Boolean> =
        preferencesData.map { preferences ->
            resolveUseSystemDynamicColor(
                storedValue = preferences[PreferenceKeys.USE_SYSTEM_DYNAMIC_COLOR],
                useInstanceColor = preferences[PreferenceKeys.USE_NEXTCLOUD_INSTANCE_COLOR] ?: false,
                isDynamicColorSupported = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S
            )
        }

    suspend fun setUseSystemDynamicColor(value: Boolean) =
        setPreference(PreferenceKeys.USE_SYSTEM_DYNAMIC_COLOR, value)

    fun getSearchByUsername(): Flow<Boolean> =
        getPreference(PreferenceKeys.SEARCH_BY_USERNAME, true)

    suspend fun setSearchByUsername(value: Boolean) =
        setPreference(PreferenceKeys.SEARCH_BY_USERNAME, value)

    internal fun urlPolicy(): Flow<UrlPolicy> = preferencesData.map { settings ->
        val legacy = if (settings[PreferenceKeys.USE_STRICT_URL_MATCHING] == false) UrlMode.DOMAIN else UrlMode.WWW
        val default = UrlMode.entries.find { it.name == settings[stringPreferencesKey("url_mode")] } ?: legacy
        val overrides = settings[stringSetPreferencesKey("url_rules")].orEmpty().mapNotNull { rule ->
            UrlMode.entries.find { it.name == rule.substringAfter(':') }?.let { rule.substringBefore(':') to it }
        }.toMap()
        UrlPolicy(default, overrides)
    }

    internal suspend fun setUrlMode(id: String?, mode: String) {
        sharedPreferences.edit { settings ->
            if (id == null) settings[stringPreferencesKey("url_mode")] = mode
            else {
                val key = stringSetPreferencesKey("url_rules")
                val rules = settings[key].orEmpty().filterNot { it.startsWith("$id:") }.toMutableSet()
                if (mode.isNotBlank()) rules.add("$id:$mode")
                settings[key] = rules
            }
        }
    }

    internal fun offlineEnabled() = getPreference(booleanPreferencesKey("offline_changes"), false)
    internal suspend fun setOfflineEnabled(value: Boolean) =
        setPreference(booleanPreferencesKey("offline_changes"), value)

    internal fun offlineJournal() = _encryptedSharedPrefs.getString("offline_journal", null) ?: "[]"
    internal fun writeOfflineJournal(value: String) =
        _encryptedSharedPrefs.edit().putString("offline_journal", value).commit()

    fun getAutofillIgnoredPackages(): Flow<Set<String>> =
        getPreference(PreferenceKeys.AUTOFILL_IGNORED_PACKAGES, emptySet())

    suspend fun setAutofillIgnoredPackages(value: Set<String>) =
        setPreference(PreferenceKeys.AUTOFILL_IGNORED_PACKAGES, value)

    private val preferencesData: Flow<Preferences> =
        sharedPreferences.data
            .catch { exception ->
                if (exception is IOException) {
                    emit(emptyPreferences())
                } else {
                    throw exception
                }
            }

    private fun <T> getPreference(key: Preferences.Key<T>, defaultValue: T): Flow<T> =
        preferencesData.map { preferences ->
            preferences[key] ?: defaultValue
        }

    private suspend fun <T> setPreference(key: Preferences.Key<T>, value: T) {
        sharedPreferences.edit { preferences ->
            preferences[key] = value
        }
    }

    companion object {
        private var instance: PreferencesManager? = null

        fun getInstance(context: Context): PreferencesManager {
            synchronized(this) {
                if (instance == null) instance = PreferencesManager(context)
                return instance as PreferencesManager
            }
        }

        const val ORDER_BY_TITLE_ASCENDING = "ORDER_BY_TITLE_ASCENDING"
        const val ORDER_BY_TITLE_DESCENDING = "ORDER_BY_TITLE_DESCENDING"
        const val ORDER_BY_DATE_ASCENDING = "ORDER_BY_DATE_ASCENDING"
        const val ORDER_BY_DATE_DESCENDING = "ORDER_BY_DATE_DESCENDING"

        private object PreferenceKeys {
            val SHOW_ICONS = booleanPreferencesKey("SHOW_ICONS")
            val START_SCREEN = stringPreferencesKey("START_SCREEN")
            val HAS_APP_LOCK = booleanPreferencesKey("HAS_APP_LOCK")
            val HAS_BIOMETRIC_APP_LOCK = booleanPreferencesKey("HAS_BIOMETRIC_APP_LOCK")
            val APP_THEME = stringPreferencesKey("APP_THEME")
            val USE_NEXTCLOUD_INSTANCE_COLOR = booleanPreferencesKey("USE_NEXTCLOUD_INSTANCE_COLOR")
            val USE_SYSTEM_DYNAMIC_COLOR = booleanPreferencesKey("USE_SYSTEM_DYNAMIC_COLOR")
            val INSTANCE_COLOR = stringPreferencesKey("INSTANCE_COLOR")
            val SEARCH_BY_USERNAME = booleanPreferencesKey("SEARCH_BY_USERNAME")
            val USE_STRICT_URL_MATCHING = booleanPreferencesKey("USE_STRICT_URL_MATCHING")
            val ORDER_BY = stringPreferencesKey("ORDER_BY")
            val SHOW_OTP_TAB = booleanPreferencesKey("SHOW_OTP_TAB")
            val AUTOFILL_IGNORED_PACKAGES = stringSetPreferencesKey("AUTOFILL_IGNORED_PACKAGES")
        }
    }
}
// An instance colour chosen before dynamic colour became the default must keep working,
// because both options are mutually exclusive in settings.
fun resolveUseSystemDynamicColor(
    storedValue: Boolean?,
    useInstanceColor: Boolean,
    isDynamicColorSupported: Boolean
): Boolean = storedValue ?: (isDynamicColorSupported && !useInstanceColor)
