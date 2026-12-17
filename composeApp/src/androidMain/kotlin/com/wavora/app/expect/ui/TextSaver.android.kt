package com.wavora.app.expect.ui

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext

@Composable
actual fun rememberTextSaver(onDone: (Boolean) -> Unit): (fileName: String, text: String) -> Unit {
    val context = LocalContext.current
    var pending by remember { mutableStateOf<String?>(null) }
    val launcher =
        rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("text/csv")) { uri ->
            val text = pending
            pending = null
            if (uri != null && text != null) {
                onDone(
                    runCatching {
                        checkNotNull(context.contentResolver.openOutputStream(uri)).use { it.write(("\uFEFF" + text).toByteArray()) }
                    }.isSuccess,
                )
            }
        }
    return { fileName, text ->
        pending = text
        launcher.launch(fileName)
    }
}
