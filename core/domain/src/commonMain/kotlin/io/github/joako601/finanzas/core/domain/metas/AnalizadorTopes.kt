package io.github.joako601.finanzas.core.domain.metas

import io.github.joako601.finanzas.core.domain.dinero.Dinero
import io.github.joako601.finanzas.core.domain.dinero.sumar
import io.github.joako601.finanzas.core.domain.libro.ClaseMovimiento
import io.github.joako601.finanzas.core.domain.libro.Cuenta
import io.github.joako601.finanzas.core.domain.libro.CuentaId
import io.github.joako601.finanzas.core.domain.libro.Movimiento
import io.github.joako601.finanzas.core.domain.libro.MovimientoId
import io.github.joako601.finanzas.core.domain.libro.MovimientoResumido
import io.github.joako601.finanzas.core.domain.libro.TipoCuenta
import io.github.joako601.finanzas.core.domain.libro.resumir
import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.LocalDate
import kotlinx.datetime.minus
import kotlinx.datetime.plus
import kotlinx.datetime.until

/** Estado de avance de un tope mensual respecto al ritmo esperado para el día del mes. */
public enum class EstadoRitmoTope {
    EXCEDIDO,
    RITMO_ALTO,
    EN_RITMO,
}

/** Análisis completo de un tope mensual para una categoría en el mes calendario actual. */
public data class AnalisisTope(
    val tope: TopeCategoria,
    val categoria: Cuenta,
    /** Lo gastado este mes y los anteriores. */
    val gasto: GastoDeCategoria,
    /** Lo que queda disponible dentro del tope (`>= $0.00`). */
    val restante: Dinero,
    /** Cuánto se pasó del tope (`$0.00` si no se ha excedido). */
    val excedente: Dinero,
    /** Disponible diario para los días que faltan del mes (incluyendo hoy). */
    val disponiblePorDiaRestante: Dinero,
    /** Cuánto más (o menos, negativo) se ha gastado de lo que tocaría a hoy gastando parejo todo el mes. */
    val adelantado: Dinero,
    /** Proporción real consumida (`0f..Float.MAX_VALUE`); puede superar `1f` si está excedido. */
    val fraccionConsumida: Float,
    /** Porcentaje entero redondeado (`0..N`). */
    val porcentajeEntero: Int,
    val ritmo: EstadoRitmoTope,
    /** Movimientos de gasto del mes actual pertenecientes a esta categoría (más recientes primero). */
    val movimientosMesActual: List<MovimientoResumido>,
) {
    /** Ya se gastó tanto que conviene avisar, igual que al registrar ([AnalizadorTopes.avisar]). */
    val porAgotarse: Boolean get() = gasto.esteMes.centavos >= tope.limiteMensual.centavos * AnalizadorTopes.UMBRAL_AVISO
}

/** Lo gastado en un mes ([mes] es su día 1). */
public data class MesDeGasto(val mes: LocalDate, val gastado: Dinero)

/** Lo que se gasta en una categoría, para ponerle un tope o revisar cómo va. */
public data class GastoDeCategoria(
    /** Los [AnalizadorTopes.MESES_HISTORIAL] meses anteriores, del más antiguo al más reciente. */
    val anteriores: List<MesDeGasto>,
    val esteMes: Dinero,
    /** Cuántos de [anteriores] ya se registraban en la app: los de antes salen en cero, pero no dicen nada. */
    val mesesEnElLibro: Int,
) {
    /** El promedio de los meses anteriores con gasto o, si no hay ninguno, lo de este mes. */
    val promedio: Dinero = anteriores.map { it.gastado }.filter { it.esPositivo }
        .let { if (it.isEmpty()) esteMes else Dinero(it.sumar().centavos / it.size) }

    /** El [promedio] hacia arriba, a $50 (a $10 si es menor a $100); `$0.00` si nunca se ha gastado. */
    val sugerido: Dinero
        get() {
            val paso = if (promedio.centavos >= 10_000L) 5_000L else 1_000L
            val resto = promedio.centavos % paso
            return if (resto == 0L) promedio else promedio + Dinero(paso - resto)
        }

    /** En cuántos de los [mesesEnElLibro] se habría pasado [limite]. */
    public fun mesesPasados(limite: Dinero): Int = anteriores.takeLast(mesesEnElLibro).count { it.gastado > limite }
}

