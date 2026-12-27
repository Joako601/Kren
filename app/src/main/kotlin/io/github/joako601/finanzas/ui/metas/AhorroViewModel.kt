package io.github.joako601.finanzas.ui.metas

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import io.github.joako601.finanzas.KrenApp
import io.github.joako601.finanzas.core.domain.dinero.Dinero
import io.github.joako601.finanzas.core.domain.metas.AnalisisMetaAhorro
import io.github.joako601.finanzas.core.domain.metas.AnalizadorMetas
import io.github.joako601.finanzas.core.domain.metas.AnalizadorTopes
import io.github.joako601.finanzas.core.domain.metas.AporteMeta
import io.github.joako601.finanzas.core.domain.metas.EstadoMetaAhorro
import io.github.joako601.finanzas.core.domain.metas.HistoriaDeMeta
import io.github.joako601.finanzas.core.domain.metas.MetaAhorro
import io.github.joako601.finanzas.core.domain.metas.MetaAhorroId
import io.github.joako601.finanzas.core.domain.metas.PlanDeMeta
import io.github.joako601.finanzas.core.domain.metas.RepositorioMetas
import io.github.joako601.finanzas.core.domain.metas.ResumenMetasAhorro
import io.github.joako601.finanzas.core.domain.metas.ServicioMetas
import io.github.joako601.finanzas.core.domain.recurrentes.panoramaFijos
import io.github.joako601.finanzas.ui.Formulario
import io.github.joako601.finanzas.ui.cerrar
import io.github.joako601.finanzas.ui.componentes.limpiarMonto
import io.github.joako601.finanzas.ui.componentes.textoEditable
import io.github.joako601.finanzas.ui.disponible.CalculoLinea
import io.github.joako601.finanzas.ui.editar
import io.github.joako601.finanzas.ui.guardar
import io.github.joako601.finanzas.ui.hoy
import io.github.joako601.finanzas.ui.intentar
import kotlin.math.roundToInt
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.LocalDate
import kotlinx.datetime.daysUntil
import kotlinx.datetime.plus

/** Lo que muestra la sub-pestaña Ahorro. */
data class EstadoAhorro(
    val hoy: LocalDate,
    val cargando: Boolean = true,
    val resumen: ResumenMetasAhorro? = null,
    private val historias: Map<MetaAhorroId, HistoriaDeMeta> = emptyMap(),
    /** Lo que queda del disponible sin contar lo apartado. */
    val sinApartar: Dinero = Dinero.CERO,
    /** Lo apartado que ya no cabe en el disponible. */
    val apartadoDeMas: Dinero = Dinero.CERO,
    /** Lo que dejan libre los pagos fijos en un mes; `null` si no hay cobros fijos con qué saberlo. */
    val quedaAlMes: Dinero? = null,
    /** Tres meses de gastos; solo se calcula mientras no hay metas. */
    val fondoDeEmergencia: Dinero? = null,
) {
    fun metaDe(id: MetaAhorroId?): AnalisisMetaAhorro? =
        if (id == null) null else resumen?.run { metasActivas + metasArchivadas }?.firstOrNull { it.meta.id == id }

    fun historiaDe(meta: MetaAhorro): HistoriaDeMeta = historias[meta.id] ?: HistoriaDeMeta(emptyList(), emptyList(), null)
}

/** Lo que propone una meta al ponerle fecha. */
internal const val MESES_PROPUESTOS = 6

