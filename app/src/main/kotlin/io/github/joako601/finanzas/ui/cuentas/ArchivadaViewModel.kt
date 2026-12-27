package io.github.joako601.finanzas.ui.cuentas

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import io.github.joako601.finanzas.KrenApp
import io.github.joako601.finanzas.core.domain.cuentas.AlEliminarCuenta
import io.github.joako601.finanzas.core.domain.cuentas.ServicioCuentas
import io.github.joako601.finanzas.core.domain.libro.Cuenta
import io.github.joako601.finanzas.core.domain.libro.RepositorioLibro
import io.github.joako601.finanzas.ui.Formulario
import io.github.joako601.finanzas.ui.cerrar
import io.github.joako601.finanzas.ui.editar
import io.github.joako601.finanzas.ui.guardar
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/** Una cuenta, tarjeta o persona archivada que se tocó en Perfil → Cuentas. */
data class ArchivadaAbierta(
    val cuenta: Cuenta,
    /** Lo que se borraría; con dato, se está pidiendo confirmar. */
    val alEliminar: AlEliminarCuenta? = null,
    val errorAlGuardar: Boolean = false,
    override val guardando: Boolean = false,
) : Formulario<ArchivadaAbierta> {
    override fun marcar(guardando: Boolean, error: Boolean) = copy(guardando = guardando, errorAlGuardar = error)
}

/** Reactivar una archivada o eliminarla definitivamente (D-045). Una activa no pasa por aquí: primero se archiva. */
class ArchivadaViewModel(private val libro: RepositorioLibro, private val servicio: ServicioCuentas) : ViewModel() {

    private val _abierta = MutableStateFlow<ArchivadaAbierta?>(null)
    val abierta: StateFlow<ArchivadaAbierta?> = _abierta.asStateFlow()

    fun abrir(cuenta: Cuenta) {
        if (cuenta.archivada) _abierta.value = ArchivadaAbierta(cuenta)
    }

    fun cerrar() = _abierta.cerrar()

    /** Vuelve con su historial y su saldo. */
    fun reactivar() = guardar(_abierta) {
        libro.cambiarArchivada(it.cuenta.id, archivada = false)
        null
    }

    fun pedirEliminar() = guardar(_abierta) { it.copy(alEliminar = servicio.alEliminar(it.cuenta.id)) }

    fun cancelarEliminar() = _abierta.editar { it.copy(alEliminar = null) }

    /** Solo después de confirmar: no se puede deshacer. */
    fun eliminar() {
        if (_abierta.value?.alEliminar == null) return
        guardar(_abierta) {
            servicio.eliminarArchivada(it.cuenta)
            null
        }
    }

    companion object {
        val Fabrica: ViewModelProvider.Factory = viewModelFactory {
            initializer {
                val app = this[ViewModelProvider.AndroidViewModelFactory.APPLICATION_KEY] as KrenApp
                ArchivadaViewModel(app.contenedor.repositorioLibro, app.contenedor.servicioCuentas)
            }
        }
    }
}
