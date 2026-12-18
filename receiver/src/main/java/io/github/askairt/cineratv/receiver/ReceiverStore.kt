package io.github.askairt.cineratv.receiver

import android.content.Context
import java.util.UUID

/** Receiver identity and the single phone pairing this TV keeps. */
class ReceiverStore(context: Context) : ReceiverIdentity {
  private val prefs = context.applicationContext
    .getSharedPreferences("cinera_receiver", Context.MODE_PRIVATE)

  override val receiverId: String
    get() = prefs.getString(KEY_ID, null) ?: synchronized(this) {
      prefs.getString(KEY_ID, null) ?: UUID.randomUUID().toString().also {
        prefs.edit().putString(KEY_ID, it).apply()
      }
    }

  override val pairedToken: String?
    get() = prefs.getString(KEY_TOKEN, null)?.takeIf { it.isNotBlank() }

  override val pairedName: String?
    get() = prefs.getString(KEY_NAME, null)?.takeIf { it.isNotBlank() }

  override fun savePairing(token: String, phoneName: String) {
    prefs.edit()
      .putString(KEY_TOKEN, token)
      .putString(KEY_NAME, phoneName)
      .apply()
  }

  override fun clearPairing() {
    prefs.edit().remove(KEY_TOKEN).remove(KEY_NAME).apply()
  }

  private companion object {
    const val KEY_ID = "receiver_id"
    const val KEY_TOKEN = "paired_token"
    const val KEY_NAME = "paired_phone_name"
  }
}
