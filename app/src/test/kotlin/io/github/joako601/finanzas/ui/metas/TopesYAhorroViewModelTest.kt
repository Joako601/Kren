package io.github.joako601.finanzas.ui.metas

import io.github.joako601.finanzas.ui.movimientos.LibroEnMemoria
import io.github.joako601.finanzas.ui.recurrentes.RecurrentesFalso
import io.github.joako601.finanzas.ui.tarjetas.TarjetasFalso
import io.github.joako601.finanzas.core.domain.dinero.Dinero
import io.github.joako601.finanzas.core.domain.libro.ClaseRegistro
import io.github.joako601.finanzas.core.domain.libro.Cuenta
import io.github.joako601.finanzas.core.domain.libro.CuentaId
import io.github.joako601.finanzas.core.domain.libro.Movimiento
import io.github.joako601.finanzas.core.domain.libro.Registro
import io.github.joako601.finanzas.core.domain.libro.TipoCuenta
import io.github.joako601.finanzas.core.domain.metas.AnalisisMetaAhorro
import io.github.joako601.finanzas.core.domain.metas.EstadoMetaAhorro
import io.github.joako601.finanzas.core.domain.metas.MetaAhorro
import io.github.joako601.finanzas.core.domain.metas.AporteMeta
import io.github.joako601.finanzas.core.domain.metas.MetaAhorroId
import io.github.joako601.finanzas.core.domain.metas.RepositorioMetas
import io.github.joako601.finanzas.core.domain.metas.ServicioMetas
import io.github.joako601.finanzas.core.domain.metas.TopeCategoria
import io.github.joako601.finanzas.core.domain.recurrentes.Periodicidad
import io.github.joako601.finanzas.core.domain.recurrentes.Recurrente
import io.github.joako601.finanzas.core.domain.recurrentes.RecurrenteId
import io.github.joako601.finanzas.ui.disponible.calcularLinea
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import kotlinx.datetime.LocalDate
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class TopesYAhorroViewModelTest {

    private val hoy = LocalDate(2026, 11, 15)
    private val efectivo = Cuenta(CuentaId(1), "Efectivo", TipoCuenta.ACTIVO)
    private val comida = Cuenta(CuentaId(2), "Comida fuera", TipoCuenta.GASTO)
    private val super_ = Cuenta(CuentaId(3), "Súper y despensa", TipoCuenta.GASTO)

    private val libro = libroCon(
        cuentas = listOf(efectivo, comida, super_),
        movimientosIniciales = listOf(
            Registro.gasto(LocalDate(2026, 10, 10), Dinero.pesos(1_850), efectivo, comida),
        ),
    )
    private val tarjetas = TarjetasFalso(emptyList(), emptyList())
    private val recurrentes = RecurrentesFalso(emptyList())
    private val metas = MetasFalso()

    @Before
    fun antes() = Dispatchers.setMain(UnconfinedTestDispatcher())

    @After
    fun despues() = Dispatchers.resetMain()

    private suspend fun kotlinx.coroutines.test.TestScope.topes(): TopesViewModel {
        val vm = TopesViewModel(libro, metas, ServicioMetas(metas)) { hoy }
        backgroundScope.launch { vm.estado.collect {} }
        vm.estado.first { !it.cargando }
        return vm
    }

    private suspend fun kotlinx.coroutines.test.TestScope.ahorro(libro: LibroEnMemoria = this@TopesYAhorroViewModelTest.libro): AhorroViewModel {
        val vm = AhorroViewModel(calcularLinea(libro, tarjetas, recurrentes, metas, flowOf(hoy)), metas, ServicioMetas(metas)) { hoy }
        backgroundScope.launch { vm.estado.collect {} }
        vm.estado.first { !it.cargando }
        return vm
    }

    private fun EstadoTopes.sinTope(categoria: Cuenta) = sinTope.single { it.categoria == categoria }

    @Test
    fun las_categorias_sin_tope_van_de_mas_a_menos_gasto_y_el_monto_ya_viene_propuesto() = runTest {
        val vm = topes()
        assertEquals(listOf(comida, super_), vm.estado.value.sinTope.map { it.categoria })

        vm.elegirCategoria()
        assertTrue(vm.eligiendo.value)
        vm.abrirNuevo(vm.estado.value.sinTope(comida))

        assertFalse(vm.eligiendo.value)
        assertEquals("1850", vm.editor.value?.montoTexto)

        // "Elegir otra categoría" vuelve a la lista; sin gastos no se inventa una cifra.
        vm.elegirCategoria()
        assertNull(vm.editor.value)
        vm.abrirNuevo(vm.estado.value.sinTope(super_))
        assertEquals("", vm.editor.value?.montoTexto)
    }

    @Test
    fun tocar_categoria_en_analisis_crea_tope_nuevo_o_abre_el_existente() = runTest {
        val vm = topes()

        // Sin tope: abre la hoja con esa categoría (no la de más gasto).
        vm.abrirTopeDeCategoria(super_.id)
        assertEquals(super_, vm.editor.value?.categoria)
        vm.cambiarMonto("2000")
        vm.guardar()
        advanceUntilIdle()
        vm.estado.first { it.resumen?.topes?.size == 1 }

        // Con tope: abre su pantalla.
        vm.abrirTopeDeCategoria(super_.id)
        assertEquals(super_.id, vm.abierto.value)
    }

    @Test
    fun un_tope_en_cero_no_se_guarda() = runTest {
        val vm = topes()
        vm.abrirNuevo(vm.estado.value.sinTope(super_))
        vm.cambiarMonto("0")
        assertNull(vm.editor.value?.limite)
        vm.guardar()
        advanceUntilIdle()

        assertEquals(super_, vm.editor.value?.categoria)
        assertTrue(metas.topes.value.isEmpty())
    }

    @Test
    fun poner_cambiar_y_quitar_un_tope() = runTest {
        val vm = topes()
        vm.abrirNuevo(vm.estado.value.sinTope(comida))
        vm.cambiarMonto("2500")
        vm.guardar()
        advanceUntilIdle()

        assertNull(vm.editor.value)
        val puesto = vm.estado.first { it.resumen?.topes?.size == 1 }
        assertEquals(listOf(super_), puesto.sinTope.map { it.categoria })

        vm.abrir(comida.id)
        vm.abrirEdicion(puesto.resumen!!.topes.single())
        assertEquals("2500", vm.editor.value?.montoTexto)
        vm.cambiarMonto("3000")
        vm.guardar()
        advanceUntilIdle()
        assertEquals(Dinero.pesos(3_000), metas.topes.value.single().limiteMensual)

        val cambiado = vm.estado.first { it.resumen?.topes?.singleOrNull()?.tope?.limiteMensual == Dinero.pesos(3_000) }
        vm.abrirEdicion(cambiado.resumen!!.topes.single())
        vm.quitar()
        advanceUntilIdle()
        assertTrue(metas.topes.value.isEmpty())
        assertNull(vm.editor.value)
        assertNull(vm.abierto.value)
    }

    @Test
    fun si_no_se_pudo_quitar_el_tope_la_hoja_sigue_abierta_y_lo_dice() = runTest {
        val vm = topes()
        vm.abrirNuevo(vm.estado.value.sinTope(comida))
        vm.guardar()
        advanceUntilIdle()
        vm.abrir(comida.id)
        vm.abrirEdicion(vm.estado.first { it.resumen?.topes?.size == 1 }.resumen!!.topes.single())

        metas.fallarAlEliminar = true
        vm.quitar()
        advanceUntilIdle()

        assertEquals(true, vm.editor.value?.errorAlGuardar)
        assertEquals(false, vm.editor.value?.guardando)
        assertEquals(comida.id, vm.abierto.value)
        assertEquals(1, metas.topes.value.size)
    }

    /** Crea una meta como lo hace la hoja y regresa su análisis. */
    private suspend fun kotlinx.coroutines.test.TestScope.crear(vm: AhorroViewModel, nombre: String, objetivo: Long, conFecha: Boolean = false): AnalisisMetaAhorro {
        vm.abrirNueva(nombre, Dinero.pesos(objetivo), conFecha)
        vm.guardarMeta()
        advanceUntilIdle()
        return vm.estado.first { it.metaDe(vm.abierta.value) != null }.metaDe(vm.abierta.value)!!
    }

    private suspend fun kotlinx.coroutines.test.TestScope.mover(vm: AhorroViewModel, meta: AnalisisMetaAhorro, saca: Boolean, monto: String, loGaste: Boolean = false): AnalisisMetaAhorro {
        vm.abrirMovimiento(meta, saca)
        vm.editarMovimiento { copy(montoTexto = monto, loGaste = loGaste) }
        val quedaria = vm.movimiento.value!!.quedaria
        vm.guardarMovimiento()
        advanceUntilIdle()
        return vm.estado.first { it.metaDe(meta.meta.id)?.meta?.apartado == quedaria }.metaDe(meta.meta.id)!!
    }

    @Test
    fun al_crear_una_meta_se_abre_su_pantalla_y_empieza_en_cero() = runTest {
        val vm = ahorro()
        vm.abrirNueva("Viaje", conFecha = true)
        assertEquals(LocalDate(2027, 5, 15), vm.editor.value?.fecha)
        assertEquals(6, vm.editor.value?.meses)

        // Sin cifra no se guarda.
        vm.guardarMeta()
        advanceUntilIdle()
        assertTrue(metas.metas.value.isEmpty())

        vm.editar { copy(objetivoTexto = "9000") }
        // 181 días son 12 quincenas completas.
        assertEquals(Dinero.pesos(750), vm.editor.value?.plan?.porQuincena)
        vm.guardarMeta()
        advanceUntilIdle()

        assertNull(vm.editor.value)
        assertEquals(metas.metas.value.single().id, vm.abierta.value)
        assertEquals(Dinero.CERO, metas.metas.value.single().apartado)
    }

    @Test
    fun apartar_y_sacar_dejan_historial_y_sacar_de_mas_no_se_guarda() = runTest {
        val vm = ahorro()
        val nueva = crear(vm, "Fondo de emergencia", 10_000)
        val conDinero = mover(vm, nueva, saca = false, monto = "1500")

        vm.abrirMovimiento(conDinero, saca = true)
        vm.editarMovimiento { copy(montoTexto = "2000") }
        assertTrue(vm.movimiento.value!!.quedaria.esNegativo)
        vm.guardarMovimiento()
        advanceUntilIdle()
        assertEquals("2000", vm.movimiento.value?.montoTexto)
        assertEquals(Dinero.pesos(1_500), metas.metas.value.single().apartado)
        vm.cerrarMovimiento()

        val final = mover(vm, conDinero, saca = true, monto = "500")
        val historia = vm.estado.first { it.historiaDe(final.meta).movimientos.size == 2 }.historiaDe(final.meta)
        assertEquals(listOf(Dinero.pesos(1_500), -Dinero.pesos(500)), historia.movimientos.map { it.monto })
        assertEquals(Dinero.pesos(1_000), historia.movimientos.last().lleva)
    }

    @Test
    fun la_quincena_ya_viene_escrita_al_apartar_si_la_meta_tiene_fecha() = runTest {
        val vm = ahorro()
        val conFecha = crear(vm, "Viaje", 9_000, conFecha = true)
        vm.abrirMovimiento(conFecha, saca = false)
        assertEquals(conFecha.cuotaQuincenal, vm.movimiento.value?.monto)

        // Al sacar de una meta sin juntar no se propone nada.
        vm.abrirMovimiento(conFecha, saca = true)
        assertEquals("", vm.movimiento.value?.montoTexto)
        assertEquals(false, vm.movimiento.value?.loGaste)
    }

    @Test
    fun usar_una_meta_junta_la_archiva_y_deja_el_gasto_listo_para_inicio() = runTest {
        val vm = ahorro()
        val junta = mover(vm, crear(vm, "Viaje", 3_000), saca = false, monto = "3000")
        assertEquals(EstadoMetaAhorro.COMPLETADA, junta.estado)

        vm.abrirMovimiento(junta, saca = true)
        assertEquals(Dinero.pesos(3_000), vm.movimiento.value?.monto)
        assertEquals(true, vm.movimiento.value?.seArchiva)
        vm.guardarMovimiento()
        advanceUntilIdle()

        assertEquals(GastoDesdeRetiro(Dinero.pesos(3_000), "Viaje"), vm.gastoDesdeRetiro.value)
        assertNull(vm.abierta.value)
        assertTrue(metas.metas.value.single().archivada)
        vm.consumirGastoDesdeRetiro()
        assertNull(vm.gastoDesdeRetiro.value)
    }

    @Test
    fun vaciar_una_meta_a_medias_no_la_archiva() = runTest {
        val vm = ahorro()
        val aMedias = mover(vm, crear(vm, "Viaje", 3_000), saca = false, monto = "1000")
        val vacia = mover(vm, aMedias, saca = true, monto = "1000", loGaste = true)
        assertFalse(vacia.meta.archivada)
        assertEquals(GastoDesdeRetiro(Dinero.pesos(1_000), "Viaje"), vm.gastoDesdeRetiro.value)
    }

    @Test
    fun editar_archivar_reactivar_y_eliminar_conservan_lo_apartado_hasta_el_final() = runTest {
        val vm = ahorro()
        val meta = mover(vm, crear(vm, "Viaje", 3_000), saca = false, monto = "1000")

        vm.abrirEdicion(meta.meta)
        vm.editar { copy(nombre = "Viaje a Oaxaca", reservarDeDisponible = false) }
        vm.guardarMeta()
        advanceUntilIdle()
        assertEquals("Viaje a Oaxaca" to Dinero.pesos(1_000), metas.metas.value.single().let { it.nombre to it.apartado })
        assertFalse(metas.metas.value.single().reservarDeDisponible)

        vm.abrirEdicion(metas.metas.value.single())
        vm.archivar()
        advanceUntilIdle()
        assertTrue(metas.metas.value.single().archivada)
        assertNull(vm.abierta.value)

        vm.reactivar(vm.estado.first { it.resumen?.metasArchivadas?.size == 1 }.resumen!!.metasArchivadas.single().meta)
        advanceUntilIdle()
        assertFalse(metas.metas.value.single().archivada)
        assertEquals(Dinero.pesos(1_000), metas.metas.value.single().apartado)

        vm.pedirEliminar(metas.metas.value.single())
        vm.eliminar()
        advanceUntilIdle()
        assertTrue(metas.metas.value.isEmpty())
        assertNull(vm.porEliminar.value)
    }

    @Test
    fun lo_apartado_de_mas_coincide_con_disponible_real_descontando_pagos_proximos() = runTest {
        val capital = Cuenta(CuentaId(99), "Saldos iniciales", TipoCuenta.CAPITAL)
        val libroConSaldo = libroCon(
            cuentas = listOf(efectivo, comida, super_, capital),
            movimientosIniciales = listOf(
                Registro.saldoInicial(hoy, efectivo, Dinero.pesos(5_000), capital),
            ),
        )
        // Pago fijo próximo de $3,000 -> disponible real = $2,000 (aunque en cuentas haya $5,000).
        recurrentes.lista.value = listOf(
            Recurrente(
                id = RecurrenteId(1),
                nombre = "Renta",
                clase = ClaseRegistro.GASTO,
                montoEstimado = Dinero.pesos(3_000),
                categoria = comida.id,
                periodicidad = Periodicidad.MENSUAL,
                inicio = LocalDate(2026, 11, 25),
                proxima = LocalDate(2026, 11, 25),
            ),
        )
        val vm = ahorro(libroConSaldo)
        val meta = mover(vm, crear(vm, "Fondo", 10_000), saca = false, monto = "500")
        assertEquals(Dinero.pesos(1_500), vm.estado.first { it.sinApartar == Dinero.pesos(1_500) }.sinApartar)
        // Sin cobros fijos no se sabe qué queda al mes.
        assertNull(vm.estado.value.quedaAlMes)

        mover(vm, meta, saca = false, monto = "3000")
        // $3,500 apartados - $2,000 disponible real = $1,500 de más (igual que en Inicio).
        assertEquals(Dinero.CERO, vm.estado.first { it.apartadoDeMas == Dinero.pesos(1_500) }.sinApartar)
    }
}

