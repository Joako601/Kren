package io.github.joako601.finanzas.core.domain.libro

import io.github.joako601.finanzas.core.domain.dinero.Dinero
import io.github.joako601.finanzas.core.domain.dinero.sumar
import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.LocalDate
import kotlinx.datetime.minus
import kotlinx.datetime.monthsUntil
import kotlinx.datetime.plus

/** Lo que entró, lo que salió y lo que solo cambió de lugar: transferencias y pagos de tarjeta. */
public data class SumaDeMovimientos(val entra: Dinero, val sale: Dinero, val movido: Dinero) {
    /** Lo que se dice primero: lo que salió; si nada salió, lo que entró; si tampoco, lo que se movió. */
    val principal: ClaseMovimiento? = when {
        sale.esPositivo -> ClaseMovimiento.GASTO
        entra.esPositivo -> ClaseMovimiento.INGRESO
        movido.esPositivo -> ClaseMovimiento.TRANSFERENCIA
        else -> null
    }

    public fun de(clase: ClaseMovimiento?): Dinero = when (clase) {
        ClaseMovimiento.GASTO -> sale
        ClaseMovimiento.INGRESO -> entra
        ClaseMovimiento.TRANSFERENCIA -> movido
        else -> Dinero.CERO
    }
}

public data class MesDeHistorial(val primerDia: LocalDate, val suma: SumaDeMovimientos)

/**
 * Lo encontrado en el historial, visto por mes. [suma] y [conteo] son del mes elegido o, sin uno, de todo.
 */
public data class ResumenHistorial(
    /** Todos los meses desde que hay historial, también aquellos en los que no se encontró nada. */
    val meses: List<MesDeHistorial>,
    /** `null` = todos los meses. */
    val mes: LocalDate?,
    val suma: SumaDeMovimientos,
    val conteo: Int,
    /** Primer mes con algo encontrado. */
    val desde: LocalDate?,
    /** Lo encontrado está en dos meses o más. */
    val variosMeses: Boolean,
    /** Lo de un mes normal; `null` si un mes está elegido o si no hay dos meses completos que promediar. */
    val alMes: Dinero?,
    /**
     * Cuánto más (o menos, en negativo) salió que en el mes anterior. El mes en curso se compara hasta el
     * mismo día. `null` si no hay contra qué comparar.
     */
    val contraElAnterior: Dinero?,
)

/** Lo que cambió lo que tienes: ingresos menos gastos. Transferencias y pagos de tarjeta no cuentan. */
public fun List<MovimientoResumido>.neto(): Dinero = sumar().let { it.entra - it.sale }

private fun List<MovimientoResumido>.sumar(): SumaDeMovimientos {
    fun de(vararg clases: ClaseMovimiento) = filter { it.clase in clases }.map { it.monto }.sumar()
    return SumaDeMovimientos(
        entra = de(ClaseMovimiento.INGRESO),
        sale = de(ClaseMovimiento.GASTO),
        movido = de(ClaseMovimiento.TRANSFERENCIA, ClaseMovimiento.PAGO_TARJETA),
    )
}

public val LocalDate.primerDiaDelMes: LocalDate get() = LocalDate(year, month, 1)

/** El último mes con movimientos, sin pasar del actual: en un mes recién empezado se ve el anterior. */
public fun ultimoMesCon(todos: List<MovimientoResumido>, hoy: LocalDate): LocalDate? =
    todos.map { it.movimiento.fecha }.let { fechas -> fechas.filter { it <= hoy }.maxOrNull() ?: fechas.minOrNull() }?.primerDiaDelMes

/**
 * Resume [hallados], que son [todos] o los que pasaron un filtro. [mes] es el día 1 del mes elegido.
 *
 * El mes en que se empezó a usar la app casi siempre está incompleto: no entra en promedios ni comparaciones.
 */
public fun resumirHistorial(
    todos: List<MovimientoResumido>,
    hallados: List<MovimientoResumido>,
    mes: LocalDate?,
    hoy: LocalDate,
): ResumenHistorial {
    val inicio = todos.minOfOrNull { it.movimiento.fecha }
        ?: return ResumenHistorial(emptyList(), mes, emptyList<MovimientoResumido>().sumar(), 0, null, false, null, null)
    val esteMes = hoy.primerDiaDelMes
    val final = maxOf(todos.maxOf { it.movimiento.fecha }.primerDiaDelMes, esteMes)
    val porMes = hallados.groupBy { it.movimiento.fecha.primerDiaDelMes }
    val meses = List(inicio.primerDiaDelMes.monthsUntil(final) + 1) { k ->
        val primerDia = inicio.primerDiaDelMes.plus(k, DateTimeUnit.MONTH)
        MesDeHistorial(primerDia, porMes[primerDia].orEmpty().sumar())
    }
    val primerCompleto = if (inicio.day == 1) inicio else inicio.primerDiaDelMes.plus(1, DateTimeUnit.MONTH)
    val visibles = if (mes == null) hallados else porMes[mes].orEmpty()
    val suma = visibles.sumar()
    val desde = porMes.keys.minOrNull()
    return ResumenHistorial(
        meses = meses,
        mes = mes,
        suma = suma,
        conteo = visibles.size,
        desde = desde,
        variosMeses = porMes.size > 1,
        alMes = if (mes != null || desde == null || porMes.size < 2) {
            null
        } else {
            val completos = meses.filter { it.primerDia >= maxOf(desde, primerCompleto) && it.primerDia < esteMes }
            val total = completos.map { it.suma.de(suma.principal) }.sumar()
            if (completos.size < 2 || total.esCero) null else Dinero((total.centavos + completos.size / 2) / completos.size)
        },
        contraElAnterior = mes?.let { diferenciaConElAnterior(porMes, it, primerCompleto, hoy) },
    )
}

private fun diferenciaConElAnterior(
    porMes: Map<LocalDate, List<MovimientoResumido>>,
    mes: LocalDate,
    primerCompleto: LocalDate,
    hoy: LocalDate,
): Dinero? {
    val anterior = mes.minus(1, DateTimeUnit.MONTH)
    if (anterior < primerCompleto || mes > hoy) return null
    fun sale(de: LocalDate) = porMes[de].orEmpty()
        .filter { mes != hoy.primerDiaDelMes || it.movimiento.fecha.day <= hoy.day }
        .sumar().sale
    val antes = sale(anterior)
    val ahora = sale(mes)
    return (ahora - antes).takeIf { ahora.esPositivo && antes.esPositivo && !it.esCero }
}

/** Si [escrito] es el principio de este monto: "450" encuentra $450.00 y $450.50; "$1,290", $1,290.00. */
public fun Dinero.empiezaCon(escrito: String): Boolean {
    val cifras = escrito.filterNot { it == '$' || it == ',' || it.isWhitespace() }
    return cifras.isNotEmpty() && cifras.first() != '.' &&
        absoluto().formatear().filterNot { it == '$' || it == ',' }.startsWith(cifras)
}
