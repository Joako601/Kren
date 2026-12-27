package io.github.joako601.finanzas.ui.movimientos

import kotlinx.coroutines.test.TestScope
import io.github.joako601.finanzas.ui.cuentas.CuentasViewModel
import io.github.joako601.finanzas.ui.cuentas.SaldoCuenta
import io.github.joako601.finanzas.ui.movimientos.DePrueba.comida
import io.github.joako601.finanzas.ui.movimientos.DePrueba.debito
import io.github.joako601.finanzas.ui.movimientos.DePrueba.efectivo
import io.github.joako601.finanzas.ui.movimientos.DePrueba.hoy
import io.github.joako601.finanzas.ui.movimientos.DePrueba.super_
import io.github.joako601.finanzas.core.domain.dinero.Dinero
import io.github.joako601.finanzas.core.domain.libro.Registro
import io.github.joako601.finanzas.core.domain.libro.ServicioLibro
import io.github.joako601.finanzas.core.domain.libro.TipoCuenta
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.job
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import kotlinx.datetime.LocalDate
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class BusquedaViewModelTest {

    private val libro = DePrueba.libro()

    @Before
    fun antes() = Dispatchers.setMain(UnconfinedTestDispatcher())

    private lateinit var abierto: BusquedaViewModel

    /** El filtro corre en otro hilo: se espera a que termine de cancelarse antes de quitar Main. */
    @After
    fun despues() {
        runBlocking { abierto.viewModelScope.coroutineContext.job.cancelAndJoin() }
        Dispatchers.resetMain()
    }

    /** Suscribe el resultado como lo haría la pantalla. */
    private fun TestScope.viewModel() = BusquedaViewModel(libro) { hoy }.also { vm ->
        abierto = vm
        backgroundScope.launch { vm.historial.collect {} }
    }

    private suspend fun BusquedaViewModel.con(encontrados: Int) = historial.first { it?.encontrados == encontrados }!!

    @Test
    fun buscar_por_texto_sin_acentos_en_nota_o_categoria_y_sumar() = runTest {
        libro.registrar(Registro.gasto(LocalDate(2026, 11, 3), Dinero.pesos(300), efectivo, super_, "despensa"))
        libro.registrar(Registro.gasto(LocalDate(2026, 11, 4), Dinero.pesos(120), debito, comida, "super tacos"))
        libro.registrar(Registro.gasto(LocalDate(2026, 10, 30), Dinero.pesos(50), efectivo, super_, ""))
        val vm = viewModel()
        vm.abrir()

        vm.cambiar { copy(texto = "SUPER") }
        assertEquals(Dinero.pesos(470), vm.con(3).resumen.suma.sale)

        vm.cambiar { copy(mes = LocalDate(2026, 11, 1), cuentaId = efectivo.id) }
        val filtrado = vm.con(2)
        assertEquals(LocalDate(2026, 11, 3), filtrado.dias.single().fecha)
        assertEquals(Dinero.pesos(300), filtrado.resumen.suma.sale)

        vm.cerrar()
        assertEquals(null, vm.historial.first { it == null })
    }

    @Test
    fun buscar_por_monto() = runTest {
        libro.registrar(Registro.gasto(LocalDate(2026, 11, 3), Dinero.pesos(1_290), efectivo, super_, ""))
        libro.registrar(Registro.gasto(LocalDate(2026, 11, 4), Dinero.pesos(290), debito, comida, ""))
        val vm = viewModel()
        vm.abrir()

        vm.cambiar { copy(texto = "$1,290") }
        assertEquals(LocalDate(2026, 11, 3), vm.con(1).dias.single().fecha)
        vm.cambiar { copy(texto = "77") }
        assertEquals(emptyList<DiaDeMovimientos>(), vm.con(0).dias)
    }

    @Test
    fun sin_filtrar_se_ve_un_mes_y_al_filtrar_todos() = runTest {
        libro.registrar(Registro.gasto(LocalDate(2026, 11, 3), Dinero.pesos(300), efectivo, super_, ""))
        libro.registrar(Registro.gasto(LocalDate(2026, 10, 30), Dinero.pesos(50), efectivo, super_, ""))
        val vm = viewModel()
        vm.abrir()
        assertEquals(LocalDate(2026, 11, 1), vm.con(2).resumen.mes)
        assertEquals(1, vm.con(2).dias.size)

        vm.cambiar { copy(mes = LocalDate(2026, 10, 1)) }
        assertEquals(LocalDate(2026, 10, 1), vm.filtro.value?.mes)

        // Al empezar a filtrar se busca en todos los meses.
        vm.cambiar { copy(categoriaId = super_.id) }
        assertNull(vm.filtro.value?.mes)
        assertEquals(2, vm.historial.first { it?.resumen?.mes == null && it != null }!!.dias.size)

        // Con el filtro puesto, el mes elegido se queda aunque cambie lo escrito.
        vm.cambiar { copy(mes = LocalDate(2026, 10, 1)) }
        vm.cambiar { copy(texto = "súper") }
        assertEquals(LocalDate(2026, 10, 1), vm.filtro.value?.mes)
        vm.cambiar { copy(texto = "", categoriaId = null) }
        assertNull(vm.filtro.value?.mes)
    }

    @Test
    fun buscar_a_una_persona_encuentra_su_saldo_y_lo_que_se_le_entrego() = runTest {
        val jose = ServicioLibro(libro).crearCuentaDeDinero("José", Dinero.pesos(500), hoy, tipo = TipoCuenta.PERSONA)
        libro.registrar(Registro.transferencia(hoy, Dinero.pesos(200), debito, jose))
        libro.registrar(Registro.transferencia(hoy, Dinero.pesos(100), debito, efectivo))
        val vm = viewModel()
        vm.abrir()

        vm.cambiar { copy(texto = "jose") }
        // El saldo con el que se dio de alta aparece, pero no es dinero que se haya movido.
        assertEquals(Dinero.pesos(200), vm.con(2).resumen.suma.movido)
        // Las cuentas propias siguen saliendo solo con su filtro.
        vm.cambiar { copy(texto = "efectivo") }
        vm.con(0)
    }

    @Test
    fun ver_movimientos_de_una_cuenta_cierra_la_edicion_y_filtra_por_ella() = runTest {
        val vm = viewModel()
        val cuentas = CuentasViewModel(libro, ServicioLibro(libro), { hoy })
        cuentas.abrirEditarCuenta(SaldoCuenta(debito, Dinero.pesos(10_000)))

        // Lo que hace "Ver movimientos" del diálogo de cuenta en Inicio.
        cuentas.cerrarNuevaCuenta()
        vm.verMovimientosDe(debito.id)

        assertNull(cuentas.nuevaCuenta.value)
        assertEquals(Filtro(cuentaId = debito.id), vm.filtro.value)
    }
}
