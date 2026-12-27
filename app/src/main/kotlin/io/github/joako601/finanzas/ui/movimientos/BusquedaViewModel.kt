package io.github.joako601.finanzas.ui.movimientos

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import io.github.joako601.finanzas.KrenApp
import io.github.joako601.finanzas.core.domain.libro.CuentaId
import io.github.joako601.finanzas.core.domain.libro.RepositorioLibro
import io.github.joako601.finanzas.ui.diasDesde
import io.github.joako601.finanzas.ui.hoy
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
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
import kotlinx.coroutines.flow.update
import kotlinx.datetime.LocalDate

/** El historial completo, por mes y con búsqueda. */
class BusquedaViewModel(
    libro: RepositorioLibro,
    fechaDeHoy: () -> LocalDate = ::hoy,
) : ViewModel() {

    private val _filtro = MutableStateFlow<Filtro?>(null)

    /** `null` = historial cerrado. */
    val filtro: StateFlow<Filtro?> = _filtro.asStateFlow()

    private val dias = combine(libro.observarCuentas(), libro.observarMovimientos()) { cuentas, movimientos ->
        diasDe(movimientos, cuentas.associateBy { it.id })
    }
    private val fecha = diasDesde(fechaDeHoy)

    /** Cerrado no se arma nada: los últimos días de Inicio salen de su propio estado. */
    @OptIn(ExperimentalCoroutinesApi::class)
    val historial: StateFlow<EstadoHistorial?> = _filtro.map { it != null }.distinctUntilChanged()
        .flatMapLatest { abierto ->
            if (abierto) combine(dias, _filtro, fecha) { d, f, hoy -> f?.let { armarHistorial(d, it, hoy) } } else flowOf(null)
        }
        .flowOn(Dispatchers.Default)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    fun abrir() {
        _filtro.value = Filtro()
    }

    /** Desde la edición de una cuenta: sus movimientos, con todo lo demás sin filtrar. */
    fun verMovimientosDe(cuentaId: CuentaId) {
        _filtro.value = Filtro(cuentaId = cuentaId)
    }

    /** Desde la edición de una categoría. */
    fun verMovimientosDeCategoria(categoriaId: CuentaId) {
        _filtro.value = Filtro(categoriaId = categoriaId)
    }

    fun cerrar() {
        _filtro.value = null
    }

    /** Al empezar a filtrar se busca en todos los meses, y al dejar de hacerlo se vuelve al último. */
    fun cambiar(cambio: Filtro.() -> Filtro) = _filtro.update { antes ->
        antes?.cambio()?.let { if (it.filtra == antes.filtra) it else it.copy(mes = null) }
    }

    companion object {
        val Fabrica: ViewModelProvider.Factory = viewModelFactory {
            initializer {
                val app = this[ViewModelProvider.AndroidViewModelFactory.APPLICATION_KEY] as KrenApp
                BusquedaViewModel(app.contenedor.repositorioLibro)
            }
        }
    }
}
