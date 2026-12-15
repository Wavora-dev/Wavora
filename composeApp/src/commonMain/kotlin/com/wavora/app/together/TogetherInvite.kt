package com.wavora.app.together

import kotlinx.coroutines.flow.MutableStateFlow

/** Enlaces de invitación: una página en GitHub Pages que abre wavora://together?code=XXXX. */
object TogetherInvite {
    /** Código recibido por enlace, a la espera de que el usuario escriba su nombre y toque Unirse. */
    val pendingCode = MutableStateFlow("")

    fun link(code: String) = "https://wavora-dev.github.io/Wavora/join.html?code=$code"

    /** Acepta el código suelto o el enlace completo pegado. */
    fun codeFrom(input: String) = input.substringAfter("code=").substringBefore('&').trim().take(8).uppercase()
}
