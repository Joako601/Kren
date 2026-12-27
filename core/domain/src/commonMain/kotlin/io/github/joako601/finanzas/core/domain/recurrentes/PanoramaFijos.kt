package io.github.joako601.finanzas.core.domain.recurrentes

import io.github.joako601.finanzas.core.domain.dinero.Dinero
import io.github.joako601.finanzas.core.domain.dinero.sumar
import io.github.joako601.finanzas.core.domain.libro.ClaseRegistro
import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.LocalDate
import kotlinx.datetime.daysUntil
import kotlinx.datetime.minus
import kotlinx.datetime.plus

/** Si una fecha de la serie ya se registró u omitió, si pasó sin registrarse o si todavía no llega. */
public enum class EstadoFijo { YA_PASO, PENDIENTE, POR_VENIR }

public data class FechaDeFijo(val fijo: Recurrente, val fecha: LocalDate, val estado: EstadoFijo)

/** Un mes del calendario con todo lo fijo que cae en él, por fecha. */
public data class MesDeFijos(val primerDia: LocalDate, val fechas: List<FechaDeFijo>) {
    val dias: Int = primerDia.daysUntil(primerDia.plus(1, DateTimeUnit.MONTH))
    val entra: Dinero = fechas.totalDe(ClaseRegistro.INGRESO)
    val sale: Dinero = fechas.totalDe(ClaseRegistro.GASTO)

    /** Lo que cae cada día del mes; los días sin nada no vienen. */
    val porDia: Map<Int, List<FechaDeFijo>> = fechas.groupBy { it.fecha.day }
}

public fun List<FechaDeFijo>.totalDe(clase: ClaseRegistro): Dinero =
    filter { it.fijo.clase == clase }.map { it.fijo.montoEstimado }.sumar()

/**
 * El mes en que más sale por un pago que no es de cada mes ([por]). [cobrosAntes]: cuántas veces
 * llega el ingreso principal antes de esa fecha, sin contar los que ya se registraron.
 */
public data class MesPesado(val mes: MesDeFijos, val por: FechaDeFijo, val cobrosAntes: Int) {
    /** Lo que hay que apartar de cada cobro; se redondea hacia arriba para que alcance. */
    val porCobro: Dinero? =
        if (cobrosAntes == 0) null else Dinero((por.fijo.montoEstimado.centavos + cobrosAntes - 1) / cobrosAntes)
}

/** Lo fijo visto por mes: cuánto entra y sale en uno normal y qué cae en cada uno de los próximos doce. */
public data class PanoramaFijos(
    val entraAlMes: Dinero,
    /** Pagos que caen todos los meses, del que más pesa al que menos. */
    val deCadaMes: List<Recurrente>,
    /** Pagos bimestrales, anuales o más espaciados, en el mismo orden. */
    val deVezEnCuando: List<Recurrente>,
    val meses: List<MesDeFijos>,
    val pesado: MesPesado?,
) {
    val saleAlMes: Dinero = (deCadaMes + deVezEnCuando).map { it.alMes }.sumar()
    val quedaAlMes: Dinero get() = entraAlMes - saleAlMes

    /** Lo más que entra o sale en un solo día de los doce meses: con esa medida se comparan todos. */
    val mayorDeUnDia: Dinero = meses.flatMap { it.porDia.values }
        .maxOfOrNull { maxOf(it.totalDe(ClaseRegistro.INGRESO), it.totalDe(ClaseRegistro.GASTO)) } ?: Dinero.CERO
}

/**
 * Lo que la serie pesa en un mes normal: un pago anual cuenta una doceava parte. Con días fijos se usa
 * el año de 365.25 días, que da 4.35 semanas por mes (con 4 faltaría casi un mes al año).
 */
public val Recurrente.alMes: Dinero
    get() {
        val centavos = montoEstimado.centavos
        return when (val cada = periodicidad) {
            is Periodicidad.CadaDias -> Dinero(dividir(centavos * 1_461, 48L * cada.dias))
            is Periodicidad.CadaMeses -> Dinero(dividir(centavos, cada.meses.toLong()))
            is Periodicidad.DosVecesAlMes -> montoEstimado + montoEstimado
        }
    }

