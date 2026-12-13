package com.wavora.app.render

import androidx.compose.ui.awt.ComposeWindow
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.WindowPlacement
import androidx.compose.ui.window.WindowPosition
import androidx.compose.ui.window.WindowState
import com.wavora.logger.Logger
import java.awt.Frame
import java.awt.GraphicsConfiguration
import java.awt.GraphicsEnvironment
import java.awt.MouseInfo
import java.awt.Point
import java.awt.Rectangle
import java.awt.Toolkit

/**
 * Tamaño y posición de la ventana principal respecto del monitor (v2.3.2).
 *
 * PROBLEMA: un usuario con pantalla 1920x1080 veía la ventana cortada (sin
 * barra de título ni menú lateral). La ventana es sin bordes y en Compose el
 * tamaño está en dp (= unidades AWT, o sea píxeles / escala de Windows). Con
 * la escala de Windows en 150 %, un monitor de 1920x1080 mide 1280x720 en esas
 * unidades, y la ventana arrancaba SIEMPRE en 1280x780: más alta que la
 * pantalla. Además el centrado multiplicaba por la escala unas coordenadas que
 * en Java 9+ ya vienen en unidades escaladas (`GraphicsConfiguration.bounds`),
 * con lo que la ventana quedaba corrida hacia arriba y a la izquierda. Tampoco
 * se limitaba un tamaño guardado, ni se evitaba que una ventana maximizada sin
 * bordes se pasara del área útil del monitor.
 *
 * AHORA: todo se calcula en las mismas unidades que usa la ventana, dentro del
 * área útil del monitor (sin la barra de tareas), y después de abrir se
 * verifica y se corrige ([verifyAndFix]) dejando la medición en el log.
 */
object WindowGeometry {
    private const val TAG = "WindowGeometry"

    private const val DEFAULT_WIDTH = 1280f
    private const val DEFAULT_HEIGHT = 780f

    /** Mínimos razonables de la UI (siempre limitados por lo que entre en el monitor). */
    private const val MIN_WIDTH = 860f
    private const val MIN_HEIGHT = 560f

    /** Primera vez (sin tamaño guardado): se deja un margen en vez de ocupar todo el monitor. */
    private const val FIRST_RUN_FILL = 0.94f

    /** Margen de tolerancia al comparar (bordes invisibles de Windows, redondeos). */
    private const val TOLERANCE = 4

    /** Una maximizada sin bordes puede pasarse unos píxeles; más que esto ya es un error. */
    private const val MAXIMIZED_OVERSHOOT = 24

    data class Placement(
        val size: DpSize,
        val x: Int,
        val y: Int,
    )

    /** Área útil (sin barra de tareas) del monitor, en unidades AWT (= dp). */
    fun workArea(gc: GraphicsConfiguration): Rectangle {
        val bounds = gc.bounds
        val insets = runCatching { Toolkit.getDefaultToolkit().getScreenInsets(gc) }.getOrNull()
        if (insets == null) return Rectangle(bounds)
        val horizontal = insets.left + insets.right
        val vertical = insets.top + insets.bottom
        // Insets absurdos (más de un cuarto de pantalla): se ignoran.
        if (horizontal > bounds.width / 4 || vertical > bounds.height / 4) return Rectangle(bounds)
        return Rectangle(bounds.x + insets.left, bounds.y + insets.top, bounds.width - horizontal, bounds.height - vertical)
    }

    private fun allConfigurations(): List<GraphicsConfiguration> =
        GraphicsEnvironment
            .getLocalGraphicsEnvironment()
            .screenDevices
            .map { it.defaultConfiguration }

    /** Monitor donde está el puntero del mouse (donde el usuario abrió la app), o el principal. */
    fun activeConfiguration(): GraphicsConfiguration {
        val ge = GraphicsEnvironment.getLocalGraphicsEnvironment()
        val pointer = runCatching { MouseInfo.getPointerInfo()?.location }.getOrNull()
        val atPointer = pointer?.let { p -> allConfigurations().firstOrNull { it.bounds.contains(p) } }
        return atPointer ?: ge.defaultScreenDevice.defaultConfiguration
    }

