package io.github.joako601.finanzas.ui.perfil

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import io.github.joako601.finanzas.KrenApp
import io.github.joako601.finanzas.core.domain.dinero.Dinero
import io.github.joako601.finanzas.core.domain.libro.Cuenta
import io.github.joako601.finanzas.core.domain.libro.CuentaId
import io.github.joako601.finanzas.core.domain.libro.ErrorCategoria
import io.github.joako601.finanzas.core.domain.libro.RepositorioLibro
import io.github.joako601.finanzas.core.domain.libro.ServicioLibro
import io.github.joako601.finanzas.core.domain.libro.TipoCuenta
import io.github.joako601.finanzas.core.domain.libro.UsoReciente
import io.github.joako601.finanzas.core.domain.libro.usoReciente
import io.github.joako601.finanzas.core.domain.metas.RepositorioMetas
import io.github.joako601.finanzas.core.domain.metas.archivarCategorias
import io.github.joako601.finanzas.ui.Formulario
import io.github.joako601.finanzas.ui.cerrar
import io.github.joako601.finanzas.ui.componentes.claveDeIconoPorNombre
import io.github.joako601.finanzas.ui.componentes.iconoPropuesto
import io.github.joako601.finanzas.ui.diasDesde
import io.github.joako601.finanzas.ui.dictado.PalabrasDictado
import io.github.joako601.finanzas.ui.dictado.PreferenciaPalabrasDictado
import io.github.joako601.finanzas.ui.dictado.limpiarPalabra
import io.github.joako601.finanzas.ui.editar
import io.github.joako601.finanzas.ui.guardar
import io.github.joako601.finanzas.ui.hoy
import io.github.joako601.finanzas.ui.intentar
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.datetime.LocalDate

/** Las categorías, por nombre; la pantalla las ordena por uso. */
data class EstadoCategorias(
    val deGasto: List<Cuenta> = emptyList(),
    val deIngreso: List<Cuenta> = emptyList(),
    val archivadas: List<Cuenta> = emptyList(),
) {
    val activas: List<Cuenta> get() = deGasto + deIngreso
}

/** La palabra que se escribe ya elige otra categoría. Su propio nombre no se le puede quitar. */
data class PalabraOcupada(val palabra: String, val duena: Cuenta, val sePuedeMover: Boolean)

/** Hoja de crear o editar una categoría (Perfil → Categorías). */
data class EditorCategoria(
    val tipo: TipoCuenta,
    val editando: Cuenta? = null,
    val nombre: String = editando?.nombre.orEmpty(),
    val icono: String? = editando?.icono,
    /** Palabras con las que el dictado la reconoce; ver [PalabrasDictado]. */
    val palabras: List<String> = emptyList(),
    val palabraNueva: String = "",
    val ocupada: PalabraOcupada? = null,
    /** Las que se quitarán de otra categoría al guardar. */
    val movidas: Map<String, Cuenta> = emptyMap(),
    /** Archivarla pide confirmar cuando también se lleva su tope. */
    val confirmandoArchivar: Boolean = false,
    val error: ErrorCategoria? = null,
    val errorAlGuardar: Boolean = false,
    override val guardando: Boolean = false,
) : Formulario<EditorCategoria> {
    override fun marcar(guardando: Boolean, error: Boolean) = copy(guardando = guardando, errorAlGuardar = error)

    /** El elegido o, mientras no se elija, el que sale del nombre; una del catálogo conserva el suyo aunque se renombre. */
    val claveDeIcono: String? get() = icono ?: if (editando == null) iconoPropuesto(nombre) else claveDeIconoPorNombre(editando.nombre)
}

/**
 * Perfil → Categorías: cuánto se usa cada una, crear, editar, palabras para el dictado, archivar
 * (una o varias) y reactivar.
 */
