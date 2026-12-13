package com.example.data.local

import android.content.Context
import android.os.Build
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.firebase.WaslaThemeMode
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.dataStore: DataStore<Preferences> by preferencesDataStore(name = "bluechat_prefs")

class UserPreferencesRepository(private val context: Context) {
  private object Keys {
    val NICKNAME = stringPreferencesKey("nickname")
    val AUTO_LISTEN = booleanPreferencesKey("auto_listen")
    val THEME_MODE = stringPreferencesKey("theme_mode")
  }

  val nickname: Flow<String> =
    context.dataStore.data.map { prefs ->
      prefs[Keys.NICKNAME]?.takeIf { it.isNotBlank() } ?: Build.MODEL ?: "جهازي"
    }

  val autoListen: Flow<Boolean> =
    context.dataStore.data.map { prefs -> prefs[Keys.AUTO_LISTEN] ?: true }

  val themeMode: Flow<WaslaThemeMode> =
    context.dataStore.data.map { prefs -> WaslaThemeMode.fromRaw(prefs[Keys.THEME_MODE]) }

  suspend fun setNickname(name: String) {
    context.dataStore.edit { prefs -> prefs[Keys.NICKNAME] = name.trim() }
  }

  suspend fun setAutoListen(enabled: Boolean) {
    context.dataStore.edit { prefs -> prefs[Keys.AUTO_LISTEN] = enabled }
  }

  suspend fun setThemeMode(mode: WaslaThemeMode) {
    context.dataStore.edit { prefs -> prefs[Keys.THEME_MODE] = mode.name }
  }
}
