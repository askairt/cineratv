@file:OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)

package io.github.askairt.cineratv.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.askairt.cineratv.data.settings.KidsModePrefs
import io.github.askairt.cineratv.ui.components.CinemaChip
import io.github.askairt.cineratv.ui.components.TvActionButton
import io.github.askairt.cineratv.ui.theme.CinemaSurfaceHigh
import io.github.askairt.cineratv.ui.theme.ProjectorAmber

private enum class KidsPinDialogMode {
  VERIFY,
  SET,
  CHANGE
}

/** Compact notice shown on Home and Discover while Kids Mode is active. */
@Composable
fun KidsModeExitBanner(
  text: String,
  tagPrefix: String,
  modifier: Modifier = Modifier
) {
  var showDialog by remember { mutableStateOf(false) }
  Surface(
    modifier = modifier
      .fillMaxWidth()
      .padding(horizontal = 12.dp, vertical = 4.dp)
      .testTag("${tagPrefix}_kids_banner"),
    shape = RoundedCornerShape(12.dp),
    color = CinemaSurfaceHigh,
    border = BorderStroke(1.dp, ProjectorAmber.copy(alpha = 0.4f))
  ) {
    Row(
      modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
      Icon(
        imageVector = Icons.Filled.Lock,
        contentDescription = null,
        tint = ProjectorAmber,
        modifier = Modifier.size(18.dp)
      )
      Text(
        text = text,
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurface,
        modifier = Modifier.weight(1f)
      )
      TvActionButton(
        label = "Exit",
        onClick = { showDialog = true },
        primary = false,
        tag = "${tagPrefix}_kids_exit"
      )
    }
  }
  if (showDialog) {
    KidsPinDialog(
      mode = KidsPinDialogMode.VERIFY,
      onDismiss = { showDialog = false },
      onVerified = { showDialog = false }
    )
  }
}

/**
 * Settings → Kids Mode. Enabling requires a 4-digit PIN; disabling, changing
 * the PIN and starting in Kids Mode all go through the PIN dialog.
 */
@Composable
fun KidsModeSettingsCard() {
  val settings by KidsModePrefs.settings.collectAsStateWithLifecycle()
  var dialogMode by remember { mutableStateOf<KidsPinDialogMode?>(null) }
  var enableAfterSet by remember { mutableStateOf(false) }
  var startAfterSet by remember { mutableStateOf(false) }

  SettingsCard(title = "Kids Mode", tag = "settings_kids_mode_card") {
    Row(
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
      Icon(
        imageVector = Icons.Filled.Lock,
        contentDescription = null,
        tint = ProjectorAmber,
        modifier = Modifier.size(22.dp)
      )
      Column(modifier = Modifier.weight(1f)) {
        Text(
          text = if (settings.enabled) "Kids Mode is on" else "Kids Mode is off",
          style = MaterialTheme.typography.titleMedium,
          color = MaterialTheme.colorScheme.onSurface
        )
        Text(
          text = if (settings.enabled) {
            "Home shows only the Kids shelf. Discover and search return Family & Animation only."
          } else {
            "Restrict Home, Discover and search to Family & Animation. Leaving Kids Mode requires a 4-digit PIN."
          },
          style = MaterialTheme.typography.bodySmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant
        )
      }
    }

    if (settings.enabled) {
      FlowRow(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
      ) {
        TvActionButton(
          label = "Exit Kids Mode",
          onClick = { dialogMode = KidsPinDialogMode.VERIFY },
          primary = false,
          tag = "kids_mode_exit"
        )
        TvActionButton(
          label = "Change PIN",
          onClick = { dialogMode = KidsPinDialogMode.CHANGE },
          primary = false,
          tag = "kids_mode_change_pin"
        )
      }
    } else {
      FlowRow(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
      ) {
        TvActionButton(
          label = if (settings.hasPin) "Enable Kids Mode" else "Set PIN & Enable",
          onClick = {
            if (settings.hasPin) {
              KidsModePrefs.setEnabled(true)
            } else {
              enableAfterSet = true
              startAfterSet = false
              dialogMode = KidsPinDialogMode.SET
            }
          },
          primary = true,
          tag = "kids_mode_enable"
        )
        if (settings.hasPin) {
          TvActionButton(
            label = "Change PIN",
            onClick = { dialogMode = KidsPinDialogMode.CHANGE },
            primary = false,
            tag = "kids_mode_change_pin"
          )
        }
      }
    }

    FlowRow(
      horizontalArrangement = Arrangement.spacedBy(8.dp),
      verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
      CinemaChip(
        label = "Start in Kids Mode",
        selected = settings.startInKidsMode,
        onClick = {
          if (settings.startInKidsMode) {
            KidsModePrefs.setStartInKidsMode(false)
          } else if (settings.hasPin) {
            KidsModePrefs.setStartInKidsMode(true)
          } else {
            enableAfterSet = false
            startAfterSet = true
            dialogMode = KidsPinDialogMode.SET
          }
        },
        tag = "kids_mode_start_toggle",
        compact = true
      )
    }

    Text(
      text = "While enabled: Home shows only the Kids shelf; Discover and search return only Family/Animation titles; Library, Add-ons and CS3 provider browsing are hidden. Forgetting the PIN requires clearing app data.",
      style = MaterialTheme.typography.bodySmall,
      color = MaterialTheme.colorScheme.onSurfaceVariant
    )
  }

  dialogMode?.let { mode ->
    KidsPinDialog(
      mode = mode,
      onDismiss = {
        dialogMode = null
        enableAfterSet = false
        startAfterSet = false
      },
      onVerified = { dialogMode = null },
      onSet = {
        if (enableAfterSet) KidsModePrefs.setEnabled(true)
        if (startAfterSet) KidsModePrefs.setStartInKidsMode(true)
        dialogMode = null
        enableAfterSet = false
        startAfterSet = false
      }
    )
  }
}

