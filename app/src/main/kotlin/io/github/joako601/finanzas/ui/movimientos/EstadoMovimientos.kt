package io.github.joako601.finanzas.ui.movimientos

import io.github.joako601.finanzas.core.domain.recurrentes.Recurrente
import io.github.joako601.finanzas.ui.cuentas.SaldoCuenta
import io.github.joako601.finanzas.ui.Formulario
import io.github.joako601.finanzas.core.domain.dinero.Dinero
import io.github.joako601.finanzas.core.domain.libro.ClaseRegistro
import io.github.joako601.finanzas.core.domain.libro.Cuenta
import io.github.joako601.finanzas.core.domain.libro.TipoCuenta
import io.github.joako601.finanzas.core.domain.libro.CuentaId
import io.github.joako601.finanzas.core.domain.libro.ErrorRegistro
import io.github.joako601.finanzas.core.domain.libro.Movimiento
import io.github.joako601.finanzas.core.domain.libro.MovimientoId
import io.github.joako601.finanzas.core.domain.libro.MovimientoResumido
import io.github.joako601.finanzas.core.domain.libro.resumir
import io.github.joako601.finanzas.core.domain.metas.AnalizadorTopes
import io.github.joako601.finanzas.core.domain.metas.AvisoTope
import io.github.joako601.finanzas.core.domain.metas.TopeCategoria
import io.github.joako601.finanzas.core.domain.aviso.AvisoPendiente
import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.LocalDate
import kotlinx.datetime.minus
import io.github.joako601.finanzas.ui.personas.Persona

/** Lo que muestra la pantalla principal. Inmutable: cada cambio produce un estado nuevo. */
data class EstadoMovimientos(
    val cargando: Boolean = true,
    val cuentasDeDinero: List<SaldoCuenta> = emptyList(),
    /** Tarjetas de crédito: se ofrecen como forma de pago de un gasto, no de un ingreso. */
    val tarjetas: List<Cuenta> = emptyList(),
    val totalEnCuentas: Dinero = Dinero.CERO,
    val categoriasDeGasto: List<Cuenta> = emptyList(),
    val categoriasDeIngreso: List<Cuenta> = emptyList(),
    val dias: List<DiaDeMovimientos> = emptyList(),
    /** Con quien hay préstamos (D-035), primero con quien más; quien está a mano, al final. */
    val personas: List<Persona> = emptyList(),
    /** Efectivo, débito, tarjetas y personas archivadas, para reactivarlas desde Perfil. */
    val archivadas: List<SaldoCuenta> = emptyList(),
    /** Saldo de cada cuenta; en una tarjeta es negativo cuando se debe. */
    val saldos: Map<CuentaId, Dinero> = emptyMap(),
    /** Categorías de gasto e ingreso archivadas, para reactivarlas desde Perfil. */
    val categoriasArchivadas: List<Cuenta> = emptyList(),
)

/** Días hacia atrás que cuentan para ordenar las categorías de la captura por uso. */
private const val DIAS_USO_CATEGORIAS = 90

/**
 * Las más usadas en los últimos [DIAS_USO_CATEGORIAS] días primero; las demás (y los empates)
 * conservan su orden original, así la captura no se reacomoda sin motivo.
 */
fun ordenarPorUso(categorias: List<Cuenta>, dias: List<DiaDeMovimientos>, hoy: LocalDate): List<Cuenta> {
    val desde = hoy.minus(DIAS_USO_CATEGORIAS, DateTimeUnit.DAY)
    val usos = dias.asSequence()
        .filter { it.fecha >= desde }
        .flatMap { it.movimientos }
        .mapNotNull { it.categoria?.id }
        .groupingBy { it }
        .eachCount()
    // sortedByDescending es estable: los empates quedan en el orden de entrada.
    return categorias.sortedByDescending { usos[it.id] ?: 0 }
}

/** Aviso discreto en la captura cuando el gasto se acerca al tope de su categoría o lo pasa. */
fun avisoTope(captura: Captura, topes: List<TopeCategoria>, dias: List<DiaDeMovimientos>, categorias: List<Cuenta>): AvisoTope? {
    if (captura.clase != ClaseRegistro.GASTO) return null
    val tope = topes.firstOrNull { it.categoriaId == captura.categoriaId } ?: return null
    val categoria = categorias.firstOrNull { it.id == tope.categoriaId } ?: return null
    val monto = montoDeCaptura(captura.montoTexto) ?: return null
    return AnalizadorTopes.avisar(tope, categoria, monto, captura.fecha, dias.asSequence().flatMap { it.movimientos }, captura.editando)
}

data class DiaDeMovimientos(val fecha: LocalDate, val movimientos: List<MovimientoResumido>)

