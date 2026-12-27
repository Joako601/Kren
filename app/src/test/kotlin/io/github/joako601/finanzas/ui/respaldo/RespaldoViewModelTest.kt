package io.github.joako601.finanzas.ui.respaldo

import io.github.joako601.finanzas.core.data.respaldo.ErrorRespaldo
import io.github.joako601.finanzas.core.data.respaldo.ResumenRespaldo
import io.github.joako601.finanzas.core.domain.dinero.Dinero
import io.github.joako601.finanzas.core.domain.libro.Asiento
import io.github.joako601.finanzas.core.domain.libro.CuentaId
import io.github.joako601.finanzas.core.domain.libro.Movimiento
import io.github.joako601.finanzas.core.domain.libro.MovimientoId
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import kotlinx.datetime.LocalDate
import org.junit.After
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.io.IOException

@OptIn(ExperimentalCoroutinesApi::class)
class RespaldoViewModelTest {

    private val hoy = LocalDate(2026, 11, 19)
    private val sobre = byteArrayOf(1, 2, 3)

    /** Lo que escribe y lee el selector de archivos, en memoria. */
    private class ArchivosFalsos : Archivos {
        val escritos = mutableMapOf<String, ByteArray>()
        val paraLeer = mutableMapOf<String, ByteArray>()
        val borrados = mutableListOf<String>()
        var fallaAlEscribir = false

        override suspend fun leer(uri: String): ByteArray = paraLeer[uri] ?: throw IOException("no existe")
        override suspend fun escribir(uri: String, datos: ByteArray) {
            if (fallaAlEscribir) throw IOException("sin espacio")
            escritos[uri] = datos
        }
        override suspend fun borrar(uri: String) {
            borrados += uri
            escritos.remove(uri)
        }
    }

    private class HistorialEnMemoria(var fecha: LocalDate? = null, var marca: Long? = null) : HistorialRespaldos {
        val lista = mutableListOf<RespaldoHecho>()
        override fun ultimo(): LocalDate? = fecha
        override fun hechos(): List<RespaldoHecho> = lista.toList()
        override fun marca(): Long? = marca
        override fun anotar(hecho: RespaldoHecho, marca: Long) {
            fecha = hecho.fecha
            lista.add(0, hecho)
            this.marca = marca
        }
        override fun moverMarca(marca: Long) {
            this.marca = marca
        }
    }

    private fun movimiento(id: Long, fecha: LocalDate) = Movimiento(
        id = MovimientoId(id),
        fecha = fecha,
        descripcion = "",
        asientos = listOf(Asiento(CuentaId(1), -Dinero.pesos(10)), Asiento(CuentaId(2), Dinero.pesos(10))),
    )

    private val resumen = ResumenRespaldo(movimientos = 3, cuentas = 2, pagosFijos = 1, metas = 0, hasta = hoy)
    private val movimientos = MutableStateFlow(
        listOf(movimiento(3, hoy), movimiento(5, LocalDate(2026, 2, 1)), movimiento(9, LocalDate(2025, 11, 19))),
    )
    private var periodoPedido: ((LocalDate) -> Boolean)? = null

    private val archivos = ArchivosFalsos()
    private val ultimo = HistorialEnMemoria()
    private var contrasenaUsada: String? = null
    private var restaurado: Pair<ByteArray, String>? = null
    private var comprobado: Pair<ByteArray, String>? = null
    private var errorAlRestaurar: Exception? = null
    private var errorAlCrear: Exception? = null

    private val operaciones = OperacionesRespaldo(
        crear = { contrasena ->
            errorAlCrear?.let { throw it }
            contrasenaUsada = String(contrasena)
            sobre
        },
        restaurar = { datos, contrasena ->
            errorAlRestaurar?.let { throw it }
            restaurado = datos to String(contrasena)
        },
        comprobar = { datos, contrasena ->
            errorAlRestaurar?.let { throw it }
            comprobado = datos to String(contrasena)
            resumen
        },
        pareceRespaldo = { it.isNotEmpty() && it[0] == 1.toByte() },
        csv = { incluye ->
            periodoPedido = incluye
            "\uFEFFFecha,Tipo\r\n"
        },
        movimientos = movimientos,
        resumen = flowOf(resumen),
    )

