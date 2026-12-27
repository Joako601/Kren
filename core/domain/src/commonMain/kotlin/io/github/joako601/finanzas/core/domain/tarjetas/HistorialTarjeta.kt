package io.github.joako601.finanzas.core.domain.tarjetas

import io.github.joako601.finanzas.core.domain.dinero.Dinero
import io.github.joako601.finanzas.core.domain.dinero.sumar
import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.LocalDate
import kotlinx.datetime.daysUntil
import kotlinx.datetime.minus

/** Cómo le fue a un corte frente a su pago para no generar intereses. */
public sealed interface ResultadoCorte {
    /** Falta pagar y quedan [dias]; 0 = vence hoy. */
    public data class EnCurso(val dias: Int) : ResultadoCorte

    /** Es el último corte, falta pagar y su fecha límite pasó hace [dias]. */
    public data class Vencido(val dias: Int) : ResultadoCorte

    public data class ATiempo(val fecha: LocalDate) : ResultadoCorte

    /** Se cubrió [dias] después de su fecha límite. */
    public data class Tarde(val fecha: LocalDate, val dias: Int) : ResultadoCorte

    /** Llegó el siguiente corte y quedó [falta] sin pagar. */
    public data class Incompleto(val falta: Dinero) : ResultadoCorte

    /** No falta nada, pero no por sus pagos: no pedían nada, o lo cubrió una devolución o un saldo a favor. */
    public data object Cubierto : ResultadoCorte
}

/** Un estado de cuenta capturado y lo que se pagó de él. */
public data class CorteDeTarjeta(val estado: EstadoDeCuenta, val pagado: Dinero, val resultado: ResultadoCorte)

/** Del último corte al pago del siguiente: las cuatro fechas entre las que cae hoy. */
public data class CicloTarjeta(
    val corte: LocalDate,
    val limite: LocalDate,
    val proximoCorte: LocalDate,
    val proximoLimite: LocalDate,
)

/**
 * Los cortes de [estados] (una sola tarjeta, del más reciente al más viejo). A cada uno le tocan los
 * pagos después de su corte (S4) y hasta el siguiente capturado; al último, todos los que sigan.
 * El último nunca pide más que la [deuda] de hoy, igual que [situacionTarjeta].
 */
internal fun cortesDe(estados: List<EstadoDeCuenta>, pagos: List<PagoATarjeta>, hoy: LocalDate, deuda: Dinero): List<CorteDeTarjeta> =
    estados.mapIndexed { i, estado ->
        val siguiente = estados.getOrNull(i - 1)?.fechaCorte
        val suyos = pagos.filter { it.fecha > estado.fechaCorte && (siguiente == null || it.fecha <= siguiente) }.sortedBy { it.fecha }
        val pagado = suyos.map { it.monto }.sumar()
        var suma = Dinero.CERO
        val cubiertoEl = suyos.firstOrNull {
            suma += it.monto
            suma >= estado.pagoSinIntereses
        }?.fecha
        val falta = (estado.pagoSinIntereses - pagado).let { if (siguiente == null) minOf(it, maxOf(deuda, Dinero.CERO)) else it }
        val pasados = estado.fechaLimite.daysUntil(cubiertoEl ?: hoy)
        CorteDeTarjeta(
            estado,
            pagado,
            when {
                cubiertoEl != null -> if (pasados > 0) ResultadoCorte.Tarde(cubiertoEl, pasados) else ResultadoCorte.ATiempo(cubiertoEl)
                !falta.esPositivo -> ResultadoCorte.Cubierto
                siguiente != null -> ResultadoCorte.Incompleto(falta)
                pasados > 0 -> ResultadoCorte.Vencido(pasados)
                else -> ResultadoCorte.EnCurso(-pasados)
            },
        )
    }

/** El ciclo de [hoy]. El día del corte sigue siendo del que termina: lo que se compra todavía entra en él. */
internal fun cicloDe(tarjeta: Tarjeta, estados: List<EstadoDeCuenta>, hoy: LocalDate, calendario: CalendarioBancario): CicloTarjeta {
    val corte = CalendarioTarjeta.ultimoCorteHasta(tarjeta, hoy.minus(1, DateTimeUnit.DAY))
    val proximo = CalendarioTarjeta.siguienteCorteDesde(tarjeta, hoy)
    val real = estadoDelCorte(estados, corte)
    return CicloTarjeta(
        corte = real?.fechaCorte ?: corte,
        limite = real?.fechaLimite ?: calendario.limite(tarjeta, corte),
        proximoCorte = proximo,
        proximoLimite = calendario.limite(tarjeta, proximo),
    )
}