    /** Monitor que más muestra de [rect] (al menos 120x60), o null si ninguno. */
    private fun configurationShowing(rect: Rectangle): GraphicsConfiguration? =
        allConfigurations()
            .map { gc -> gc to gc.bounds.intersection(rect) }
            .filter { (_, visible) -> !visible.isEmpty && visible.width >= 120 && visible.height >= 60 }
            .maxByOrNull { (_, visible) -> visible.width.toLong() * visible.height }
            ?.first

    /**
     * Tamaño y posición con los que abrir la ventana. [savedSize] / [savedPosition]
     * son lo último guardado (null = nunca se guardó). Nunca devuelve una ventana
     * más grande que el área útil del monitor ni fuera de él.
     */
    fun initialPlacement(
        savedSize: DpSize?,
        savedPosition: Point?,
    ): Placement =
        try {
            val requested = savedSize ?: DpSize(DEFAULT_WIDTH.dp, DEFAULT_HEIGHT.dp)
            val savedHere =
                savedPosition?.let { p ->
                    val rect = Rectangle(p.x, p.y, requested.width.value.toInt(), requested.height.value.toInt())
                    configurationShowing(rect)?.let { it to p }
                }
            val gc = savedHere?.first ?: activeConfiguration()
            val area = workArea(gc)
            val size = fitSize(requested, area, leaveMargin = savedSize == null)
            val origin =
                if (savedHere != null) {
                    clampOrigin(savedHere.second.x, savedHere.second.y, size, area)
                } else {
                    centered(size, area)
                }
            Logger.w(TAG, "Ventana inicial: tamaño=$size pos=(${origin.x},${origin.y}) areaUtil=$area escala=${gc.defaultTransform.scaleX}")
            Placement(size, origin.x, origin.y)
        } catch (e: Throwable) {
            // Sin acceso a la configuración gráfica: tamaño por defecto y que el sistema decida.
            Logger.e(TAG, "No se pudo calcular la ventana inicial: ${e.message}", e)
            Placement(DpSize((DEFAULT_WIDTH * FIRST_RUN_FILL).dp, (DEFAULT_HEIGHT * FIRST_RUN_FILL).dp), 80, 60)
        }

    /**
     * Posición guardada de una ventana secundaria (mini reproductor): se acomoda
     * dentro del área útil del monitor que la muestra, o devuelve null si ya no
     * cae en ninguno (p. ej. se desenchufó ese monitor) para que el llamador use
     * su posición por defecto. Acepta coordenadas negativas (monitores a la
     * izquierda o arriba del principal).
     */
    fun restorePosition(
        savedPosition: Point,
        size: DpSize,
    ): Point? =
        try {
            val rect = Rectangle(savedPosition.x, savedPosition.y, size.width.value.toInt(), size.height.value.toInt())
            val gc = configurationShowing(rect)
            if (gc == null) null else clampOrigin(savedPosition.x, savedPosition.y, size, workArea(gc))
        } catch (e: Throwable) {
            Logger.w(TAG, "No se pudo validar la posición guardada: ${e.message}")
            null
        }

    internal fun fitSize(
        requested: DpSize,
        area: Rectangle,
        leaveMargin: Boolean,
    ): DpSize {
        val fill = if (leaveMargin) FIRST_RUN_FILL else 1f
        val w = finiteOr(requested.width.value, DEFAULT_WIDTH)
        val h = finiteOr(requested.height.value, DEFAULT_HEIGHT)
        val fitW = w.coerceAtMost(area.width * fill).coerceAtLeast(minOf(MIN_WIDTH, area.width.toFloat()))
        val fitH = h.coerceAtMost(area.height * fill).coerceAtLeast(minOf(MIN_HEIGHT, area.height.toFloat()))
        return DpSize(fitW.dp, fitH.dp)
    }

    private fun finiteOr(
        value: Float,
        fallback: Float,
    ): Float = if (value.isFinite() && value > 0f) value else fallback

    internal fun centered(
        size: DpSize,
        area: Rectangle,
    ): Point =
        Point(
            area.x + ((area.width - size.width.value) / 2f).toInt(),
            area.y + ((area.height - size.height.value) / 2f).toInt(),
        )

