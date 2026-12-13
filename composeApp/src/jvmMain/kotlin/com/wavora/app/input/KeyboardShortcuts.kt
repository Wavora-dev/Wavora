package com.wavora.app.input

import com.wavora.logger.Logger
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.awt.KeyEventDispatcher
import java.awt.KeyboardFocusManager
import java.awt.Window
import java.awt.event.InputEvent
import java.awt.event.KeyEvent
import java.util.prefs.Preferences

/**
 * Atajos de teclado configurables (v2.3.1; modo global desde v2.3.2).
 *
 * POR QUÉ NO ANDABAN (v2.3.0): estaban en el `onKeyEvent` de la ventana de
 * Compose, que solo recibe teclas cuando algún elemento de la UI tiene el foco.
 * Usando la app con el mouse casi nunca hay un elemento enfocado, así que las
 * teclas no llegaban a ningún lado.
 *
 * MODO LOCAL (por defecto): se escuchan con un `KeyEventDispatcher` de AWT, que
 * recibe TODAS las teclas de la app antes que Compose, y se filtran a la
 * ventana principal y al mini reproductor (que se registra con
 * [registerMiniPlayer]; mantiene además sus propias teclas sueltas: Espacio y
 * flechas). Cuando una tecla coincide con un atajo, se consume (Compose no la
 * ve). Solo funcionan con una ventana de Wavora al frente.
 *
 * MODO GLOBAL (Ajustes › Rendimiento (PC) › Atajos de teclado, apagado por
 * defecto, solo Windows): las mismas combinaciones se registran en el sistema
 * con [GlobalShortcuts] y funcionan desde cualquier ventana, también con la app
 * minimizada o en la bandeja. Las combinaciones que no sirven como globales
 * (sin Ctrl/Alt, reservadas por Windows, o ya usadas por otra app) siguen
 * funcionando en modo local cuando Wavora está al frente.
 *
 * Para no interferir con la escritura (búsqueda, nombres de playlist, etc.),
 * un atajo tiene que usar Ctrl o Alt, o ser una tecla F1–F12: así nunca choca
 * con escribir texto. Por eso no se pueden asignar atajos de "una sola tecla".
 * La excepción fija son Espacio y flechas (ver [plainKeyAction]). En modo global la regla es más estricta (ver
 * [GlobalShortcuts.invalidReason]): una tecla F suelta no alcanza.
 *
 * Se guarda en java.util.prefs (Wavora/Shortcuts).
 */
object KeyboardShortcuts {
    private const val TAG = "KeyboardShortcuts"
    private const val KEY_ENABLED = "enabled"
    private const val KEY_GLOBAL = "global"

    enum class Action {
        PLAY_PAUSE,
        NEXT,
        PREVIOUS,
        VOLUME_UP,
        VOLUME_DOWN,
        LIKE,
        MINI_PLAYER,
    }

    /** Combinación: código de tecla AWT + modificadores (máscara *_DOWN_MASK). */
    data class Binding(
        val keyCode: Int,
        val modifiers: Int,
    ) {
        /** Texto para mostrar, en el idioma del sistema (ej. "Ctrl+Alt+Right"). */
        fun label(): String {
            val mods = InputEvent.getModifiersExText(modifiers)
            val key = KeyEvent.getKeyText(keyCode)
            return if (mods.isBlank()) key else "$mods+$key"
        }

        fun serialize(): String = "$keyCode,$modifiers"

        companion object {
            fun parse(raw: String?): Binding? {
                if (raw.isNullOrBlank()) return null
                val parts = raw.split(',')
                val code = parts.getOrNull(0)?.toIntOrNull() ?: return null
                val mods = parts.getOrNull(1)?.toIntOrNull() ?: return null
                return Binding(code, mods)
            }
        }
    }

    private const val CTRL = InputEvent.CTRL_DOWN_MASK
    private const val ALT = InputEvent.ALT_DOWN_MASK
    private const val SHIFT = InputEvent.SHIFT_DOWN_MASK
    private const val META = InputEvent.META_DOWN_MASK
    private const val CTRL_ALT = CTRL or ALT
    private const val RELEVANT_MODIFIERS = CTRL or ALT or SHIFT or META

