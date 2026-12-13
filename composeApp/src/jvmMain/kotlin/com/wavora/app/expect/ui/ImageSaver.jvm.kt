package com.wavora.app.expect.ui

import androidx.compose.runtime.Composable
import java.io.File

@Composable
actual fun rememberImageSaver(onDone: (Boolean) -> Unit): (fileName: String, bytes: ByteArray) -> Unit =
    { fileName, bytes ->
        val home = File(System.getProperty("user.home"))
        val folder = File(home, "Pictures").takeIf { it.isDirectory } ?: home
        onDone(runCatching { File(folder, fileName).writeBytes(bytes) }.isSuccess)
    }
