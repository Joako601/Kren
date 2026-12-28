package io.github.joako601.finanzas.widget

import io.github.joako601.finanzas.core.domain.dinero.Dinero
import io.github.joako601.finanzas.core.domain.disponible.LineaDeTiempo
import io.github.joako601.finanzas.core.domain.disponible.TipoEvento
import io.github.joako601.finanzas.core.domain.libro.TipoCuenta
import io.github.joako601.finanzas.core.domain.metas.AnalizadorMetas
import io.github.joako601.finanzas.core.domain.metas.EstadoMetaAhorro
import io.github.joako601.finanzas.core.ui.MONTO_OCULTO
import io.github.joako601.finanzas.ui.disponible.CalculoLinea
import kotlinx.datetime.LocalDate

internal const val PROXIMOS_EN_WIDGET = 4

/** Un pago o ingreso por llegar. [monto] ya viene escrito, con `+` si entra, o tapado. */
internal data class ProximoWidget(val nombre: String, val fecha: LocalDate, val monto: String)

/** La tarjeta que se paga primero. [avance] va de 0 a 100 conforme se acerca su fecha límite. */
internal data class TarjetaWidget(val id: Long, val nombre: String, val dias: Int, val vencida: Boolean, val avance: Int)

/** [monto] es lo apartado, ya escrito o tapado. */
internal data class MetaWidget(val nombre: String, val fecha: LocalDate?, val monto: String)

/**
 * Lo que enseñan los widgets, con los montos ya escritos. Con los montos del widget apagados
 * (Perfil → Privacidad) aquí ya no hay cifras: quien dibuja no puede enseñar una por error.
 */
internal data class DatosWidget(
    val hoy: LocalDate,
    val oculto: Boolean,
    val enCuentas: String,
    val disponible: String,
    val apartado: String,
    /** Lo que toca gastar hoy; `null` si no se espera ningún ingreso o no queda nada. */
    val paraHoy: String?,
    /** Largo de las dos barras, de 0 a 1. Iguales, como en el logo, si los montos van tapados. */
    val barraTienes: Float,
    val barraApartado: Float,
    val proximos: List<ProximoWidget>,
    val tarjeta: TarjetaWidget?,
    val meta: MetaWidget?,
)

/** `null` sin cuentas: un widget no inventa un $0. */
internal fun CalculoLinea.paraWidget(oculto: Boolean): DatosWidget? {
    if (cuentas.none { it.tipo == TipoCuenta.ACTIVO }) return null
    fun texto(monto: Dinero) = if (oculto) MONTO_OCULTO else monto.formatear().removeSuffix(".00")
    val mayor = maxOf(linea.enCuentas, linea.comprometido).centavos
    fun barra(monto: Dinero) = if (oculto || mayor <= 0) 1f else (monto.centavos.toFloat() / mayor).coerceIn(0f, 1f)
    val pago = linea.eventos.firstOrNull { it.tipo == TipoEvento.PAGO_TARJETA && it.tarjeta != null }
    val metas = AnalizadorMetas.analizar(metas, hoy).metasActivas
    val meta = (metas.firstOrNull { it.estado == EstadoMetaAhorro.EN_CURSO } ?: metas.firstOrNull())?.meta
    return DatosWidget(
        hoy = hoy,
        oculto = oculto,
        enCuentas = texto(linea.enCuentas),
        disponible = texto(linea.disponible),
        apartado = texto(linea.comprometido),
        // A pesos cerrados y hacia abajo: es una guía para el día, no un saldo.
        paraHoy = linea.disponibleAlDia?.let { texto(Dinero(it.centavos / 100 * 100)) },
        barraTienes = barra(linea.enCuentas),
        barraApartado = barra(linea.comprometido),
        proximos = linea.eventos.filter { it.mueveDinero }.take(PROXIMOS_EN_WIDGET).map {
            ProximoWidget(it.nombre, it.fecha, (if (it.tipo == TipoEvento.INGRESO_ESPERADO && !oculto) "+" else "") + texto(it.monto))
        },
        tarjeta = pago?.let {
            val dias = linea.diaDe(it)
            TarjetaWidget(it.tarjeta!!.valor, it.nombre, dias, it.vencido, 100 - 100 * dias / LineaDeTiempo.DIAS)
        },
        meta = meta?.let { MetaWidget(it.nombre, it.fechaLimite, texto(it.apartado)) },
    )
}
