package io.github.askairt.cineratv.di

import android.content.Context
import io.github.askairt.cineratv.data.local.CineraDatabase
import io.github.askairt.cineratv.data.network.StremioProtocolClient
import io.github.askairt.cineratv.data.provider.CloudStreamHost
import io.github.askairt.cineratv.data.provider.ProviderPrefs
import io.github.askairt.cineratv.data.repository.CineraRepository
import io.github.askairt.cineratv.data.stream.StreamPrefs
import io.github.askairt.cineratv.player.TorrentStreamEngine

class AppContainer(context: Context) {
  val appContext: Context = context.applicationContext

  init {
    // CloudStream extensions resolve an application context from a global, and
    // the Sources screen has toggles that need one before any screen is shown.
    CloudStreamHost.boot(appContext)
    ProviderPrefs.attach(appContext)
    StreamPrefs.attach(appContext)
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
}
