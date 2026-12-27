package io.github.joako601.finanzas.core.domain.cuentas

import io.github.joako601.finanzas.core.domain.dinero.Dinero
import io.github.joako601.finanzas.core.domain.dinero.sumar
import io.github.joako601.finanzas.core.domain.libro.Asiento
import io.github.joako601.finanzas.core.domain.libro.ClaseMovimiento
import io.github.joako601.finanzas.core.domain.libro.ClaseRegistro
import io.github.joako601.finanzas.core.domain.libro.Cuenta
import io.github.joako601.finanzas.core.domain.libro.CuentaId
import io.github.joako601.finanzas.core.domain.libro.Movimiento
import io.github.joako601.finanzas.core.domain.libro.MovimientoId
import io.github.joako601.finanzas.core.domain.libro.MovimientoResumido
import io.github.joako601.finanzas.core.domain.libro.Registro
import io.github.joako601.finanzas.core.domain.libro.RepositorioEnMemoria
import io.github.joako601.finanzas.core.domain.libro.RepositorioRecurrentesEnMemoria
import io.github.joako601.finanzas.core.domain.libro.RepositorioTarjetasEnMemoria
import io.github.joako601.finanzas.core.domain.libro.TipoCuenta
import io.github.joako601.finanzas.core.domain.libro.resumir
import io.github.joako601.finanzas.core.domain.recurrentes.Periodicidad
import io.github.joako601.finanzas.core.domain.recurrentes.Recurrente
import io.github.joako601.finanzas.core.domain.tarjetas.EstadoDeCuenta
import io.github.joako601.finanzas.core.domain.tarjetas.PagoATarjeta
import io.github.joako601.finanzas.core.domain.tarjetas.pagosATarjetas
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import kotlinx.datetime.LocalDate
import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** Eliminar una archivada (D-045) borra lo suyo y no le mueve un centavo a nadie más. */
class ServicioCuentasTest {

    private val tarjetas = RepositorioTarjetasEnMemoria()
    private val recurrentes = RepositorioRecurrentesEnMemoria()
    private val libro = RepositorioEnMemoria(tarjetas.tarjetas, tarjetas.estados, recurrentes.recurrentes)
    private val servicio = ServicioCuentas(libro, tarjetas, recurrentes)

    private fun dia(dia: Int) = LocalDate(2026, 12, dia)
    private fun p(pesos: Long) = Dinero(pesos * 100)

    private suspend fun cuenta(nombre: String, tipo: TipoCuenta = TipoCuenta.ACTIVO, saldo: Long = 0): Cuenta =
        libro.crearCuenta(nombre, tipo).also {
            if (saldo != 0L) libro.registrar(Registro.saldoInicial(dia(1), it, p(saldo), libro.cuentaDeSaldosIniciales()))
        }

    private suspend fun tarjeta(nombre: String, deuda: Long = 0): Cuenta = cuenta(nombre, TipoCuenta.PASIVO, -deuda).also {
        tarjetas.guardarTarjeta(it, p(30_000), 5, 25)
        tarjetas.guardarEstadoDeCuenta(EstadoDeCuenta(null, it.id, dia(5), dia(25), p(500), p(50), null, null))
    }

    private suspend fun fijo(nombre: String, categoria: Cuenta, cuenta: Cuenta?) = recurrentes.guardar(
        Recurrente(null, nombre, ClaseRegistro.GASTO, p(100), categoria.id, Periodicidad.MENSUAL, dia(10), dia(10), cuenta?.id),
    )

    private suspend fun archivar(vararg cuentas: Cuenta) = cuentas.forEach { libro.cambiarArchivada(it.id, archivada = true) }

    private suspend fun archivarYEliminar(cuenta: Cuenta) {
        archivar(cuenta)
        servicio.eliminarArchivada(cuenta.copy(archivada = true))
    }

    private suspend fun cuentas(): Map<CuentaId, Cuenta> = libro.observarCuentas().first().associateBy { it.id }
    private suspend fun movimientos(): List<Movimiento> = libro.observarMovimientos().first()
    private suspend fun resumen(id: MovimientoId): MovimientoResumido = movimientos().single { it.id == id }.resumir(cuentas())
    private suspend fun pagos(): List<PagoATarjeta> = pagosATarjetas(movimientos(), cuentas())

    /** El saldo de cada cuenta que lo lleva; las categorías sí pierden los gastos de la eliminada. */
    private suspend fun saldos(): Map<Cuenta, Dinero> = cuentas().values.filter { it.tipo.llevaSaldo }.associateWith { libro.saldoDe(it.id) }

