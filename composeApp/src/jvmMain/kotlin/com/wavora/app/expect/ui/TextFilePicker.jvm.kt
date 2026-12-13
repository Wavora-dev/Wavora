package com.wavora.app.expect.ui

import androidx.compose.runtime.Composable
import java.awt.FileDialog
import java.awt.Frame
import java.io.File

@Composable
actual fun rememberTextFilePicker(onText: (String) -> Unit): () -> Unit =
    {
        val dialog = FileDialog(null as Frame?, "CSV", FileDialog.LOAD)
        dialog.isVisible = true
        val name = dialog.file
        if (name != null) {
            runCatching { File(dialog.directory, name).readText() }.getOrNull()?.let(onText)
        }
    }