    internal fun clampOrigin(
        x: Int,
        y: Int,
        size: DpSize,
        area: Rectangle,
    ): Point {
        val w = size.width.value.toInt()
        val h = size.height.value.toInt()
        val maxX = maxOf(area.x, area.x + area.width - w)
        val maxY = maxOf(area.y, area.y + area.height - h)
        return Point(x.coerceIn(area.x, maxX), y.coerceIn(area.y, maxY))
    }

    /**
     * Una ventana sin bordes maximizada por Windows se pasa del monitor (o tapa
     * la barra de tareas) si no se le indica hasta dónde. En el monitor
     * principal se le fija el área útil. En otros monitores se deja como estaba:
     * ahí Windows interpreta esas coordenadas relativas al monitor y no se pudo
     * comprobar en equipos con varios.
     */
    fun updateMaximizedBounds(window: ComposeWindow) {
        if (!RenderConfig.isWindows) return
        try {
            val gc = window.graphicsConfiguration ?: return
            val bounds = gc.bounds
            val target: Rectangle? = if (bounds.x == 0 && bounds.y == 0) workArea(gc) else null
            if (window.maximizedBounds != target) window.maximizedBounds = target
        } catch (e: Throwable) {
            Logger.w(TAG, "No se pudo fijar el área de maximizado: ${e.message}")
        }
    }

    /**
     * Mide la ventana ya abierta, deja el resultado en el log (para poder ver
     * qué pasó en la PC de un usuario sin pedirle nada) y la corrige si quedó
     * fuera del monitor. Devuelve true si tuvo que corregir algo.
     */
    fun verifyAndFix(
        window: ComposeWindow,
        state: WindowState,
    ): Boolean =
        try {
            val gc = window.graphicsConfiguration
            if (gc == null) {
                false
            } else {
                val bounds = gc.bounds
                val area = workArea(gc)
                val wb = window.bounds
                val api = runCatching { window.renderApi.name }.getOrNull()
                Logger.w(
                    TAG,
                    "Ventana abierta: estado=${state.placement} bounds=$wb pantalla=$bounds areaUtil=$area " +
                        "escala=${gc.defaultTransform.scaleX} render=$api",
                )
                when (state.placement) {
                    WindowPlacement.Floating -> fixFloating(window, state, wb, bounds, area)
                    WindowPlacement.Maximized -> fixMaximized(state, wb, bounds, area)
                    else -> false
                }
            }
        } catch (e: Throwable) {
            Logger.w(TAG, "No se pudo verificar la ventana: ${e.message}")
            false
        }

    private fun fixFloating(
        window: ComposeWindow,
        state: WindowState,
        wb: Rectangle,
        bounds: Rectangle,
        area: Rectangle,
    ): Boolean {
        if (window.extendedState and Frame.ICONIFIED != 0) return false
        val outside =
            wb.width > area.width + TOLERANCE ||
                wb.height > area.height + TOLERANCE ||
                wb.x < bounds.x - TOLERANCE ||
                wb.y < bounds.y - TOLERANCE ||
                wb.x + wb.width > bounds.x + bounds.width + TOLERANCE ||
                wb.y + wb.height > bounds.y + bounds.height + TOLERANCE
        if (!outside) return false
        val size = fitSize(DpSize(wb.width.dp, wb.height.dp), area, leaveMargin = false)
        val origin = clampOrigin(wb.x, wb.y, size, area)
        Logger.w(TAG, "La ventana se pasaba del monitor: se ajusta a tamaño=$size pos=(${origin.x},${origin.y})")
        state.size = size
        state.position = WindowPosition(origin.x.dp, origin.y.dp)
        return true
    }

    private fun fixMaximized(
        state: WindowState,
        wb: Rectangle,
        bounds: Rectangle,
        area: Rectangle,
    ): Boolean {
        val overshoot = wb.width > bounds.width + MAXIMIZED_OVERSHOOT || wb.height > bounds.height + MAXIMIZED_OVERSHOOT
        if (!overshoot) return false
        Logger.w(TAG, "La ventana maximizada se pasaba del monitor: se reemplaza por una ventana del tamaño del área útil")
        state.placement = WindowPlacement.Floating
        state.size = DpSize(area.width.dp, area.height.dp)
        state.position = WindowPosition(area.x.dp, area.y.dp)
        return true
    }
}
