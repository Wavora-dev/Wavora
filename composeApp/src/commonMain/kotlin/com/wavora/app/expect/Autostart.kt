package com.wavora.app.expect

/** Iniciar con el sistema. Solo existe en Windows instalado (no en desarrollo ni en Android). */
expect fun isAutostartSupported(): Boolean

expect fun isAutostartEnabled(): Boolean

expect fun setAutostart(enabled: Boolean)