    /**
     * Valores por defecto (v2.3.2): todos con Ctrl+Alt, así se pueden usar como
     * atajos globales sin pisar combinaciones comunes de otras apps (Alt+←/→ es
     * "atrás/adelante" del navegador, Ctrl+L la barra de direcciones, Ctrl+Espacio
     * el cambio de método de entrada, etc.).
     */
    val defaults: Map<Action, Binding?> =
        mapOf(
            Action.PLAY_PAUSE to Binding(KeyEvent.VK_SPACE, CTRL_ALT),
            Action.NEXT to Binding(KeyEvent.VK_RIGHT, CTRL_ALT),
            Action.PREVIOUS to Binding(KeyEvent.VK_LEFT, CTRL_ALT),
            Action.VOLUME_UP to Binding(KeyEvent.VK_UP, CTRL_ALT),
            Action.VOLUME_DOWN to Binding(KeyEvent.VK_DOWN, CTRL_ALT),
            Action.LIKE to Binding(KeyEvent.VK_L, CTRL_ALT),
            Action.MINI_PLAYER to Binding(KeyEvent.VK_M, CTRL_ALT),
        )

    /**
     * Valores por defecto de v2.3.1. Quien los tiene guardados tal cual y activa
     * el modo global los recibe cambiados por los nuevos: como globales le
     * quitarían Alt+←/→, Ctrl+L, etc. a todas las demás apps.
     */
    private val legacyDefaults: Map<Action, Binding> =
        mapOf(
            Action.PLAY_PAUSE to Binding(KeyEvent.VK_SPACE, CTRL),
            Action.NEXT to Binding(KeyEvent.VK_RIGHT, ALT),
            Action.PREVIOUS to Binding(KeyEvent.VK_LEFT, ALT),
            Action.VOLUME_UP to Binding(KeyEvent.VK_UP, ALT),
            Action.VOLUME_DOWN to Binding(KeyEvent.VK_DOWN, ALT),
            Action.LIKE to Binding(KeyEvent.VK_L, CTRL),
            Action.MINI_PLAYER to Binding(KeyEvent.VK_M, CTRL),
        )

    private val prefs: Preferences by lazy { Preferences.userRoot().node("Wavora/Shortcuts") }

    private val isWindows = System.getProperty("os.name", "").contains("Windows", ignoreCase = true)

    /** El modo global solo existe en Windows. */
    val globalSupported: Boolean = isWindows

    private val _enabled = MutableStateFlow(readEnabled())
    val enabled: StateFlow<Boolean> = _enabled.asStateFlow()

    private val _global = MutableStateFlow(globalSupported && readGlobal())

    /** true = los atajos funcionan desde cualquier ventana (apagado por defecto). */
    val globalMode: StateFlow<Boolean> = _global.asStateFlow()

    private val _bindings = MutableStateFlow(readBindings())
    val bindings: StateFlow<Map<Action, Binding?>> = _bindings.asStateFlow()

    /** Acción que está esperando una combinación nueva (pantalla de Ajustes), o null. */
    private val _capturing = MutableStateFlow<Action?>(null)
    val capturing: StateFlow<Action?> = _capturing.asStateFlow()

    /** Último aviso al capturar (ej. "usá Ctrl o Alt"), para mostrar en Ajustes. */
    private val _captureError = MutableStateFlow<CaptureError?>(null)
    val captureError: StateFlow<CaptureError?> = _captureError.asStateFlow()

    enum class CaptureError {
        NEEDS_MODIFIER,
        GLOBAL_NEEDS_MODIFIER,
        GLOBAL_RESERVED,
        GLOBAL_UNSUPPORTED_KEY,
    }

    @Volatile
    private var mainWindow: Window? = null

    @Volatile
    private var miniPlayerWindow: Window? = null

    @Volatile
    private var handler: ((Action) -> Unit)? = null

    @Volatile
    private var installed = false

    private val dispatcher =
        KeyEventDispatcher { event ->
            try {
                dispatch(event)
            } catch (e: Throwable) {
                Logger.e(TAG, "Error procesando atajo: ${e.message}", e)
                false
            }
        }

