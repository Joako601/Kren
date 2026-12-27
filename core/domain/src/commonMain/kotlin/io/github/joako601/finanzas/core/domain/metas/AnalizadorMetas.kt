package io.github.joako601.finanzas.core.domain.metas

import io.github.joako601.finanzas.core.domain.dinero.Dinero
import kotlin.math.ceil
import kotlin.math.roundToLong
import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.LocalDate
import kotlinx.datetime.daysUntil
import kotlinx.datetime.plus

/** Estado de avance de una meta o apartado de ahorro respecto a su objetivo y fecha límite. */
public enum class EstadoMetaAhorro {
    FECHA_ALCANZADA,
    EN_CURSO,
    COMPLETADA,
}

/** Análisis calculado para una meta o apartado individual. */
public data class AnalisisMetaAhorro(
    val meta: MetaAhorro,
    /** Cuánto falta para llegar al objetivo (`$0.00` si ya se completó). */
    val faltante: Dinero,
    /** Cuánto excede del objetivo si el usuario aportó de más (`$0.00` en caso normal). */
    val excedente: Dinero,
    /** Proporción acotada `0f..1f` para barras de progreso 1D. */
    val fraccionAvance: Float,
    /** Porcentaje entero redondeado (`0..N`, puede superar `100` si hay sobre-aportación). */
    val porcentajeEntero: Int,
    val estado: EstadoMetaAhorro,
    /** Días hasta [MetaAhorro.fechaLimite] (`null` si no tiene fecha límite; `<= 0` si ya venció). */
    val diasRestantes: Int?,
    /** Cuota sugerida por quincena (solo si está en curso y faltan al menos 15 días). */
    val cuotaQuincenal: Dinero?,
)

/** Todos los apartados juntos. */
public data class ResumenMetasAhorro(
    val totalApartado: Dinero,
    /** Lo que hay que apartar por quincena para que las metas con fecha lleguen a tiempo; `$0.00` si ninguna lo pide. */
    val cuotaQuincenal: Dinero,
    val metasActivas: List<AnalisisMetaAhorro>,
    val metasArchivadas: List<AnalisisMetaAhorro>,
)

/** Un día en que cambió lo apartado: cuánto ([monto] negativo si se sacó) y con cuánto quedó. */
public data class PasoDeMeta(val fecha: LocalDate, val monto: Dinero, val lleva: Dinero)

/** Lo que se ha apartado en una meta y a dónde va a ese paso. */
public data class HistoriaDeMeta(
    /** Cada aporte y retiro, del más antiguo al más reciente. */
    val movimientos: List<PasoDeMeta>,
    /** Los mismos, juntos por día y sin los días que quedaron igual. */
    val dias: List<PasoDeMeta>,
    /** `null` si ya se juntó o si todavía no hay con qué calcularlo. */
    val ritmo: RitmoDeMeta?,
)

/** Al paso que se lleva: cuánto se aparta al mes, a pesos cerrados, y cuándo se juntaría. */
public data class RitmoDeMeta(val alMes: Dinero, val llegaria: LocalDate)

/** Lo que hay que apartar para juntar una meta en su fecha. */
public data class PlanDeMeta(
    val porQuincena: Dinero,
    val alMes: Dinero,
    /** Lo que dejan libre los pagos fijos; `null` si no se sabe cuánto entra. */
    val quedaAlMes: Dinero?,
) {
    val cabe: Boolean get() = quedaAlMes == null || alMes <= quedaAlMes
}

/**
 * Relación transparente entre el disponible tras pagos obligatorios (`LineaDeTiempo.disponible`)
 * y las metas activas marcadas con [MetaAhorro.reservarDeDisponible] = true.
 *
 * Los apartados voluntarios nunca se mezclan ni se disfrazan como deuda bancaria: se muestran
 * como una capa informativa encima del disponible real.
 */
public data class DesgloseDisponibleMetas(
    /** Suma de lo apartado en metas activas con reserva habilitada. */
    val apartadoEnMetas: Dinero,
    /** Liquidez libre tras cubrir pagos próximos y apartados reservados (`>= $0.00`). */
    val disponibleLibre: Dinero,
    /** Cuánto de los apartados reservados excede el disponible positivo actual (`$0.00` si alcanza). */
    val excesoApartados: Dinero,
    /** Metas activas con reserva y saldo positivo que componen [apartadoEnMetas]. */
    val metasReservadas: List<MetaAhorro>,
) {
    public val hayApartados: Boolean get() = apartadoEnMetas.esPositivo
}