@Composable
private fun KidsPinDialog(
  mode: KidsPinDialogMode,
  onDismiss: () -> Unit,
  onVerified: () -> Unit = {},
  onSet: (String) -> Unit = {}
) {
  var current by remember { mutableStateOf("") }
  var newPin by remember { mutableStateOf("") }
  var confirmPin by remember { mutableStateOf("") }
  var error by remember { mutableStateOf<String?>(null) }
  AlertDialog(
    onDismissRequest = onDismiss,
    title = {
      Text(
        text = when (mode) {
          KidsPinDialogMode.VERIFY -> "Exit Kids Mode"
          KidsPinDialogMode.SET -> "Set Kids Mode PIN"
          KidsPinDialogMode.CHANGE -> "Change Kids Mode PIN"
        }
      )
    },
    text = {
      Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        if (mode != KidsPinDialogMode.SET) {
          OutlinedTextField(
            value = current,
            onValueChange = {
              current = it.filter { ch -> ch.isDigit() }.take(KidsModePrefs.PIN_LENGTH)
              error = null
            },
            label = { Text("Current PIN") },
            singleLine = true,
            visualTransformation = PasswordVisualTransformation(),
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
            modifier = Modifier.testTag("kids_pin_current")
          )
        }
        if (mode != KidsPinDialogMode.VERIFY) {
          OutlinedTextField(
            value = newPin,
            onValueChange = {
              newPin = it.filter { ch -> ch.isDigit() }.take(KidsModePrefs.PIN_LENGTH)
              error = null
            },
            label = { Text("New PIN") },
            singleLine = true,
            visualTransformation = PasswordVisualTransformation(),
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
            modifier = Modifier.testTag("kids_pin_new")
          )
          OutlinedTextField(
            value = confirmPin,
            onValueChange = {
              confirmPin = it.filter { ch -> ch.isDigit() }.take(KidsModePrefs.PIN_LENGTH)
              error = null
            },
            label = { Text("Confirm PIN") },
            singleLine = true,
            visualTransformation = PasswordVisualTransformation(),
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
            modifier = Modifier.testTag("kids_pin_confirm")
          )
        }
        Text(
          text = "PIN must be ${KidsModePrefs.PIN_LENGTH} digits.",
          style = MaterialTheme.typography.bodySmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        error?.let {
          Text(
            text = it,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.error
          )
        }
      }
    },
    confirmButton = {
      TextButton(
        onClick = {
          when (mode) {
            KidsPinDialogMode.VERIFY -> {
              if (KidsModePrefs.verifyPin(current)) {
                KidsModePrefs.setEnabled(false)
                onVerified()
              } else {
                error = "Incorrect PIN"
              }
            }
            KidsPinDialogMode.SET -> {
              when {
                newPin.length != KidsModePrefs.PIN_LENGTH -> error = "PIN must be 4 digits"
                newPin != confirmPin -> error = "PINs do not match"
                KidsModePrefs.setPin(newPin) -> onSet(newPin)
                else -> error = "Could not save PIN"
              }
            }
            KidsPinDialogMode.CHANGE -> {
              when {
                !KidsModePrefs.verifyPin(current) -> error = "Incorrect current PIN"
                newPin.length != KidsModePrefs.PIN_LENGTH -> error = "PIN must be 4 digits"
                newPin != confirmPin -> error = "PINs do not match"
                KidsModePrefs.setPin(newPin) -> onSet(newPin)
                else -> error = "Could not save PIN"
              }
            }
          }
        },
        modifier = Modifier.testTag("kids_pin_submit")
      ) {
        Text(if (mode == KidsPinDialogMode.VERIFY) "Unlock" else "Save")
      }
    },
    dismissButton = {
      TextButton(onClick = onDismiss) { Text("Cancel") }
    }
  )
}
