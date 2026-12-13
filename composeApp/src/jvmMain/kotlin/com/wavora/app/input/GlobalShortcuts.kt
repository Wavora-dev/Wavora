package com.wavora.app.input

import com.sun.jna.Native
import com.sun.jna.platform.win32.Kernel32
import com.sun.jna.platform.win32.User32
import com.sun.jna.platform.win32.WinDef
import com.sun.jna.platform.win32.WinUser
import com.sun.jna.win32.StdCallLibrary
import com.wavora.logger.Logger
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.awt.event.InputEvent
import java.awt.event.KeyEvent
import javax.swing.SwingUtilities

/**
 * Atajos de teclado GLOBALES (v2.3.2, Windows): las combinaciones de
 * [KeyboardShortcuts] funcionan desde cualquier ventana, con Wavora
 * minimizada o en la bandeja.
 *
 * Usa `RegisterHotKey` (igual que [GlobalMediaKeys]): no es un hook de teclado,
 * no lee ninguna otra tecla y no dispara alertas de antivirus. Windows le
 * entrega la combinación SOLO a Wavora y no a la ventana que está al frente,
 * por eso se eligen combinaciones con Ctrl+Alt (ver defaults en
 * [KeyboardShortcuts]) y se rechazan las reservadas (Ctrl+C, Alt+F4, etc.).
 *
 * Si otra app (o Windows) ya tiene registrada una combinación, queda para ella
 * y se informa como [Status.TAKEN] en Ajustes; las demás siguen funcionando.
 *
 * Los registros pertenecen a un hilo propio con su cola de mensajes. Para
 * cambiar las combinaciones se le avisa con un mensaje propio ([WM_RELOAD]) y
 * ese mismo hilo las vuelve a registrar.
 */
object GlobalShortcuts {
    private const val TAG = "GlobalShortcuts"

    private const val WM_HOTKEY = 0x0312
    private const val WM_QUIT = 0x0012
    private const val WM_RELOAD = 0x8001 // WM_APP + 1

    private const val MOD_ALT = 0x0001
    private const val MOD_CONTROL = 0x0002
    private const val MOD_SHIFT = 0x0004
    private const val MOD_WIN = 0x0008
    private const val MOD_NOREPEAT = 0x4000

    /** Ids de RegisterHotKey: 1..4 son de [GlobalMediaKeys]. */
    private const val ID_BASE = 100

    private const val PM_NOREMOVE = 0x0000

    enum class Status { ACTIVE, TAKEN, INVALID }

    enum class Invalid { NEEDS_MODIFIER, UNSUPPORTED_KEY, RESERVED }

    private val isWindows = System.getProperty("os.name", "").contains("Windows", ignoreCase = true)

    private val _status = MutableStateFlow<Map<KeyboardShortcuts.Action, Status>>(emptyMap())

    /** Estado de cada atajo global (solo tiene entradas mientras el modo global está activo). */
    val status: StateFlow<Map<KeyboardShortcuts.Action, Status>> = _status.asStateFlow()

    @Volatile
    private var wanted: Map<KeyboardShortcuts.Action, KeyboardShortcuts.Binding> = emptyMap()

    @Volatile
    private var handler: ((KeyboardShortcuts.Action) -> Unit)? = null

    @Volatile
    private var thread: Thread? = null

    @Volatile
    private var threadId: Int = 0

    private val registeredIds = mutableSetOf<Int>()

    /** Guarda a quién avisar y arranca el hilo si ya hay combinaciones pedidas. */
    @Synchronized
    fun start(onAction: (KeyboardShortcuts.Action) -> Unit) {
        handler = onAction
        if (isWindows && wanted.isNotEmpty() && thread == null) launchThread()
    }

    @Synchronized
    fun stop() {
        val id = threadId
        if (id != 0) {
            runCatching { HotkeyUser32.INSTANCE.PostThreadMessageW(id, WM_QUIT, WinDef.WPARAM(0), WinDef.LPARAM(0)) }
        }
        thread = null
        threadId = 0
        handler = null
        _status.value = emptyMap()
    }

