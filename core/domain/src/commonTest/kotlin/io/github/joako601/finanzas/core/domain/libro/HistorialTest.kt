package io.github.joako601.finanzas.core.domain.libro

import io.github.joako601.finanzas.core.domain.dinero.Dinero
import kotlinx.datetime.LocalDate
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class HistorialTest {

    private val hoy = LocalDate(2026, 12, 24)
    private val debito = Cuenta(CuentaId(1), "Débito", TipoCuenta.ACTIVO)
    private val efectivo = Cuenta(CuentaId(2), "Efectivo", TipoCuenta.ACTIVO)
    private val nu = Cuenta(CuentaId(3), "Nu", TipoCuenta.PASIVO)
    private val comida = Cuenta(CuentaId(4), "Comida", TipoCuenta.GASTO)
    private val sueldo = Cuenta(CuentaId(5), "Sueldo", TipoCuenta.INGRESO)
    private val capital = Cuenta(CuentaId(6), "Saldos iniciales", TipoCuenta.CAPITAL)
    private val cuentas = listOf(debito, efectivo, nu, comida, sueldo, capital).associateBy { it.id }

    private fun gasto(mes: Int, dia: Int, pesos: Long) = Registro.gasto(LocalDate(2026, mes, dia), Dinero.pesos(pesos), debito, comida, "").resumir(cuentas)
    private fun ingreso(mes: Int, dia: Int, pesos: Long) = Registro.ingreso(LocalDate(2026, mes, dia), Dinero.pesos(pesos), debito, sueldo, "").resumir(cuentas)
    private fun mover(mes: Int, dia: Int, pesos: Long, hacia: Cuenta = efectivo) = Registro.transferencia(LocalDate(2026, mes, dia), Dinero.pesos(pesos), debito, hacia).resumir(cuentas)
    private fun inicial(mes: Int, dia: Int, pesos: Long) = Registro.saldoInicial(LocalDate(2026, mes, dia), debito, Dinero.pesos(pesos), capital).resumir(cuentas)

    @Test
    fun mover_dinero_no_es_gasto_ni_ingreso_y_el_saldo_inicial_no_se_suma() {
        val dia = listOf(gasto(12, 3, 300), ingreso(12, 3, 1_000), mover(12, 3, 200), inicial(12, 3, 9_000))
        assertEquals(Dinero.pesos(700), dia.neto())

        val resumen = resumirHistorial(dia, dia, LocalDate(2026, 12, 1), hoy)
        assertEquals(SumaDeMovimientos(Dinero.pesos(1_000), Dinero.pesos(300), Dinero.pesos(200)), resumen.suma)
        assertEquals(4, resumen.conteo)
        assertEquals(ClaseMovimiento.GASTO, resumen.suma.principal)
        assertNull(resumirHistorial(dia, listOf(dia.last()), null, hoy).suma.principal)
    }

    @Test
    fun vienen_todos_los_meses_aunque_en_alguno_no_haya_nada() {
        val todos = listOf(gasto(8, 1, 100), gasto(11, 5, 50))
        val resumen = resumirHistorial(todos, todos, null, hoy)
        assertEquals(listOf(8, 9, 10, 11, 12), resumen.meses.map { it.primerDia.month.ordinal + 1 })
        assertEquals(listOf(100L, 0L, 0L, 50L, 0L), resumen.meses.map { it.suma.sale.centavos / 100 })
        assertEquals(LocalDate(2026, 8, 1), resumen.desde)
        assertTrue(resumen.variosMeses)
    }

    @Test
    fun el_mes_en_curso_se_compara_hasta_el_mismo_dia() {
        val todos = listOf(gasto(10, 1, 10), gasto(11, 10, 400), gasto(11, 24, 100), gasto(11, 25, 5_000), gasto(12, 2, 300))
        fun contra(mes: Int) = resumirHistorial(todos, todos, LocalDate(2026, mes, 1), hoy).contraElAnterior
        assertEquals(-Dinero.pesos(200), contra(12))
        assertEquals(Dinero.pesos(5_490), contra(11))
        assertNull(contra(10), "no hay mes antes del primero")
    }

    @Test
    fun el_primer_mes_incompleto_no_sirve_para_comparar_ni_promediar() {
        val todos = listOf(gasto(10, 20, 10), gasto(11, 10, 400), gasto(12, 2, 300))
        assertNull(resumirHistorial(todos, todos, LocalDate(2026, 11, 1), hoy).contraElAnterior)
        // Solo noviembre está completo: un mes no hace promedio.
        assertNull(resumirHistorial(todos, todos, null, hoy).alMes)
    }

    @Test
    fun lo_de_un_mes_normal_cuenta_los_meses_sin_nada_y_no_el_que_va_en_curso() {
        val historial = listOf(gasto(7, 1, 1), gasto(8, 5, 100), gasto(10, 5, 200), gasto(12, 5, 9_000))
        val hallados = historial.drop(1)
        // Agosto 100, septiembre 0, octubre 200, noviembre 0.
        assertEquals(Dinero.pesos(75), resumirHistorial(historial, hallados, null, hoy).alMes)
        assertNull(resumirHistorial(historial, hallados, LocalDate(2026, 8, 1), hoy).alMes)
        assertNull(resumirHistorial(historial, hallados.takeLast(1), null, hoy).alMes, "lo que pasó una vez no es de cada mes")
    }

    @Test
    fun al_empezar_un_mes_se_ve_el_ultimo_con_movimientos() {
        val todos = listOf(gasto(10, 20, 10), gasto(11, 10, 400))
        assertEquals(LocalDate(2026, 11, 1), ultimoMesCon(todos, hoy))
        assertEquals(LocalDate(2026, 10, 1), ultimoMesCon(todos, LocalDate(2026, 10, 25)))
        assertNull(ultimoMesCon(emptyList(), hoy))
        assertEquals(emptyList(), resumirHistorial(emptyList(), emptyList(), null, hoy).meses)
    }

    @Test
    fun un_monto_se_encuentra_como_se_escribe() {
        val monto = Dinero.pesos(1_290, 50)
        for (escrito in listOf("1290", "$1,290", "1290.5", "$ 1,290.50", "12")) assertTrue(monto.empiezaCon(escrito), escrito)
        for (escrito in listOf("290", "1290.51", "$", "", ".", "1290 tacos")) assertFalse(monto.empiezaCon(escrito), escrito)
    }
}