/** Todos los topes activos en el mes de [hoy]. */
public data class ResumenTopesMes(
    val hoy: LocalDate,
    val diaDelMes: Int,
    val diasDelMes: Int,
    /** Los que faltan del mes contando hoy, igual que [AnalisisTope.disponiblePorDiaRestante]: `1` es el último. */
    val diasRestantes: Int,
    val fraccionMesTranscurrido: Float,
    /** Lo que queda entre los topes que no se han pasado: lo que se pasó en uno no se le quita a otro. */
    val totalRestante: Dinero,
    /** Lo que se pasaron, juntos, los [pasados]. */
    val totalExcedente: Dinero,
    val topes: List<AnalisisTope>,
    /** Gastos de este mes en categorías sin tope: lo que ningún tope está vigilando. */
    val gastadoSinTope: Dinero = Dinero.CERO,
) {
    val pasados: List<AnalisisTope> get() = topes.filter { it.excedente.esPositivo }
}

/** Aviso al registrar un gasto: lo que quedaría del tope de la categoría, o cuánto se pasaría. */
public data class AvisoTope(val categoria: String, val restante: Dinero? = null, val excedente: Dinero? = null)

/**
 * Los gastos de cada categoría en cada mes (su día 1). Es la única regla de qué cuenta como gasto
 * de una categoría y en qué mes: la usan el análisis, el tope que se propone y el aviso de la captura.
 */
private fun Sequence<MovimientoResumido>.gastosPorCategoriaYMes(): Map<CuentaId, Map<LocalDate, List<MovimientoResumido>>> =
    filter { it.clase == ClaseMovimiento.GASTO && it.categoria != null }
        .groupBy { it.categoria!!.id }
        .mapValues { (_, gastos) -> gastos.groupBy { inicioDelMes(it.movimiento.fecha) } }

private fun List<MovimientoResumido>?.total(): Dinero = orEmpty().map { it.monto }.sumar()

private fun inicioDelMes(fecha: LocalDate) = LocalDate(fecha.year, fecha.month, 1)

/**
 * Motor puro de cálculo para topes mensuales por categoría.
 *
 * Reglas contables:
 * - Solo cuenta movimientos clasificados como [ClaseMovimiento.GASTO] (efectivo, débito y
 *   compras con tarjeta de crédito).
 * - Nunca cuenta pagos de tarjeta, transferencias, ingresos ni saldos iniciales: cero doble conteo.
 * - Compara el consumo contra el día actual del mes con un colchón de tolerancia de 8 puntos
 *   porcentuales para evitar falsas alarmas al inicio del mes.
 */
public object AnalizadorTopes {

    /** Colchón sobre la fracción del mes transcurrido antes de marcar "Ritmo alto". */
    private const val MARGEN_RITMO_TOLERANCIA: Double = 0.08

    public const val MESES_HISTORIAL: Int = 5

    /** A partir de qué parte del tope se avisa: antes sería ruido. */
    internal const val UMBRAL_AVISO: Double = 0.8

    /** Los gastos del mes de [hoy] y de los [MESES_HISTORIAL] anteriores. */
    private fun gastosRecientes(cuentas: Map<CuentaId, Cuenta>, movimientos: List<Movimiento>, hoy: LocalDate) =
        inicioDelMes(hoy).let { mes ->
            movimientos.asSequence()
                .filter { it.fecha >= mes.minus(MESES_HISTORIAL, DateTimeUnit.MONTH) && it.fecha < mes.plus(1, DateTimeUnit.MONTH) }
                .map { it.resumir(cuentas) }
                .gastosPorCategoriaYMes()
        }

