package io.github.joako601.finanzas.core.domain.libro

import io.github.joako601.finanzas.core.domain.dinero.Dinero
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import kotlinx.datetime.LocalDate
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNull

/** Lo que se han dado tú y una persona, y desde cuándo se deben (D-042). */
class CuentaConPersonaTest {

    private val debito = Cuenta(CuentaId(10), "Débito", TipoCuenta.ACTIVO)
    private val ana = Cuenta(CuentaId(12), "Ana", TipoCuenta.PERSONA)
    private val beto = Cuenta(CuentaId(13), "Beto", TipoCuenta.PERSONA)
    private val capital = Cuenta(CuentaId(14), "Saldos iniciales", TipoCuenta.CAPITAL)
    private val cuentas = listOf(debito, ana, beto, capital).associateBy { it.id }
    private var siguiente = 1L

    private fun dia(mes: Int, dia: Int) = LocalDate(2026, mes, dia)
    private fun p(pesos: Long) = Dinero(pesos * 100)
    private fun Movimiento.listo() = copy(id = MovimientoId(siguiente++)).resumir(cuentas)
    private fun leDi(fecha: LocalDate, pesos: Long, a: Cuenta = ana) = Registro.transferencia(fecha, p(pesos), debito, a).listo()
    private fun meDio(fecha: LocalDate, pesos: Long, de: Cuenta = ana) = Registro.transferencia(fecha, p(pesos), de, debito).listo()
    private fun ya(fecha: LocalDate, pesos: Long) = Registro.saldoInicial(fecha, ana, p(pesos), capital).listo()

    @Test
    fun cada_paso_dice_que_fue_y_cuanto_quedo() {
        val movimientos = listOf(
            leDi(dia(9, 12), 400), meDio(dia(9, 28), 400), leDi(dia(11, 3), 1_000), meDio(dia(11, 20), 300), leDi(dia(12, 9), 250),
            leDi(dia(11, 4), 70, a = beto),
        )

        // El historial llega del más nuevo al más viejo; el orden no importa.
        val cuenta = movimientos.reversed().cuentaCon(ana.id)

        assertEquals(
            listOf(
                Triple(PasoConPersona.LE_PRESTASTE, p(400), p(400)),
                Triple(PasoConPersona.TE_PAGO, -p(400), Dinero.CERO),
                Triple(PasoConPersona.LE_PRESTASTE, p(1_000), p(1_000)),
                Triple(PasoConPersona.TE_PAGO, -p(300), p(700)),
                Triple(PasoConPersona.LE_PRESTASTE, p(250), p(950)),
            ),
            cuenta.movimientos.map { Triple(it.paso, it.cambio, it.queda) },
        )
        assertEquals(p(950), cuenta.saldo)
        // Ni el pago parcial ni el segundo préstamo mueven la fecha; haber quedado a mano en septiembre, sí.
        assertEquals(dia(11, 3), cuenta.desde)
    }

    @Test
    fun cuando_yo_debo_dar_es_pagar_y_recibir_es_que_me_presten() {
        val cuenta = listOf(ya(dia(10, 15), -2_000), leDi(dia(11, 15), 500), meDio(dia(11, 16), 100)).cuentaCon(ana.id)

        assertEquals(listOf(PasoConPersona.YA_LE_DEBIAS, PasoConPersona.LE_PAGASTE, PasoConPersona.TE_PRESTO), cuenta.movimientos.map { it.paso })
        assertEquals(-p(1_600), cuenta.saldo)
        assertEquals(dia(10, 15), cuenta.desde)
    }

    @Test
    fun pagar_de_mas_o_quedar_a_mano_vuelve_a_empezar_la_fecha() {
        val aMano = listOf(leDi(dia(12, 1), 200), meDio(dia(12, 5), 200))
        assertEquals(dia(12, 5), aMano.cuentaCon(ana.id).desde)

        val deMas = listOf(leDi(dia(12, 1), 200), meDio(dia(12, 5), 250), leDi(dia(12, 8), 20))
        assertEquals(dia(12, 5), deMas.cuentaCon(ana.id).desde)
        assertEquals(-p(30), deMas.cuentaCon(ana.id).saldo)
    }

    @Test
    fun un_ajuste_no_es_prestamo_ni_pago_y_sin_movimientos_no_hay_fecha() {
        val ajuste = Registro.saldoInicial(dia(12, 2), ana, -p(50), capital, Registro.DESCRIPCION_AJUSTE).listo()
        val cuenta = listOf(ya(dia(12, 1), 500), ajuste).cuentaCon(ana.id)
        assertEquals(listOf(PasoConPersona.YA_TE_DEBIA, PasoConPersona.AJUSTE), cuenta.movimientos.map { it.paso })
        assertEquals(p(450), cuenta.saldo)

        assertEquals(CuentaConPersona(), listOf(leDi(dia(12, 1), 10, a = beto)).cuentaCon(ana.id))
    }

