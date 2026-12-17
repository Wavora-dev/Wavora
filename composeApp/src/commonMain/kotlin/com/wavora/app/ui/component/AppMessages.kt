package com.wavora.app.ui.component

import kotlinx.coroutines.flow.MutableStateFlow

/** Mensajes cortos para mostrar en un aviso flotante desde cualquier pantalla. */
object AppMessages {
    val text = MutableStateFlow<String?>(null)
}
