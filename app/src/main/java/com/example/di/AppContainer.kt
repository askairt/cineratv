package com.example.di

import android.content.Context
import com.example.data.local.CineraDatabase
import com.example.data.network.StremioProtocolClient
import com.example.data.repository.CineraRepository
import com.example.player.TorrentStreamEngine

class AppContainer(context: Context) {
  private val appContext = context.applicationContext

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