    /**
     * Pide el conjunto de combinaciones que deben estar registradas (vacío =
     * ninguna). Se puede llamar desde cualquier hilo y todas las veces que haga
     * falta: el hilo de mensajes las vuelve a registrar.
     */
    @Synchronized
    fun update(newWanted: Map<KeyboardShortcuts.Action, KeyboardShortcuts.Binding>) {
        wanted = newWanted
        if (!isWindows) return
        if (newWanted.isEmpty()) {
            _status.value = emptyMap()
            if (threadId != 0) postReload()
            return
        }
        if (thread == null) {
            if (handler != null) launchThread()
        } else {
            postReload()
        }
    }

    private fun launchThread() {
        thread =
            Thread({ loop() }, "Wavora-GlobalShortcuts").apply {
                isDaemon = true
                start()
            }
    }

    private fun postReload() {
        val id = threadId
        if (id != 0) {
            runCatching { HotkeyUser32.INSTANCE.PostThreadMessageW(id, WM_RELOAD, WinDef.WPARAM(0), WinDef.LPARAM(0)) }
        }
    }

    private fun loop() {
        val user32 = User32.INSTANCE
        try {
            val msg = WinUser.MSG()
            // PeekMessage crea la cola de mensajes del hilo: sin ella
            // PostThreadMessage fallaría si llega un cambio muy temprano.
            HotkeyUser32.INSTANCE.PeekMessageW(msg, null, 0, 0, PM_NOREMOVE)
            threadId = Kernel32.INSTANCE.GetCurrentThreadId()
            registerAll(user32)

            while (user32.GetMessage(msg, null, 0, 0) > 0) {
                if (msg.message == WM_HOTKEY) {
                    val action = KeyboardShortcuts.Action.entries.getOrNull(msg.wParam.toInt() - ID_BASE)
                    val h = handler
                    if (action != null && h != null) {
                        // Al hilo de UI, igual que un click en el reproductor.
                        SwingUtilities.invokeLater { runCatching { h(action) } }
                    }
                } else if (msg.message == WM_RELOAD) {
                    unregisterAll(user32)
                    registerAll(user32)
                }
            }
            unregisterAll(user32)
        } catch (e: Throwable) {
            Logger.e(TAG, "Atajos globales desactivados por un error: ${e.message}", e)
        } finally {
            threadId = 0
            synchronized(this) {
                if (thread === Thread.currentThread()) thread = null
            }
        }
    }

    private fun registerAll(user32: User32) {
        registeredIds.clear()
        val result = HashMap<KeyboardShortcuts.Action, Status>()
        wanted.forEach { (action, binding) ->
            val vk = toWinVk(binding.keyCode)
            if (invalidReason(binding) != null || vk == null) {
                result[action] = Status.INVALID
                return@forEach
            }
            var mods = toWinModifiers(binding.modifiers)
            // El volumen se puede dejar apretado; el resto se dispara una sola vez.
            if (action != KeyboardShortcuts.Action.VOLUME_UP && action != KeyboardShortcuts.Action.VOLUME_DOWN) {
                mods = mods or MOD_NOREPEAT
            }
            val id = ID_BASE + action.ordinal
            if (user32.RegisterHotKey(null, id, mods, vk)) {
                registeredIds += id
                result[action] = Status.ACTIVE
            } else {
                Logger.w(TAG, "El atajo $action (${binding.label()}) ya lo usa otra app o Windows; se deja para ella")
                result[action] = Status.TAKEN
            }
        }
        _status.value = result
    }

    private fun unregisterAll(user32: User32) {
        registeredIds.forEach { runCatching { user32.UnregisterHotKey(null, it) } }
        registeredIds.clear()
    }

    // ---------------------------------------------------------------------
    // Validación y conversión AWT -> Win32
    // ---------------------------------------------------------------------

    private const val CTRL = InputEvent.CTRL_DOWN_MASK
    private const val ALT = InputEvent.ALT_DOWN_MASK
    private const val SHIFT = InputEvent.SHIFT_DOWN_MASK
    private const val META = InputEvent.META_DOWN_MASK

    /**
     * Por qué una combinación NO sirve como atajo global (null = sirve). Un
     * atajo global le quita la combinación a TODAS las apps, así que exige
     * Ctrl/Alt (nunca una tecla suelta ni solo Shift) y deja afuera las que
     * rompen el sistema.
     */
    fun invalidReason(binding: KeyboardShortcuts.Binding): Invalid? {
        val mods = binding.modifiers and (CTRL or ALT or SHIFT or META)
        if (mods and (CTRL or ALT or META) == 0) return Invalid.NEEDS_MODIFIER
        if (toWinVk(binding.keyCode) == null) return Invalid.UNSUPPORTED_KEY
        if (isReserved(binding.keyCode, mods)) return Invalid.RESERVED
        return null
    }

