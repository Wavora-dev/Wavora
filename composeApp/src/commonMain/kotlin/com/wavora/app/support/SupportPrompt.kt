package com.wavora.app.support

/** Cuándo mostrar el cartel de apoyo: cada 10 aperturas o cada 3 horas de uso, lo que pase primero. */
object SupportPrompt {
    const val OPENS = 10
    const val USAGE_MINUTES = 180
    const val MIN_GAP_MS = 24 * 60 * 60 * 1000L // nunca más de una vez por día
    const val NEW_OPEN_AFTER_MS = 5 * 60 * 1000L // volver antes de 5 min no es otra apertura

    fun shouldShow(
        opens: Int,
        usageMinutes: Int,
        lastShownMs: Long,
        nowMs: Long,
    ): Boolean = (opens >= OPENS || usageMinutes >= USAGE_MINUTES) && nowMs - lastShownMs >= MIN_GAP_MS
}