/** Hoja para crear una meta de ahorro, o corregir [editando]. */
data class EditorMeta(
    val hoy: LocalDate,
    val quedaAlMes: Dinero?,
    val nombre: String = "",
    val objetivoTexto: String = "",
    val fecha: LocalDate? = null,
    val reservarDeDisponible: Boolean = true,
    val editando: MetaAhorro? = null,
    val errorAlGuardar: Boolean = false,
    override val guardando: Boolean = false,
) : Formulario<EditorMeta> {
    override fun marcar(guardando: Boolean, error: Boolean) = copy(guardando = guardando, errorAlGuardar = error)

    /** Lo escrito; `null` si todavía no es una meta. */
    val objetivo: Dinero? = Dinero.parsear(objetivoTexto)?.takeIf { it.esPositivo }
    val falta: Dinero? get() = objetivo?.let { maxOf(it - (editando?.apartado ?: Dinero.CERO), Dinero.CERO) }
    val plan: PlanDeMeta? get() = falta?.let { falta -> fecha?.let { AnalizadorMetas.planear(falta, it, hoy, quedaAlMes) } }

    /** En cuántos meses es [fecha], al más cercano. */
    val meses: Int? get() = fecha?.let { (hoy.daysUntil(it) / DIAS_POR_MES).roundToInt().coerceAtLeast(1) }

    fun enMeses(meses: Int) = copy(fecha = hoy.plus(meses, DateTimeUnit.MONTH))

    private companion object {
        const val DIAS_POR_MES = 30.44
    }
}

/** Hoja para apartar dinero en una meta o, si [saca], quitárselo. */
data class MovimientoDeMeta(
    val analisis: AnalisisMetaAhorro,
    val saca: Boolean,
    val montoTexto: String = "",
    /** Al sacar: se gastó, así que sigue la captura de ese gasto. */
    val loGaste: Boolean = false,
    val errorAlGuardar: Boolean = false,
    override val guardando: Boolean = false,
) : Formulario<MovimientoDeMeta> {
    override fun marcar(guardando: Boolean, error: Boolean) = copy(guardando = guardando, errorAlGuardar = error)

    val monto: Dinero = Dinero.parsear(montoTexto) ?: Dinero.CERO

    /** Con cuánto quedaría la meta; negativo si se quiere sacar más de lo que hay. */
    val quedaria: Dinero get() = analisis.meta.apartado.let { if (saca) it - monto else it + monto }

    /** Se juntó, se gastó completa y ya no queda nada: la meta cumplió. */
    val seArchiva: Boolean get() = loGaste && quedaria.esCero && analisis.estado == EstadoMetaAhorro.COMPLETADA
}

/** Lo que se sacó de una meta para gastarlo: monto y nota sugerida para la captura. */
data class GastoDesdeRetiro(val monto: Dinero, val nota: String)

/** Diálogo de confirmación para eliminar una meta de ahorro. */
data class EliminacionMeta(
    val meta: MetaAhorro,
    val eliminando: Boolean = false,
    val errorAlEliminar: Boolean = false,
) : Formulario<EliminacionMeta> {
    override val guardando: Boolean get() = eliminando

    override fun marcar(guardando: Boolean, error: Boolean) = copy(eliminando = guardando, errorAlEliminar = error)
}

