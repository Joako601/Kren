package io.github.joako601.finanzas.widget

import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.os.Bundle
import android.util.Log
import android.view.View
import android.widget.RemoteViews
import io.github.joako601.finanzas.Contenedor
import io.github.joako601.finanzas.ETIQUETA_LOG
import io.github.joako601.finanzas.R
import io.github.joako601.finanzas.recordatorios.enSegundoPlano
import io.github.joako601.finanzas.ui.formatoCercano
import io.github.joako601.finanzas.ui.formatoDiaSemana
import io.github.joako601.finanzas.ui.perfil.PreferenciasPrivacidad
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay

/**
 * Lo común de los widgets (D-034, D-046). Se actualizan al salir de la app, que es donde cambian los
 * datos, y cada 6 horas por el cambio de día. Todos salen del mismo cálculo que Inicio.
 */
abstract class WidgetKren : AppWidgetProvider() {

    /** Cómo se ve con [datos]; `null` si no hay cuentas o no se pudo leer. [ancho] del widget en dp. */
    internal abstract fun vistas(contexto: Context, datos: DatosWidget?, ancho: Int): RemoteViews

    override fun onUpdate(context: Context, manager: AppWidgetManager, ids: IntArray) = actualizar(context)

    // Al cambiarlo de tamaño, las barras se dibujan otra vez a su medida.
    override fun onAppWidgetOptionsChanged(context: Context, manager: AppWidgetManager, id: Int, opciones: Bundle) = actualizar(context)

    private fun actualizar(contexto: Context) =
        enSegundoPlano(contexto, "el widget") { actualizarWidgets(contexto, it, listOf(this)) }
}

private val WIDGETS =
    listOf(WidgetDisponible(), WidgetFlujo(), WidgetSigue(), WidgetRegistrar(), WidgetLogo(), WidgetTarjeta(), WidgetMeta())

private const val ANCHO_SIN_MEDIDA = 320

/** Redibuja [cuales], con un solo cálculo para todos. No hace nada si no hay ninguno puesto. */
internal suspend fun actualizarWidgets(contexto: Context, contenedor: Contenedor, cuales: List<WidgetKren> = WIDGETS) {
    val manager = AppWidgetManager.getInstance(contexto) ?: return
    val puestos = cuales.flatMap { widget -> manager.getAppWidgetIds(ComponentName(contexto, widget.javaClass)).map { widget to it } }
    if (puestos.isEmpty()) return
    // Al salir, deja terminar un guardado. En frío, deja cargar los días inhábiles: sin ellos
    // la cifra podría no ser la de Inicio.
    // shortcut: espera fija; si la caché de Mercado tarda más, usar una señal de "ya cargó".
    delay(1_000)
    val datos = try {
        contenedor.calculoAlDia().paraWidget(oculto = !PreferenciasPrivacidad(contexto).montosEnWidget)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        Log.w(ETIQUETA_LOG, "Los widgets no pudieron leer el disponible", e)
        null
    }
    puestos.forEach { (widget, id) ->
        val ancho = manager.getAppWidgetOptions(id).getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH).takeIf { it > 0 } ?: ANCHO_SIN_MEDIDA
        manager.updateAppWidget(id, widget.vistas(contexto, datos, ancho))
    }
}

/** El disponible real y registrar, en un renglón. */
class WidgetDisponible : WidgetKren() {
    override fun vistas(contexto: Context, datos: DatosWidget?, ancho: Int) = contexto.vistas(R.layout.widget_disponible).apply {
        val tapado = datos?.oculto == true
        setTextViewText(R.id.widget_cifra, datos?.disponible ?: contexto.getString(R.string.widget_sin_dato))
        datos?.let { setContentDescription(R.id.widget_cifra, contexto.getString(R.string.widget_disponible_leido, it.disponible)) }
        setViewVisibility(R.id.widget_cifra, if (tapado) View.INVISIBLE else View.VISIBLE)
        setViewVisibility(R.id.widget_tapado, if (tapado) View.VISIBLE else View.GONE)
        setOnClickPendingIntent(R.id.widget_registrar, Accesos.alAbrir(contexto, Accesos.REGISTRAR))
    }
}

/** Lo que tienes, lo que queda libre y lo apartado, con el logo a escala. */
class WidgetFlujo : WidgetKren() {
    override fun vistas(contexto: Context, datos: DatosWidget?, ancho: Int) = contexto.vistas(R.layout.widget_flujo).apply {
        val densidad = contexto.resources.displayMetrics.density
        fun barra(largo: Float, apartado: Boolean) =
            dibujarBarra(((ancho - 2 * MARGEN) * densidad).toInt(), (ALTO_BARRA * densidad).toInt(), largo, apartado, densidad)
        setTextViewText(R.id.widget_cifra, datos?.disponible ?: contexto.getString(R.string.widget_sin_dato))
        datos?.let { setContentDescription(R.id.widget_cifra, contexto.getString(R.string.widget_disponible_leido, it.disponible)) }
        setTextViewText(R.id.widget_tienes, datos?.let { contexto.getString(R.string.widget_tienes, it.enCuentas) }.orEmpty())
        setTextViewText(R.id.widget_apartado, datos?.let { contexto.getString(R.string.widget_apartado, it.apartado) }.orEmpty())
        setImageViewBitmap(R.id.widget_barra_tienes, barra(datos?.barraTienes ?: 1f, apartado = false))
        setImageViewBitmap(R.id.widget_barra_apartado, barra(datos?.barraApartado ?: 1f, apartado = true))
    }

    private companion object {
        // Los de widget_flujo.xml, en dp.
        const val MARGEN = 22
        const val ALTO_BARRA = 44
    }
}

