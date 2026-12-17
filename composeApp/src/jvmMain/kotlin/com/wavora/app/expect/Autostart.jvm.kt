package com.wavora.app.expect

import java.util.concurrent.TimeUnit

private const val RUN_KEY = "HKCU\\Software\\Microsoft\\Windows\\CurrentVersion\\Run"
private const val VALUE = "Wavora"

private fun installedExe(): String? =
    ProcessHandle
        .current()
        .info()
        .command()
        .orElse(null)
        ?.takeIf { it.endsWith(".exe", ignoreCase = true) && !it.contains("java", ignoreCase = true) }

private fun reg(vararg args: String): Pair<Int, String> =
    runCatching {
        val process = ProcessBuilder(listOf("reg") + args).redirectErrorStream(true).start()
        val output = process.inputStream.bufferedReader().readText()
        process.waitFor(10, TimeUnit.SECONDS)
        process.exitValue() to output
    }.getOrDefault(-1 to "")

actual fun isAutostartSupported(): Boolean = System.getProperty("os.name").orEmpty().startsWith("Windows") && installedExe() != null

actual fun isAutostartEnabled(): Boolean = isAutostartSupported() && reg("query", RUN_KEY, "/v", VALUE).first == 0

actual fun setAutostart(enabled: Boolean) {
    if (enabled) {
        val exe = installedExe() ?: return
        reg("add", RUN_KEY, "/v", VALUE, "/t", "REG_SZ", "/d", "\"$exe\" --minimized", "/f")
    } else {
        reg("delete", RUN_KEY, "/v", VALUE, "/f")
    }
}
