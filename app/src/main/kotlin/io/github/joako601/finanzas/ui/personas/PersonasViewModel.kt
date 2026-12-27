package io.github.joako601.finanzas.ui.personas

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import io.github.joako601.finanzas.KrenApp
import io.github.joako601.finanzas.core.domain.dinero.Dinero
import io.github.joako601.finanzas.core.domain.libro.Cuenta
import io.github.joako601.finanzas.core.domain.libro.CuentaConPersona
import io.github.joako601.finanzas.core.domain.libro.CuentaId
import io.github.joako601.finanzas.core.domain.libro.RepositorioLibro
import io.github.joako601.finanzas.core.domain.libro.ServicioLibro
import io.github.joako601.finanzas.ui.Formulario
import io.github.joako601.finanzas.ui.cerrar
import io.github.joako601.finanzas.ui.componentes.limpiarMonto
import io.github.joako601.finanzas.ui.componentes.textoEditable
import io.github.joako601.finanzas.ui.editar
import io.github.joako601.finanzas.ui.guardar
import io.github.joako601.finanzas.ui.hoy
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.datetime.LocalDate

/** Alguien con quien hay préstamos (D-035) y todo lo que se han dado. */
data class Persona(val cuenta: Cuenta, val trato: CuentaConPersona) {
    /** Positivo = te debe; negativo = le debes. */
    val saldo: Dinero get() = trato.saldo
}

/** Alta de una persona, con el préstamo de una vez, o corrección de su nombre y de lo que se deben. */
data class FormularioPersona(
    val nombre: String = "",
    val montoTexto: String = "",
    val leDebo: Boolean = false,
    /** De qué cuenta salió o a cuál llegó; `null` = ya se lo debían y ninguna cambia. Solo al dar de alta. */
    val cuenta: Cuenta? = null,
    val fecha: LocalDate,
    val editando: Persona? = null,
    val errorNombre: Boolean = false,
    val errorMonto: Boolean = false,
    /** Lo que alcanza en [cuenta], si al guardar no alcanzó. */
    val alcanza: Dinero? = null,
    val confirmandoArchivar: Boolean = false,
    val errorAlGuardar: Boolean = false,
    override val guardando: Boolean = false,
) : Formulario<FormularioPersona> {
    override fun marcar(guardando: Boolean, error: Boolean) = copy(guardando = guardando, errorAlGuardar = error)

    /** Lo escrito, sin signo: en blanco es 0; `null` si no se entiende. */
    val monto: Dinero? get() = if (montoTexto.isBlank()) Dinero.CERO else Dinero.parsear(montoTexto)

    /** Con signo: positivo = te debe. */
    val saldo: Dinero? get() = monto?.let { if (leDebo) -it else it }
}

/** Las personas de "Me deben / Debo": cuál está abierta, darlas de alta, corregirlas y archivarlas (D-042). */
class PersonasViewModel(
    private val libro: RepositorioLibro,
    private val servicio: ServicioLibro,
    private val fechaDeHoy: () -> LocalDate,
) : ViewModel() {

    private val _abierta = MutableStateFlow<CuentaId?>(null)

    /** La persona cuya pantalla se ve; `null` = ninguna. */
    val abierta: StateFlow<CuentaId?> = _abierta.asStateFlow()

    private val _formulario = MutableStateFlow<FormularioPersona?>(null)
    val formulario: StateFlow<FormularioPersona?> = _formulario.asStateFlow()

    fun abrir(persona: CuentaId) {
        _abierta.value = persona
    }

    fun cerrar() {
        _abierta.value = null
    }

    /** [cuenta] es de donde se propone que salió el dinero. */
    fun abrirNueva(cuenta: Cuenta?) {
        _formulario.value = FormularioPersona(cuenta = cuenta, fecha = fechaDeHoy())
    }

    fun abrirEdicion(persona: Persona) {
        _formulario.value = FormularioPersona(
            nombre = persona.cuenta.nombre,
            montoTexto = persona.saldo.textoEditable(),
            leDebo = persona.saldo.esNegativo,
            fecha = fechaDeHoy(),
            editando = persona,
        )
    }

    fun cerrarFormulario() = _formulario.cerrar()

    fun editar(cambio: FormularioPersona.() -> FormularioPersona) = _formulario.editar { actual ->
        actual.cambio().let {
            it.copy(
                nombre = it.nombre.take(Cuenta.LARGO_MAXIMO_NOMBRE),
                montoTexto = limpiarMonto(it.montoTexto),
                errorNombre = it.errorNombre && it.nombre == actual.nombre,
                errorMonto = it.errorMonto && it.montoTexto == actual.montoTexto,
                alcanza = null,
            )
        }
    }

    fun guardar() = guardar(_formulario) { actual ->
        val saldo = actual.saldo
        when {
            actual.nombre.isBlank() || saldo == null -> actual.copy(errorNombre = actual.nombre.isBlank(), errorMonto = saldo == null)
            actual.editando != null -> {
                servicio.editarCuentaDeDinero(actual.editando.cuenta, actual.nombre, actual.editando.saldo, saldo, actual.fecha)
                null
            }
            else -> servicio.crearPersona(actual.nombre, saldo, actual.cuenta, actual.fecha)?.let { actual.copy(alcanza = it) }
        }
    }

    fun pedirArchivar() = editar { copy(confirmandoArchivar = editando != null) }

    fun cancelarArchivar() = editar { copy(confirmandoArchivar = false) }

    /** Deja de aparecer y de contar, pero conserva su historial. */
    fun archivar() {
        val persona = _formulario.value?.takeIf { it.confirmandoArchivar }?.editando ?: return
        guardar(_formulario) {
            libro.cambiarArchivada(persona.cuenta.id, archivada = true)
            cerrar()
            null
        }
    }

    companion object {
        val Fabrica: ViewModelProvider.Factory = viewModelFactory {
            initializer {
                val contenedor = (this[ViewModelProvider.AndroidViewModelFactory.APPLICATION_KEY] as KrenApp).contenedor
                PersonasViewModel(contenedor.repositorioLibro, contenedor.servicioLibro, ::hoy)
            }
        }
    }
}
