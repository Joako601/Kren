package io.github.joako601.finanzas.ui.perfil

import io.github.joako601.finanzas.R
import io.github.joako601.finanzas.core.domain.dinero.Dinero
import io.github.joako601.finanzas.core.domain.libro.Cuenta
import io.github.joako601.finanzas.core.domain.libro.CuentaId
import io.github.joako601.finanzas.core.domain.libro.ErrorCategoria
import io.github.joako601.finanzas.core.domain.libro.Registro
import io.github.joako601.finanzas.core.domain.libro.ServicioLibro
import io.github.joako601.finanzas.core.domain.libro.TipoCuenta
import io.github.joako601.finanzas.core.domain.metas.TopeCategoria
import io.github.joako601.finanzas.ui.componentes.iconoDeCategoria
import io.github.joako601.finanzas.ui.dictado.PalabrasDictado
import io.github.joako601.finanzas.ui.metas.MetasFalso
import io.github.joako601.finanzas.ui.movimientos.DePrueba.efectivo
import io.github.joako601.finanzas.ui.movimientos.DePrueba.hoy
import io.github.joako601.finanzas.ui.movimientos.LibroEnMemoria
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class CategoriasViewModelTest {

    private val comida = Cuenta(CuentaId(10), "Comida fuera", TipoCuenta.GASTO)
    private val transporte = Cuenta(CuentaId(11), "Transporte", TipoCuenta.GASTO)
    private val regalos = Cuenta(CuentaId(12), "Regalos", TipoCuenta.GASTO)
    private val libro = LibroEnMemoria(listOf(efectivo, comida, transporte, regalos), fondos = mapOf(efectivo.id to Dinero.pesos(5_000)))
    private val metas = MetasFalso()
    private val palabras = PalabrasDictado.EnMemoria()

    @Before
    fun antes() = Dispatchers.setMain(UnconfinedTestDispatcher())

    @After
    fun despues() = Dispatchers.resetMain()

    private suspend fun TestScope.categorias(): CategoriasViewModel {
        val vm = CategoriasViewModel(libro, ServicioLibro(libro), metas, palabras) { hoy }
        backgroundScope.launch { vm.estado.collect {} }
        backgroundScope.launch { vm.topes.collect {} }
        vm.estado.first { it.deGasto.isNotEmpty() }
        vm.topes.first { it.size == metas.topes.value.size }
        return vm
    }

    private fun nombres(lista: List<Cuenta>) = lista.map { it.nombre }

    @Test
    fun archivar_varias_se_lleva_sus_topes_y_reactivar_no_los_regresa() = runTest {
        metas.topes.value = listOf(TopeCategoria(regalos.id, Dinero.pesos(500)), TopeCategoria(comida.id, Dinero.pesos(2_000)))
        val vm = categorias()

        vm.archivar(listOf(regalos.id, transporte.id))
        assertEquals(listOf("Comida fuera"), nombres(vm.estado.value.deGasto))
        assertEquals(listOf("Regalos", "Transporte"), nombres(vm.estado.value.archivadas))
        assertEquals(setOf(comida.id), vm.topes.value.keys)

        vm.reactivar(regalos)
        assertEquals(listOf("Comida fuera", "Regalos"), nombres(vm.estado.value.deGasto))
        assertEquals(setOf(comida.id), vm.topes.value.keys)
    }

    @Test
    fun archivar_la_que_se_edita_solo_pide_confirmar_si_tiene_tope() = runTest {
        metas.topes.value = listOf(TopeCategoria(regalos.id, Dinero.pesos(500)))
        val vm = categorias()

        vm.abrirEditar(transporte)
        vm.archivarEditada()
        assertNull(vm.editor.value)
        assertEquals(listOf("Transporte"), nombres(vm.estado.value.archivadas))

        vm.abrirEditar(regalos)
        vm.archivarEditada()
        assertTrue(vm.editor.value!!.confirmandoArchivar)
        assertEquals(listOf("Transporte"), nombres(vm.estado.value.archivadas))
        vm.archivarEditada()
        assertNull(vm.editor.value)
        assertEquals(listOf("Regalos", "Transporte"), nombres(vm.estado.value.archivadas))
        assertTrue(vm.topes.value.isEmpty())
    }

    @Test
    fun una_palabra_de_otra_categoria_no_se_agrega_hasta_moverla() = runTest {
        val vm = categorias()
        vm.abrirEditar(comida)
        vm.escribirPalabra("Uber")
        assertEquals(transporte, vm.editor.value!!.ocupada!!.duena)

        vm.agregarPalabra()
        assertFalse("uber" in vm.editor.value!!.palabras)

        vm.moverPalabra()
        assertNull(vm.editor.value!!.ocupada)
        // Hasta guardar, Transporte la conserva.
        assertTrue("uber" in palabras.de("Transporte"))
        vm.guardar()
        assertTrue("uber" in palabras.de("Comida fuera"))
        assertFalse("uber" in palabras.de("Transporte"))
        assertTrue("taxi" in palabras.de("Transporte"))
    }

    @Test
    fun quitar_una_palabra_recien_movida_la_deja_donde_estaba() = runTest {
        val vm = categorias()
        vm.abrirEditar(comida)
        vm.escribirPalabra("uber")
        vm.moverPalabra()
        vm.quitarPalabra("uber")
        vm.guardar()
        assertTrue("uber" in palabras.de("Transporte"))
        assertFalse("uber" in palabras.de("Comida fuera"))
    }

    @Test
    fun el_nombre_de_otra_categoria_no_se_puede_mover() = runTest {
        val vm = categorias()
        vm.abrirEditar(comida)
        vm.escribirPalabra("regalos")
        assertFalse(vm.editor.value!!.ocupada!!.sePuedeMover)
        vm.moverPalabra()
        assertFalse("regalos" in vm.editor.value!!.palabras)
    }

    @Test
    fun el_icono_de_una_nueva_sale_del_nombre_y_renombrar_conserva_el_que_tenia() = runTest {
        val vm = categorias()
        vm.abrirNueva(TipoCuenta.GASTO)
        vm.editar { copy(nombre = "Curso de inglés") }
        assertEquals("educacion", vm.editor.value!!.claveDeIcono)
        vm.editar { copy(icono = "otros") }
        vm.guardar()
        assertEquals("otros", libro.cuentasActuales().single { it.nombre == "Curso de inglés" }.icono)

        vm.abrirEditar(comida)
        vm.guardar()
        assertNull(libro.cuentasActuales().single { it.id == comida.id }.icono)
        vm.abrirEditar(comida)
        vm.editar { copy(nombre = "Restaurantes") }
        vm.guardar()
        assertEquals(R.drawable.ic_cat_comida, iconoDeCategoria(libro.cuentasActuales().single { it.id == comida.id }))

        vm.abrirNueva(TipoCuenta.GASTO)
        vm.editar { copy(nombre = "transporte") }
        vm.guardar()
        assertEquals(ErrorCategoria.NOMBRE_REPETIDO, vm.editor.value!!.error)
    }

    @Test
    fun el_uso_sale_del_historial() = runTest {
        libro.registrar(Registro.gasto(hoy, Dinero.pesos(120), efectivo, comida, ""))
        val vm = categorias()
        val uso = vm.uso.first { it != null }!!
        assertEquals(Dinero.pesos(120), uso.de(comida.id).monto)
        assertNull(uso.de(regalos.id).ultima)
    }
}
