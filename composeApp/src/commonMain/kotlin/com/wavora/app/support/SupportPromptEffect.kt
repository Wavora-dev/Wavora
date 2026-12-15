package com.wavora.app.support

import com.wavora.domain.manager.DataStoreManager
import com.wavora.domain.mediaservice.handler.MediaPlayerHandler
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import org.koin.compose.koinInject
import kotlin.time.Clock
import kotlin.time.ExperimentalTime

private const val OPENS_KEY = "support_opens"
private const val MINUTES_KEY = "support_minutes"
private const val SHOWN_KEY = "support_last_shown"
private const val TICK_MS = 15_000L

/**
 * Cuenta aperturas (incluye volver desde segundo plano) y minutos de uso (app a la vista
 * o música sonando). Solo pide mostrar el cartel con la app a la vista y si [canShow].
 */
@OptIn(ExperimentalTime::class)
@Composable
fun SupportPromptEffect(
    canShow: Boolean,
    onShow: () -> Unit,
) {
    val dataStore = koinInject<DataStoreManager>()
    val player = koinInject<MediaPlayerHandler>()
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    val allowed by rememberUpdatedState(canShow)
    val show by rememberUpdatedState(onShow)

    LaunchedEffect(lifecycle) {
        suspend fun read(key: String) = dataStore.getString(key).first()?.toLongOrNull() ?: 0L

        var hiddenSince = 0L
        var wasVisible = false
        var usedMs = 0L
        var first = true
        while (true) {
            val now = Clock.System.now().toEpochMilliseconds()
            val visible = lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED)
            if (visible && !wasVisible && (first || now - hiddenSince >= SupportPrompt.NEW_OPEN_AFTER_MS)) {
                dataStore.putString(OPENS_KEY, (read(OPENS_KEY) + 1).toString())
                first = false
            }
            if (!visible && wasVisible) hiddenSince = now
            wasVisible = visible

            if (visible || player.controlState.value.isPlaying) usedMs += TICK_MS
            if (usedMs >= 60_000) {
                usedMs -= 60_000
                dataStore.putString(MINUTES_KEY, (read(MINUTES_KEY) + 1).toString())
            }
            if (visible &&
                allowed &&
                SupportPrompt.shouldShow(
                    read(OPENS_KEY).toInt(),
                    read(MINUTES_KEY).toInt(),
                    read(SHOWN_KEY),
                    now,
                )
            ) {
                dataStore.putString(OPENS_KEY, "0")
                dataStore.putString(MINUTES_KEY, "0")
                dataStore.putString(SHOWN_KEY, now.toString())
                show()
            }
            delay(TICK_MS)
        }
    }
}