    private val despachador = UnconfinedTestDispatcher()

    @Before
    fun antes() = Dispatchers.setMain(despachador)

    @After
    fun despues() = Dispatchers.resetMain()

    private fun viewModel() = RespaldoViewModel(operaciones, archivos, ultimo, despachador) { hoy }

    @Test
    fun la_contrasena_debe_tener_8_caracteres_y_coincidir() {
        val vm = viewModel()
        vm.abrirNuevoRespaldo()

        vm.editarNuevo { copy(contrasena = "corta", confirmacion = "corta") }
        assertFalse(vm.validarNuevo())
        assertEquals(ErrorContrasena.CORTA, vm.nuevo.value?.error)

        vm.editarNuevo { copy(contrasena = "        ", confirmacion = "        ") }
        assertFalse(vm.validarNuevo())
        assertEquals(ErrorContrasena.CORTA, vm.nuevo.value?.error)

        vm.editarNuevo { copy(contrasena = "quincena del 15", confirmacion = "quincena del 30") }
        assertFalse(vm.validarNuevo())
        assertEquals(ErrorContrasena.NO_COINCIDE, vm.nuevo.value?.error)

        vm.editarNuevo { copy(confirmacion = "quincena del 15") }
        assertNull("editar borra el error", vm.nuevo.value?.error)
        assertTrue(vm.validarNuevo())
    }

    @Test
    fun limpiar_aviso_quita_el_resultado_anterior_y_conserva_la_fecha() = runTest {
        val vm = viewModel()
        vm.abrirNuevoRespaldo()
        vm.editarNuevo { copy(contrasena = "quincena del 15", confirmacion = "quincena del 15") }
        vm.guardarRespaldo("content://drive/respaldo")
        assertEquals(Aviso.RESPALDO_GUARDADO, vm.estado.value.aviso)

        vm.limpiarAviso()

        assertNull(vm.estado.value.aviso)
        assertEquals(hoy, vm.estado.value.ultimo)
    }

    @Test
    fun guardar_escribe_el_archivo_cifrado_y_anota_la_fecha() = runTest {
        val vm = viewModel()
        vm.abrirNuevoRespaldo()
        vm.editarNuevo { copy(contrasena = "quincena del 15", confirmacion = "quincena del 15") }

        vm.guardarRespaldo("content://drive/respaldo")

        assertArrayEquals(sobre, archivos.escritos["content://drive/respaldo"])
        assertEquals("quincena del 15", contrasenaUsada)
        assertEquals(hoy, ultimo.fecha)
        assertEquals(hoy, vm.estado.value.ultimo)
        assertEquals(Aviso.RESPALDO_GUARDADO, vm.estado.value.aviso)
        assertNull("la contraseña no se queda en memoria", vm.nuevo.value)
        assertNull(vm.estado.value.tarea)
    }

    @Test
    fun si_no_se_puede_escribir_no_cuenta_como_respaldo() = runTest {
        archivos.fallaAlEscribir = true
        val vm = viewModel()
        vm.abrirNuevoRespaldo()
        vm.editarNuevo { copy(contrasena = "quincena del 15", confirmacion = "quincena del 15") }

        vm.guardarRespaldo("content://lleno")

        assertNull(ultimo.fecha)
        assertEquals(Aviso.NO_SE_PUDO_ESCRIBIR, vm.estado.value.aviso)
        assertEquals("el archivo a medias no se queda", listOf("content://lleno"), archivos.borrados)
    }