    @Test
    fun los_tramos_son_el_cierre_de_cada_dia_antes_de_hoy() {
        val cuenta = listOf(leDi(dia(12, 1), 100), leDi(dia(12, 1), 50), meDio(dia(12, 4), 30), meDio(dia(12, 9), 20)).cuentaCon(ana.id)

        assertEquals(listOf(dia(12, 1) to p(150), dia(12, 4) to p(120)), cuenta.tramos(hoy = dia(12, 9)).map { it.fecha to it.queda })
        assertEquals(3, cuenta.tramos(hoy = dia(12, 10)).size)
    }

    @Test
    fun se_dice_como_quedaria_antes_de_registrar() {
        fun de(antes: Long, queda: Long) = resultadoAlMover(p(antes), p(queda))
        assertEquals(ResultadoConPersona.A_MANO, de(950, 0))
        assertEquals(ResultadoConPersona.TE_FALTARIA_COBRAR, de(950, 450))
        assertEquals(ResultadoConPersona.DE_MAS_LE_DEBERIAS, de(950, -50))
        assertEquals(ResultadoConPersona.TE_DEBERIA, de(950, 1_200))
        assertEquals(ResultadoConPersona.TE_DEBERIA, de(0, 100))
        assertEquals(ResultadoConPersona.TE_FALTARIA_PAGAR, de(-1_000, -500))
        assertEquals(ResultadoConPersona.DE_MAS_TE_DEBERIA, de(-1_000, 20))
        assertEquals(ResultadoConPersona.LE_DEBERIAS, de(-1_000, -1_100))
        assertEquals(ResultadoConPersona.LE_DEBERIAS, de(0, -100))
    }

    @Test
    fun el_total_solo_sale_si_suma_a_dos_del_mismo_lado() {
        assertNull(totalConPersonas(listOf(p(950), -p(1_000), Dinero.CERO)))
        assertEquals(TotalConPersonas(p(1_130), p(1_000)), totalConPersonas(listOf(p(950), -p(1_000), p(180))))
        assertEquals(TotalConPersonas(Dinero.CERO, p(30)), totalConPersonas(listOf(-p(10), -p(20))))
    }

    // ---- Dar de alta con el préstamo ----

    private val libro = RepositorioEnMemoria()
    private val servicio = ServicioLibro(libro)

    private suspend fun banco(pesos: Long) = servicio.crearCuentaDeDinero("Banco", p(pesos), dia(9, 1))
    private suspend fun saldoDe(nombre: String) = libro.saldoDe(libro.observarCuentas().first().single { it.nombre == nombre }.id)

    @Test
    fun dar_de_alta_a_alguien_mueve_el_dinero_en_el_mismo_paso() = runTest {
        val banco = banco(1_000)

        assertNull(servicio.crearPersona(" Karla ", p(600), banco, dia(12, 24)))
        assertEquals(p(600) to p(400), saldoDe("Karla") to libro.saldoDe(banco.id))

        assertNull(servicio.crearPersona("Beto", -p(250), banco, dia(12, 24)))
        assertEquals(-p(250) to p(650), saldoDe("Beto") to libro.saldoDe(banco.id))
        assertEquals(TipoCuenta.PERSONA, libro.observarCuentas().first().last().tipo)
    }

    @Test
    fun si_ya_me_lo_debia_mis_cuentas_no_cambian() = runTest {
        val banco = banco(1_000)

        assertNull(servicio.crearPersona("Karla", p(5_000), cuenta = null, fecha = dia(11, 3)))
        assertNull(servicio.crearPersona("Sin deuda", Dinero.CERO, banco, dia(12, 24)))

        assertEquals(listOf(p(5_000), Dinero.CERO, p(1_000)), listOf(saldoDe("Karla"), saldoDe("Sin deuda"), libro.saldoDe(banco.id)))
        assertEquals(dia(11, 3), libro.observarMovimientos().first().first().fecha)
    }

    @Test
    fun si_no_alcanza_no_se_crea_a_nadie() = runTest {
        val banco = banco(500)
        val antes = libro.observarCuentas().first()

        assertEquals(p(500), servicio.crearPersona("Karla", p(501), banco, dia(12, 24)))
        assertFailsWith<IllegalArgumentException> { servicio.crearPersona("  ", p(10), banco, dia(12, 24)) }

        assertEquals(antes, libro.observarCuentas().first())
    }
}
