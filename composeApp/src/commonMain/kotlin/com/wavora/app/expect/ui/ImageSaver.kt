package com.wavora.app.expect.ui

import androidx.compose.runtime.Composable

/** Devuelve una función que guarda un JPEG; avisa el resultado por [onDone]. */
@Composable
expect fun rememberImageSaver(onDone: (Boolean) -> Unit): (fileName: String, bytes: ByteArray) -> Unit
