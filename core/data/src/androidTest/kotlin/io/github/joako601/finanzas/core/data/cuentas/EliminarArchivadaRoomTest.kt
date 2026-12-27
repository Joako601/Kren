package io.github.joako601.finanzas.core.data.cuentas

import android.database.sqlite.SQLiteConstraintException
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import io.github.joako601.finanzas.core.data.KrenDatabase
import io.github.joako601.finanzas.core.data.libro.RepositorioLibroRoom
import io.github.joako601.finanzas.core.data.recurrentes.RepositorioRecurrentesRoom
import io.github.joako601.finanzas.core.data.tarjetas.RepositorioTarjetasRoom
import io.github.joako601.finanzas.core.domain.cuentas.AlEliminarCuenta
import io.github.joako601.finanzas.core.domain.cuentas.ServicioCuentas
import io.github.joako601.finanzas.core.domain.dinero.Dinero
import io.github.joako601.finanzas.core.domain.dinero.sumar
import io.github.joako601.finanzas.core.domain.libro.ClaseRegistro
import io.github.joako601.finanzas.core.domain.libro.Cuenta
import io.github.joako601.finanzas.core.domain.libro.CuentaId
import io.github.joako601.finanzas.core.domain.libro.Registro
import io.github.joako601.finanzas.core.domain.libro.ServicioLibro
import io.github.joako601.finanzas.core.domain.libro.TipoCuenta
import io.github.joako601.finanzas.core.domain.libro.resumir
import io.github.joako601.finanzas.core.domain.recurrentes.Periodicidad
import io.github.joako601.finanzas.core.domain.recurrentes.ServicioRecurrentes
import io.github.joako601.finanzas.core.domain.tarjetas.ServicioTarjetas
import io.github.joako601.finanzas.core.domain.tarjetas.pagosATarjetas
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import kotlinx.datetime.LocalDate
import org.junit.After
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue

/** Eliminar una archivada (D-045) contra las llaves foráneas y las transacciones de verdad. */
@RunWith(AndroidJUnit4::class)
class EliminarArchivadaRoomTest {

    private lateinit var baseDeDatos: KrenDatabase
    private lateinit var libro: RepositorioLibroRoom
    private lateinit var tarjetas: RepositorioTarjetasRoom
    private lateinit var recurrentes: RepositorioRecurrentesRoom
    private lateinit var servicio: ServicioCuentas
    private lateinit var debito: Cuenta
    private lateinit var efectivo: Cuenta
    private lateinit var nu: Cuenta
    private val hoy = LocalDate(2026, 12, 20)

    /** Débito y Nu con de todo: gastos, una transferencia, un pago, un estado de cuenta y un pago fijo cada una. */
    @Before
    fun abrir() = runTest {
        baseDeDatos = KrenDatabase.enMemoria(InstrumentationRegistry.getInstrumentation().targetContext)
        libro = RepositorioLibroRoom(baseDeDatos)
        tarjetas = RepositorioTarjetasRoom(baseDeDatos.tarjetasDao())
        recurrentes = RepositorioRecurrentesRoom(baseDeDatos.recurrentesDao())
        servicio = ServicioCuentas(libro, tarjetas, recurrentes)

        val servicioLibro = ServicioLibro(libro)
        val servicioTarjetas = ServicioTarjetas(libro, tarjetas)
        val fijos = ServicioRecurrentes(servicioLibro, recurrentes)
        efectivo = categoria("Efectivo")
        val luz = categoria("Luz, agua y gas")
        debito = servicioLibro.crearCuentaDeDinero("Débito", Dinero.pesos(5_000), hoy)
        val tarjeta = servicioTarjetas.crearTarjeta("Nu", Dinero.pesos(30_000), 15, 5, Dinero.pesos(900), hoy)
        nu = tarjeta.cuenta
        servicioTarjetas.capturarEstadoDeCuenta(tarjeta, LocalDate(2026, 12, 15), LocalDate(2027, 1, 5), "900", "90")
        libro.registrar(Registro.gasto(hoy, Dinero.pesos(100), debito, luz))
        libro.registrar(Registro.gasto(hoy, Dinero.pesos(1_200), nu, luz).copy(meses = 12))
        libro.registrar(Registro.transferencia(hoy, Dinero.pesos(300), debito, efectivo, "cajero"))
        libro.registrar(Registro.pagoDeTarjeta(hoy, Dinero.pesos(250), debito, nu, "quincena"))
        fijos.crear("CFE", ClaseRegistro.GASTO, Dinero.pesos(650), luz, Periodicidad.BIMESTRAL, hoy, hoy, debito)
        fijos.crear("Internet", ClaseRegistro.GASTO, Dinero.pesos(500), luz, Periodicidad.MENSUAL, hoy, hoy, nu)
    }

    @After
    fun cerrar() {
        baseDeDatos.close()
    }

    private suspend fun categoria(nombre: String) = cuentas().values.single { it.nombre == nombre }
    private suspend fun cuentas(): Map<CuentaId, Cuenta> = libro.observarCuentas().first().associateBy { it.id }
    private suspend fun pagos() = pagosATarjetas(libro.observarMovimientos().first(), cuentas())

    private suspend fun archivar(cuenta: Cuenta): Cuenta {
        libro.cambiarArchivada(cuenta.id, archivada = true)
        return cuenta.copy(archivada = true)
    }