    /** Todo lo guardado, para comprobar que no cambió nada. */
    private suspend fun base() = listOf(cuentas(), movimientos(), tarjetas.tarjetas.value, tarjetas.estados.value, recurrentes.recurrentes.value)

    private suspend fun comprobarSinRestosDe(cuenta: Cuenta) {
        assertNull(cuentas()[cuenta.id])
        assertTrue(libro.movimientosDe(cuenta.id).isEmpty(), "quedan movimientos de ${cuenta.nombre}")
        assertTrue(tarjetas.tarjetas.value.none { it.id == cuenta.id }, "quedan los datos de ${cuenta.nombre}")
        assertTrue(tarjetas.estados.value.none { it.tarjeta == cuenta.id }, "quedan estados de cuenta de ${cuenta.nombre}")
        assertTrue(recurrentes.recurrentes.value.none { it.cuenta == cuenta.id }, "un pago fijo usa ${cuenta.nombre}")
        assertEquals(Dinero.CERO, libro.observarSaldos().first().values.sumar())
    }

    @Test
    fun una_activa_no_se_elimina_ni_cambia_nada_aunque_la_pantalla_diga_que_esta_archivada() = runTest {
        val comida = cuenta("Comida", TipoCuenta.GASTO)
        val debito = cuenta("Débito", saldo = 1_000)
        val efectivo = cuenta("Efectivo", saldo = 200)
        val nu = tarjeta("Nu", deuda = 300)
        val ana = cuenta("Ana", TipoCuenta.PERSONA)
        libro.registrar(Registro.gasto(dia(2), p(50), debito, comida))
        libro.registrar(Registro.transferencia(dia(3), p(100), debito, efectivo, "cajero"))
        libro.registrar(Registro.transferencia(dia(3), p(80), debito, ana, "cena"))
        libro.registrar(Registro.pagoDeTarjeta(dia(4), p(150), debito, nu))
        fijo("Internet", comida, debito)
        fijo("Streaming", comida, nu)
        val antes = base()

        for (activa in listOf(debito, nu, ana)) {
            assertFailsWith<IllegalStateException> { servicio.eliminarArchivada(activa.copy(archivada = true)) }
            assertEquals(antes, base(), "cambió algo al intentar con ${activa.nombre}")
        }
    }

    @Test
    fun una_categoria_no_se_elimina_aunque_este_archivada() = runTest {
        val debito = cuenta("Débito", saldo = 1_000)
        val comida = cuenta("Comida", TipoCuenta.GASTO)
        val sueldo = cuenta("Sueldo", TipoCuenta.INGRESO)
        libro.registrar(Registro.gasto(dia(2), p(50), debito, comida))
        val capital = libro.cuentaDeSaldosIniciales()
        archivar(comida, sueldo, capital)
        val antes = base()

        for (categoria in listOf(comida, sueldo, capital)) {
            assertFailsWith<IllegalArgumentException> { servicio.eliminarArchivada(categoria.copy(archivada = true)) }
        }
        assertEquals(antes, base())
    }

    @Test
    fun se_borran_sus_gastos_sus_ingresos_y_su_saldo_inicial_y_nada_de_las_demas() = runTest {
        val comida = cuenta("Comida", TipoCuenta.GASTO)
        val sueldo = cuenta("Sueldo", TipoCuenta.INGRESO)
        val debito = cuenta("Débito", saldo = 1_000)
        val efectivo = cuenta("Efectivo", saldo = 200)
        libro.registrar(Registro.gasto(dia(2), p(50), debito, comida))
        libro.registrar(Registro.ingreso(dia(3), p(900), debito, sueldo))
        libro.registrar(Registro.gasto(dia(4), p(30), efectivo, comida, "tacos"))
        val deEfectivo = libro.movimientosDe(efectivo.id)

        archivarYEliminar(debito)

        comprobarSinRestosDe(debito)
        assertEquals(deEfectivo, movimientos())
        assertEquals(p(30), libro.saldoDe(comida.id))
    }