    @Test
    fun si_falla_el_cifrado_se_borra_el_archivo_vacio_y_se_avisa() = runTest {
        errorAlCrear = IllegalStateException("base cerrada")
        val vm = viewModel()
        vm.abrirNuevoRespaldo()
        vm.editarNuevo { copy(contrasena = "quincena del 15", confirmacion = "quincena del 15") }

        vm.guardarRespaldo("content://drive/vacio")

        assertEquals(listOf("content://drive/vacio"), archivos.borrados)
        assertEquals(Aviso.NO_SE_PUDO_ESCRIBIR, vm.estado.value.aviso)
        assertNull(vm.estado.value.tarea)
        assertNull(ultimo.fecha)
    }

    @Test
    fun si_android_cerro_la_app_mientras_elegia_carpeta_se_borra_el_archivo_y_se_avisa() = runTest {
        // Tras la muerte del proceso el ViewModel es nuevo: no tiene la contraseña.
        val vm = viewModel()

        vm.guardarRespaldo("content://drive/huerfano")

        assertEquals(listOf("content://drive/huerfano"), archivos.borrados)
        assertEquals(Aviso.RESPALDO_INTERRUMPIDO, vm.estado.value.aviso)
    }

    @Test
    fun un_error_inesperado_al_restaurar_se_muestra_como_respaldo_danado() = runTest {
        archivos.paraLeer["content://respaldo"] = sobre
        errorAlRestaurar = IllegalStateException("disco lleno")
        val vm = viewModel()
        vm.elegirParaRestaurar("content://respaldo")
        vm.editarRestaurar("quincena del 15")

        vm.confirmarRestaurar()

        assertEquals(ErrorRespaldo.Motivo.BASE_INVALIDA, vm.porRestaurar.value?.error)
        assertFalse(vm.porRestaurar.value!!.trabajando)
    }

    @Test
    fun cancelar_el_selector_deja_abierto_el_dialogo_de_contrasena() {
        val vm = viewModel()
        vm.abrirNuevoRespaldo()
        vm.editarNuevo { copy(contrasena = "quincena del 15", confirmacion = "quincena del 15") }

        vm.guardarRespaldo(null)

        assertEquals("quincena del 15", vm.nuevo.value?.contrasena)
        assertTrue(archivos.escritos.isEmpty())
    }

    @Test
    fun un_archivo_que_no_es_respaldo_se_avisa_antes_de_pedir_contrasena() = runTest {
        archivos.paraLeer["content://foto"] = byteArrayOf(9, 9)
        val vm = viewModel()

        vm.elegirParaRestaurar("content://foto")

        assertNull(vm.porRestaurar.value)
        assertEquals(Aviso.NO_ES_RESPALDO, vm.estado.value.aviso)
    }

    @Test
    fun contrasena_equivocada_deja_el_dialogo_con_el_motivo() = runTest {
        archivos.paraLeer["content://respaldo"] = sobre
        errorAlRestaurar = ErrorRespaldo(ErrorRespaldo.Motivo.CONTRASENA_O_DANADO)
        val vm = viewModel()
        vm.elegirParaRestaurar("content://respaldo")
        vm.editarRestaurar("otra cosa")

        vm.confirmarRestaurar()

        assertEquals(ErrorRespaldo.Motivo.CONTRASENA_O_DANADO, vm.porRestaurar.value?.error)
        assertFalse(vm.porRestaurar.value!!.trabajando)
        assertNull(vm.estado.value.aviso)
    }

    @Test
    fun restaurar_bien_cierra_el_dialogo_y_avisa() = runTest {
        archivos.paraLeer["content://respaldo"] = sobre
        val vm = viewModel()
        vm.elegirParaRestaurar("content://respaldo")
        vm.editarRestaurar("quincena del 15")

        vm.confirmarRestaurar()

        assertArrayEquals(sobre, restaurado?.first)
        assertEquals("quincena del 15", restaurado?.second)
        assertNull(vm.porRestaurar.value)
        assertEquals(Aviso.DATOS_RESTAURADOS, vm.estado.value.aviso)
    }

