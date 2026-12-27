package io.github.joako601.finanzas.ui.cuentas

import io.github.joako601.finanzas.core.domain.cuentas.AlEliminarCuenta
import io.github.joako601.finanzas.core.domain.cuentas.ServicioCuentas
import io.github.joako601.finanzas.core.domain.dinero.Dinero
import io.github.joako601.finanzas.core.domain.libro.ClaseRegistro
import io.github.joako601.finanzas.core.domain.libro.CuentaId
import io.github.joako601.finanzas.core.domain.libro.Registro
import io.github.joako601.finanzas.core.domain.libro.ServicioLibro
import io.github.joako601.finanzas.core.domain.recurrentes.Periodicidad
import io.github.joako601.finanzas.core.domain.recurrentes.Recurrente
import io.github.joako601.finanzas.core.domain.recurrentes.RecurrenteId
import io.github.joako601.finanzas.core.domain.tarjetas.EstadoDeCuenta
import io.github.joako601.finanzas.core.domain.tarjetas.Tarjeta
import io.github.joako601.finanzas.ui.movimientos.DePrueba.comida
import io.github.joako601.finanzas.ui.movimientos.DePrueba.debito
import io.github.joako601.finanzas.ui.movimientos.DePrueba.efectivo
import io.github.joako601.finanzas.ui.movimientos.DePrueba.hoy
import io.github.joako601.finanzas.ui.movimientos.DePrueba.nu
import io.github.joako601.finanzas.ui.movimientos.LibroEnMemoria
import io.github.joako601.finanzas.ui.recurrentes.RecurrentesFalso
import io.github.joako601.finanzas.ui.tarjetas.TarjetasFalso
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import kotlinx.datetime.LocalDate
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

/** La hoja de una archivada: reactivarla o eliminarla para siempre (D-045). */
@OptIn(ExperimentalCoroutinesApi::class)
class ArchivadaViewModelTest {

    private val tarjetas = TarjetasFalso(
        listOf(Tarjeta(nu, Dinero.pesos(30_000), diaDeCorte = 15, diaLimite = 5)),
        listOf(EstadoDeCuenta(1, nu.id, LocalDate(2026, 11, 15), LocalDate(2026, 12, 5), Dinero.pesos(500), Dinero.pesos(50), null, null)),
    )
    private val recurrentes = RecurrentesFalso(
        listOf(
            Recurrente(RecurrenteId(1), "Internet", ClaseRegistro.GASTO, Dinero.pesos(500), comida.id, Periodicidad.MENSUAL, hoy, hoy, debito.id),
            Recurrente(RecurrenteId(2), "Streaming", ClaseRegistro.GASTO, Dinero.pesos(200), comida.id, Periodicidad.MENSUAL, hoy, hoy, nu.id),
        ),
    )
    private val libro = LibroEnMemoria(
        listOf(efectivo, debito, comida, nu),
        enLaMismaBase = listOf(tarjetas.tarjetas, tarjetas.estados, recurrentes.lista),
    )
    private val archivada = debito.copy(archivada = true)

    @Before
    fun antes() = Dispatchers.setMain(UnconfinedTestDispatcher())

    @After
    fun despues() = Dispatchers.resetMain()

    private fun hoja() = ArchivadaViewModel(libro, ServicioCuentas(libro, tarjetas, recurrentes))

    /** Débito archivado con un gasto, una transferencia a Efectivo y un pago a Nu. */
    private suspend fun archivarDebito() {
        libro.registrar(Registro.gasto(hoy, Dinero.pesos(50), debito, comida))
        libro.registrar(Registro.transferencia(hoy, Dinero.pesos(300), debito, efectivo))
        libro.registrar(Registro.pagoDeTarjeta(hoy, Dinero.pesos(100), debito, nu))
        libro.cambiarArchivada(debito.id, archivada = true)
    }

    private suspend fun estaArchivada(id: CuentaId) = libro.observarCuentas().first().single { it.id == id }.archivada

    /** Todo lo guardado, para comprobar que no cambió nada. */
    private fun base() = listOf(
        libro.cuentasActuales(), libro.movimientos.value, tarjetas.tarjetas.value, tarjetas.estados.value, recurrentes.lista.value,
    )

    @Test
    fun una_activa_no_abre_la_hoja() = runTest {
        val vm = hoja()
        vm.abrir(debito)
        assertNull(vm.abierta.value)

        // Con la hoja cerrada ninguna acción hace nada.
        val antes = base()
        vm.pedirEliminar()
        vm.eliminar()
        vm.reactivar()
        assertNull(vm.abierta.value)
        assertEquals(antes, base())
    }

