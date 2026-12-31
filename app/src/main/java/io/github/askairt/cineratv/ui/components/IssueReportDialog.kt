package io.github.askairt.cineratv.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.BugReport
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import io.github.askairt.cineratv.data.diagnostics.DiagnosticReport
import io.github.askairt.cineratv.ui.theme.CinemaSurface
import io.github.askairt.cineratv.ui.theme.CinemaSurfaceHigh
import io.github.askairt.cineratv.ui.theme.JetBrainsMonoFontFamily
import io.github.askairt.cineratv.ui.theme.ProjectorAmber
import io.github.askairt.cineratv.ui.theme.StreamReadyEmerald

/**
 * Bug report dialog that collects device/crash/logcat diagnostics and opens a
 * prefilled GitHub issue (with Copy / Share log fallbacks for TV boxes).
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun IssueReportDialog(
  initialTitle: String = "",
  initialDescription: String = "",
  onDismiss: () -> Unit,
  collectReport: suspend () -> DiagnosticReport,
  onOpenGitHub: (title: String, description: String, includeLogs: Boolean, report: DiagnosticReport?) -> String,
  onCopyLog: (DiagnosticReport) -> String,
  onShareLog: (DiagnosticReport) -> String
) {
  var title by remember { mutableStateOf(initialTitle) }
  var description by remember { mutableStateOf(initialDescription) }
  var includeLogs by remember { mutableStateOf(true) }
  var report by remember { mutableStateOf<DiagnosticReport?>(null) }
  var isCollecting by remember { mutableStateOf(true) }
  var statusMessage by remember { mutableStateOf<String?>(null) }

  LaunchedEffect(Unit) {
    isCollecting = true
    report = runCatching { collectReport() }.getOrNull()
    isCollecting = false
  }

  Dialog(
    onDismissRequest = onDismiss,
    properties = DialogProperties(usePlatformDefaultWidth = false)
  ) {
    Surface(
      modifier = Modifier
        .widthIn(max = 620.dp)
        .fillMaxWidth(0.94f)
        .testTag("issue_report_dialog"),
      shape = RoundedCornerShape(18.dp),
      color = CinemaSurface,
      border = BorderStroke(1.5.dp, ProjectorAmber)
    ) {
      Column(
        modifier = Modifier
          .verticalScroll(rememberScrollState())
          .padding(24.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
      ) {
        Row(
          modifier = Modifier.fillMaxWidth(),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
          Icon(
            imageVector = Icons.Filled.BugReport,
            contentDescription = null,
            tint = ProjectorAmber,
            modifier = Modifier.size(26.dp)
          )
          Column(modifier = Modifier.weight(1f)) {
            Text(
              text = "Report an Issue",
              style = MaterialTheme.typography.headlineSmall,
              color = MaterialTheme.colorScheme.onSurface
            )
            Text(
              text = "Opens GitHub with device info & logs prefilled.",
              style = MaterialTheme.typography.bodySmall,
              color = MaterialTheme.colorScheme.onSurfaceVariant
            )
          }
        }

        OutlinedTextField(
          value = title,
          onValueChange = { title = it },
          label = { Text("Title") },
          placeholder = { Text("Short summary (optional)") },
          singleLine = true,
          modifier = Modifier
            .fillMaxWidth()
            .testTag("issue_report_title")
        )

        OutlinedTextField(
          value = description,
          onValueChange = { description = it },
          label = { Text("Description") },
          placeholder = { Text("What happened? Steps to reproduce…") },
          minLines = 3,
          maxLines = 5,
          modifier = Modifier
            .fillMaxWidth()
            .testTag("issue_report_description")
        )

        Row(
          modifier = Modifier.fillMaxWidth(),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.SpaceBetween
        ) {
          Text(
            text = "Include device info & logs",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurface
          )
          Switch(
            checked = includeLogs,
            onCheckedChange = { includeLogs = it },
            modifier = Modifier.testTag("issue_report_include_logs")
          )
        }

        if (includeLogs) {
          Surface(
            modifier = Modifier
              .fillMaxWidth()
              .heightIn(min = 72.dp, max = 180.dp)
              .testTag("issue_report_log_preview"),
            shape = RoundedCornerShape(10.dp),
            color = CinemaSurfaceHigh
          ) {
            val previewText = when {
              isCollecting -> "Collecting logs…"
              report != null -> report!!.fullText
              else -> "Unable to collect logs."
            }
            Text(
              text = previewText,
              style = MaterialTheme.typography.bodySmall,
              fontFamily = JetBrainsMonoFontFamily,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
              modifier = Modifier
                .verticalScroll(rememberScrollState())
                .padding(12.dp)
            )
          }
        }

        if (!statusMessage.isNullOrBlank()) {
          Text(
            text = statusMessage.orEmpty(),
            style = MaterialTheme.typography.bodySmall,
            color = StreamReadyEmerald,
            modifier = Modifier.testTag("issue_report_status")
          )
        }

        FlowRow(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.spacedBy(10.dp, Alignment.End),
          verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
          TvActionButton(
            label = "Close",
            onClick = onDismiss,
            primary = false,
            tag = "issue_report_close"
          )
          report?.let { currentReport ->
            TvActionButton(
              label = "Copy Log",
              icon = Icons.Filled.ContentCopy,
              onClick = { statusMessage = onCopyLog(currentReport) },
              primary = false,
              tag = "issue_report_copy_log"
            )
            TvActionButton(
              label = "Share Log",
              icon = Icons.Filled.Share,
              onClick = { statusMessage = onShareLog(currentReport) },
              primary = false,
              tag = "issue_report_share_log"
            )
          }
          TvActionButton(
            label = "Open GitHub Issue",
            icon = Icons.AutoMirrored.Filled.OpenInNew,
            onClick = {
              statusMessage = onOpenGitHub(title, description, includeLogs, report)
            },
            primary = true,
            tag = "issue_report_open_github"
          )
        }
      }
    }
  }
}