/** El historial agrupado por día, en el orden en que llega. */
fun diasDe(movimientos: List<Movimiento>, cuentas: Map<CuentaId, Cuenta>): List<DiaDeMovimientos> = movimientos
    .map { it.resumir(cuentas) }
    .groupBy { it.movimiento.fecha }
    .map { (fecha, lista) -> DiaDeMovimientos(fecha, lista) }

/** Categorías para [captura]; al editar, la archivada del movimiento sigue disponible. */
fun EstadoMovimientos.categoriasPara(captura: Captura): List<Cuenta> = when (captura.clase) {
    ClaseRegistro.GASTO -> categoriasDeGasto + captura.archivadas.filter { it.tipo == TipoCuenta.GASTO }
    ClaseRegistro.INGRESO -> categoriasDeIngreso + captura.archivadas.filter { it.tipo == TipoCuenta.INGRESO }
}

/** Un gasto se puede pagar con tarjeta; un ingreso llega a efectivo o débito, o a la tarjeta de una devolución. */
fun EstadoMovimientos.cuentasPara(captura: Captura): List<Cuenta> {
    val esGasto = captura.clase == ClaseRegistro.GASTO
    return cuentasDeDinero.map { it.cuenta } + tarjetas.filter { esGasto || it.id == captura.devolucionA } +
        captura.archivadas.filter { if (esGasto) it.tipo.esDeDinero else it.tipo == TipoCuenta.ACTIVO || it.id == captura.devolucionA }
}

/** Formulario de captura abierto. `null` en el ViewModel significa hoja cerrada. */
data class Captura(
    val clase: ClaseRegistro = ClaseRegistro.GASTO,
    /** Abierta desde "+ → Por voz": la hoja empieza escuchando. */
    val porVoz: Boolean = false,
    /** Abierta desde el atajo "Foto del ticket": la hoja empieza con la cámara. */
    val porFoto: Boolean = false,
    val montoTexto: String = "",
    val cuentaId: CuentaId? = null,
    val categoriaId: CuentaId? = null,
    val fecha: LocalDate,
    val nota: String = "",
    val errores: Set<ErrorRegistro> = emptySet(),
    /** Lo que alcanza en la cuenta elegida; solo viene con [ErrorRegistro.SIN_FONDOS]. */
    val disponible: Dinero? = null,
    val errorAlGuardar: Boolean = false,
    override val guardando: Boolean = false,
    /** Movimiento que se está editando; `null` al capturar uno nuevo. */
    val editando: MovimientoId? = null,
    /** Al editar: su cuenta o categoría si ya está archivada, para poder conservarla. */
    val archivadas: List<Cuenta> = emptyList(),
    /** Plazo a meses sin intereses; solo cuenta en un gasto con tarjeta (D-022). */
    val meses: Int? = null,
    /** Sugerencia de un aviso bancario que se está confirmando; al guardar se quita de pendientes. */
    val aviso: AvisoPendiente? = null,
    /** Pago o cobro fijo que corresponde a [aviso]; al guardar pasa a su siguiente fecha (D-034). */
    val fijo: Recurrente? = null,
    /** La tarjeta que recibe una devolución: la única que se ofrece en un ingreso (D-035). */
    val devolucionA: CuentaId? = null,
) : Formulario<Captura> {
    override fun marcar(guardando: Boolean, error: Boolean) = copy(guardando = guardando, errorAlGuardar = error)
}

/** Una transferencia abierta: entre cuentas propias, o con una persona. */
data class Transferencia(
    /** Entre cuáles se puede mover; al editar, incluye las suyas aunque ya estén archivadas. */
    val cuentas: List<Cuenta> = emptyList(),
    val montoTexto: String = "",
    val desdeId: CuentaId? = null,
    val haciaId: CuentaId? = null,
    val fecha: LocalDate,
    val nota: String = "",
    val errores: Set<ErrorRegistro> = emptySet(),
    /** Lo que alcanza en la cuenta de origen; solo viene con [ErrorRegistro.SIN_FONDOS]. */
    val disponible: Dinero? = null,
    val errorAlGuardar: Boolean = false,
    override val guardando: Boolean = false,
    val editando: MovimientoId? = null,
) : Formulario<Transferencia> {
    override fun marcar(guardando: Boolean, error: Boolean) = copy(guardando = guardando, errorAlGuardar = error)

    val desde: Cuenta? get() = cuentas.firstOrNull { it.id == desdeId }
    val hacia: Cuenta? get() = cuentas.firstOrNull { it.id == haciaId }

    /** Con quién, si es un préstamo o un pago (D-035); `null` entre cuentas propias. */
    val persona: Cuenta? get() = listOfNotNull(desde, hacia).firstOrNull { it.tipo == TipoCuenta.PERSONA }
}