    /**
     * Si gastar [monto] en [fecha] deja a [categoria] en el 80 % de su [tope] o más, o lo pasa.
     * [editando] no se cuenta: su monto anterior se va a reemplazar.
     */
    public fun avisar(
        tope: TopeCategoria,
        categoria: Cuenta,
        monto: Dinero,
        fecha: LocalDate,
        movimientos: Sequence<MovimientoResumido>,
        editando: MovimientoId? = null,
    ): AvisoTope? {
        val gastado = movimientos
            .filter { it.categoria?.id == categoria.id && (editando == null || it.movimiento.id != editando) }
            .gastosPorCategoriaYMes()[categoria.id]?.get(inicioDelMes(fecha)).total()
        val total = gastado + monto
        return when {
            total > tope.limiteMensual -> AvisoTope(categoria.nombre, excedente = total - tope.limiteMensual)
            total.centavos >= tope.limiteMensual.centavos * UMBRAL_AVISO -> AvisoTope(categoria.nombre, restante = tope.limiteMensual - total)
            else -> null
        }
    }

    public fun analizar(
        topes: List<TopeCategoria>,
        cuentas: List<Cuenta>,
        movimientos: List<Movimiento>,
        hoy: LocalDate,
    ): ResumenTopesMes {
        val inicioMes = inicioDelMes(hoy)
        val diasDelMes = inicioMes.plus(1, DateTimeUnit.MONTH).minus(1, DateTimeUnit.DAY).day
        val diaDelMes = hoy.day.coerceIn(1, diasDelMes)
        val diasRestantes = diasDelMes - diaDelMes + 1
        val fraccionMesDouble = (diaDelMes.toDouble() / diasDelMes.toDouble()).coerceIn(0.0, 1.0)
        val fraccionMes = fraccionMesDouble.toFloat()

        val porId = cuentas.associateBy { it.id }
        val gastos = gastosRecientes(porId, movimientos, hoy)
        val mesesEnElLibro = mesesEnElLibro(movimientos, inicioMes)

        // Archivar quita el tope (D-044); los que se archivaron antes todavía lo tienen guardado.
        val vivos = topes.filter { porId[it.categoriaId]?.archivada == false }
        val analisisLista = vivos.map { tope ->
            val categoria = porId.getValue(tope.categoriaId)
            val listaMovs = gastos[tope.categoriaId]?.get(inicioMes).orEmpty()
                .sortedByDescending { it.movimiento.fecha }
            val gasto = gastoDe(gastos[tope.categoriaId].orEmpty(), inicioMes, mesesEnElLibro)
            val gastado = gasto.esteMes
            val restante = if (gastado < tope.limiteMensual) tope.limiteMensual - gastado else Dinero.CERO
            val excedente = if (gastado > tope.limiteMensual) gastado - tope.limiteMensual else Dinero.CERO
            val disponiblePorDia = if (restante.esPositivo) {
                Dinero(restante.centavos / diasRestantes.toLong())
            } else {
                Dinero.CERO
            }

            val fraccionDouble = (gastado.centavos.toDouble() / tope.limiteMensual.centavos.toDouble())
                .coerceAtLeast(0.0)
            val fraccion = fraccionDouble.toFloat()
            val porcentaje = porcentajeEntero(fraccionDouble, quedaDinero = restante.esPositivo)
            val ritmo = evaluarRitmo(
                gastado = gastado,
                limite = tope.limiteMensual,
                fraccionConsumida = fraccionDouble,
                fraccionMes = fraccionMesDouble,
                esUltimoDia = diaDelMes >= diasDelMes,
            )

            AnalisisTope(
                tope = tope,
                categoria = categoria,
                gasto = gasto,
                restante = restante,
                excedente = excedente,
                disponiblePorDiaRestante = disponiblePorDia,
                adelantado = gastado - Dinero(tope.limiteMensual.centavos * diaDelMes / diasDelMes),
                fraccionConsumida = fraccion,
                porcentajeEntero = porcentaje,
                ritmo = ritmo,
                movimientosMesActual = listaMovs,
            )
        }.sortedWith(
            compareBy<AnalisisTope> { it.ritmo.ordinal }
                .thenByDescending { it.fraccionConsumida }
                .thenBy { it.categoria.nombre },
        )

        return ResumenTopesMes(
            hoy = hoy,
            diaDelMes = diaDelMes,
            diasDelMes = diasDelMes,
            diasRestantes = diasRestantes,
            fraccionMesTranscurrido = fraccionMes,
            totalRestante = analisisLista.map { it.restante }.sumar(),
            totalExcedente = analisisLista.map { it.excedente }.sumar(),
            topes = analisisLista,
            gastadoSinTope = gastos
                .filterKeys { id -> vivos.none { it.categoriaId == id } }
                .values.map { it[inicioMes].total() }.sumar(),
        )
    }