    /** Lo llama DesktopApp cuando la ventana principal existe y la app está lista. */
    fun install(
        window: Window,
        onAction: (Action) -> Unit,
    ) {
        mainWindow = window
        handler = onAction
        if (!installed) {
            KeyboardFocusManager.getCurrentKeyboardFocusManager().addKeyEventDispatcher(dispatcher)
            installed = true
        }
        if (globalSupported) {
            GlobalShortcuts.start(onAction)
            syncGlobal()
        }
    }

    /** El mini reproductor avisa que existe: los atajos también funcionan estando él al frente. */
    fun registerMiniPlayer(window: Window) {
        miniPlayerWindow = window
    }

    fun unregisterMiniPlayer(window: Window) {
        if (miniPlayerWindow === window) miniPlayerWindow = null
    }

    fun uninstall() {
        if (installed) {
            KeyboardFocusManager.getCurrentKeyboardFocusManager().removeKeyEventDispatcher(dispatcher)
            installed = false
        }
        if (globalSupported) GlobalShortcuts.stop()
        handler = null
        mainWindow = null
        miniPlayerWindow = null
    }

    private fun dispatch(event: KeyEvent): Boolean {
        val window = mainWindow ?: return false
        // Solo teclas de la ventana principal y del mini reproductor (no el login, etc.).
        val component = event.component ?: return false
        val source = (component as? Window) ?: javax.swing.SwingUtilities.getWindowAncestor(component)
        val fromMain = source === window
        val fromMini = source != null && source === miniPlayerWindow
        if (!fromMain && !fromMini) return false

        // Asignar una combinación nueva solo se hace desde Ajustes (ventana principal).
        val capture = _capturing.value
        if (capture != null) return if (fromMain) handleCapture(capture, event) else false

        if (!_enabled.value || event.id != KeyEvent.KEY_PRESSED) return false
        val pressed = Binding(event.keyCode, event.modifiersEx and RELEVANT_MODIFIERS)
        val action =
            _bindings.value.entries.firstOrNull { it.value == pressed }?.key
                ?: plainKeyAction(event).takeIf { fromMain }
                ?: return false
        handler?.invoke(action) ?: return false
        event.consume()
        return true
    }

    /**
     * Espacio y flechas sin modificadores en la ventana principal (igual que en el
     * mini reproductor). Solo si la tecla llega al lienzo de Compose (no a un
     * navegador embebido, como el del login) y no hay un campo de texto activo:
     * Compose Desktop expone inputMethodRequests mientras se está escribiendo.
     */
    private fun plainKeyAction(event: KeyEvent): Action? {
        if (event.modifiersEx and RELEVANT_MODIFIERS != 0) return null
        val component = event.component ?: return null
        if (!component.javaClass.name.startsWith("org.jetbrains.skiko")) return null
        if (component.inputMethodRequests != null) return null
        return when (event.keyCode) {
            KeyEvent.VK_SPACE -> Action.PLAY_PAUSE
            KeyEvent.VK_RIGHT -> Action.NEXT
            KeyEvent.VK_LEFT -> Action.PREVIOUS
            else -> null
        }
    }

    private fun handleCapture(
        action: Action,
        event: KeyEvent,
    ): Boolean {
        // Mientras se captura, la ventana no recibe ninguna tecla.
        if (event.id != KeyEvent.KEY_PRESSED) return true
        val code = event.keyCode
        if (code == KeyEvent.VK_ESCAPE) {
            cancelCapture()
            return true
        }
        // Se espera a la tecla "real" (las de modificador solas no cuentan).
        if (code == KeyEvent.VK_CONTROL || code == KeyEvent.VK_ALT || code == KeyEvent.VK_SHIFT ||
            code == KeyEvent.VK_META || code == KeyEvent.VK_ALT_GRAPH || code == KeyEvent.VK_UNDEFINED
        ) {
            return true
        }
        val mods = event.modifiersEx and RELEVANT_MODIFIERS
        val isFunctionKey = code in KeyEvent.VK_F1..KeyEvent.VK_F12
        if (!isFunctionKey && (mods and (CTRL or ALT or META)) == 0) {
            _captureError.value = CaptureError.NEEDS_MODIFIER
            return true
        }
        val candidate = Binding(code, mods)
        if (_global.value) {
            val error =
                when (GlobalShortcuts.invalidReason(candidate)) {
                    GlobalShortcuts.Invalid.NEEDS_MODIFIER -> CaptureError.GLOBAL_NEEDS_MODIFIER
                    GlobalShortcuts.Invalid.UNSUPPORTED_KEY -> CaptureError.GLOBAL_UNSUPPORTED_KEY
                    GlobalShortcuts.Invalid.RESERVED -> CaptureError.GLOBAL_RESERVED
                    null -> null
                }
            if (error != null) {
                _captureError.value = error
                return true
            }
        }
        _capturing.value = null
        _captureError.value = null
        setBinding(action, candidate)
        return true
    }