/**
 * Motor puro de análisis para metas / apartados de ahorro ("cajitas").
 *
 * No altera la partida doble ni los saldos reales de efectivo/débito: evalúa progreso,
 * cuotas sugeridas hacia arriba (para nunca quedar corto) y consistencia contra el saldo real.
 */
public object AnalizadorMetas {

    /** Menos días o aportes que esto no dicen a qué paso se va. */
    private const val DIAS_MINIMOS_DE_RITMO = 30
    private const val APORTES_MINIMOS_DE_RITMO = 2

    private const val DIAS_POR_QUINCENA = 15

    public fun analizar(metas: List<MetaAhorro>, hoy: LocalDate): ResumenMetasAhorro {
        val (archivadas, activas) = metas.partition { it.archivada }
        val analisisActivas = activas
            .map { analizarUna(it, hoy) }
            .sortedWith(
                compareBy<AnalisisMetaAhorro> { it.estado.ordinal }
                    .thenBy { it.meta.fechaLimite ?: LocalDate(9999, 12, 31) }
                    .thenByDescending { it.fraccionAvance }
                    .thenBy { it.meta.nombre },
            )
        return ResumenMetasAhorro(
            totalApartado = activas.map { it.apartado }.sumarSaturado(),
            cuotaQuincenal = analisisActivas.mapNotNull { it.cuotaQuincenal }.sumarSaturado(),
            metasActivas = analisisActivas,
            metasArchivadas = archivadas.map { analizarUna(it, hoy) }.sortedBy { it.meta.nombre },
        )
    }

    /**
     * Cómo se ha juntado [meta] según sus [aportes], en cualquier orden. Lo apartado antes de la v7 no
     * tiene historial (D-023): los pasos empiezan con esa diferencia y no cuenta para el ritmo, porque
     * no se sabe de cuándo es.
     */
    public fun historiaDe(meta: MetaAhorro, aportes: List<AporteMeta>, hoy: LocalDate): HistoriaDeMeta {
        val anotado = aportes.fold(Dinero.CERO) { suma, aporte -> suma + aporte.monto }
        val sinHistorial = meta.apartado - anotado
        // Vienen del más reciente al más antiguo: al revés, los del mismo día conservan su orden.
        val movimientos = conLoQueLleva(aportes.asReversed().sortedBy { it.fecha }, sinHistorial)
        val dias = conLoQueLleva(
            movimientos.groupBy { it.fecha }.map { (fecha, delDia) ->
                AporteMeta(fecha, delDia.fold(Dinero.CERO) { suma, paso -> suma + paso.monto })
            }.filterNot { it.monto.esCero },
            sinHistorial,
        )
        return HistoriaDeMeta(movimientos, dias, ritmoDe(meta, aportes, anotado, hoy))
    }

    private fun conLoQueLleva(aportes: List<AporteMeta>, desde: Dinero): List<PasoDeMeta> {
        var lleva = desde
        return aportes.map { aporte ->
            lleva += aporte.monto
            PasoDeMeta(aporte.fecha, aporte.monto, lleva)
        }
    }

    private fun ritmoDe(meta: MetaAhorro, aportes: List<AporteMeta>, anotado: Dinero, hoy: LocalDate): RitmoDeMeta? {
        val falta = meta.objetivo - meta.apartado
        val dias = aportes.minOfOrNull { it.fecha }?.daysUntil(hoy) ?: return null
        val pocos = aportes.count { it.monto.esPositivo } < APORTES_MINIMOS_DE_RITMO || dias < DIAS_MINIMOS_DE_RITMO
        if (pocos || !falta.esPositivo || !anotado.esPositivo) return null
        val alDia = anotado.centavos.toDouble() / dias
        val pesosAlMes = (alDia * 30 / 100).roundToLong()
        // Un siglo es "nunca", y así el día siempre existe.
        val faltanDias = ceil(falta.centavos / alDia).coerceAtMost(36_500.0).toInt()
        return RitmoDeMeta(Dinero.pesos(pesosAlMes), hoy.plus(faltanDias, DateTimeUnit.DAY))
    }

    /** Lo que habría que apartar para juntar [falta] en [fecha]; `null` si no falta nada o queda menos de una quincena. */
    public fun planear(falta: Dinero, fecha: LocalDate, hoy: LocalDate, quedaAlMes: Dinero?): PlanDeMeta? =
        cuotaQuincenal(falta, hoy.daysUntil(fecha))?.let { PlanDeMeta(it, it + it, quedaAlMes) }

