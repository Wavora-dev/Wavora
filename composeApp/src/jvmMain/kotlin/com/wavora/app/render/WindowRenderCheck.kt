package com.wavora.app.render

import com.sun.jna.Native
import com.sun.jna.platform.win32.WinDef
import com.sun.jna.win32.StdCallLibrary
import com.wavora.logger.Logger
import java.awt.Color
import java.awt.Frame
import java.awt.Robot
import java.awt.Window
import java.io.File
import javax.swing.JOptionPane
import javax.swing.SwingUtilities
import kotlin.math.abs

/**
 * Verifica que la ventana REALMENTE se vea cuando se usa Direct3D.
 *
 * El bug viejo no era un crash: la app corría pero la ventana quedaba en
 * blanco/transparente. Eso no se puede detectar mirando excepciones, así que
 * se leen unos pocos píxeles de la pantalla donde CustomTitleBar tiene que
 * estar: el punto de color de la marca (gradiente violeta-celeste, a 19 dp del
 * borde y a 22 dp de la parte de arriba, o espejado en idiomas de derecha a
 * izquierda) y el fondo sólido #0B0B0F de la barra.
 *
 * v2.3.2 - lo que cambió y por qué:
 *  - Antes se miraba SOLO el color #0B0B0F, que es también el fondo de toda la
 *    app: con la ventana corrida o cortada igual "se veía bien". Ahora se
 *    busca el punto de color, que solo está si la barra está donde corresponde.
 *  - Antes se leía lo que hubiera en pantalla en esas coordenadas, aunque fuera
 *    OTRA ventana (un navegador, un overlay) tapando a la de Wavora: eso daba
 *    "ventana en blanco" sin que lo fuera. Ahora, si hay otra ventana visible
 *    encima de la nuestra en ese punto, ese punto no cuenta (resultado "no sé").
 *
 * Devuelve true (se ve), false (no se ve) o null (no se puede saber ahora:
 * minimizada, sin foco, tapada, fuera de pantalla, etc.; se reintenta).
 */
object WindowRenderCheck {
    private const val TAG = "WindowRenderCheck"
    private val TITLE_BAR = Color(0x0B, 0x0B, 0x0F)
    private const val TOLERANCE = 12

    /** Centro vertical de CustomTitleBar (44dp de alto). En Windows, 1dp = 1 unidad AWT. */
    private const val TITLE_BAR_CENTER_Y = 22

    /** Centro del punto de color de CustomTitleBar: 16dp de padding + 3dp de radio. */
    private const val DOT_CENTER_X = 19

    fun check(window: Window): Boolean? =
        try {
            when {
                !window.isShowing || !window.isActive -> null
                window is Frame && (window.extendedState and Frame.ICONIFIED) != 0 -> null
                window.width < 300 -> null
                else -> sample(window)
            }
        } catch (e: Throwable) {
            Logger.w(TAG, "No se pudo verificar la ventana: ${e.message}")
            null
        }

    private fun sample(window: Window): Boolean? {
        val screen = window.graphicsConfiguration?.bounds ?: return null
        val origin = window.locationOnScreen
        val robot = Robot()

        fun usable(relX: Int): Boolean {
            val x = origin.x + relX
            val y = origin.y + TITLE_BAR_CENTER_Y
            return screen.contains(x, y) && !isCovered(window, relX, TITLE_BAR_CENTER_Y)
        }

        fun color(relX: Int): Color = robot.getPixelColor(origin.x + relX, origin.y + TITLE_BAR_CENTER_Y)

        val width = window.width
        val dotXs =
            listOf(DOT_CENTER_X - 2, DOT_CENTER_X, DOT_CENTER_X + 2, width - DOT_CENTER_X - 2, width - DOT_CENTER_X, width - DOT_CENTER_X + 2)
                .filter(::usable)
        val barXs = listOf(0.3, 0.5, 0.7).map { (width * it).toInt() }.filter(::usable)

        if (dotXs.isEmpty() && barXs.isEmpty()) return null
        if (dotXs.any { color(it).isBrandDot() }) return true
        // Vimos la zona de la barra y el punto de la marca no está: la ventana no
        // está dibujando donde debería (en blanco, corrida o cortada).
        if (dotXs.isNotEmpty()) return false
        // Punto tapado: se cae al criterio anterior (color de fondo de la barra).
        return barXs.any { color(it).isClose(TITLE_BAR) }
    }

    private fun Color.isClose(other: Color): Boolean =
        abs(red - other.red) <= TOLERANCE &&
            abs(green - other.green) <= TOLERANCE &&
            abs(blue - other.blue) <= TOLERANCE

    /** Violeta (A259FF), índigo (6A5CFF) y celeste (00D4FF) del gradiente de la marca: azul alto y por encima del rojo. */
    private fun Color.isBrandDot(): Boolean = blue >= 190 && blue - red >= 60

    // ---------------------------------------------------------------------
    // ¿Hay otra ventana visible encima de la nuestra en ese punto? (Win32)
    // ---------------------------------------------------------------------

    private const val GW_HWNDPREV = 3
    private const val GWL_EXSTYLE = -20
    private const val WS_EX_TRANSPARENT = 0x20
    private const val MAX_WINDOWS_WALKED = 1000

