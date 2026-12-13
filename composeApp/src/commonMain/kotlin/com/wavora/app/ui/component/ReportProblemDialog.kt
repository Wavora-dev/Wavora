package com.wavora.app.ui.component

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.unit.dp
import com.wavora.app.expect.shareLogs
import com.wavora.app.report.ReportProblem
import com.wavora.app.report.platformEnvironmentInfo
import com.wavora.app.ui.theme.LocalAppTypography
import com.wavora.app.utils.VersionManager
import multiplatform.network.cmptoast.ToastGravity
import multiplatform.network.cmptoast.showToast
import org.jetbrains.compose.resources.stringResource
import wavora.composeapp.generated.resources.Res
import wavora.composeapp.generated.resources.close
import wavora.composeapp.generated.resources.report_problem_message
import wavora.composeapp.generated.resources.report_problem_open_issue
import wavora.composeapp.generated.resources.report_problem_prepare_log
import wavora.composeapp.generated.resources.report_problem_privacy
import wavora.composeapp.generated.resources.report_problem_title
import wavora.composeapp.generated.resources.share_diagnostic_logs_failed

/**
 * "Report a problem": opens a pre-filled GitHub issue (app version + device) and prepares a sanitized copy of
 * this session's diagnostic log for the user to attach to it. GitHub cannot receive attachments through a
 * link, so attaching the file is a manual step the dialog explains.
 */
@Composable
fun ReportProblemDialog(onDismiss: () -> Unit) {
    val uriHandler = LocalUriHandler.current
    val logUnavailable = stringResource(Res.string.share_diagnostic_logs_failed)
    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                text = stringResource(Res.string.report_problem_title),
                style = LocalAppTypography.current.titleSmall,
            )
        },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Text(
                    text = stringResource(Res.string.report_problem_message),
                    style = LocalAppTypography.current.bodyMedium,
                )
                Text(
                    text = stringResource(Res.string.report_problem_privacy),
                    style = LocalAppTypography.current.bodySmall,
                )
                TextButton(
                    onClick = {
                        if (!shareLogs()) showToast(logUnavailable, ToastGravity.Bottom)
                    },
                ) {
                    Text(text = stringResource(Res.string.report_problem_prepare_log))
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = {
                    uriHandler.openUri(
                        ReportProblem.buildIssueUrl(
                            appVersion = VersionManager.getVersionName(),
                            environment = platformEnvironmentInfo(),
                        ),
                    )
                },
            ) {
                Text(text = stringResource(Res.string.report_problem_open_issue))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(text = stringResource(Res.string.close))
            }
        },
    )
}