    private fun isReserved(
        keyCode: Int,
        mods: Int,
    ): Boolean =
        when {
            mods == CTRL &&
                keyCode in
                intArrayOf(
                    KeyEvent.VK_C,
                    KeyEvent.VK_V,
                    KeyEvent.VK_X,
                    KeyEvent.VK_Z,
                    KeyEvent.VK_Y,
                    KeyEvent.VK_A,
                ) -> true
            mods == ALT && keyCode in intArrayOf(KeyEvent.VK_F4, KeyEvent.VK_TAB, KeyEvent.VK_SPACE, KeyEvent.VK_ESCAPE) -> true
            mods == (CTRL or SHIFT) && keyCode == KeyEvent.VK_ESCAPE -> true
            mods == (CTRL or ALT) && keyCode == KeyEvent.VK_DELETE -> true
            else -> false
        }

    private fun toWinModifiers(awtMods: Int): Int {
        var m = 0
        if (awtMods and CTRL != 0) m = m or MOD_CONTROL
        if (awtMods and ALT != 0) m = m or MOD_ALT
        if (awtMods and SHIFT != 0) m = m or MOD_SHIFT
        if (awtMods and META != 0) m = m or MOD_WIN
        return m
    }

    /**
     * Código de tecla de AWT -> código virtual de Windows (null = no se puede
     * usar como global). Letras, números, F1-F12, flechas, espacio, Inicio/Fin,
     * RePág/AvPág y el teclado numérico coinciden en ambos; el resto se traduce.
     */
    internal fun toWinVk(awtKeyCode: Int): Int? =
        when (awtKeyCode) {
            in KeyEvent.VK_A..KeyEvent.VK_Z -> awtKeyCode
            in KeyEvent.VK_0..KeyEvent.VK_9 -> awtKeyCode
            in KeyEvent.VK_F1..KeyEvent.VK_F12 -> awtKeyCode
            in KeyEvent.VK_NUMPAD0..KeyEvent.VK_NUMPAD9 -> awtKeyCode
            KeyEvent.VK_SPACE,
            KeyEvent.VK_LEFT,
            KeyEvent.VK_UP,
            KeyEvent.VK_RIGHT,
            KeyEvent.VK_DOWN,
            KeyEvent.VK_PAGE_UP,
            KeyEvent.VK_PAGE_DOWN,
            KeyEvent.VK_HOME,
            KeyEvent.VK_END,
            -> awtKeyCode
            KeyEvent.VK_ENTER -> 0x0D
            KeyEvent.VK_INSERT -> 0x2D
            KeyEvent.VK_DELETE -> 0x2E
            KeyEvent.VK_COMMA -> 0xBC
            KeyEvent.VK_MINUS -> 0xBD
            KeyEvent.VK_PERIOD -> 0xBE
            KeyEvent.VK_SLASH -> 0xBF
            KeyEvent.VK_SEMICOLON -> 0xBA
            KeyEvent.VK_EQUALS -> 0xBB
            KeyEvent.VK_OPEN_BRACKET -> 0xDB
            KeyEvent.VK_BACK_SLASH -> 0xDC
            KeyEvent.VK_CLOSE_BRACKET -> 0xDD
            else -> null
        }
}

/**
 * PostThreadMessageW / PeekMessageW declarados a mano (nombre exacto de la DLL)
 * para no depender de que la versión de jna-platform los exponga en su User32.
 */
@Suppress("FunctionName")
private interface HotkeyUser32 : StdCallLibrary {
    fun PostThreadMessageW(
        idThread: Int,
        msg: Int,
        wParam: WinDef.WPARAM,
        lParam: WinDef.LPARAM,
    ): Boolean

    fun PeekMessageW(
        lpMsg: WinUser.MSG,
        hWnd: WinDef.HWND?,
        wMsgFilterMin: Int,
        wMsgFilterMax: Int,
        wRemoveMsg: Int,
    ): Boolean

    companion object {
        val INSTANCE: HotkeyUser32 by lazy { Native.load("user32", HotkeyUser32::class.java) }
    }
}
