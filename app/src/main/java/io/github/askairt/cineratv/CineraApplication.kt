package io.github.askairt.cineratv

import android.app.Application
import coil.ImageLoader
import coil.ImageLoaderFactory
import io.github.askairt.cineratv.di.AppContainer
import io.github.askairt.cineratv.data.network.TlsSupport
import okhttp3.OkHttpClient
import java.util.concurrent.TimeUnit

class CineraApplication : Application(), ImageLoaderFactory {

  val container: AppContainer by lazy { AppContainer(this) }

  override fun onCreate() {
    super.onCreate()
    CrashReporter.install(this)
    TlsSupport.init(this)
  }

  override fun newImageLoader(): ImageLoader {
    val client = TlsSupport.applyTo(
      OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(25, TimeUnit.SECONDS)
        .followRedirects(true)
    ).build()
    return ImageLoader.Builder(this)
      .okHttpClient(client)
      .crossfade(true)
      .build()
  }
}