    @Test
    fun con_una_tarjeta_se_van_sus_datos_y_sus_estados_de_cuenta_y_los_de_otra_se_quedan() = runTest {
        val comida = cuenta("Comida", TipoCuenta.GASTO)
        val nu = tarjeta("Nu", deuda = 300)
        val bbva = tarjeta("BBVA", deuda = 700)
        libro.registrar(Registro.gasto(dia(2), p(1_200), nu, comida).copy(meses = 12))

        archivarYEliminar(nu)

        comprobarSinRestosDe(nu)
        assertEquals(listOf(bbva.id), tarjetas.tarjetas.value.map { it.id })
        assertEquals(listOf(bbva.id), tarjetas.estados.value.map { it.tarjeta })
        assertEquals(-p(700), libro.saldoDe(bbva.id))
    }

    @Test
    fun ningun_otro_saldo_cambia_sea_cual_sea_la_eliminada() = runTest {
        val debito = cuenta("Débito", saldo = 5_000)
        val efectivo = cuenta("Efectivo", saldo = 800)
        val vieja = cuenta("Vieja", saldo = 400)
        val nu = tarjeta("Nu", deuda = 900)
        val ana = cuenta("Ana", TipoCuenta.PERSONA, saldo = -100)
        libro.registrar(Registro.transferencia(dia(2), p(500), debito, efectivo))
        libro.registrar(Registro.transferencia(dia(3), p(70), vieja, debito))
        libro.registrar(Registro.pagoDeTarjeta(dia(4), p(250), debito, nu))
        libro.registrar(Registro.pagoDeTarjeta(dia(5), p(60), vieja, nu))
        libro.registrar(Registro.transferencia(dia(6), p(300), debito, ana))
        libro.registrar(Registro.transferencia(dia(7), p(40), ana, efectivo))
        // También la otra puede estar archivada: se puede reactivar y su saldo debe seguir ahí.
        archivar(vieja)

        for (eliminada in listOf(debito, ana, nu, efectivo)) {
            archivar(eliminada)
            val antes = saldos().filterKeys { it.id != eliminada.id }

            servicio.eliminarArchivada(eliminada.copy(archivada = true))

            assertEquals(antes, saldos(), "cambió un saldo al eliminar ${eliminada.nombre}")
            comprobarSinRestosDe(eliminada)
        }
        assertEquals(p(270), libro.saldoDe(vieja.id))
    }

    @Test
    fun una_transferencia_se_queda_en_la_otra_como_ajuste_con_su_fecha_y_su_id() = runTest {
        val debito = cuenta("Débito", saldo = 1_000)
        val efectivo = cuenta("Efectivo", saldo = 200)
        val ana = cuenta("Ana", TipoCuenta.PERSONA)
        val llego = libro.registrar(Registro.transferencia(dia(2), p(500), debito, efectivo, "cajero"))
        val salio = libro.registrar(Registro.transferencia(dia(3), p(120), efectivo, debito))
        val prestamo = libro.registrar(Registro.transferencia(dia(4), p(80), debito, ana, "cena"))

        archivarYEliminar(debito)

        fun comprobar(r: MovimientoResumido, cuenta: Cuenta, monto: Dinero, fecha: LocalDate, aLaBaja: Boolean) {
            assertTrue(r.esAjuste, "$r no es un ajuste")
            assertEquals(cuenta.id, r.cuenta?.id)
            assertEquals(monto, r.monto)
            assertEquals(fecha, r.movimiento.fecha)
            assertEquals(aLaBaja, r.esAjusteALaBaja)
        }
        comprobar(resumen(llego), efectivo, p(500), dia(2), aLaBaja = false)
        comprobar(resumen(salio), efectivo, p(120), dia(3), aLaBaja = true)
        comprobar(resumen(prestamo), ana, p(80), dia(4), aLaBaja = false)
    }

    @Test
    fun un_pago_hecho_desde_la_eliminada_sigue_contando_para_la_tarjeta() = runTest {
        val debito = cuenta("Débito", saldo = 1_000)
        val nu = tarjeta("Nu", deuda = 900)
        val deudaInicial = movimientos().first().id!!
        val pago = libro.registrar(Registro.pagoDeTarjeta(dia(8), p(250), debito, nu, "quincena"))
        val antes = pagos()
        assertEquals(listOf(PagoATarjeta(nu.id, dia(8), p(250))), antes)

        archivarYEliminar(debito)

        assertEquals(antes, pagos())
        val resumido = resumen(pago)
        assertEquals(ClaseMovimiento.PAGO_TARJETA, resumido.clase)
        assertEquals("quincena", resumido.movimiento.descripcion)
        assertEquals(dia(8), resumido.movimiento.fecha)
        assertNull(resumido.cuenta)
        assertEquals(nu.id, resumido.contraparte?.id)
        // Lo que ya se debía al darla de alta también va contra capital y no es un pago.
        assertEquals(ClaseMovimiento.SALDO_INICIAL, resumen(deudaInicial).clase)
        assertFalse(resumen(deudaInicial).esAjuste)
    }