    /** % entero de [fraccion]. Si todavía queda dinero nunca dice 100 %, para no contradecir "Te quedan $X" (igual que en metas). */
    private fun porcentajeEntero(fraccion: Double, quedaDinero: Boolean): Int {
        val bruto = (fraccion * 100.0 + 0.5).coerceIn(0.0, Int.MAX_VALUE.toDouble()).toInt()
        return if (quedaDinero) bruto.coerceAtMost(99) else bruto
    }

    /** Lo gastado en cada categoría de gasto, tenga o no tope y aunque nunca se haya usado. */
    public fun gastosPorCategoria(cuentas: List<Cuenta>, movimientos: List<Movimiento>, hoy: LocalDate): Map<CuentaId, GastoDeCategoria> {
        val inicioMes = inicioDelMes(hoy)
        val gastos = gastosRecientes(cuentas.associateBy { it.id }, movimientos, hoy)
        val mesesEnElLibro = mesesEnElLibro(movimientos, inicioMes)
        return cuentas.filter { it.tipo == TipoCuenta.GASTO }
            .associate { it.id to gastoDe(gastos[it.id].orEmpty(), inicioMes, mesesEnElLibro) }
    }

    /**
     * Tres meses de gastos entre todas las categorías, hacia arriba a $100, según los meses terminados
     * con gastos; `null` si todavía no hay ninguno.
     */
    public fun fondoDeEmergencia(cuentas: List<Cuenta>, movimientos: List<Movimiento>, hoy: LocalDate): Dinero? {
        val porMes = gastosPorCategoria(cuentas, movimientos, hoy).values.flatMap { it.anteriores }
            .groupBy({ it.mes }, { it.gastado }).values.map { it.sumar() }.filter { it.esPositivo }
        if (porMes.isEmpty()) return null
        val tresMeses = porMes.sumar().centavos / porMes.size * 3
        return Dinero((tresMeses + 9_999) / 10_000 * 10_000)
    }

    private fun gastoDe(porMes: Map<LocalDate, List<MovimientoResumido>>, inicioMes: LocalDate, mesesEnElLibro: Int) = GastoDeCategoria(
        anteriores = (MESES_HISTORIAL downTo 1).map { atras ->
            val mes = inicioMes.minus(atras, DateTimeUnit.MONTH)
            MesDeGasto(mes, porMes[mes].total())
        },
        esteMes = porMes[inicioMes].total(),
        mesesEnElLibro = mesesEnElLibro,
    )

    /** Cuántos meses antes de [inicioMes] hay desde el primer movimiento, hasta [MESES_HISTORIAL]. */
    private fun mesesEnElLibro(movimientos: List<Movimiento>, inicioMes: LocalDate): Int {
        val primero = movimientos.minOfOrNull { it.fecha } ?: return 0
        return inicioDelMes(primero).until(inicioMes, DateTimeUnit.MONTH).toInt().coerceIn(0, MESES_HISTORIAL)
    }

    private fun evaluarRitmo(
        gastado: Dinero,
        limite: Dinero,
        fraccionConsumida: Double,
        fraccionMes: Double,
        esUltimoDia: Boolean,
    ): EstadoRitmoTope = when {
        gastado > limite -> EstadoRitmoTope.EXCEDIDO
        !gastado.esPositivo -> EstadoRitmoTope.EN_RITMO
        gastado == limite && !esUltimoDia -> EstadoRitmoTope.RITMO_ALTO
        fraccionConsumida > fraccionMes + MARGEN_RITMO_TOLERANCIA -> EstadoRitmoTope.RITMO_ALTO
        else -> EstadoRitmoTope.EN_RITMO
    }
}
