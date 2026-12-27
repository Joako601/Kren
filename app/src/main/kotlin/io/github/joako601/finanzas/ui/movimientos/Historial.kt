package io.github.joako601.finanzas.ui.movimientos

import io.github.joako601.finanzas.core.domain.libro.empiezaCon
import io.github.joako601.finanzas.core.domain.libro.ClaseMovimiento
import io.github.joako601.finanzas.core.domain.libro.Cuenta
import io.github.joako601.finanzas.core.domain.libro.CuentaId
import io.github.joako601.finanzas.core.domain.libro.MovimientoResumido
import io.github.joako601.finanzas.core.domain.libro.ResumenHistorial
import io.github.joako601.finanzas.core.domain.libro.primerDiaDelMes
import io.github.joako601.finanzas.core.domain.libro.resumirHistorial
import io.github.joako601.finanzas.core.domain.libro.ultimoMesCon
import kotlinx.datetime.LocalDate

/**
 * Búsqueda y filtros sobre el historial. `null` en cada campo = sin filtrar. [mes] es el día 1 del mes;
 * no cuenta como filtro: sin uno, el historial abre en el último mes con movimientos.
 */
data class Filtro(
    val texto: String = "",
    val mes: LocalDate? = null,
    val cuentaId: CuentaId? = null,
    val clase: ClaseMovimiento? = null,
    val categoriaId: CuentaId? = null,
) {
    val filtra: Boolean get() = conPartes || texto.isNotBlank()

    /** Hay un tipo, una categoría o una cuenta elegidos. */
    val conPartes: Boolean get() = cuentaId != null || clase != null || categoriaId != null
}

/** Por qué se puede filtrar, con cuántos movimientos tiene cada opción; de la más usada a la menos. */
data class OpcionesDeFiltro(
    val clases: List<Pair<ClaseMovimiento, Int>>,
    val categorias: List<Pair<Cuenta, Int>>,
    val cuentas: List<Pair<Cuenta, Int>>,
)

data class EstadoHistorial(
    val hoy: LocalDate,
    /** Los del mes elegido o, sin uno, todo lo encontrado. */
    val dias: List<DiaDeMovimientos>,
    val resumen: ResumenHistorial,
    /** Cuántos se encontraron en todos los meses. */
    val encontrados: Int,
    val opciones: OpcionesDeFiltro,
)

/** Los tipos que se ofrecen como filtro; los demás (saldos iniciales) solo aparecen sin filtrar por tipo. */
private val CLASES_FILTRO = listOf(ClaseMovimiento.GASTO, ClaseMovimiento.INGRESO, ClaseMovimiento.TRANSFERENCIA)

/** Pagar la tarjeta también es mover dinero entre cuentas propias. */
private fun ClaseMovimiento.paraFiltrar() = if (this == ClaseMovimiento.PAGO_TARJETA) ClaseMovimiento.TRANSFERENCIA else this

fun armarHistorial(dias: List<DiaDeMovimientos>, filtro: Filtro, hoy: LocalDate): EstadoHistorial {
    val todos = dias.flatMap { it.movimientos }
    val hallados = if (filtro.filtra) todos.filter(filtro.condicion()) else todos
    val mes = filtro.mes ?: if (filtro.filtra) null else ultimoMesCon(todos, hoy)
    val visibles = if (mes == null) hallados else hallados.filter { it.movimiento.fecha.primerDiaDelMes == mes }
    return EstadoHistorial(
        hoy = hoy,
        dias = visibles.groupBy { it.movimiento.fecha }.map { (fecha, lista) -> DiaDeMovimientos(fecha, lista) },
        resumen = resumirHistorial(todos, hallados, mes, hoy),
        encontrados = hallados.size,
        opciones = opcionesDe(todos, filtro.clase),
    )
}

/** El texto se busca en la nota, la categoría, la persona y el monto. */
private fun Filtro.condicion(): (MovimientoResumido) -> Boolean {
    val buscado = texto.trim().sinAcentos()
    return { m ->
        (cuentaId == null || m.cuenta?.id == cuentaId || m.contraparte?.id == cuentaId) &&
            (clase == null || m.clase.paraFiltrar() == clase) &&
            (categoriaId == null || m.categoria?.id == categoriaId) &&
            (buscado.isEmpty() || m.monto.empiezaCon(buscado) ||
                listOfNotNull(m.movimiento.descripcion, m.categoria?.nombre, m.persona?.nombre).any { it.sinAcentos().contains(buscado) })
    }
}

private fun opcionesDe(todos: List<MovimientoResumido>, clase: ClaseMovimiento?): OpcionesDeFiltro {
    fun contar(cuentas: List<Cuenta>) = cuentas.groupBy { it.id }.values.map { it.first() to it.size }.sortedByDescending { it.second }
    return OpcionesDeFiltro(
        clases = CLASES_FILTRO.map { c -> c to todos.count { it.clase.paraFiltrar() == c } }.filter { it.second > 0 },
        // Solo las que aparecen en el historial (incluidas archivadas), del tipo elegido si hay uno.
        categorias = contar(todos.filter { clase == null || it.clase == clase }.mapNotNull { it.categoria }),
        cuentas = contar(todos.flatMap { listOfNotNull(it.cuenta, it.contraparte) }),
    )
}

/** "Súper" encuentra "super": sin acentos y en minúsculas. */
private fun String.sinAcentos(): String =
    java.text.Normalizer.normalize(lowercase(), java.text.Normalizer.Form.NFD).replace(Regex("\\p{Mn}+"), "")