    /** Todo lo guardado, para comprobar que no cambió nada. */
    private suspend fun base() = listOf(
        cuentas(), libro.observarMovimientos().first(), libro.observarSaldos().first(), tarjetas.observarTarjetas().first(),
        tarjetas.observarEstadosDeCuenta().first(), recurrentes.observarRecurrentes().first(),
    )

    private fun contar(consulta: String): Int = baseDeDatos.openHelper.writableDatabase.query("SELECT COUNT(*) FROM $consulta").use {
        it.moveToFirst()
        it.getInt(0)
    }

    private suspend fun comprobarBaseSanaSin(cuenta: Cuenta) {
        val id = cuenta.id.valor
        assertEquals(0, contar("cuenta WHERE id = $id"))
        assertEquals(0, contar("asiento WHERE cuenta_id = $id"))
        assertEquals(0, contar("tarjeta WHERE cuenta_id = $id"))
        assertEquals(0, contar("estado_de_cuenta WHERE tarjeta_id = $id"))
        assertEquals(0, contar("recurrente WHERE cuenta_id = $id"))
        assertEquals(0, contar("asiento WHERE movimiento_id NOT IN (SELECT id FROM movimiento)"), "asientos huérfanos")
        assertEquals(0, contar("movimiento WHERE id NOT IN (SELECT movimiento_id FROM asiento)"), "movimientos sin asientos")
        assertEquals(0, contar("pragma_foreign_key_check"), "llaves foráneas rotas")
        assertEquals(Dinero.CERO, libro.observarSaldos().first().values.sumar())
    }

    @Test
    fun eliminar_una_tarjeta_con_estados_pago_y_fijo_respeta_las_llaves_foraneas() = runTest {
        val archivada = archivar(nu)
        val saldoDebito = libro.saldoDe(debito.id)
        val aviso = servicio.alEliminar(nu.id)
        assertEquals(AlEliminarCuenta(seBorran = 2, seQuedan = 1, fijos = 1), aviso)

        servicio.eliminarArchivada(archivada)

        comprobarBaseSanaSin(nu)
        assertTrue(tarjetas.observarTarjetas().first().isEmpty())
        assertTrue(tarjetas.observarEstadosDeCuenta().first().isEmpty())
        assertEquals(saldoDebito, libro.saldoDe(debito.id))
        assertEquals(mapOf("CFE" to debito.id, "Internet" to null), recurrentes.observarRecurrentes().first().associate { it.nombre to it.cuenta })
        val ajuste = libro.observarMovimientos().first().map { it.resumir(cuentas()) }.single { it.esAjuste }
        assertEquals(debito.id, ajuste.cuenta?.id)
        assertTrue(ajuste.esAjusteALaBaja)
    }

    @Test
    fun eliminar_un_debito_conserva_el_pago_a_la_tarjeta_y_la_transferencia() = runTest {
        val archivada = archivar(debito)
        val pagosAntes = pagos()
        val saldosAntes = listOf(efectivo, nu).map { libro.saldoDe(it.id) }
        val transferencia = libro.movimientosDe(efectivo.id).single()

        servicio.eliminarArchivada(archivada)

        comprobarBaseSanaSin(debito)
        assertEquals(1, pagosAntes.size)
        assertEquals(pagosAntes, pagos())
        assertEquals(saldosAntes, listOf(efectivo, nu).map { libro.saldoDe(it.id) })
        val ajuste = libro.movimientosDe(efectivo.id).single()
        assertEquals(transferencia.id, ajuste.id)
        assertEquals(transferencia.fecha, ajuste.fecha)
        assertTrue(ajuste.resumir(cuentas()).esAjuste)
        assertEquals(mapOf("CFE" to null, "Internet" to nu.id), recurrentes.observarRecurrentes().first().associate { it.nombre to it.cuenta })
    }

    @Test
    fun una_activa_falla_y_la_transaccion_revierte_todo() = runTest {
        val antes = base()
        for (activa in listOf(debito, nu)) {
            assertFailsWith<IllegalStateException> { servicio.eliminarArchivada(activa.copy(archivada = true)) }
            assertEquals(antes, base(), "cambió algo al intentar con ${activa.nombre}")
        }
    }

    @Test
    fun el_repositorio_solo_borra_una_archivada_sin_movimientos() = runTest {
        val vacia = libro.crearCuenta("Vacía", TipoCuenta.ACTIVO)
        assertFailsWith<IllegalStateException> { libro.eliminarArchivada(vacia.id) }
        assertFailsWith<IllegalStateException> { libro.eliminarArchivada(CuentaId(9_999)) }
        archivar(debito)
        val antes = base()
        assertFailsWith<SQLiteConstraintException> { libro.eliminarArchivada(debito.id) }
        assertEquals(antes, base())

        archivar(vacia)
        libro.eliminarArchivada(vacia.id)
        assertEquals(null, cuentas()[vacia.id])
    }

    @Test
    fun eliminar_las_dos_no_deja_restos_y_sus_ids_no_se_reutilizan() = runTest {
        val primera = archivar(debito)
        val segunda = archivar(nu)
        servicio.eliminarArchivada(primera)
        servicio.eliminarArchivada(segunda)

        comprobarBaseSanaSin(debito)
        comprobarBaseSanaSin(nu)
        assertEquals(libro.movimientosDe(efectivo.id), libro.observarMovimientos().first())
        assertEquals(Dinero.pesos(300), libro.saldoDe(efectivo.id))
        assertTrue(libro.crearCuenta("Nueva", TipoCuenta.ACTIVO).id.valor > nu.id.valor)
    }
}
