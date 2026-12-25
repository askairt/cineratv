package io.github.askairt.cineratv.data.backup

import android.content.Context
import android.content.SharedPreferences
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import io.github.askairt.cineratv.CineraApplication
import io.github.askairt.cineratv.cast.ReceiverStore
import io.github.askairt.cineratv.data.local.CineraDatabase
import io.github.askairt.cineratv.data.provider.ProviderPrefs
import io.github.askairt.cineratv.data.settings.HomePrefs
import io.github.askairt.cineratv.data.settings.KidsModePrefs
import io.github.askairt.cineratv.data.settings.OnboardingPrefs
import io.github.askairt.cineratv.data.settings.PlayerPrefs
import io.github.askairt.cineratv.data.settings.SimklPrefs
import io.github.askairt.cineratv.data.settings.ThemeMode
import io.github.askairt.cineratv.data.settings.ThemePrefs
import io.github.askairt.cineratv.data.stream.StreamPrefs
import io.github.askairt.cineratv.data.stream.StreamSortOrder
import io.github.askairt.cineratv.ui.player.SubtitleBackgroundOption
import io.github.askairt.cineratv.ui.player.SubtitleColorOption
import io.github.askairt.cineratv.ui.player.SubtitleSizeOption
import io.github.askairt.cineratv.ui.player.SubtitleStyle
import io.github.askairt.cineratv.ui.theme.CineraPaletteId
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * Verifies the post-restore re-attach path: `AppContainer.reloadAfterRestore()`
 * must make every preference-backed singleton and the subtitle style reflect the
 * restored files, while Kids Mode and Simkl state stays on their untouched
 * values.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class BackupReattachTest {

  @Test
  fun `restore reattaches settings state and subtitle style but keeps kids mode and simkl`() {
    val app = ApplicationProvider.getApplicationContext<CineraApplication>()
    val context: Context = app
    clearPrefs(context)
    seedCurrentDeviceState(context)
    seedSensitiveState(context)

    // Creating the container attaches the current (pre-restore) state.
    val container = app.container
    assertEquals(ThemeMode.DARK, ThemePrefs.mode)
    assertTrue(HomePrefs.settings.value.showTrending)
    assertEquals(StreamSortOrder.QUALITY, StreamPrefs.sortOrder())
    assertFalse(OnboardingPrefs.isCompleted.value)
    assertTrue(KidsModePrefs.isEnabled)
    assertEquals("simkl-access-sentinel", SimklPrefs.settings.value.accessToken)

    val database = Room.inMemoryDatabaseBuilder(context, CineraDatabase::class.java)
      .allowMainThreadQueries()
      .build()
    try {
      val manager = BackupManager(context, database) { container.reloadAfterRestore() }
      runBlocking { manager.applyRestore(restoredSnapshot()) }

      // Theme
      assertEquals(ThemeMode.LIGHT, ThemePrefs.mode)
      assertEquals(CineraPaletteId.EMERALD, ThemePrefs.palette)
      assertTrue(ThemePrefs.dynamicColor)

      // Home
      assertEquals("RANDOM", HomePrefs.settings.value.heroMode.name)
      assertFalse(HomePrefs.settings.value.showTrending)
      assertFalse(HomePrefs.settings.value.showKids)

      // Player
      assertEquals("JAPANESE", PlayerPrefs.settings.value.audioLanguage)
      assertEquals("ENGLISH", PlayerPrefs.settings.value.subtitleLanguage)
      assertFalse(PlayerPrefs.settings.value.showBufferInfo)
      assertEquals("ON_PAUSE", PlayerPrefs.settings.value.xrayDisplayMode)

      // StreamLens
      assertEquals(setOf("4K", "1080p"), StreamPrefs.allowedQualities())
      assertEquals(6, StreamPrefs.maxPerQuality())
      assertEquals(StreamSortOrder.SEEDERS, StreamPrefs.sortOrder())

      // Providers
      assertEquals(setOf("Dubbindo"), ProviderPrefs.disabledNames())
      assertFalse(ProviderPrefs.isEnabledByName("Dubbindo"))
      assertTrue(ProviderPrefs.isEnabledByName("Other"))

      // Onboarding gate
      assertTrue(OnboardingPrefs.isCompleted.value)

      // Cast
      assertEquals(
        "phone-restored",
        context.getSharedPreferences("cinera_cast", Context.MODE_PRIVATE).getString("phone_id", null)
      )
      val receivers = ReceiverStore(context).all()
      assertEquals(1, receivers.size)
      assertEquals("tv-1", receivers.single().id)
      assertEquals("pair-token", receivers.single().token)

      // The Settings subtitle preview reloads from cinera_prefs after restore.
      val subtitle = SubtitleStyle.load(
        context.getSharedPreferences("cinera_prefs", Context.MODE_PRIVATE)
      )
      assertEquals(SubtitleColorOption.YELLOW, subtitle.color)
      assertEquals(SubtitleSizeOption.XLARGE, subtitle.size)
      assertEquals(SubtitleBackgroundOption.SOLID, subtitle.background)

      // Kids Mode and Simkl were never in the backup and stay on their own values.
      assertTrue(KidsModePrefs.isEnabled)
      assertTrue(KidsModePrefs.hasPin)
      assertTrue(KidsModePrefs.settings.value.startInKidsMode)
      assertEquals("client-sentinel", SimklPrefs.settings.value.clientId)
      assertEquals("simkl-access-sentinel", SimklPrefs.settings.value.accessToken)
      assertEquals("simkl-refresh-sentinel", SimklPrefs.settings.value.refreshToken)
      assertEquals("Sentinel", SimklPrefs.settings.value.accountName)
      assertFalse(SimklPrefs.settings.value.autoSyncEnabled)
    } finally {
      database.close()
    }
  }

  private fun restoredSnapshot(): BackupSnapshot = BackupSnapshot(
    appVersion = "261225-0022",
    exportedAt = "2026-12-11T14:40:00Z",
    exportedAtMs = 1_797_000_000_000L,
    prefs = mapOf(
      "cinera_prefs" to mapOf(
        "player_subtitle_color" to BackupPrefValue.Str("YELLOW"),
        "player_subtitle_size" to BackupPrefValue.Str("XLARGE"),
        "player_subtitle_background" to BackupPrefValue.Str("SOLID")
      ),
      "cinera_theme_prefs" to mapOf(
        "theme_mode" to BackupPrefValue.Str("LIGHT"),
        "theme_palette" to BackupPrefValue.Str("EMERALD"),
        "dynamic_color" to BackupPrefValue.Bool(true)
      ),
      "cinera_home_prefs" to mapOf(
        "hero_mode" to BackupPrefValue.Str("RANDOM"),
        "show_trending" to BackupPrefValue.Bool(false),
        "show_kids" to BackupPrefValue.Bool(false)
      ),
      "cinera_player_prefs" to mapOf(
        "default_audio_language" to BackupPrefValue.Str("JAPANESE"),
        "default_subtitle_language" to BackupPrefValue.Str("ENGLISH"),
        "show_buffer_info" to BackupPrefValue.Bool(false),
        "xray_display_mode" to BackupPrefValue.Str("ON_PAUSE")
      ),
      "cinera_stream_prefs" to mapOf(
        "allowed_qualities" to BackupPrefValue.StringSet(setOf("4K", "1080p")),
        "max_per_quality" to BackupPrefValue.IntValue(6),
        "sort_order" to BackupPrefValue.Str("SEEDERS"),
        "quality_migration_v2_done" to BackupPrefValue.Bool(true)
      ),
      "cinera_providers" to mapOf(
        "disabled_providers" to BackupPrefValue.StringSet(setOf("Dubbindo"))
      ),
      "cinera_cast" to mapOf("phone_id" to BackupPrefValue.Str("phone-restored")),
      "cinera_cast_receivers" to mapOf(
        "receivers" to BackupPrefValue.Str(
          "[{\"id\":\"tv-1\",\"name\":\"Living Room TV\",\"host\":\"192.168.1.5\"," +
            "\"port\":8080,\"token\":\"pair-token\",\"lastSeenAtMs\":123}]"
        )
      ),
      "cinera_onboarding_prefs" to mapOf(
        "onboarding_completed_v1" to BackupPrefValue.Bool(true)
      )
    ),
    database = BackupDatabase()
  )

  private fun seedCurrentDeviceState(context: Context) {
    write(context, "cinera_prefs") {
      putString("player_subtitle_color", "WHITE")
      putString("player_subtitle_size", "SMALL")
      putString("player_subtitle_background", "NONE")
    }
    write(context, "cinera_theme_prefs") {
      putString("theme_mode", "DARK")
      putString("theme_palette", "MIDNIGHT")
      putBoolean("dynamic_color", false)
    }
    write(context, "cinera_home_prefs") {
      putString("hero_mode", "TRENDING")
      putBoolean("show_trending", true)
      putBoolean("show_kids", true)
    }
    write(context, "cinera_player_prefs") {
      putString("default_audio_language", "AUTO")
      putString("default_subtitle_language", "OFF")
      putBoolean("show_buffer_info", true)
      putString("xray_display_mode", "WITH_CONTROLS")
    }
    write(context, "cinera_stream_prefs") {
      putStringSet("allowed_qualities", setOf("720p"))
      putInt("max_per_quality", 1)
      putString("sort_order", "QUALITY")
      putBoolean("quality_migration_v2_done", true)
    }
    write(context, "cinera_providers") {
      putStringSet("disabled_providers", setOf("Other"))
    }
    write(context, "cinera_cast") { putString("phone_id", "phone-current") }
    write(context, "cinera_cast_receivers") { putString("receivers", "[]") }
    write(context, "cinera_onboarding_prefs") { putBoolean("onboarding_completed_v1", false) }
  }

  private fun seedSensitiveState(context: Context) {
    write(context, "cinera_kids_mode") {
      putBoolean("enabled", true)
      putString("pin_hash", "kids-pin-hash-sentinel")
      putBoolean("start_in_kids_mode", true)
    }
    write(context, "cinera_simkl_prefs") {
      putString("simkl_client_id", "client-sentinel")
      putString("simkl_access_token", "simkl-access-sentinel")
      putString("simkl_refresh_token", "simkl-refresh-sentinel")
      putString("simkl_account_name", "Sentinel")
      putBoolean("simkl_auto_sync", false)
    }
  }

  private fun write(
    context: Context,
    file: String,
    block: SharedPreferences.Editor.() -> Unit
  ) {
    context.getSharedPreferences(file, Context.MODE_PRIVATE).edit().apply(block).commit()
  }

  private fun clearPrefs(context: Context) {
    for (file in BACKUP_PREFS_FILES + BACKUP_EXCLUDED_PREFS_FILES) {
      context.getSharedPreferences(file, Context.MODE_PRIVATE).edit().clear().commit()
    }
  }
}