    /**
     * true si alguna ventana visible que está POR ENCIMA de la nuestra (en el
     * orden Z) contiene el punto; las ventanas "transparentes al mouse"
     * (overlays de juegos, etc.) no cuentan porque no tapan lo de abajo. Ante
     * cualquier duda devuelve true: es preferible no verificar a dar un falso
     * "ventana en blanco".
     */
    private fun isCovered(
        window: Window,
        relX: Int,
        relY: Int,
    ): Boolean =
        try {
            val api = Win32Probe.INSTANCE
            val me = WinDef.HWND(Native.getWindowPointer(window))
            val mine = WinDef.RECT()
            if (!api.GetWindowRect(me, mine)) {
                true
            } else {
                val scale = window.graphicsConfiguration?.defaultTransform?.scaleX ?: 1.0
                val px = mine.left + (relX * scale).toInt()
                val py = mine.top + (relY * scale).toInt()
                var covered = false
                var current = api.GetWindow(me, GW_HWNDPREV)
                var walked = 0
                while (current != null && !covered && walked++ < MAX_WINDOWS_WALKED) {
                    if (api.IsWindowVisible(current) && !api.IsIconic(current) &&
                        (api.GetWindowLongW(current, GWL_EXSTYLE) and WS_EX_TRANSPARENT) == 0
                    ) {
                        val r = WinDef.RECT()
                        if (api.GetWindowRect(current, r) && px >= r.left && px < r.right && py >= r.top && py < r.bottom) {
                            covered = true
                        }
                    }
                    current = api.GetWindow(current, GW_HWNDPREV)
                }
                covered
            }
        } catch (e: Throwable) {
            true
        }

    /** Funciones de user32 declaradas a mano (nombre exacto de la DLL), sin depender de la versión de jna-platform. */
    @Suppress("FunctionName")
    private interface Win32Probe : StdCallLibrary {
        fun GetWindow(
            hWnd: WinDef.HWND,
            uCmd: Int,
        ): WinDef.HWND?

        fun IsWindowVisible(hWnd: WinDef.HWND): Boolean

        fun IsIconic(hWnd: WinDef.HWND): Boolean

        fun GetWindowRect(
            hWnd: WinDef.HWND,
            rect: WinDef.RECT,
        ): Boolean

        fun GetWindowLongW(
            hWnd: WinDef.HWND,
            nIndex: Int,
        ): Int

        companion object {
            val INSTANCE: Win32Probe by lazy { Native.load("user32", Win32Probe::class.java) }
        }
    }

    /**
     * Aviso nativo (Swing, NO Compose): se ve aunque Compose no esté pintando.
     * Ofrece reiniciar ya en modo compatible.
     */
    fun showFallbackDialog(onExit: () -> Unit) {
        SwingUtilities.invokeLater {
            val options = arrayOf("Reiniciar ahora", "Más tarde")
            val choice =
                JOptionPane.showOptionDialog(
                    null,
                    "Wavora no pudo confirmar que la ventana se vea bien con la aceleración por hardware en esta PC.\n" +
                        "La próxima vez se va a abrir en modo compatible (sin aceleración).\n\n" +
                        "Se vuelve a probar sola cuando actualices Wavora, y podés activarla antes\n" +
                        "en Ajustes > Aceleración por hardware.",
                    "Wavora",
                    JOptionPane.DEFAULT_OPTION,
                    JOptionPane.WARNING_MESSAGE,
                    null,
                    options,
                    options[0],
                )
            if (choice == 0) {
                AppRestart.scheduleRelaunch()
                onExit()
            }
        }
    }
}

/**
 * Reinicio de la app (para aplicar un cambio de aceleración por hardware).
 *
 * Wavora tiene una guarda de instancia única: si se lanzara la nueva instancia
 * mientras esta sigue viva, la nueva solo le pediría a esta que se muestre y
 * se cerraría. Por eso se lanza a través de `cmd` con ~2 s de espera, y esta
 * instancia se cierra enseguida. Los procesos hijos heredan la identidad del
 * paquete MSIX, así que la nueva instancia arranca igual que desde el menú
 * Inicio.
 */
object AppRestart {
    private const val TAG = "AppRestart"

    /**
     * Cierre ordenado de la app (libera el reproductor y sale). Lo registra
     * WavoraMainWindow en DesktopApp.kt; si no está, se sale del proceso.
     */
    @Volatile
    var exitHandler: (() -> Unit)? = null

    /** Relanza (si se puede) y cierra esta instancia. */
    fun restartNow() {
        scheduleRelaunch()
        val exit = exitHandler
        if (exit != null) exit() else kotlin.system.exitProcess(0)
    }

    /** Devuelve false si no se puede relanzar (ej. corriendo desde el IDE): el usuario la abre a mano. */
    fun scheduleRelaunch(): Boolean {
        if (!RenderConfig.isWindows) return false
        return try {
            val exe = ProcessHandle.current().info().command().orElse(null) ?: return false
            val name = File(exe).name.lowercase()
            if (!name.endsWith(".exe") || name == "java.exe" || name == "javaw.exe") return false
            // ping como espera: `timeout` falla sin consola. Mismo armado de
            // comando como string único que ya usa WindowsProtocolRegistrar.
            ProcessBuilder("cmd.exe", "/c", "ping -n 3 127.0.0.1 >nul & start \"\" \"$exe\"")
                .redirectErrorStream(true)
                .start()
            true
        } catch (e: Exception) {
            Logger.e(TAG, "No se pudo relanzar la app: ${e.message}", e)
            false
        }
    }
}