    private fun cuotaQuincenal(falta: Dinero, dias: Int): Dinero? =
        if (falta.esPositivo && dias >= DIAS_POR_QUINCENA) dividirHaciaArriba(falta, dias / DIAS_POR_QUINCENA) else null

    public fun analizarUna(meta: MetaAhorro, hoy: LocalDate): AnalisisMetaAhorro {
        val faltante = if (meta.apartado < meta.objetivo) meta.objetivo - meta.apartado else Dinero.CERO
        val excedente = if (meta.apartado > meta.objetivo) meta.apartado - meta.objetivo else Dinero.CERO
        val fraccionDouble = (meta.apartado.centavos.toDouble() / meta.objetivo.centavos.toDouble())
            .coerceAtLeast(0.0)
        val porcentajeBruto = (fraccionDouble * 100.0 + 0.5)
            .coerceIn(0.0, Int.MAX_VALUE.toDouble())
            .toInt()
        // Si todavía falta dinero, nunca redondear a 100% para evitar contradecir "Te faltan $X".
        val porcentaje = if (faltante.esPositivo) porcentajeBruto.coerceAtMost(99) else porcentajeBruto
        val diasRestantes = meta.fechaLimite?.let { hoy.daysUntil(it) }

        val estado = when {
            !faltante.esPositivo -> EstadoMetaAhorro.COMPLETADA
            diasRestantes != null && diasRestantes <= 0 -> EstadoMetaAhorro.FECHA_ALCANZADA
            else -> EstadoMetaAhorro.EN_CURSO
        }

        return AnalisisMetaAhorro(
            meta = meta,
            faltante = faltante,
            excedente = excedente,
            fraccionAvance = fraccionDouble.toFloat().coerceIn(0f, 1f),
            porcentajeEntero = porcentaje,
            estado = estado,
            diasRestantes = diasRestantes,
            cuotaQuincenal = diasRestantes?.let { cuotaQuincenal(faltante, it) },
        )
    }

    /**
     * Calcula el desglose entre [disponible] (resultado de `LineaDeTiempo`) y las metas activas
     * con `reservarDeDisponible = true`.
     */
    public fun calcularDesgloseDisponible(
        disponible: Dinero,
        metas: List<MetaAhorro>,
    ): DesgloseDisponibleMetas {
        val reservadas = metas
            .filter { !it.archivada && it.reservarDeDisponible && it.apartado.esPositivo }
            .sortedWith(compareByDescending<MetaAhorro> { it.apartado.centavos }.thenBy { it.nombre })
        val apartadoEnMetas = reservadas.map { it.apartado }.sumarSaturado()
        val disponiblePositivo = if (disponible.esPositivo) disponible else Dinero.CERO
        val disponibleLibre = if (disponiblePositivo > apartadoEnMetas) {
            disponiblePositivo - apartadoEnMetas
        } else {
            Dinero.CERO
        }
        val excesoApartados = if (apartadoEnMetas > disponiblePositivo) {
            apartadoEnMetas - disponiblePositivo
        } else {
            Dinero.CERO
        }
        return DesgloseDisponibleMetas(
            apartadoEnMetas = apartadoEnMetas,
            disponibleLibre = disponibleLibre,
            excesoApartados = excesoApartados,
            metasReservadas = reservadas,
        )
    }

    /**
     * Suma cantidades no negativas saturando a `Long.MAX_VALUE` para agregaciones informativas sin crash.
     * No es `sumar()`: un respaldo alterado puede traer metas enormes y la pantalla no debe tronar.
     */
    private fun Iterable<Dinero>.sumarSaturado(): Dinero {
        var total = 0L
        for (monto in this) {
            val c = monto.centavos
            total = if (c > 0L && total > Long.MAX_VALUE - c) Long.MAX_VALUE else total + c
        }
        return Dinero(total)
    }

    /** Divide centavos redondeando hacia arriba sin desborde de `Long`, asegurando cubrir el objetivo. */
    private fun dividirHaciaArriba(monto: Dinero, partes: Int): Dinero {
        val divisor = partes.coerceAtLeast(1).toLong()
        val cociente = monto.centavos / divisor
        val residuo = monto.centavos % divisor
        return if (residuo == 0L) Dinero(cociente) else Dinero(cociente) + Dinero(1L)
    }
}
