package io.github.joako601.finanzas.core.domain.libro

import io.github.joako601.finanzas.core.domain.dinero.Dinero
import io.github.joako601.finanzas.core.domain.dinero.sumar
import kotlinx.datetime.LocalDate

/** Qué fue cada movimiento con una persona. Pagar acerca a estar a mano; prestar aleja. */
public enum class PasoConPersona { LE_PRESTASTE, LE_PAGASTE, TE_PAGO, TE_PRESTO, YA_TE_DEBIA, YA_LE_DEBIAS, AJUSTE }

/** Qué es dar ([leDoy]) o recibir dinero cuando el saldo es [antes]: positivo = te debe; negativo = le debes. */
public fun pasoAlMover(antes: Dinero, leDoy: Boolean): PasoConPersona = when {
    leDoy -> if (antes.esNegativo) PasoConPersona.LE_PAGASTE else PasoConPersona.LE_PRESTASTE
    else -> if (antes.esPositivo) PasoConPersona.TE_PAGO else PasoConPersona.TE_PRESTO
}

/** Un movimiento con una persona y el saldo que dejó. */
public data class MovimientoConPersona(
    val resumen: MovimientoResumido,
    val paso: PasoConPersona,
    /** Cuánto cambió el saldo: positivo si le diste. */
    val cambio: Dinero,
    val queda: Dinero,
)

/** Todo lo que se han dado tú y una persona (D-042), del movimiento más viejo al más nuevo. */
public data class CuentaConPersona(
    val movimientos: List<MovimientoConPersona> = emptyList(),
    /** Desde cuándo te debe, le debes o están a mano; un pago parcial no la mueve. `null` sin movimientos. */
    val desde: LocalDate? = null,
) {
    /** Positivo = te debe; negativo = le debes. */
    val saldo: Dinero get() = movimientos.lastOrNull()?.queda ?: Dinero.CERO

    /** Cómo cerró cada día anterior a [hoy]: lo de hoy todavía no dura nada y ya lo dice [saldo]. */
    public fun tramos(hoy: LocalDate): List<MovimientoConPersona> = movimientos
        .filterIndexed { i, m -> m.fecha < hoy && movimientos.getOrNull(i + 1)?.fecha != m.fecha }
}

public val MovimientoConPersona.fecha: LocalDate get() = resumen.movimiento.fecha

/** Cuánto movió el saldo de [cuenta]. */
public fun Movimiento.cambioEn(cuenta: CuentaId): Dinero = asientos.filter { it.cuenta == cuenta }.map { it.monto }.sumar()

public fun Iterable<MovimientoResumido>.cuentaCon(persona: CuentaId): CuentaConPersona {
    var saldo = Dinero.CERO
    var desde: LocalDate? = null
    val movimientos = filter { it.persona?.id == persona }
        .sortedWith(compareBy({ it.movimiento.fecha }, { it.movimiento.id?.valor }))
        .map { resumen ->
            val antes = saldo
            val cambio = resumen.movimiento.cambioEn(persona)
            saldo = antes + cambio
            if (desde == null || saldo.lado != antes.lado) desde = resumen.movimiento.fecha
            val paso = when {
                resumen.esAjuste -> PasoConPersona.AJUSTE
                resumen.clase == ClaseMovimiento.SALDO_INICIAL -> if (cambio.esPositivo) PasoConPersona.YA_TE_DEBIA else PasoConPersona.YA_LE_DEBIAS
                else -> pasoAlMover(antes, leDoy = cambio.esPositivo)
            }
            MovimientoConPersona(resumen, paso, cambio, saldo)
        }
    return CuentaConPersona(movimientos, desde)
}

/** De qué lado de la línea está un saldo: 1 = te debe, -1 = le debes, 0 = a mano. */
private val Dinero.lado: Int get() = compareTo(Dinero.CERO)

/** Cómo quedaría la cuenta con alguien al mover dinero. */
public enum class ResultadoConPersona { A_MANO, TE_DEBERIA, TE_FALTARIA_COBRAR, LE_DEBERIAS, TE_FALTARIA_PAGAR, DE_MAS_LE_DEBERIAS, DE_MAS_TE_DEBERIA }

/** De un saldo [antes] a uno que [queda]. */
public fun resultadoAlMover(antes: Dinero, queda: Dinero): ResultadoConPersona = when {
    queda.esCero -> ResultadoConPersona.A_MANO
    queda.esPositivo -> when {
        antes.esNegativo -> ResultadoConPersona.DE_MAS_TE_DEBERIA
        queda < antes -> ResultadoConPersona.TE_FALTARIA_COBRAR
        else -> ResultadoConPersona.TE_DEBERIA
    }
    antes.esPositivo -> ResultadoConPersona.DE_MAS_LE_DEBERIAS
    queda > antes -> ResultadoConPersona.TE_FALTARIA_PAGAR
    else -> ResultadoConPersona.LE_DEBERIAS
}

/** Lo que te deben entre todos y lo que debes entre todos, los dos en positivo. */
public data class TotalConPersonas(val teDeben: Dinero, val debes: Dinero)

/** `null` si no hay dos personas del mismo lado: su total sería el saldo que ya se ve en su renglón. */
public fun totalConPersonas(saldos: List<Dinero>): TotalConPersonas? {
    val (teDeben, debes) = saldos.filterNot { it.esCero }.partition { it.esPositivo }
    return if (teDeben.size < 2 && debes.size < 2) null else TotalConPersonas(teDeben.sumar(), -debes.sumar())
}
