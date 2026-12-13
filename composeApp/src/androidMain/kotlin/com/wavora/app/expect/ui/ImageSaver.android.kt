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
actual fun rememberImageSaver(onDone: (Boolean) -> Unit): (fileName: String, bytes: ByteArray) -> Unit {
    val context = LocalContext.current
    var pending by remember { mutableStateOf<ByteArray?>(null) }
    val launcher =
        rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("image/jpeg")) { uri ->
            val bytes = pending
            pending = null
            if (uri != null && bytes != null) {
                val result =
                    runCatching {
                        checkNotNull(context.contentResolver.openOutputStream(uri)).use { it.write(bytes) }
                    }
                onDone(result.isSuccess)
            }
        }
    return { fileName, bytes ->
        pending = bytes
        launcher.launch(fileName)
    }
}