    @Test
    fun al_eliminar_la_tarjeta_el_debito_conserva_su_saldo_con_un_ajuste_a_la_baja() = runTest {
        val debito = cuenta("Débito", saldo = 1_000)
        val nu = tarjeta("Nu", deuda = 900)
        val pago = libro.registrar(Registro.pagoDeTarjeta(dia(8), p(250), debito, nu, "quincena"))

        archivarYEliminar(nu)

        assertEquals(p(750), libro.saldoDe(debito.id))
        val resumido = resumen(pago)
        assertTrue(resumido.esAjuste)
        assertTrue(resumido.esAjusteALaBaja)
        assertEquals(debito.id, resumido.cuenta?.id)
        assertEquals(p(250), resumido.monto)
        assertTrue(pagos().isEmpty())
    }

    @Test
    fun los_pagos_fijos_que_la_usaban_siguen_sin_cuenta_y_los_demas_no_cambian() = runTest {
        val comida = cuenta("Comida", TipoCuenta.GASTO)
        val debito = cuenta("Débito")
        val efectivo = cuenta("Efectivo")
        fijo("Internet", comida, debito)
        fijo("Renta", comida, efectivo)
        fijo("Luz", comida, null)
        val antes = recurrentes.recurrentes.value

        archivarYEliminar(debito)

        assertEquals(antes.map { if (it.nombre == "Internet") it.copy(cuenta = null) else it }, recurrentes.recurrentes.value)
    }

    @Test
    fun lo_que_avisa_antes_es_lo_que_pasa() = runTest {
        val comida = cuenta("Comida", TipoCuenta.GASTO)
        val debito = cuenta("Débito", saldo = 1_000)
        val efectivo = cuenta("Efectivo", saldo = 200)
        val nu = tarjeta("Nu", deuda = 300)
        libro.registrar(Registro.gasto(dia(2), p(50), debito, comida))
        libro.registrar(Registro.gasto(dia(2), p(20), efectivo, comida))
        libro.registrar(Registro.transferencia(dia(3), p(100), debito, efectivo))
        libro.registrar(Registro.pagoDeTarjeta(dia(4), p(150), debito, nu))
        libro.registrar(Registro.pagoDeTarjeta(dia(5), p(10), debito, nu))
        fijo("Internet", comida, debito)
        fijo("Renta", comida, efectivo)
        archivar(debito)
        val antes = movimientos()

        // Preguntar no cambia nada.
        val aviso = servicio.alEliminar(debito.id)
        assertEquals(AlEliminarCuenta(seBorran = 2, seQuedan = 3, fijos = 1), aviso)
        assertEquals(antes, movimientos())

        servicio.eliminarArchivada(debito.copy(archivada = true))

        assertEquals(aviso.seBorran, antes.size - movimientos().size)
        assertEquals(aviso.seQuedan, movimientos().count { it !in antes })
        assertEquals(aviso.fijos, recurrentes.recurrentes.value.count { it.cuenta == null })
    }

    @Test
    fun una_cuenta_sin_nada_se_elimina_y_avisa_ceros() = runTest {
        val vacia = cuenta("Vacía")
        assertEquals(AlEliminarCuenta(0, 0, 0), servicio.alEliminar(vacia.id))
        archivarYEliminar(vacia)
        comprobarSinRestosDe(vacia)
    }

    @Test
    fun eliminar_despues_la_otra_no_deja_restos() = runTest {
        val efectivo = cuenta("Efectivo", saldo = 200)
        val debito = cuenta("Débito", saldo = 1_000)
        val vieja = cuenta("Vieja", saldo = 500)
        val nu = tarjeta("Nu", deuda = 300)
        libro.registrar(Registro.transferencia(dia(2), p(100), debito, vieja))
        libro.registrar(Registro.transferencia(dia(3), p(40), vieja, debito))
        libro.registrar(Registro.pagoDeTarjeta(dia(4), p(150), debito, nu))
        archivar(debito, vieja, nu)

        servicio.eliminarArchivada(debito.copy(archivada = true))
        assertEquals(p(560), libro.saldoDe(vieja.id))
        // Lo que quedó de la primera ya solo es de estas: se va con ellas.
        assertEquals(AlEliminarCuenta(seBorran = 3, seQuedan = 0, fijos = 0), servicio.alEliminar(vieja.id))
        assertEquals(AlEliminarCuenta(seBorran = 2, seQuedan = 0, fijos = 0), servicio.alEliminar(nu.id))
        servicio.eliminarArchivada(vieja.copy(archivada = true))
        servicio.eliminarArchivada(nu.copy(archivada = true))

        listOf(debito, vieja, nu).forEach { comprobarSinRestosDe(it) }
        assertEquals(libro.movimientosDe(efectivo.id), movimientos())
        assertEquals(p(200), libro.saldoDe(efectivo.id))
    }