/** Sub-pestaña Ahorro de Metas: lo que se aparta para algo, sin sacarlo de las cuentas (D-043). */
class AhorroViewModel(
    /** El mismo de Inicio: el disponible de Metas no puede diferir del de la línea de tiempo. */
    calculo: Flow<CalculoLinea>,
    repositorioMetas: RepositorioMetas,
    private val servicio: ServicioMetas,
    private val fechaDeHoy: () -> LocalDate,
) : ViewModel() {

    val estado: StateFlow<EstadoAhorro> = combine(calculo, aportesPorMeta(repositorioMetas)) { c, aportes ->
        val desglose = c.estado.desgloseMetas
        val fijos = panoramaFijos(c.recurrentes, c.hoy)
        EstadoAhorro(
            hoy = c.hoy,
            cargando = false,
            resumen = AnalizadorMetas.analizar(c.metas, c.hoy),
            historias = c.metas.mapNotNull { meta ->
                meta.id?.let { it to AnalizadorMetas.historiaDe(meta, aportes[it].orEmpty(), c.hoy) }
            }.toMap(),
            sinApartar = desglose?.disponibleLibre ?: Dinero.CERO,
            apartadoDeMas = desglose?.excesoApartados ?: Dinero.CERO,
            quedaAlMes = if (fijos.entraAlMes.esCero) null else fijos.quedaAlMes,
            fondoDeEmergencia = if (c.metas.isEmpty()) AnalizadorTopes.fondoDeEmergencia(c.cuentas, c.movimientos, c.hoy) else null,
        )
    }
        .flowOn(Dispatchers.Default)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), EstadoAhorro(fechaDeHoy()))

    @OptIn(ExperimentalCoroutinesApi::class)
    private fun aportesPorMeta(repositorio: RepositorioMetas): Flow<Map<MetaAhorroId, List<AporteMeta>>> =
        repositorio.observarMetas()
            .map { metas -> metas.mapNotNull { it.id } }
            .distinctUntilChanged()
            .flatMapLatest { ids ->
                if (ids.isEmpty()) flowOf(emptyMap()) else combine(ids.map { id -> repositorio.observarAportes(id).map { id to it } }) { it.toMap() }
            }

    private val _abierta = MutableStateFlow<MetaAhorroId?>(null)

    /** La meta cuya pantalla se ve; `null` = ninguna. */
    val abierta: StateFlow<MetaAhorroId?> = _abierta.asStateFlow()

    private val _editor = MutableStateFlow<EditorMeta?>(null)
    val editor: StateFlow<EditorMeta?> = _editor.asStateFlow()

    private val _movimiento = MutableStateFlow<MovimientoDeMeta?>(null)
    val movimiento: StateFlow<MovimientoDeMeta?> = _movimiento.asStateFlow()

    private val _porEliminar = MutableStateFlow<EliminacionMeta?>(null)
    val porEliminar: StateFlow<EliminacionMeta?> = _porEliminar.asStateFlow()

    private val _errorAlReactivar = MutableStateFlow(false)
    val errorAlReactivar: StateFlow<Boolean> = _errorAlReactivar.asStateFlow()

    /** Lo sacado que debe abrirse como gasto en Inicio; se consume al atenderlo. */
    private val _gastoDesdeRetiro = MutableStateFlow<GastoDesdeRetiro?>(null)
    val gastoDesdeRetiro: StateFlow<GastoDesdeRetiro?> = _gastoDesdeRetiro.asStateFlow()

    fun consumirGastoDesdeRetiro() {
        _gastoDesdeRetiro.value = null
    }

    fun abrir(id: MetaAhorroId) {
        _errorAlReactivar.value = false
        _abierta.value = id
    }

    fun cerrar() {
        _abierta.value = null
    }

    // ---- Crear y corregir ----

    /** [conFecha] propone medio año; sin ella, la meta va al paso que se lleve. */
    fun abrirNueva(nombre: String = "", objetivo: Dinero? = null, conFecha: Boolean = true) {
        val nueva = EditorMeta(
            hoy = fechaDeHoy(),
            quedaAlMes = estado.value.quedaAlMes,
            nombre = nombre,
            objetivoTexto = objetivo?.textoEditable().orEmpty(),
        )
        _editor.value = if (conFecha) nueva.enMeses(MESES_PROPUESTOS) else nueva
    }

    fun abrirEdicion(meta: MetaAhorro) {
        _editor.value = EditorMeta(
            hoy = fechaDeHoy(),
            quedaAlMes = estado.value.quedaAlMes,
            nombre = meta.nombre,
            objetivoTexto = meta.objetivo.textoEditable(),
            fecha = meta.fechaLimite,
            reservarDeDisponible = meta.reservarDeDisponible,
            editando = meta,
        )
    }

    fun cerrarEditor() = _editor.cerrar()

    fun editar(cambio: EditorMeta.() -> EditorMeta) = _editor.editar { actual ->
        actual.cambio().let { it.copy(nombre = it.nombre.take(MetaAhorro.LARGO_MAXIMO_NOMBRE), objetivoTexto = limpiarMonto(it.objetivoTexto)) }
    }

    /** Al crearla se abre su pantalla: lo que sigue es apartar. */
    fun guardarMeta() = guardar(_editor) { actual ->
        val objetivo = actual.objetivo
        if (objetivo == null || servicio.validarMeta(actual.nombre, actual.objetivoTexto).isNotEmpty()) return@guardar actual
        if (actual.editando == null) {
            abrir(servicio.crearMeta(actual.nombre, objetivo, actual.fecha, actual.reservarDeDisponible, actual.hoy))
        } else {
            servicio.actualizarMeta(
                actual.editando.vigente().copy(
                    nombre = actual.nombre,
                    objetivo = objetivo,
                    fechaLimite = actual.fecha,
                    reservarDeDisponible = actual.reservarDeDisponible,
                ),
            )
        }
        null
    }

    /** Como está hoy en la base: nunca se guarda `archivada` ni se compara lo apartado con datos viejos. */
    private fun MetaAhorro.vigente(): MetaAhorro = estado.value.metaDe(id)?.meta ?: this

    /** Deja de estar en la lista y de restarse del disponible, pero conserva lo apartado. */
    fun archivar() = guardar(_editor) { actual ->
        val meta = actual.editando ?: return@guardar actual
        servicio.actualizarMeta(meta.vigente().copy(archivada = true))
        cerrar()
        null
    }

    fun reactivar(meta: MetaAhorro) {
        viewModelScope.launch {
            _errorAlReactivar.value = !intentar { servicio.actualizarMeta(meta.vigente().copy(archivada = false)) }
        }
    }

    fun pedirEliminar(meta: MetaAhorro) {
        _porEliminar.value = EliminacionMeta(meta)
    }

    fun cancelarEliminar() = _porEliminar.cerrar()

    fun eliminar() = guardar(_porEliminar) { actual ->
        actual.meta.id?.let { servicio.eliminarMeta(it) }
        _editor.value = null
        cerrar()
        null
    }

    // ---- Apartar y sacar ----

    /** El monto ya viene escrito: la quincena al apartar y, si la meta se juntó, todo al sacar para usarla. */
    fun abrirMovimiento(analisis: AnalisisMetaAhorro, saca: Boolean) {
        val usarla = saca && analisis.estado == EstadoMetaAhorro.COMPLETADA
        val propuesto = if (saca) analisis.meta.apartado.takeIf { usarla } else analisis.cuotaQuincenal
        _movimiento.value = MovimientoDeMeta(analisis, saca, propuesto?.textoEditable().orEmpty(), loGaste = usarla)
    }

    fun cerrarMovimiento() = _movimiento.cerrar()

    fun editarMovimiento(cambio: MovimientoDeMeta.() -> MovimientoDeMeta) =
        _movimiento.editar { actual -> actual.cambio().let { it.copy(montoTexto = limpiarMonto(it.montoTexto)) } }

    fun guardarMovimiento() = guardar(_movimiento) { pedido ->
        val actual = pedido.copy(analisis = estado.value.metaDe(pedido.analisis.meta.id) ?: pedido.analisis)
        val meta = actual.analisis.meta
        val error = servicio.validarMovimientoMeta(
            montoTexto = actual.montoTexto,
            maximoPermitido = meta.apartado.takeIf { actual.saca },
            apartadoActualParaAporte = meta.apartado.takeIf { !actual.saca },
        )
        if (error != null) return@guardar actual
        if (!actual.saca) {
            servicio.aportarAMeta(meta, actual.monto, fechaDeHoy())
        } else {
            servicio.retirarDeMeta(meta, actual.monto, fechaDeHoy(), archivarSiQuedaEnCero = actual.seArchiva)
            if (actual.loGaste) {
                // Sigue en Inicio: al volver a Metas no debe esperar esta pantalla.
                cerrar()
                _gastoDesdeRetiro.value = GastoDesdeRetiro(actual.monto, meta.nombre)
            }
        }
        null
    }

    companion object {

        val Fabrica: ViewModelProvider.Factory = viewModelFactory {
            initializer {
                val contenedor = (this[ViewModelProvider.AndroidViewModelFactory.APPLICATION_KEY] as KrenApp).contenedor
                AhorroViewModel(
                    calculo = contenedor.calculoLinea,
                    repositorioMetas = contenedor.repositorioMetas,
                    servicio = contenedor.servicioMetas,
                    fechaDeHoy = ::hoy,
                )
            }
        }
    }
}