/** Sale menos de una vez al mes. */
public val Recurrente.esDeVezEnCuando: Boolean
    get() = when (val cada = periodicidad) {
        is Periodicidad.CadaDias -> cada.dias > 31
        is Periodicidad.CadaMeses -> cada.meses > 1
        is Periodicidad.DosVecesAlMes -> false
    }

/** Qué días del mes ya tienen algo fijo. Lo semanal y lo catorcenal no cuentan: no caen siempre el mismo día. */
public fun List<Recurrente>.porDiaDelMes(): Map<Int, List<Recurrente>> =
    flatMap { fijo ->
        when (val cada = fijo.periodicidad) {
            is Periodicidad.CadaDias -> emptyList()
            is Periodicidad.CadaMeses -> listOf(fijo.inicio.day to fijo)
            is Periodicidad.DosVecesAlMes -> listOf(cada.primerDia to fijo, cada.segundoDia to fijo)
        }
    }.groupBy({ it.first }, { it.second })

public fun panoramaFijos(fijos: List<Recurrente>, hoy: LocalDate): PanoramaFijos {
    val (pagos, cobros) = fijos.sortedByDescending { it.alMes }.partition { it.clase == ClaseRegistro.GASTO }
    val esteMes = LocalDate(hoy.year, hoy.month, 1)
    val meses = List(MESES) { k ->
        val primerDia = esteMes.plus(k, DateTimeUnit.MONTH)
        val ultimo = primerDia.plus(1, DateTimeUnit.MONTH).minus(1, DateTimeUnit.DAY)
        val fechas = fijos.flatMap { fijo ->
            fijo.fechasEntre(primerDia, ultimo).map { fecha ->
                val estado = when {
                    fecha < fijo.proxima -> EstadoFijo.YA_PASO
                    fecha < hoy -> EstadoFijo.PENDIENTE
                    else -> EstadoFijo.POR_VENIR
                }
                FechaDeFijo(fijo, fecha, estado)
            }
        }
        MesDeFijos(primerDia, fechas.sortedBy { it.fecha })
    }
    val (deVezEnCuando, deCadaMes) = pagos.partition { it.esDeVezEnCuando }
    val panorama = PanoramaFijos(cobros.map { it.alMes }.sumar(), deCadaMes, deVezEnCuando, meses, pesado = null)
    return panorama.copy(pesado = mesPesado(panorama, cobros.firstOrNull(), hoy))
}

private const val MESES = 12

/** Un mes "pesa" si sale al menos 15 % más que en uno normal; con menos, no hay nada que avisar. */
private const val PORCENTAJE_PESADO = 115

private fun mesPesado(panorama: PanoramaFijos, cobro: Recurrente?, hoy: LocalDate): MesPesado? {
    val mes = panorama.meses.maxBy { it.sale }
    if (mes.sale.centavos * 100 < panorama.saleAlMes.centavos * PORCENTAJE_PESADO) return null
    val por = mes.fechas
        .filter { it.fijo.clase == ClaseRegistro.GASTO && it.fijo.esDeVezEnCuando && it.estado == EstadoFijo.POR_VENIR }
        .maxByOrNull { it.fijo.montoEstimado } ?: return null
    val cobrosAntes = cobro?.fechasEntre(maxOf(hoy, cobro.proxima), por.fecha.minus(1, DateTimeUnit.DAY))?.size ?: 0
    return MesPesado(mes, por, cobrosAntes)
}

private fun Recurrente.fechasEntre(desde: LocalDate, hasta: LocalDate): List<LocalDate> =
    generateSequence(periodicidad.siguienteDespues(inicio, desde.minus(1, DateTimeUnit.DAY))) { periodicidad.siguienteDespues(inicio, it) }
        .takeWhile { it <= hasta }
        .toList()

/** División de positivos redondeada al centavo. */
private fun dividir(centavos: Long, entre: Long): Long = (centavos + entre / 2) / entre