    /** La app no crea movimientos de tres cuentas, pero el libro los permite. */
    @Test
    fun si_las_otras_dos_se_compensan_entre_si_no_hace_falta_capital() = runTest {
        val comida = cuenta("Comida", TipoCuenta.GASTO)
        val debito = cuenta("Débito")
        val efectivo = cuenta("Efectivo")
        val ahorro = cuenta("Ahorro")
        val id = libro.registrar(
            Movimiento(
                null, dia(2), "", listOf(
                    Asiento(efectivo.id, p(100)), Asiento(ahorro.id, -p(100)), Asiento(comida.id, p(20)), Asiento(debito.id, -p(20)),
                ),
            ),
        )

        archivarYEliminar(debito)

        comprobarSinRestosDe(debito)
        assertEquals(listOf(Asiento(efectivo.id, p(100)), Asiento(ahorro.id, -p(100))), movimientos().single { it.id == id }.asientos)
    }

    /** Lo mismo con libros al azar: se eliminan todas, una por una, en cualquier orden. */
    @Test
    fun con_libros_al_azar_se_cumple_todo_al_eliminar_una_tras_otra() = runTest {
        val azar = Random(seed = 45)
        repeat(30) { vuelta ->
            val comida = cuenta("Comida $vuelta", TipoCuenta.GASTO)
            val sueldo = cuenta("Sueldo $vuelta", TipoCuenta.INGRESO)
            val dinero = List(3) { cuenta("Cuenta $vuelta-$it", saldo = azar.nextLong(0, 900)) }
            val credito = List(2) { tarjeta("Tarjeta $vuelta-$it", deuda = azar.nextLong(0, 900)) }
            val personas = List(2) { cuenta("Persona $vuelta-$it", TipoCuenta.PERSONA, saldo = azar.nextLong(-90, 90)) }
            repeat(40) {
                val monto = Dinero(azar.nextLong(1, 100_000))
                val fecha = dia(azar.nextInt(1, 29))
                val (una, otra) = dinero.shuffled(azar)
                libro.registrar(
                    when (azar.nextInt(6)) {
                        0 -> Registro.gasto(fecha, monto, (dinero + credito).random(azar), comida)
                        1 -> Registro.ingreso(fecha, monto, (dinero + credito).random(azar), sueldo)
                        2 -> Registro.transferencia(fecha, monto, una, otra)
                        3 -> Registro.transferencia(fecha, monto, una, personas.random(azar))
                        4 -> Registro.transferencia(fecha, monto, personas.random(azar), una)
                        else -> Registro.pagoDeTarjeta(fecha, monto, una, credito.random(azar), "pago $it")
                    },
                )
            }
            (dinero + credito + null).forEach { fijo("Fijo $vuelta", comida, it) }

            for (eliminada in (dinero + credito + personas).shuffled(azar)) {
                archivar(eliminada)
                val saldosAntes = saldos().filterKeys { it.id != eliminada.id }
                val pagosAntes = pagos().filter { it.tarjeta != eliminada.id }
                val movimientosAntes = movimientos()
                val sinCuentaAntes = recurrentes.recurrentes.value.count { it.cuenta == null }
                val aviso = servicio.alEliminar(eliminada.id)

                servicio.eliminarArchivada(eliminada.copy(archivada = true))

                comprobarSinRestosDe(eliminada)
                assertEquals(saldosAntes, saldos())
                assertEquals(pagosAntes, pagos())
                assertEquals(aviso.seBorran, movimientosAntes.size - movimientos().size)
                assertEquals(aviso.seQuedan, movimientos().count { it !in movimientosAntes })
                assertEquals(aviso.fijos, recurrentes.recurrentes.value.count { it.cuenta == null } - sinCuentaAntes)
            }
            assertTrue(movimientos().isEmpty(), "sin cuentas no queda ningún movimiento")
        }
    }
}
