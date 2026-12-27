package io.github.joako601.finanzas.core.domain.libro

import io.github.joako601.finanzas.core.domain.dinero.Dinero
import kotlinx.datetime.LocalDate
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class UsoRecienteTest {

    private val hoy = LocalDate(2026, 12, 26)
    private val debito = Cuenta(CuentaId(1), "Débito", TipoCuenta.ACTIVO)
    private val nu = Cuenta(CuentaId(2), "Nu", TipoCuenta.PASIVO)
    private val vieja = Cuenta(CuentaId(3), "Vieja", TipoCuenta.ACTIVO)
    private val comida = Cuenta(CuentaId(4), "Comida", TipoCuenta.GASTO)
    private val sueldo = Cuenta(CuentaId(5), "Sueldo", TipoCuenta.INGRESO)
    private val capital = Cuenta(CuentaId(6), "Saldos iniciales", TipoCuenta.CAPITAL)
    private val cuentas = listOf(debito, nu, vieja, comida, sueldo, capital)

    private fun gasto(mes: Int, dia: Int, pesos: Long, con: Cuenta = debito) =
        Registro.gasto(LocalDate(2026, mes, dia), Dinero.pesos(pesos), con, comida, "")

    @Test
    fun una_cuenta_suma_solo_sus_gastos_pero_cuenta_todo_lo_que_la_toca() {
        val uso = usoReciente(
            cuentas,
            listOf(
                gasto(8, 3, 50, vieja),
                gasto(12, 1, 300),
                gasto(12, 20, 900, nu),
                Registro.ingreso(LocalDate(2026, 12, 15), Dinero.pesos(8_000), debito, sueldo, ""),
                Registro.pagoDeTarjeta(LocalDate(2026, 12, 22), Dinero.pesos(900), debito, nu),
            ),
            hoy,
        )
        assertEquals(Uso(veces = 3, gastos = 1, monto = Dinero.pesos(300), ultima = LocalDate(2026, 12, 22)), uso.de(debito.id))
        assertEquals(Uso(veces = 2, gastos = 1, monto = Dinero.pesos(900), ultima = LocalDate(2026, 12, 22)), uso.de(nu.id))
        assertEquals(Uso(ultima = LocalDate(2026, 8, 3)), uso.de(vieja.id))
        assertEquals(Dinero.pesos(1_200), uso.de(comida.id).monto)
        assertEquals(Dinero.pesos(8_000), uso.de(sueldo.id).monto)
        assertEquals(Dinero.pesos(1_200) to Dinero.pesos(8_000), uso.gastado to uso.recibido)
        assertEquals(Dinero.pesos(400), uso.alMes(uso.de(comida.id)))
        assertEquals(listOf(25, 75, 100), listOf(debito, nu, comida).map { uso.porcentajeDeLoGastado(uso.de(it.id)) })
    }

    @Test
    fun los_90_dias_incluyen_hoy() {
        val primero = LocalDate(2026, 9, 28)
        val uso = usoReciente(cuentas, listOf(gasto(9, 27, 10), gasto(9, 28, 20)), hoy)
        assertEquals(primero, uso.desde)
        assertEquals(Dinero.pesos(20), uso.gastado)
        assertTrue(uso.completo)
        assertFalse(usoReciente(cuentas, listOf(gasto(9, 29, 20)), hoy).completo)
    }

    @Test
    fun con_poco_historial_no_se_promedia_y_se_dice_desde_cuando() {
        val uso = usoReciente(cuentas, listOf(gasto(12, 10, 600)), hoy)
        assertEquals(LocalDate(2026, 12, 10), uso.desde)
        assertNull(uso.alMes(uso.de(comida.id)))
    }

    @Test
    fun ni_el_saldo_inicial_ni_lo_futuro_cuentan_como_uso() {
        val uso = usoReciente(
            cuentas,
            listOf(Registro.saldoInicial(LocalDate(2026, 12, 1), debito, Dinero.pesos(500), capital), gasto(12, 30, 100)),
            hoy,
        )
        assertEquals(Uso(), uso.de(debito.id))
        assertEquals(Dinero.CERO, uso.gastado)
        assertFalse(uso.completo)
    }

    @Test
    fun casi_todo_no_es_todo() {
        val uso = usoReciente(cuentas, listOf(gasto(12, 1, 9_999), gasto(12, 2, 1, nu)), hoy)
        assertEquals(99 to 1, uso.porcentajeDeLoGastado(uso.de(debito.id)) to uso.porcentajeDeLoGastado(uso.de(nu.id)))
    }
}