    @Test
    fun reactivar_la_devuelve_a_las_cuentas_y_cierra() = runTest {
        archivarDebito()
        val cuentas = CuentasViewModel(libro, ServicioLibro(libro), { hoy }, UltimaCuentaUsada.EnMemoria())
        cuentas.estado.first { e -> e.cuentasDeDinero.map { it.cuenta } == listOf(efectivo) && e.archivadas.any { it.cuenta.id == debito.id } }
        val movimientos = libro.movimientos.value
        val vm = hoja()
        vm.abrir(archivada)
        assertEquals(ArchivadaAbierta(archivada), vm.abierta.value)

        vm.reactivar()

        assertNull(vm.abierta.value)
        cuentas.estado.first { e -> e.cuentasDeDinero.size == 2 && e.archivadas.isEmpty() }
        assertEquals("vuelve con su historial", movimientos, libro.movimientos.value)
    }

    @Test
    fun eliminar_sin_confirmar_no_hace_nada() = runTest {
        archivarDebito()
        val antes = base()
        val vm = hoja()
        vm.abrir(archivada)

        vm.eliminar()

        assertEquals(ArchivadaAbierta(archivada), vm.abierta.value)
        assertEquals(antes, base())
    }

    @Test
    fun pedir_eliminar_dice_que_se_borra_y_cancelar_vuelve_a_la_hoja_sin_borrar() = runTest {
        archivarDebito()
        val antes = base()
        val vm = hoja()
        vm.abrir(archivada)

        vm.pedirEliminar()
        assertEquals(ArchivadaAbierta(archivada, AlEliminarCuenta(seBorran = 1, seQuedan = 2, fijos = 1)), vm.abierta.value)
        assertEquals(antes, base())

        vm.cancelarEliminar()
        assertEquals(ArchivadaAbierta(archivada), vm.abierta.value)
        // Cancelado, hay que volver a pedirlo.
        vm.eliminar()
        assertEquals(antes, base())

        vm.cerrar()
        assertNull(vm.abierta.value)
    }

    @Test
    fun eliminar_confirmado_la_borra_y_cierra() = runTest {
        archivarDebito()
        val vm = hoja()
        vm.abrir(archivada)
        vm.pedirEliminar()
        vm.eliminar()

        assertNull(vm.abierta.value)
        assertTrue(libro.cuentasActuales().none { it.id == debito.id })
        assertTrue(libro.movimientosDe(debito.id).isEmpty())
        assertEquals(2, libro.movimientos.value.size)
        assertEquals(Dinero.pesos(300), libro.saldoDe(efectivo.id))
        assertEquals(Dinero.pesos(100), libro.saldoDe(nu.id))
        assertEquals(listOf(null, nu.id), recurrentes.lista.value.map { it.cuenta })
    }

    @Test
    fun eliminar_una_tarjeta_se_lleva_sus_datos() = runTest {
        libro.cambiarArchivada(nu.id, archivada = true)
        val vm = hoja()
        vm.abrir(nu.copy(archivada = true))
        vm.pedirEliminar()
        assertEquals(AlEliminarCuenta(seBorran = 0, seQuedan = 0, fijos = 1), vm.abierta.value?.alEliminar)
        vm.eliminar()

        assertNull(vm.abierta.value)
        assertTrue(libro.cuentasActuales().none { it.id == nu.id })
        assertTrue(tarjetas.tarjetas.value.isEmpty())
        assertTrue(tarjetas.estados.value.isEmpty())
    }

    @Test
    fun si_la_base_falla_queda_abierta_con_aviso_y_se_puede_reintentar() = runTest {
        archivarDebito()
        val antes = base()
        val vm = hoja()
        vm.abrir(archivada)
        vm.pedirEliminar()
        libro.fallarAlEliminar = true
        vm.eliminar()

        val abierta = vm.abierta.value!!
        assertTrue(abierta.errorAlGuardar)
        assertEquals(false, abierta.guardando)
        assertNotNull("sigue en la confirmación", abierta.alEliminar)
        assertEquals(antes, base())

        libro.fallarAlEliminar = false
        vm.eliminar()
        assertNull(vm.abierta.value)
        assertTrue(libro.cuentasActuales().none { it.id == debito.id })
    }

    /** La hoja quedó abierta con la cuenta como estaba y mientras tanto se reactivó. */
    @Test
    fun si_ya_se_reactivo_no_se_elimina_ni_cambia_nada() = runTest {
        archivarDebito()
        val vm = hoja()
        vm.abrir(archivada)
        vm.pedirEliminar()
        libro.cambiarArchivada(debito.id, archivada = false)
        val antes = base()

        vm.eliminar()

        assertTrue(vm.abierta.value!!.errorAlGuardar)
        assertEquals(antes, base())
        assertEquals(false, estaArchivada(debito.id))
    }
}
