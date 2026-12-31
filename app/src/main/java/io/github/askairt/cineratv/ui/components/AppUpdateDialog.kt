package io.github.askairt.cineratv.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.SystemUpdate
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import io.github.askairt.cineratv.data.update.UpdateInfo
import io.github.askairt.cineratv.ui.theme.CinemaSurface
import io.github.askairt.cineratv.ui.theme.CinemaSurfaceHigh
import io.github.askairt.cineratv.ui.theme.ProjectorAmber
import io.github.askairt.cineratv.ui.theme.StreamReadyEmerald

/**
 * In-app release update dialog with a scrollable changelog.
 *
 * When [isForced] is true (or while downloading), dismissal via Back, outside
 * taps, or a "Later" action is blocked so the user must install the update.
 */
@Composable
fun AppUpdateDialog(
  info: UpdateInfo,
  currentVersion: String,
  isForced: Boolean,
  isDownloading: Boolean,
  bytesDone: Long,
  bytesTotal: Long,
  readyToInstall: Boolean,
  statusMessage: String?,
  isError: Boolean,
  onUpdateNow: () -> Unit,
  onInstallNow: () -> Unit,
  onLater: () -> Unit
) {
  val canDismiss = !isForced && !isDownloading
  val primaryFocusRequester = remember { FocusRequester() }

  LaunchedEffect(readyToInstall, isDownloading) {
    if (!isDownloading) {
      runCatching { primaryFocusRequester.requestFocus() }
    }
  }

  Dialog(
    onDismissRequest = { if (canDismiss) onLater() },
    properties = DialogProperties(
      dismissOnBackPress = canDismiss,
      dismissOnClickOutside = canDismiss,
      usePlatformDefaultWidth = false
    )
  ) {
    Surface(
      modifier = Modifier
        .widthIn(max = 560.dp)
        .fillMaxWidth(0.92f)
        .testTag("update_dialog"),
      shape = RoundedCornerShape(18.dp),
      color = CinemaSurface,
      border = BorderStroke(
        1.5.dp,
        if (isForced) MaterialTheme.colorScheme.error else ProjectorAmber
      )
    ) {
      Column(
        modifier = Modifier.padding(24.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
      ) {
        Row(
          modifier = Modifier.fillMaxWidth(),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
          Icon(
            imageVector = Icons.Filled.SystemUpdate,
            contentDescription = null,
            tint = if (isForced) MaterialTheme.colorScheme.error else ProjectorAmber,
            modifier = Modifier.size(28.dp)
          )
          Column(modifier = Modifier.weight(1f)) {
            Text(
              text = if (isForced) "Update Required" else "Update Available",
              style = MaterialTheme.typography.headlineSmall,
              color = MaterialTheme.colorScheme.onSurface
            )
            val sizeSuffix = if (info.apkSizeBytes > 0L) {
              " • ${formatBytes(info.apkSizeBytes)}"
            } else {
              ""
            }
            Text(
              text = "$currentVersion → ${info.version}$sizeSuffix",
              style = MaterialTheme.typography.bodySmall,
              color = MaterialTheme.colorScheme.onSurfaceVariant
            )
          }
        }

        if (isForced) {
          Text(
            text = "This update is required to continue using Cinera TV.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.error,
            modifier = Modifier.testTag("update_dialog_forced_notice")
          )
        }

        Text(
          text = "What's New",
          style = MaterialTheme.typography.titleMedium,
          color = MaterialTheme.colorScheme.onSurface
        )

        Surface(
          modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 72.dp, max = 240.dp)
            .testTag("update_dialog_changelog"),
          shape = RoundedCornerShape(10.dp),
          color = CinemaSurfaceHigh
        ) {
          Text(
            text = info.changelog.trim().ifBlank {
              "No changelog was published for this release."
            },
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier
              .verticalScroll(rememberScrollState())
              .padding(12.dp)
          )
        }

        if (isDownloading) {
          val fraction = if (bytesTotal > 0L) {
            (bytesDone.toFloat() / bytesTotal.toFloat()).coerceIn(0f, 1f)
          } else {
            0f
          }
          Column(
            modifier = Modifier
              .fillMaxWidth()
              .testTag("update_dialog_progress"),
            verticalArrangement = Arrangement.spacedBy(6.dp)
          ) {
            LinearProgressIndicator(
              progress = { fraction },
              modifier = Modifier.fillMaxWidth()
            )
            Text(
              text = "Downloading… ${(fraction * 100).toInt()}% " +
                "(${formatBytes(bytesDone)} / ${formatBytes(bytesTotal)})",
              style = MaterialTheme.typography.bodySmall,
              color = MaterialTheme.colorScheme.onSurfaceVariant
            )
          }
        }

        if (!statusMessage.isNullOrBlank()) {
          Text(
            text = statusMessage,
            style = MaterialTheme.typography.bodySmall,
            color = if (isError) MaterialTheme.colorScheme.error else StreamReadyEmerald,
            modifier = Modifier.testTag("update_dialog_status")
          )
        }

        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.spacedBy(12.dp, Alignment.End),
          verticalAlignment = Alignment.CenterVertically
        ) {
          Spacer(modifier = Modifier.weight(1f))
          if (canDismiss) {
            TvActionButton(
              label = "Later",
              onClick = onLater,
              primary = false,
              tag = "update_dialog_later"
            )
          }
          if (!isDownloading) {
            if (readyToInstall) {
              TvActionButton(
                label = "Install Update",
                icon = Icons.Filled.SystemUpdate,
                onClick = onInstallNow,
                primary = true,
                tag = "update_dialog_install",
                focusRequester = primaryFocusRequester
              )
            } else {
              TvActionButton(
                label = "Update Now",
                icon = Icons.Filled.Download,
                onClick = onUpdateNow,
                primary = true,
                tag = "update_dialog_update",
                focusRequester = primaryFocusRequester
              )
            }
          }
        }
      }
    }
  }
}
