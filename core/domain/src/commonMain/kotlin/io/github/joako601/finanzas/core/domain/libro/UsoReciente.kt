package io.github.joako601.finanzas.core.domain.libro

import io.github.joako601.finanzas.core.domain.dinero.Dinero
import io.github.joako601.finanzas.core.domain.dinero.sumar
import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.LocalDate
import kotlinx.datetime.minus

/** Cuánto se usa una cuenta o una categoría. */
public data class Uso(
    /** Movimientos recientes que la tocan. */
    val veces: Int = 0,
    /** De esos, cuántos son gastos; en una categoría de ingreso, ninguno. */
    val gastos: Int = 0,
    /** En una cuenta, lo gastado con ella; en una categoría, lo que suma. */
    val monto: Dinero = Dinero.CERO,
    /** La última vez, aunque ya no sea reciente; `null` = nunca. */
    val ultima: LocalDate? = null,
)

/** El uso de cada cuenta y categoría en los últimos [DIAS] días (D-044). */
public data class UsoReciente(
    val hoy: LocalDate,
    /** Desde cuándo se cuenta: hace [DIAS] días, o el primer movimiento si es más reciente. */
    val desde: LocalDate,
    /** `false` si en Kren todavía no hay [DIAS] días: un promedio al mes saldría más bajo de lo real. */
    val completo: Boolean,
    val gastado: Dinero,
    val recibido: Dinero,
    private val usos: Map<CuentaId, Uso>,
) {
    public fun de(id: CuentaId): Uso = usos[id] ?: Uso()

    /** Lo que sale al mes, o `null` si todavía no se puede saber. */
    public fun alMes(uso: Uso): Dinero? = Dinero(uso.monto.centavos / (DIAS / 30)).takeIf { completo && it.esPositivo }

    /** Qué parte de lo [gastado] es [uso], de 1 a 100; solo dice 100 si es todo. */
    public fun porcentajeDeLoGastado(uso: Uso): Int {
        val entero = ((uso.monto.centavos * 100 + gastado.centavos / 2) / gastado.centavos).toInt()
        return entero.coerceIn(1, if (uso.monto < gastado) 99 else 100)
    }

    public companion object {
        public const val DIAS: Int = 90
    }
}

/**
 * Cuenta el uso de cada cuenta y categoría. Un saldo inicial o su corrección no es usarla, y un
 * movimiento con fecha futura todavía no pasa.
 */
public fun usoReciente(cuentas: List<Cuenta>, movimientos: List<Movimiento>, hoy: LocalDate): UsoReciente {
    val porId = cuentas.associateBy { it.id }
    val hechos = movimientos.filter { it.fecha <= hoy }.map { it.resumir(porId) }.filter { it.clase != ClaseMovimiento.SALDO_INICIAL }
    val hace90 = hoy.minus(UsoReciente.DIAS - 1, DateTimeUnit.DAY)
    val primero = hechos.minOfOrNull { it.movimiento.fecha }
    val usos = hechos
        .flatMap { m -> listOfNotNull(m.cuenta, m.contraparte, m.categoria).map { it.id to m } }
        .groupBy({ it.first }, { it.second })
        .mapValues { (id, suyos) ->
            val recientes = suyos.filter { it.movimiento.fecha >= hace90 }
            val gastos = recientes.filter { it.clase == ClaseMovimiento.GASTO }
            Uso(
                veces = recientes.size,
                gastos = gastos.size,
                monto = (if (porId[id]?.tipo == TipoCuenta.INGRESO) recientes else gastos).map { it.monto }.sumar(),
                ultima = suyos.maxOf { it.movimiento.fecha },
            )
        }
    fun total(clase: ClaseMovimiento) = hechos.filter { it.clase == clase && it.movimiento.fecha >= hace90 }.map { it.monto }.sumar()
    return UsoReciente(
        hoy = hoy,
        desde = maxOf(hace90, primero ?: hoy),
        completo = primero != null && primero <= hace90,
        gastado = total(ClaseMovimiento.GASTO),
        recibido = total(ClaseMovimiento.INGRESO),
        usos = usos,
    )
}
