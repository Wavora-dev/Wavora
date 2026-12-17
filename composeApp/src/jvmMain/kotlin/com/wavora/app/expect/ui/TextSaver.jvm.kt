package com.wavora.app.expect.ui

import androidx.compose.runtime.Composable
import java.io.File

@Composable
actual fun rememberTextSaver(onDone: (Boolean) -> Unit): (fileName: String, text: String) -> Unit =
    { fileName, text ->
        val home = File(System.getProperty("user.home"))
        val folder = File(home, "Downloads").takeIf { it.isDirectory } ?: home
        // UTF-8 con BOM para que Excel respete los acentos.
        onDone(runCatching { File(folder, fileName).writeText("\uFEFF$text", Charsets.UTF_8) }.isSuccess)
    }