/** Los siguientes pagos e ingresos. */
class WidgetSigue : WidgetKren() {
    override fun vistas(contexto: Context, datos: DatosWidget?, ancho: Int) = contexto.vistas(R.layout.widget_sigue, Accesos.PROXIMOS).apply {
        val proximos = datos?.proximos.orEmpty()
        setTextViewText(R.id.widget_vacio, contexto.getString(if (datos == null) R.string.widget_sin_dato else R.string.widget_sigue_vacio))
        setViewVisibility(R.id.widget_vacio, if (proximos.isEmpty()) View.VISIBLE else View.GONE)
        removeAllViews(R.id.widget_filas)
        proximos.forEach { proximo ->
            addView(
                R.id.widget_filas,
                RemoteViews(contexto.packageName, R.layout.widget_sigue_fila).apply {
                    setTextViewText(R.id.widget_nombre, proximo.nombre)
                    setTextViewText(R.id.widget_fecha, "${proximo.fecha.formatoDiaSemana()} ${proximo.fecha.day}")
                    setTextViewText(R.id.widget_monto, proximo.monto)
                },
            )
        }
        // Con menos de cuatro, las filas conservan su alto en vez de estirarse.
        repeat(if (proximos.isEmpty()) 0 else PROXIMOS_EN_WIDGET - proximos.size) {
            addView(R.id.widget_filas, RemoteViews(contexto.packageName, R.layout.widget_sigue_fila))
        }
    }
}

/** Lo que toca hoy y las tres formas de registrar. */
class WidgetRegistrar : WidgetKren() {
    override fun vistas(contexto: Context, datos: DatosWidget?, ancho: Int) = contexto.vistas(R.layout.widget_registrar).apply {
        setTextViewText(R.id.widget_cifra, datos?.let { it.paraHoy ?: it.disponible } ?: contexto.getString(R.string.widget_sin_dato))
        // Sin un ingreso en puerta no hay entre qué días repartir: se enseña el disponible, y lo dice.
        val nota = datos?.let { if (it.paraHoy != null) R.string.widget_para_hoy else R.string.disponible_real }
        setTextViewText(R.id.widget_nota, nota?.let(contexto::getString).orEmpty())
        setOnClickPendingIntent(R.id.widget_registrar, Accesos.alAbrir(contexto, Accesos.REGISTRAR))
        setOnClickPendingIntent(R.id.widget_dictar, Accesos.alAbrir(contexto, Accesos.DICTAR))
        setOnClickPendingIntent(R.id.widget_foto, Accesos.alAbrir(contexto, Accesos.FOTO))
    }
}

/** El logo a escala, sin cifras: arriba lo que tienes, abajo lo apartado. */
class WidgetLogo : WidgetKren() {
    override fun vistas(contexto: Context, datos: DatosWidget?, ancho: Int) = contexto.vistas(R.layout.widget_logo).apply {
        val logo = dibujarLogo(
            datos?.barraTienes ?: 1f, datos?.barraApartado ?: 1f, contexto.getColor(R.color.widget_verde), contexto.resources.displayMetrics.density,
        )
        setImageViewBitmap(R.id.widget_logo, logo)
    }
}

/** Cuánto falta para pagar la siguiente tarjeta. */
class WidgetTarjeta : WidgetKren() {
    override fun vistas(contexto: Context, datos: DatosWidget?, ancho: Int): RemoteViews {
        val tarjeta = datos?.tarjeta
        return contexto.vistas(R.layout.widget_tarjeta, if (tarjeta == null) null else Accesos.VER_TARJETA, tarjeta?.id).apply {
            setTextViewText(R.id.widget_nombre, tarjeta?.nombre ?: contexto.getString(R.string.widget_tarjeta))
            setTextViewText(
                R.id.widget_cifra,
                when {
                    datos == null -> contexto.getString(R.string.widget_sin_dato)
                    tarjeta == null -> contexto.getString(R.string.widget_tarjeta_vacio)
                    tarjeta.vencida -> contexto.getString(R.string.widget_tarjeta_vencida)
                    tarjeta.dias == 0 -> contexto.getString(R.string.widget_tarjeta_hoy)
                    else -> contexto.resources.getQuantityString(R.plurals.widget_tarjeta_dias, tarjeta.dias, tarjeta.dias)
                },
            )
            setProgressBar(R.id.widget_avance, 100, tarjeta?.avance ?: 0, false)
        }
    }
}

/** Lo que llevas de la meta más cercana. */
class WidgetMeta : WidgetKren() {
    override fun vistas(contexto: Context, datos: DatosWidget?, ancho: Int) = contexto.vistas(R.layout.widget_meta).apply {
        val meta = datos?.meta
        val sinMeta = if (datos == null) R.string.widget_sin_dato else R.string.widget_meta_vacio
        setTextViewText(R.id.widget_nombre, meta?.nombre ?: contexto.getString(sinMeta))
        val fecha = meta?.fecha
        setTextViewText(R.id.widget_fecha, fecha?.formatoCercano(datos.hoy).orEmpty())
        setViewVisibility(R.id.widget_fecha, if (fecha == null) View.GONE else View.VISIBLE)
        setTextViewText(R.id.widget_monto, meta?.monto.orEmpty())
    }
}

/** El diseño [layout]; tocar el fondo abre Kren en [accion], o donde se quedó. */
private fun Context.vistas(layout: Int, accion: String? = null, id: Long? = null) = RemoteViews(packageName, layout).apply {
    setOnClickPendingIntent(R.id.widget_raiz, if (accion == null) Accesos.alAbrir(this@vistas) else Accesos.alAbrir(this@vistas, accion, id))
}
