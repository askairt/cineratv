package io.github.askairt.cineratv.receiver

/** The small slice of receiver state the control server needs. */
interface ReceiverIdentity {
  val receiverId: String
  val pairedToken: String?
  val pairedName: String?
  fun savePairing(token: String, phoneName: String)
  fun clearPairing()
}
