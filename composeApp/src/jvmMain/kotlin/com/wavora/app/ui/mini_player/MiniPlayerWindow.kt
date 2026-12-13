package com.wavora.app.ui.mini_player

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.type
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Window
import androidx.compose.ui.window.WindowPlacement
import androidx.compose.ui.window.WindowPosition
import androidx.compose.ui.window.WindowState
import com.wavora.logger.Logger
import com.wavora.app.input.KeyboardShortcuts
import com.wavora.app.render.WindowGeometry
import com.wavora.app.viewModel.SharedViewModel
import com.wavora.app.viewModel.UIEvent
import org.jetbrains.compose.resources.painterResource
import wavora.composeapp.generated.resources.Res
import wavora.composeapp.generated.resources.circle_app_icon
import java.awt.Dimension
import java.util.prefs.Preferences

/**
 * Mini player window - a separate always-on-top window for music controls.
 * Spotify-style frameless design with custom close button.
 *
 * Features:
 * - Always on top of other windows
 * - Frameless (no title bar)
 * - Resizable (default 400x110 dp)
 * - Shares player state with main window
 * - Close-safe (doesn't close main app)
 * - Remembers window position
 * - Keyboard shortcuts (Space: play/pause, Arrow keys: prev/next), plus the
 *   configurable shortcuts from Settings (see input/KeyboardShortcuts.kt)
 */
@Composable
fun MiniPlayerWindow(
    sharedViewModel: SharedViewModel,
    onCloseRequest: () -> Unit,
) {
    val prefs = remember { Preferences.userRoot().node("Wavora/MiniPlayer") }

    // Minimum size constraints
    val minWidth = 420f
    val minHeight = 80f

    // Load saved position or use default (with minimum constraints)
    val savedX = prefs.getFloat("windowX", Float.NaN)
    val savedY = prefs.getFloat("windowY", Float.NaN)
    val savedWidth = prefs.getFloat("windowWidth", 480f).coerceAtLeast(minWidth)
    val savedHeight = prefs.getFloat("windowHeight", 110f).coerceAtLeast(minHeight)

    var windowState by remember {
        mutableStateOf(
            WindowState(
                placement = WindowPlacement.Floating,
                position =
                    if (savedX.isNaN() || savedY.isNaN()) {
                        WindowPosition(Alignment.BottomEnd)
                    } else {
                        // v2.3.2: antes se forzaba a >= 0 (rompía monitores a la izquierda
                        // del principal) y no se validaba contra los monitores conectados:
                        // si se desenchufaba el monitor donde estaba, quedaba fuera de pantalla.
                        val restored =
                            WindowGeometry.restorePosition(
                                java.awt.Point(savedX.toInt(), savedY.toInt()),
                                DpSize(savedWidth.dp, savedHeight.dp),
                            )
                        if (restored == null) {
                            WindowPosition(Alignment.BottomEnd)
                        } else {
                            WindowPosition(restored.x.dp, restored.y.dp)
                        }
                    },
                size = DpSize(savedWidth.coerceAtLeast(0f).dp, savedHeight.coerceAtLeast(0f).dp),
            ),
        )
    }

    // Save position on change
    LaunchedEffect(windowState.position, windowState.size) {
        val pos = windowState.position
        Logger.w("MiniPlayerWindow", "Saving position: $pos")
        if (pos is WindowPosition.Absolute) {
            prefs.putFloat("windowX", pos.x.value)
            prefs.putFloat("windowY", pos.y.value)
        }
        prefs.putFloat("windowWidth", windowState.size.width.value)
        prefs.putFloat("windowHeight", windowState.size.height.value)
    }

    // WAVORA FIX: transparent + undecorated windows are invisible on Windows
    // with integrated or older GPU drivers. Use native decoration on Windows.
    val isWindows = remember {
        System.getProperty("os.name", "").contains("Windows", ignoreCase = true)
    }

    Window(
        onCloseRequest = onCloseRequest,
        title = "Wavora - Mini Player",
        icon = painterResource(Res.drawable.circle_app_icon),
        alwaysOnTop = true,
        undecorated = true,
        transparent = true,
        resizable = true,
        state = windowState,
        onKeyEvent = { keyEvent ->
            when {
                keyEvent.type == KeyEventType.KeyDown && keyEvent.key == Key.Spacebar -> {
                    sharedViewModel.onUIEvent(UIEvent.PlayPause)
                    true
                }

                keyEvent.type == KeyEventType.KeyDown && keyEvent.key == Key.DirectionRight -> {
                    sharedViewModel.onUIEvent(UIEvent.Next)
                    true
                }

                keyEvent.type == KeyEventType.KeyDown && keyEvent.key == Key.DirectionLeft -> {
                    sharedViewModel.onUIEvent(UIEvent.Previous)
                    true
                }

                else -> {
                    false
                }
            }
        },
    ) {
        // Set minimum size at AWT level to prevent flickering.
        // v2.3.2: sin multiplicar por la escala de Windows. El tamaño de la ventana
        // (y el mínimo de AWT) están en las mismas unidades que los dp; multiplicar
        // dejaba el mínimo en 630x120 con escala 150 % en vez de 420x80.
        LaunchedEffect(Unit) {
            (window as? java.awt.Window)?.minimumSize = Dimension(minWidth.toInt(), minHeight.toInt())
        }

        // Los atajos configurables (Ajustes › Atajos de teclado) también valen con el mini reproductor al frente.
        DisposableEffect(window) {
            KeyboardShortcuts.registerMiniPlayer(window)
            onDispose { KeyboardShortcuts.unregisterMiniPlayer(window) }
        }

        MiniPlayerRoot(
            sharedViewModel = sharedViewModel,
            onClose = onCloseRequest,
            windowState = windowState,
            window = window,
        )
    }
}