private fun libroCon(cuentas: List<Cuenta>, movimientosIniciales: List<Movimiento>) =
    LibroEnMemoria(cuentas).also { it.movimientos.value = movimientosIniciales }

internal class MetasFalso : RepositorioMetas {
    val topes = MutableStateFlow<List<TopeCategoria>>(emptyList())
    val metas = MutableStateFlow<List<MetaAhorro>>(emptyList())
    private var siguienteMeta = 1L
    var fallarAlEliminar = false

    override fun observarTopes(): Flow<List<TopeCategoria>> = topes
    override suspend fun guardarTope(tope: TopeCategoria) {
        topes.value = topes.value.filterNot { it.categoriaId == tope.categoriaId } + tope
    }
    override suspend fun eliminarTope(categoriaId: CuentaId) {
        if (fallarAlEliminar) throw IllegalStateException("base no disponible")
        topes.value = topes.value.filterNot { it.categoriaId == categoriaId }
    }
    override fun observarMetas(): Flow<List<MetaAhorro>> = metas
    override suspend fun crearMeta(meta: MetaAhorro, fecha: LocalDate): MetaAhorroId {
        val id = MetaAhorroId(siguienteMeta++)
        metas.value = metas.value + meta.copy(id = id)
        if (meta.apartado.esPositivo) aportes.value = aportes.value + (id to listOf(AporteMeta(fecha, meta.apartado)))
        return id
    }
    override suspend fun actualizarMeta(meta: MetaAhorro) {
        metas.value = metas.value.map { if (it.id == meta.id) meta else it }
    }
    override suspend fun eliminarMeta(id: MetaAhorroId) {
        metas.value = metas.value.filterNot { it.id == id }
    }
    val aportes = MutableStateFlow<Map<MetaAhorroId, List<AporteMeta>>>(emptyMap())
    override fun observarAportes(meta: MetaAhorroId): Flow<List<AporteMeta>> = aportes.map { it[meta].orEmpty() }
    override suspend fun moverApartado(meta: MetaAhorro, fecha: LocalDate, monto: Dinero) {
        actualizarMeta(meta)
        val id = meta.id!!
        aportes.value = aportes.value + (id to listOf(AporteMeta(fecha, monto)) + aportes.value[id].orEmpty())
    }
}
