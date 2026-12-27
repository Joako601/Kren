package io.github.joako601.finanzas.ui.perfil

import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.io.IOException

@OptIn(ExperimentalCoroutinesApi::class)
class PrivacidadViewModelTest {

    private val ajustes = object : AjustesPrivacidad {
        override var iniciarOculto = false
        override var ocultarEnRecientes = false
        override var bloqueo = false
        override var esperaBloqueo = 30
        override var widgetElegido: Boolean? = null
        override var montosEnAvisos = true
    }
    private var conPin = true

    private fun viewModel(borrarDatos: suspend () -> Unit = {}) = PrivacidadViewModel(ajustes, { conPin }, { false }, borrarDatos)

    @Before
    fun antes() = Dispatchers.setMain(UnconfinedTestDispatcher())

    @After
    fun despues() = Dispatchers.resetMain()

    @Test
    fun borra_una_sola_vez_y_avisa_al_terminar() {
        val base = CompletableDeferred<Unit>()
        var veces = 0
        val vm = viewModel { veces++; base.await() }

        vm.borrar()
        vm.borrar()
        assertEquals(Borrado.BORRANDO, vm.borrado.value)
        assertEquals(1, veces)

        base.complete(Unit)
        assertEquals(Borrado.TERMINADO, vm.borrado.value)
    }

    @Test
    fun si_falla_lo_dice_y_deja_reintentar() {
        var falla = true
        val vm = viewModel { if (falla) throw IOException("disco lleno") }

        vm.borrar()
        assertEquals(Borrado.FALLO, vm.borrado.value)

        falla = false
        vm.borrar()
        assertEquals(Borrado.TERMINADO, vm.borrado.value)
    }

    @Test
    fun el_bloqueo_tambien_tapa_recientes_y_cuenta_como_dos_protecciones() {
        val vm = viewModel()
        vm.bloquear(true)
        assertTrue(ajustes.bloqueo)
        assertTrue(vm.estado.value.pantallaSegura)
        assertEquals(2, vm.estado.value.protecciones)

        vm.iniciarOculto(true)
        assertEquals(3, vm.estado.value.protecciones)
    }

    @Test
    fun el_widget_sigue_la_regla_de_la_app_hasta_que_se_elige() {
        val vm = viewModel()
        assertTrue(vm.estado.value.montosEnWidget)

        vm.bloquear(true)
        assertFalse("con bloqueo se tapa solo", vm.estado.value.montosEnWidget)

        vm.montosEnWidget(true)
        assertTrue("lo elegido manda", vm.estado.value.montosEnWidget)
        vm.montosEnWidget(false)
        vm.bloquear(false)
        assertFalse(vm.estado.value.montosEnWidget)
    }

    @Test
    fun la_espera_del_pin_y_los_montos_fuera_de_kren_no_inflan_el_nivel() {
        val vm = viewModel()
        vm.esperarBloqueo(300)
        vm.montosEnWidget(false)
        vm.montosEnAvisos(false)

        assertEquals(300, ajustes.esperaBloqueo)
        assertFalse(ajustes.montosEnAvisos)
        assertEquals(0, vm.estado.value.protecciones)
    }

    @Test
    fun si_quitan_el_pin_el_bloqueo_no_protege_pero_se_recuerda() {
        val vm = viewModel()
        vm.bloquear(true)

        conPin = false
        vm.alRegresar()
        assertFalse(vm.estado.value.bloqueoActivo)
        assertFalse(vm.estado.value.pantallaSegura)
        assertEquals(0, vm.estado.value.protecciones)

        conPin = true
        vm.alRegresar()
        assertTrue(vm.estado.value.bloqueoActivo)
    }
}
