package com.wavora.app.expect

import multiplatform.network.cmptoast.showToast
import java.awt.Desktop
import java.awt.Toolkit
import java.awt.datatransfer.Clipboard
import java.awt.datatransfer.StringSelection
import java.net.URI

actual fun openUrl(url: String) {
    if (Desktop.isDesktopSupported() && Desktop.getDesktop().isSupported(Desktop.Action.BROWSE)) {
        Desktop.getDesktop().browse(URI(url))
    }
}

actual fun shareUrl(
    title: String,
    url: String,
) {
    val stringSelection = StringSelection(url)
    val clipboard: Clipboard = Toolkit.getDefaultToolkit().systemClipboard
    clipboard.setContents(stringSelection, null)
    showToast("Copied to clipboard")
}

// Desktop ya tiene acceso directo al log en disco (AuditFileLogWriter,
// %LOCALAPPDATA%/Wavora/logs) - no hace falta un share sheet acá, solo abrir
// esa carpeta en el explorador de archivos. shareLogs() en Android es el que
// resuelve el caso real que motivó esto: pedirle un log a un usuario de la
// app que no tiene ni ADB ni PC.
actual fun shareLogs(): Boolean {
    if (!Desktop.isDesktopSupported() || !Desktop.getDesktop().isSupported(Desktop.Action.OPEN)) return false
    return try {
        // Write a sanitized copy next to the raw logs and open that folder, so the user can drag the
        // "report-" file into the GitHub issue. Cookies, tokens, links, emails, IPs and user names are removed.
        val logDir = com.wavora.app.diagnostics.AuditFileLogWriter.logDir
        val latest =
            logDir
                .listFiles { f -> f.isFile && f.name.startsWith("wavora-") && f.name.endsWith(".log") }
                ?.maxByOrNull { it.lastModified() }
        if (latest != null && latest.length() > 0L) {
            val tail =
                java.io.RandomAccessFile(latest, "r").use { raf ->
                    val length = raf.length()
                    val start = maxOf(0L, length - 2L * 1024 * 1024)
                    raf.seek(start)
                    val buffer = ByteArray((length - start).toInt())
                    raf.readFully(buffer)
                    val text = String(buffer, Charsets.UTF_8)
                    if (start > 0) text.substringAfter('\n', text) else text
                }
            java.io.File(logDir, "report-wavora-diagnostic-log.txt")
                .writeText(com.wavora.app.report.LogSanitizer.sanitizeForSharing(tail))
        }
        Desktop.getDesktop().open(logDir)
        true
    } catch (e: Exception) {
        false
    }
}