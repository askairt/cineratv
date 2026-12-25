package io.github.askairt.cineratv.di

import android.content.Context
import io.github.askairt.cineratv.data.local.CineraDatabase
import io.github.askairt.cineratv.data.network.SimklClient
import io.github.askairt.cineratv.data.network.StremioProtocolClient
import io.github.askairt.cineratv.data.provider.CloudStreamHost
import io.github.askairt.cineratv.data.provider.ProviderHealthStore
import io.github.askairt.cineratv.data.provider.ProviderPrefs
import io.github.askairt.cineratv.data.repository.CineraRepository
import io.github.askairt.cineratv.data.settings.ThemePrefs
import io.github.askairt.cineratv.data.settings.HomePrefs
import io.github.askairt.cineratv.data.settings.KidsModePrefs
import io.github.askairt.cineratv.data.settings.OnboardingPrefs
import io.github.askairt.cineratv.data.settings.PlayerPrefs
import io.github.askairt.cineratv.data.settings.SimklPrefs
import io.github.askairt.cineratv.data.stream.StreamPrefs
import io.github.askairt.cineratv.data.sync.SimklSyncManager
import io.github.askairt.cineratv.player.TorrentStreamEngine
import io.github.askairt.cineratv.cast.CastController

class AppContainer(context: Context) {
  val appContext: Context = context.applicationContext

  init {
    // CloudStream extensions resolve an application context from a global, and
    // the Sources screen has toggles that need one before any screen is shown.
    CloudStreamHost.boot(appContext)
    ProviderPrefs.attach(appContext)
    ProviderHealthStore.attach(appContext)
    StreamPrefs.attach(appContext)
    // Loaded before the first composition so the saved palette/mode is applied
    // without a flash of the default dark theme.
    ThemePrefs.attach(appContext)
    HomePrefs.attach(appContext)
    KidsModePrefs.attach(appContext)
    PlayerPrefs.attach(appContext)
    OnboardingPrefs.attach(appContext)
    SimklPrefs.attach(appContext)
  }

  val database: CineraDatabase by lazy { CineraDatabase.getInstance(appContext) }
  val protocolClient: StremioProtocolClient by lazy { StremioProtocolClient() }

  val repository: CineraRepository by lazy {
    CineraRepository(
      protocolClient = protocolClient,
      libraryDao = database.libraryDao(),
      historyDao = database.watchHistoryDao(),
      addonDao = database.addonDao(),
      recentStreamDao = database.recentStreamDao()
    )
  }

  val torrentEngine: TorrentStreamEngine by lazy {
    TorrentStreamEngine(appContext)
  }

  val castController: CastController by lazy {
    CastController(appContext, repository)
  }

  val simklClient: SimklClient by lazy { SimklClient() }

  val simklSyncManager: SimklSyncManager by lazy {
    SimklSyncManager(repository, simklClient)
  }

  /**
   * Re-reads every SharedPreferences-backed setting after a backup restore.
   *
   * Room flows refresh themselves when a transaction commits; the preference
   * singletons are plain objects/StateFlows that only re-read on attach, so
   * Theme, Home, Player, StreamLens, provider toggles and the onboarding gate
   * need this to repaint with the restored values. Kids Mode and Simkl are
   * reattached from their untouched files, so their state does not change.
   */
  fun reloadAfterRestore() {
    ProviderPrefs.attach(appContext)
    StreamPrefs.attach(appContext)
    ThemePrefs.attach(appContext)
    HomePrefs.attach(appContext)
    KidsModePrefs.attach(appContext)
    PlayerPrefs.attach(appContext)
    OnboardingPrefs.attach(appContext)
    SimklPrefs.attach(appContext)
  }
}
