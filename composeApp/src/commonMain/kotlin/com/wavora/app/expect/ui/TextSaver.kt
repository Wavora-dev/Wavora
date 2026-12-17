package com.wavora.app.expect.ui

import androidx.compose.runtime.Composable

/** Devuelve una función que guarda un archivo de texto; avisa el resultado por [onDone]. */
@Composable
expect fun rememberTextSaver(onDone: (Boolean) -> Unit): (fileName: String, text: String) -> Unit
