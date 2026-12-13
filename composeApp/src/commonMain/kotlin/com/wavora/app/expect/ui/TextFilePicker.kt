package com.wavora.app.expect.ui

import androidx.compose.runtime.Composable

/** Devuelve una función que abre un archivo de texto y entrega su contenido. */
@Composable
expect fun rememberTextFilePicker(onText: (String) -> Unit): () -> Unit