    fun startCapture(action: Action) {
        _captureError.value = null
        _capturing.value = action
        // Mientras se captura hay que soltar los atajos globales: si no, el
        // sistema se tragaría la combinación que se quiere asignar.
        syncGlobal()
    }

    fun cancelCapture() {
        _capturing.value = null
        _captureError.value = null
        syncGlobal()
    }

    fun setEnabled(value: Boolean) {
        _enabled.value = value
        runCatching {
            prefs.putBoolean(KEY_ENABLED, value)
            prefs.flush()
        }
        syncGlobal()
    }

    /** Activa o apaga el modo global (solo Windows). */
    fun setGlobalMode(value: Boolean) {
        if (!globalSupported) return
        _global.value = value
        runCatching {
            prefs.putBoolean(KEY_GLOBAL, value)
            prefs.flush()
        }
        if (value) migrateLegacyDefaults()
        syncGlobal()
    }

    /** Asigna (o quita, con null) un atajo. Si la combinación la usaba otra acción, se le quita a esa. */
    fun setBinding(
        action: Action,
        binding: Binding?,
    ) {
        val updated = _bindings.value.toMutableMap()
        if (binding != null) {
            updated.entries.filter { it.key != action && it.value == binding }.forEach { updated[it.key] = null }
        }
        updated[action] = binding
        _bindings.value = updated
        saveBindings(updated)
        syncGlobal()
    }

    fun restoreDefaults() {
        _bindings.value = defaults
        saveBindings(defaults)
        setEnabled(true)
    }

    /**
     * Al activar el modo global, los valores por defecto de v2.3.1 que el
     * usuario nunca cambió pasan a los nuevos (con Ctrl+Alt). Lo que el usuario
     * personalizó se respeta; si no sirve como global, se muestra en Ajustes.
     */
    private fun migrateLegacyDefaults() {
        val current = _bindings.value
        val migrated = current.toMutableMap()
        Action.entries.forEach { action ->
            val legacy = legacyDefaults[action]
            val new = defaults[action]
            if (legacy != null && new != null && current[action] == legacy && migrated.values.none { it == new }) {
                migrated[action] = new
            }
        }
        if (migrated != current) {
            _bindings.value = migrated
            saveBindings(migrated)
        }
    }

    /** Le pasa a [GlobalShortcuts] lo que tiene que estar registrado ahora (nada si no corresponde). */
    private fun syncGlobal() {
        if (!globalSupported) return
        val wanted =
            if (_global.value && _enabled.value && _capturing.value == null) {
                _bindings.value.mapNotNull { (action, binding) -> binding?.let { action to it } }.toMap()
            } else {
                emptyMap()
            }
        GlobalShortcuts.update(wanted)
    }

    private fun readEnabled(): Boolean = runCatching { prefs.getBoolean(KEY_ENABLED, true) }.getOrDefault(true)

    private fun readGlobal(): Boolean = runCatching { prefs.getBoolean(KEY_GLOBAL, false) }.getOrDefault(false)

    private fun readBindings(): Map<Action, Binding?> =
        Action.entries.associateWith { action ->
            val raw = runCatching { prefs.get(action.name, null) }.getOrNull()
            when {
                raw == null -> defaults[action] // nunca configurado: valor por defecto
                raw.isEmpty() -> null // quitado a propósito por el usuario
                else -> Binding.parse(raw) ?: defaults[action]
            }
        }

    private fun saveBindings(map: Map<Action, Binding?>) {
        runCatching {
            map.forEach { (action, binding) -> prefs.put(action.name, binding?.serialize() ?: "") }
            prefs.flush()
        }
    }
}
