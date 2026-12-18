package com.tkno.apex.util

import android.content.Context
import android.content.SharedPreferences
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import com.tkno.apex.R
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

const val STABLE = 0
const val PRE_RELEASE = 1
const val AUTO_UPDATE = "auto_update_enabled"
const val UPDATE_CHANNEL = "update_channel"
const val APP_UPDATE_DIRECTORY = "app_update_directory"
const val APP_UPDATE_DIRECTORY_URI = "app_update_directory_uri"
const val UPDATE_BELL = "update_bell_enabled"
const val APP_UPDATE_LAST_CHECK_TIME = "app_last_update_check_time"
const val APP_UPDATE_INTERVAL_TWO_DAYS = 2 * 86_400_000L

data class DarkThemePreference(
    val darkThemeValue: Int = FOLLOW_SYSTEM,
    val isHighContrastModeEnabled: Boolean = false,
) {
    companion object {
        const val FOLLOW_SYSTEM = 1
        const val ON = 2
        const val OFF = 3
    }

    @Composable
    fun isDarkTheme(): Boolean {
        return if (darkThemeValue == FOLLOW_SYSTEM) isSystemInDarkTheme() else darkThemeValue == ON
    }

    @Composable
    fun getDarkThemeDesc(): String {
        return when (darkThemeValue) {
            FOLLOW_SYSTEM -> stringResource(R.string.follow_system)
            ON -> stringResource(R.string.on)
            else -> stringResource(R.string.off)
        }
    }
}

object PreferenceUtil {
    private const val PREFS_NAME = "apex_prefs"
    const val KEY_DARK_THEME = "dark_theme"
    const val KEY_HIGH_CONTRAST = "high_contrast_mode"

    private var sharedPreferences: SharedPreferences? = null

    private val _darkThemeFlow = MutableStateFlow(DarkThemePreference())
    val darkThemeFlow = _darkThemeFlow.asStateFlow()

    fun init(context: Context) {
        if (sharedPreferences == null) {
            val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            sharedPreferences = prefs

            val rawDark = prefs.getInt(KEY_DARK_THEME, DarkThemePreference.FOLLOW_SYSTEM)
            val darkThemeValue = when (rawDark) {
                0 -> DarkThemePreference.FOLLOW_SYSTEM
                DarkThemePreference.FOLLOW_SYSTEM -> DarkThemePreference.FOLLOW_SYSTEM
                DarkThemePreference.ON -> DarkThemePreference.ON
                DarkThemePreference.OFF -> DarkThemePreference.OFF
                else -> DarkThemePreference.FOLLOW_SYSTEM
            }
            val isHighContrast = prefs.getBoolean(KEY_HIGH_CONTRAST, false)

            _darkThemeFlow.value = DarkThemePreference(
                darkThemeValue = darkThemeValue,
                isHighContrastModeEnabled = isHighContrast
            )
        }
    }

    private fun ensurePrefs(context: Context): SharedPreferences {
        return sharedPreferences ?: context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE).also {
            sharedPreferences = it
        }
    }

    fun modifyDarkThemePreference(
        darkThemeValue: Int = _darkThemeFlow.value.darkThemeValue,
        isHighContrastModeEnabled: Boolean = _darkThemeFlow.value.isHighContrastModeEnabled,
    ) {
        _darkThemeFlow.update {
            it.copy(
                darkThemeValue = darkThemeValue,
                isHighContrastModeEnabled = isHighContrastModeEnabled
            )
        }
        sharedPreferences?.edit()?.apply {
            putInt(KEY_DARK_THEME, darkThemeValue)
            putBoolean(KEY_HIGH_CONTRAST, isHighContrastModeEnabled)
            apply()
        }
    }

    fun isAutoUpdateEnabled(context: Context): Boolean =
        ensurePrefs(context).getBoolean(AUTO_UPDATE, false)

    fun setAutoUpdateEnabled(context: Context, enabled: Boolean) {
        ensurePrefs(context).edit().putBoolean(AUTO_UPDATE, enabled).apply()
    }

    fun getUpdateChannel(context: Context): Int =
        ensurePrefs(context).getInt(UPDATE_CHANNEL, PRE_RELEASE)

    fun setUpdateChannel(context: Context, channel: Int) {
        ensurePrefs(context).edit().putInt(UPDATE_CHANNEL, channel).apply()
    }

    fun getAppUpdateDirectory(context: Context): String =
        ensurePrefs(context).getString(APP_UPDATE_DIRECTORY, "") ?: ""

    fun setAppUpdateDirectory(context: Context, path: String) {
        ensurePrefs(context).edit().putString(APP_UPDATE_DIRECTORY, path).apply()
    }

    fun getAppUpdateDirectoryUri(context: Context): String =
        ensurePrefs(context).getString(APP_UPDATE_DIRECTORY_URI, "") ?: ""

    fun setAppUpdateDirectoryUri(context: Context, uriString: String) {
        ensurePrefs(context).edit().putString(APP_UPDATE_DIRECTORY_URI, uriString).apply()
    }

    fun isUpdateBellEnabled(context: Context): Boolean =
        ensurePrefs(context).getBoolean(UPDATE_BELL, true)

    fun setUpdateBellEnabled(context: Context, enabled: Boolean) {
        ensurePrefs(context).edit().putBoolean(UPDATE_BELL, enabled).apply()
    }

    fun getAppUpdateLastCheckTime(context: Context): Long =
        ensurePrefs(context).getLong(APP_UPDATE_LAST_CHECK_TIME, 0L)

    fun recordAppUpdateCheckTime(context: Context, time: Long = System.currentTimeMillis()) {
        ensurePrefs(context).edit().putLong(APP_UPDATE_LAST_CHECK_TIME, time).apply()
    }

    fun isAppUpdateCheckDue(context: Context): Boolean {
        val lastCheck = getAppUpdateLastCheckTime(context)
        return System.currentTimeMillis() >= lastCheck + APP_UPDATE_INTERVAL_TWO_DAYS
    }

    fun isNetworkAvailableForDownload(context: Context): Boolean {
        val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
            ?: return true
        val network = cm.activeNetwork ?: return false
        val capabilities = cm.getNetworkCapabilities(network) ?: return false
        return capabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
    }
}