    @Test
    fun exportar_escribe_el_csv_en_utf8() = runTest {
        val vm = viewModel()

        vm.exportarCsv("content://descargas/movimientos.csv", PeriodoCsv.TODO)

        assertEquals("\uFEFFFecha,Tipo\r\n", archivos.escritos["content://descargas/movimientos.csv"]?.decodeToString())
        assertEquals(Aviso.CSV_GUARDADO, vm.estado.value.aviso)
    }

    @Test
    fun el_csv_solo_lleva_el_periodo_elegido_y_su_conteo_coincide() = runTest {
        val vm = viewModel()
        backgroundScope.launch(despachador) { vm.datos.collect {} }

        PeriodoCsv.entries.zip(listOf(1, 2, 3)).forEach { (periodo, esperados) ->
            vm.exportarCsv("content://descargas/movimientos.csv", periodo)

            assertEquals(periodo.name, esperados, movimientos.value.count { periodoPedido!!(it.fecha) })
            assertEquals(periodo.name, esperados, vm.datos.value?.porPeriodo?.get(periodo))
        }
    }

    @Test
    fun los_movimientos_nuevos_son_los_registrados_despues_del_ultimo_respaldo() = runTest {
        val vm = viewModel()
        backgroundScope.launch(despachador) { vm.datos.collect {} }
        assertNull("sin respaldo no se inventa un conteo", vm.datos.value?.nuevos)

        vm.abrirNuevoRespaldo()
        vm.editarNuevo { copy(contrasena = "quincena del 15", confirmacion = "quincena del 15") }
        vm.guardarRespaldo("content://drive/respaldo")
        assertEquals(0, vm.datos.value?.nuevos)
        assertEquals(listOf(RespaldoHecho(hoy, movimientos = 3, bytes = sobre.size)), vm.estado.value.hechos)

        // Se borra el más reciente y se registran dos: siguen siendo dos nuevos.
        movimientos.value = movimientos.value.filterNot { it.id?.valor == 9L } + movimiento(10, hoy) + movimiento(11, hoy)
        assertEquals(2, vm.datos.value?.nuevos)
    }

    @Test
    fun comprobar_dice_que_trae_el_archivo_sin_restaurar() = runTest {
        archivos.paraLeer["content://respaldo"] = sobre
        val vm = viewModel()
        vm.elegirParaComprobar("content://respaldo")
        vm.editarRestaurar("quincena del 15")

        vm.confirmarRestaurar()

        assertEquals("quincena del 15", comprobado?.second)
        assertNull("comprobar nunca reemplaza datos", restaurado)
        assertEquals(resumen, vm.comprobado.value)
        assertNull(vm.porRestaurar.value)
        assertNull(vm.estado.value.aviso)
    }

    @Test
    fun comprobar_con_otra_contrasena_deja_el_dialogo_con_el_motivo() = runTest {
        archivos.paraLeer["content://respaldo"] = sobre
        errorAlRestaurar = ErrorRespaldo(ErrorRespaldo.Motivo.CONTRASENA_O_DANADO)
        val vm = viewModel()
        vm.elegirParaComprobar("content://respaldo")
        vm.editarRestaurar("otra cosa")

        vm.confirmarRestaurar()

        assertEquals(ErrorRespaldo.Motivo.CONTRASENA_O_DANADO, vm.porRestaurar.value?.error)
        assertTrue(vm.porRestaurar.value!!.soloComprobar)
        assertNull(vm.comprobado.value)
    }

    @Test
    fun el_historial_guarda_cinco_y_omite_lo_que_no_se_entiende() {
        val seis = (1..6).map { RespaldoHecho(LocalDate(2026, 11, it), movimientos = it, bytes = it * 1_000) }

        assertEquals(seis.take(5), leerHechos(escribirHechos(seis)))
        assertEquals(seis.take(1), leerHechos(escribirHechos(seis.take(1)) + "\nbasura\n1,2"))
        assertTrue(leerHechos("").isEmpty())
    }
}