class CategoriasViewModel(
    private val repositorio: RepositorioLibro,
    private val servicio: ServicioLibro,
    private val metas: RepositorioMetas,
    private val palabrasDictado: PalabrasDictado,
    fechaDeHoy: () -> LocalDate,
) : ViewModel() {

    val estado: StateFlow<EstadoCategorias> = repositorio.observarCuentas()
        .map { cuentas ->
            val categorias = cuentas.filter { it.tipo == TipoCuenta.GASTO || it.tipo == TipoCuenta.INGRESO }.sortedBy { it.nombre }
            val (archivadas, activas) = categorias.partition { it.archivada }
            EstadoCategorias(
                deGasto = activas.filter { it.tipo == TipoCuenta.GASTO },
                deIngreso = activas.filter { it.tipo == TipoCuenta.INGRESO },
                archivadas = archivadas,
            )
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), EstadoCategorias())

    /** Aparte de [estado]: la raíz de Perfil solo cuenta categorías y no necesita leer el historial. */
    val uso: StateFlow<UsoReciente?> =
        combine(repositorio.observarCuentas(), repositorio.observarMovimientos(), diasDesde(fechaDeHoy), ::usoReciente)
            .flowOn(Dispatchers.Default)
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    /** El tope de cada categoría que tiene uno: archivarla se lo quita, y eso se avisa antes. */
    val topes: StateFlow<Map<CuentaId, Dinero>> = metas.observarTopes()
        .map { lista -> lista.associate { it.categoriaId to it.limiteMensual } }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyMap())

    private val _editor = MutableStateFlow<EditorCategoria?>(null)
    val editor: StateFlow<EditorCategoria?> = _editor.asStateFlow()

    private val _error = MutableStateFlow(false)

    /** Falló archivar o reactivar; se limpia al salir de la pantalla. */
    val error: StateFlow<Boolean> = _error.asStateFlow()

    fun consumirError() {
        _error.value = false
    }

    /** Los movimientos conservan su categoría; los topes sí se quitan. */
    fun archivar(categorias: Collection<CuentaId>) = intentarAparte { archivarCategorias(categorias, repositorio, metas) }

    fun reactivar(categoria: Cuenta) = intentarAparte { repositorio.cambiarArchivada(categoria.id, archivada = false) }

    private fun intentarAparte(accion: suspend () -> Unit) {
        _error.value = false
        viewModelScope.launch { _error.value = !intentar { accion() } }
    }

    fun abrirNueva(tipo: TipoCuenta) {
        _editor.value = EditorCategoria(tipo)
    }

    fun abrirEditar(categoria: Cuenta) {
        _editor.value = EditorCategoria(categoria.tipo, editando = categoria, palabras = palabrasDictado.de(categoria.nombre))
    }

    fun cerrarEditor() = _editor.cerrar()

    fun editar(cambio: EditorCategoria.() -> EditorCategoria) =
        _editor.editar { it.cambio().copy(error = null) }

    fun guardar() = guardar(_editor) { actual ->
        // Sin cambiar de nombre, una del catálogo sigue sin clave: su ícono ya sale de él.
        val icono = if (actual.nombre.trim() == actual.editando?.nombre) actual.icono else actual.claveDeIcono
        val errores = servicio.guardarCategoria(actual.editando, actual.nombre, actual.tipo, icono)
        if (errores.isEmpty()) {
            palabrasDictado.guardar(actual.editando?.nombre, actual.nombre.trim(), actual.palabras)
            actual.movidas.entries.groupBy({ it.value.nombre }, { it.key }).forEach { (duena, suyas) ->
                palabrasDictado.guardar(duena, duena, palabrasDictado.de(duena) - suyas.toSet())
            }
        }
        errores.firstOrNull()?.let { actual.copy(error = it) }
    }

    /** Archiva la que se edita. Con tope, primero se confirma. */
    fun archivarEditada() {
        val actual = _editor.value ?: return
        val categoria = actual.editando ?: return
        if (categoria.id in topes.value && !actual.confirmandoArchivar) {
            editar { copy(confirmandoArchivar = true) }
            return
        }
        guardar(_editor) {
            archivarCategorias(listOf(categoria.id), repositorio, metas)
            null
        }
    }

    fun escribirPalabra(texto: String) = editar {
        val escrito = texto.take(LARGO_PALABRA)
        copy(palabraNueva = escrito, ocupada = ocupadaEn(limpiarPalabra(escrito)))
    }

    /** Una palabra elige una sola categoría: si ya es de otra, se avisa y se puede [moverPalabra]. */
    fun agregarPalabra() = editar {
        val palabra = limpiarPalabra(palabraNueva)
        when {
            ocupadaEn(palabra) != null -> this
            palabra.isEmpty() || palabra in palabras -> copy(palabraNueva = "")
            else -> copy(palabras = listOf(palabra) + palabras, palabraNueva = "")
        }
    }

    fun moverPalabra() = editar {
        val mover = ocupada?.takeIf { it.sePuedeMover } ?: return@editar this
        copy(palabras = listOf(mover.palabra) + palabras, movidas = movidas + (mover.palabra to mover.duena), palabraNueva = "", ocupada = null)
    }

    fun quitarPalabra(palabra: String) = editar { copy(palabras = palabras - palabra, movidas = movidas - palabra) }

    private fun EditorCategoria.ocupadaEn(palabra: String): PalabraOcupada? {
        if (palabra.isEmpty() || palabra in palabras) return null
        val otras = estado.value.activas.filter { it.id != editando?.id }
        // Primero el nombre: aunque también la tenga de palabra, moverla no serviría de nada.
        otras.firstOrNull { limpiarPalabra(it.nombre) == palabra }?.let { return PalabraOcupada(palabra, it, sePuedeMover = false) }
        return otras.firstOrNull { palabra in palabrasDictado.de(it.nombre) }?.let { PalabraOcupada(palabra, it, sePuedeMover = true) }
    }

    companion object {
        private const val LARGO_PALABRA = 30

        val Fabrica: ViewModelProvider.Factory = viewModelFactory {
            initializer {
                val app = this[ViewModelProvider.AndroidViewModelFactory.APPLICATION_KEY] as KrenApp
                CategoriasViewModel(
                    repositorio = app.contenedor.repositorioLibro,
                    servicio = app.contenedor.servicioLibro,
                    metas = app.contenedor.repositorioMetas,
                    palabrasDictado = PreferenciaPalabrasDictado(app),
                    fechaDeHoy = ::hoy,
                )
            }
        }
    }
}
