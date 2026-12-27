package io.github.joako601.finanzas.ui.personas

import io.github.joako601.finanzas.core.domain.dinero.Dinero
import io.github.joako601.finanzas.core.domain.libro.Cuenta
import io.github.joako601.finanzas.core.domain.libro.ServicioLibro
import io.github.joako601.finanzas.core.domain.libro.TipoCuenta
import io.github.joako601.finanzas.core.domain.libro.cuentaCon
import io.github.joako601.finanzas.core.domain.libro.resumir
import io.github.joako601.finanzas.core.domain.libro.saldosPorCuenta
import io.github.joako601.finanzas.ui.movimientos.DePrueba
import io.github.joako601.finanzas.ui.movimientos.DePrueba.efectivo
import io.github.joako601.finanzas.ui.movimientos.DePrueba.hoy
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class PersonasViewModelTest {

    private val libro = DePrueba.libro()
    private val servicio = ServicioLibro(libro)
    private val vm = PersonasViewModel(libro, servicio) { hoy }

    @Before
    fun antes() = Dispatchers.setMain(UnconfinedTestDispatcher())

    @After
    fun despues() = Dispatchers.resetMain()

    private fun cuentaDe(nombre: String) = libro.cuentasActuales().single { it.nombre == nombre }
    private fun saldo(cuenta: Cuenta) = saldosPorCuenta(libro.movimientos.value)[cuenta.id] ?: Dinero.CERO
    private fun persona(nombre: String): Persona {
        val cuentas = libro.cuentasActuales().associateBy { it.id }
        val cuenta = cuentaDe(nombre)
        return Persona(cuenta, libro.movimientos.value.map { it.resumir(cuentas) }.cuentaCon(cuenta.id))
    }

    @Test
    fun darla_de_alta_registra_el_prestamo_y_mueve_la_cuenta_elegida() = runTest {
        vm.abrirNueva(efectivo)
        vm.editar { copy(nombre = "Luis", montoTexto = "500", leDebo = true) }
        vm.guardar()

        assertNull(vm.formulario.value)
        assertEquals(TipoCuenta.PERSONA, cuentaDe("Luis").tipo)
        assertEquals(-Dinero.pesos(500), saldo(cuentaDe("Luis")))
        assertEquals(Dinero.pesos(500), saldo(efectivo))
    }

    @Test
    fun si_ya_me_lo_debia_mis_cuentas_no_cambian() = runTest {
        vm.abrirNueva(efectivo)
        vm.editar { copy(nombre = "Ana", montoTexto = "300", cuenta = null) }
        vm.guardar()

        assertNull(vm.formulario.value)
        assertEquals(Dinero.pesos(300), saldo(cuentaDe("Ana")))
        assertEquals(Dinero.CERO, saldo(efectivo))
    }

    @Test
    fun si_la_cuenta_no_alcanza_no_se_guarda_nada_y_lo_dice() = runTest {
        vm.abrirNueva(efectivo)
        vm.editar { copy(nombre = "Ana", montoTexto = "10001") }
        vm.guardar()

        assertEquals(Dinero.pesos(10_000), vm.formulario.value?.alcanza)
        assertTrue(libro.cuentasActuales().none { it.tipo == TipoCuenta.PERSONA })
        vm.editar { copy(cuenta = null) }
        assertNull(vm.formulario.value?.alcanza)
    }

    @Test
    fun sin_nombre_o_con_un_monto_que_no_se_entiende_no_se_guarda() = runTest {
        vm.abrirNueva(efectivo)
        vm.editar { copy(montoTexto = ".") }
        vm.guardar()

        assertEquals(true to true, vm.formulario.value?.let { it.errorNombre to it.errorMonto })
        assertTrue(libro.movimientos.value.isEmpty())

        // Sin monto sí: todavía no hay nada entre los dos.
        vm.editar { copy(nombre = "Ana", montoTexto = "") }
        vm.guardar()
        assertNull(vm.formulario.value)
        assertEquals(Dinero.CERO, saldo(cuentaDe("Ana")))
    }

    @Test
    fun editarla_muestra_el_monto_sin_signo_y_anota_solo_la_diferencia() = runTest {
        servicio.crearPersona("Ana", -Dinero.pesos(300), cuenta = null, hoy)

        vm.abrirEdicion(persona("Ana"))
        assertEquals("300" to true, vm.formulario.value?.let { it.montoTexto to it.leDebo })
        // Solo cambiar el nombre no toca el saldo.
        vm.editar { copy(nombre = "Ana López") }
        vm.guardar()
        assertEquals(1, libro.movimientos.value.size)

        // El mismo monto al revés: ahora me debe.
        vm.abrirEdicion(persona("Ana López"))
        vm.editar { copy(leDebo = false) }
        vm.guardar()
        assertEquals(Dinero.pesos(300), saldo(cuentaDe("Ana López")))
        assertEquals(2, libro.movimientos.value.size)
    }

    @Test
    fun archivarla_pide_confirmar_y_cierra_su_pantalla() = runTest {
        servicio.crearPersona("Ana", Dinero.pesos(300), cuenta = null, hoy)
        val ana = persona("Ana")
        vm.abrir(ana.cuenta.id)
        vm.abrirEdicion(ana)

        vm.archivar()
        assertEquals("sin confirmar no se archiva", false, cuentaDe("Ana").archivada)

        vm.pedirArchivar()
        vm.archivar()
        assertEquals(true, cuentaDe("Ana").archivada)
        assertNull(vm.formulario.value)
        assertNull(vm.abierta.value)
        assertEquals(1, libro.movimientos.value.size)
    }

    @Test
    fun las_iniciales_salen_de_los_dos_primeros_nombres() {
        assertEquals(listOf("A", "LP", "MD", "?", "😀"), listOf("ana", "Luis Pérez", "María del Mar", "  ", "😀 ").map(::iniciales))
    }
}
