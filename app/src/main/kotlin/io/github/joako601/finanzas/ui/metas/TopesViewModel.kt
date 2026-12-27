package io.github.joako601.finanzas.ui.metas

import io.github.joako601.finanzas.ui.guardar
import io.github.joako601.finanzas.ui.cerrar
import io.github.joako601.finanzas.ui.editar
import io.github.joako601.finanzas.ui.Formulario
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import io.github.joako601.finanzas.KrenApp
import io.github.joako601.finanzas.core.domain.dinero.Dinero
import io.github.joako601.finanzas.core.domain.libro.Cuenta
import io.github.joako601.finanzas.core.domain.libro.CuentaId
import io.github.joako601.finanzas.core.domain.libro.RepositorioLibro
import io.github.joako601.finanzas.core.domain.metas.AnalisisTope
import io.github.joako601.finanzas.core.domain.metas.AnalizadorTopes
import io.github.joako601.finanzas.core.domain.metas.GastoDeCategoria
import io.github.joako601.finanzas.core.domain.metas.RepositorioMetas
import io.github.joako601.finanzas.core.domain.metas.ResumenTopesMes
import io.github.joako601.finanzas.core.domain.metas.ServicioMetas
import io.github.joako601.finanzas.ui.componentes.limpiarMonto
import io.github.joako601.finanzas.ui.diasDesde
import io.github.joako601.finanzas.ui.hoy
import io.github.joako601.finanzas.ui.componentes.textoEditable
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.stateIn
import kotlinx.datetime.LocalDate

/** Una categoría que se puede cuidar con un tope. */
data class CategoriaSinTope(val categoria: Cuenta, val gasto: GastoDeCategoria)

/** Lo que muestra la sub-pestaña Topes. */
data class EstadoTopes(
    val cargando: Boolean = true,
    val resumen: ResumenTopesMes? = null,
    /** Las activas sin tope, de la que más se gasta a la que menos. */
    val sinTope: List<CategoriaSinTope> = emptyList(),
)

/** Hoja para poner un tope en [categoria], o cambiarlo si [editando]. */
data class EditorTope(
    val categoria: Cuenta,
    val gasto: GastoDeCategoria,
    val montoTexto: String,
    val editando: Boolean,
    val errorAlGuardar: Boolean = false,
    override val guardando: Boolean = false,
) : Formulario<EditorTope> {
    override fun marcar(guardando: Boolean, error: Boolean) = copy(guardando = guardando, errorAlGuardar = error)

    /** Lo escrito; `null` si todavía no es un tope. */
    val limite: Dinero? = Dinero.parsear(montoTexto)?.takeIf { it.esPositivo }
}

/**
 * Sub-pestaña Topes de Metas: un límite mensual por categoría, que se propone según el historial
 * (D-043). No calcula la línea de tiempo del disponible: eso solo lo necesita Ahorro.
 */
class TopesViewModel(
    libro: RepositorioLibro,
    repositorioMetas: RepositorioMetas,
    private val servicio: ServicioMetas,
    fechaDeHoy: () -> LocalDate,
) : ViewModel() {

    val estado: StateFlow<EstadoTopes> = combine(
        libro.observarCuentas(),
        libro.observarMovimientos(),
        repositorioMetas.observarTopes(),
        diasDesde(fechaDeHoy),
    ) { cuentas, movimientos, topes, hoy ->
        val gastos = AnalizadorTopes.gastosPorCategoria(cuentas, movimientos, hoy)
        val conTope = topes.mapTo(HashSet()) { it.categoriaId }
        EstadoTopes(
            cargando = false,
            resumen = AnalizadorTopes.analizar(topes = topes, cuentas = cuentas, movimientos = movimientos, hoy = hoy),
            sinTope = cuentas
                .filter { !it.archivada && it.id !in conTope }
                .mapNotNull { cuenta -> gastos[cuenta.id]?.let { CategoriaSinTope(cuenta, it) } }
                .sortedWith(compareByDescending<CategoriaSinTope> { it.gasto.promedio }.thenBy { it.categoria.nombre }),
        )
    }
        .flowOn(Dispatchers.Default)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), EstadoTopes())

    private val _eligiendo = MutableStateFlow(false)

    /** Si está abierta la hoja "¿Qué quieres cuidar?". */
    val eligiendo: StateFlow<Boolean> = _eligiendo.asStateFlow()

    private val _editor = MutableStateFlow<EditorTope?>(null)
    val editor: StateFlow<EditorTope?> = _editor.asStateFlow()

    private val _abierto = MutableStateFlow<CuentaId?>(null)

    /** La categoría del tope cuya pantalla se ve; `null` = ninguna. */
    val abierto: StateFlow<CuentaId?> = _abierto.asStateFlow()

    fun abrir(categoria: CuentaId) {
        _abierto.value = categoria
    }

    fun cerrar() {
        _abierto.value = null
    }

    /** También es "Elegir otra categoría": deja lo que se estaba escribiendo. */
    fun elegirCategoria() {
        if (_editor.value?.guardando == true) return
        _editor.value = null
        _eligiendo.value = true
    }

    fun cerrarEleccion() {
        _eligiendo.value = false
    }

    /** Un tope nuevo en [elegida], ya con el promedio de lo que se gasta. */
    fun abrirNuevo(elegida: CategoriaSinTope) {
        _eligiendo.value = false
        val sugerido = elegida.gasto.sugerido
        _editor.value = EditorTope(elegida.categoria, elegida.gasto, if (sugerido.esPositivo) sugerido.textoEditable() else "", editando = false)
    }

    /**
     * Desde Análisis: abre el tope de la categoría o, si aún no tiene, la hoja para ponérselo.
     * Espera a que Metas cargue, porque se llama justo al cambiar de pestaña.
     */
    suspend fun abrirTopeDeCategoria(id: CuentaId) {
        val listo = estado.first { !it.cargando }
        if (listo.resumen?.topes?.any { it.categoria.id == id } == true) {
            abrir(id)
        } else {
            listo.sinTope.firstOrNull { it.categoria.id == id }?.let(::abrirNuevo)
        }
    }

    fun abrirEdicion(analisis: AnalisisTope) {
        _editor.value = EditorTope(analisis.categoria, analisis.gasto, analisis.tope.limiteMensual.textoEditable(), editando = true)
    }

    fun cerrarEditor() = _editor.cerrar()

    fun cambiarMonto(texto: String) = _editor.editar { it.copy(montoTexto = limpiarMonto(texto)) }

    fun guardar() = guardar(_editor) { actual ->
        val limite = actual.limite
        if (limite == null || servicio.validarTope(actual.categoria, actual.montoTexto).isNotEmpty()) return@guardar actual
        servicio.guardarTope(actual.categoria, limite)
        null
    }

    /** Sin confirmar: los gastos se quedan y volver a ponerlo son dos toques. */
    fun quitar() = guardar(_editor) { actual ->
        servicio.eliminarTope(actual.categoria.id)
        cerrar()
        null
    }

    companion object {
        val Fabrica: ViewModelProvider.Factory = viewModelFactory {
            initializer {
                val contenedor = (this[ViewModelProvider.AndroidViewModelFactory.APPLICATION_KEY] as KrenApp).contenedor
                TopesViewModel(
                    libro = contenedor.repositorioLibro,
                    repositorioMetas = contenedor.repositorioMetas,
                    servicio = contenedor.servicioMetas,
                    fechaDeHoy = ::hoy,
                )
            }
        }
    }
}
