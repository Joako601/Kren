package io.github.joako601.finanzas.core.domain.metas

import io.github.joako601.finanzas.core.domain.dinero.Dinero
import io.github.joako601.finanzas.core.domain.libro.Cuenta
import io.github.joako601.finanzas.core.domain.libro.CuentaId
import io.github.joako601.finanzas.core.domain.libro.Registro
import io.github.joako601.finanzas.core.domain.libro.TipoCuenta
import io.github.joako601.finanzas.core.domain.libro.resumir
import kotlinx.datetime.LocalDate
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class AnalizadorTopesTest {

    private val efectivo = Cuenta(CuentaId(1), "Efectivo", TipoCuenta.ACTIVO)
    private val debito = Cuenta(CuentaId(2), "Débito", TipoCuenta.ACTIVO)
    private val nu = Cuenta(CuentaId(3), "Nu", TipoCuenta.PASIVO)
    private val comida = Cuenta(CuentaId(4), "Comida fuera", TipoCuenta.GASTO)
    private val super_ = Cuenta(CuentaId(5), "Súper y despensa", TipoCuenta.GASTO)
    private val sueldo = Cuenta(CuentaId(6), "Sueldo", TipoCuenta.INGRESO)
    private val cuentas = listOf(efectivo, debito, nu, comida, super_, sueldo)

    @Test
    fun incluye_compras_con_tarjeta_y_excluye_pagos_de_tarjeta_y_transferencias() {
        val hoy = LocalDate(2026, 11, 15)
        val movimientos = listOf(
            Registro.gasto(LocalDate(2026, 11, 3), Dinero.pesos(300), efectivo, comida),
            Registro.gasto(LocalDate(2026, 11, 10), Dinero.pesos(450), nu, comida),
            Registro.pagoDeTarjeta(LocalDate(2026, 11, 12), Dinero.pesos(450), debito, nu),
            Registro.transferencia(LocalDate(2026, 11, 12), Dinero.pesos(500), debito, efectivo),
            Registro.ingreso(LocalDate(2026, 11, 15), Dinero.pesos(10_000), debito, sueldo),
        )
        val topes = listOf(TopeCategoria(comida.id, Dinero.pesos(2_000)))

        val resumen = AnalizadorTopes.analizar(topes, cuentas, movimientos, hoy)
        val analisis = resumen.topes.single()

        assertEquals(Dinero.pesos(750), analisis.gasto.esteMes)
        assertEquals(Dinero.pesos(1_250), analisis.restante)
        assertEquals(Dinero.CERO, analisis.excedente)
        assertEquals(EstadoRitmoTope.EN_RITMO, analisis.ritmo)
        assertEquals(2, analisis.movimientosMesActual.size)
    }

    @Test
    fun detecta_ritmo_alto_cuando_gasto_supera_progreso_del_mes_mas_colchon() {
        // Día 6 de 30 = 20% del mes; gastar 50% ($1,500 de $3,000) es claramente ritmo alto.
        val hoy = LocalDate(2026, 11, 6)
        val movimientos = listOf(
            Registro.gasto(LocalDate(2026, 11, 4), Dinero.pesos(1_500), debito, comida),
        )
        val topes = listOf(TopeCategoria(comida.id, Dinero.pesos(3_000)))

        val resumen = AnalizadorTopes.analizar(topes, cuentas, movimientos, hoy)
        val analisis = resumen.topes.single()

        assertEquals(EstadoRitmoTope.RITMO_ALTO, analisis.ritmo)
        // Quedan $1,500 para 25 días (incluyendo hoy) = $60/día.
        assertEquals(25, resumen.diasRestantes)
        assertEquals(Dinero.pesos(60), analisis.disponiblePorDiaRestante)
    }

    @Test
    fun en_el_ultimo_dia_del_mes_llegar_exacto_al_tope_es_en_ritmo_y_pasarse_es_excedido() {
        // Febrero 2028 es bisiesto (29 días).
        val hoy = LocalDate(2028, 2, 29)
        val movimientos = listOf(
            Registro.gasto(LocalDate(2028, 2, 20), Dinero.pesos(2_000), debito, comida),
            Registro.gasto(LocalDate(2028, 2, 25), Dinero.pesos(2_100), debito, super_),
        )
        val topes = listOf(
            TopeCategoria(comida.id, Dinero.pesos(2_000)),
            TopeCategoria(super_.id, Dinero.pesos(2_000)),
        )

        val resumen = AnalizadorTopes.analizar(topes, cuentas, movimientos, hoy)

        assertEquals(29, resumen.diasDelMes)
        assertEquals(1, resumen.diasRestantes, "el último día todavía cuenta")
        // Ordenado primero el excedido.
        assertEquals(super_.id, resumen.topes[0].categoria.id)
        assertEquals(EstadoRitmoTope.EXCEDIDO, resumen.topes[0].ritmo)
        assertEquals(Dinero.pesos(100), resumen.topes[0].excedente)
        assertEquals(Dinero.CERO, resumen.topes[0].restante)

        assertEquals(comida.id, resumen.topes[1].categoria.id)
        assertEquals(EstadoRitmoTope.EN_RITMO, resumen.topes[1].ritmo)
    }

    @Test
    fun el_tope_propuesto_es_el_promedio_hacia_arriba() {
        val hoy = LocalDate(2026, 11, 20)
        val movimientos = listOf(
            Registro.gasto(LocalDate(2026, 9, 10), Dinero.pesos(1_200), efectivo, comida),
            Registro.gasto(LocalDate(2026, 10, 12), Dinero.pesos(1_610), nu, comida),
            Registro.gasto(LocalDate(2026, 11, 5), Dinero.pesos(500), efectivo, comida),
            Registro.gasto(LocalDate(2026, 11, 6), Dinero.pesos(62), efectivo, super_),
        )
        val gastos = AnalizadorTopes.gastosPorCategoria(cuentas, movimientos, hoy)

        // El mes en curso no entra al promedio: todavía no termina.
        assertEquals(Dinero.pesos(1_405), gastos.getValue(comida.id).promedio)
        assertEquals(Dinero.pesos(1_450), gastos.getValue(comida.id).sugerido)
        // Sin meses anteriores se parte del actual; lo chico va de $10 en $10.
        assertEquals(Dinero.pesos(62), gastos.getValue(super_.id).promedio)
        assertEquals(Dinero.pesos(70), gastos.getValue(super_.id).sugerido)
        // Solo las categorías de gasto.
        assertEquals(setOf(comida.id, super_.id), gastos.keys)
    }

    @Test
    fun una_categoria_sin_gastos_no_propone_nada() {
        val gasto = AnalizadorTopes.gastosPorCategoria(cuentas, emptyList(), LocalDate(2026, 11, 20)).getValue(comida.id)
        assertEquals(Dinero.CERO, gasto.promedio)
        assertEquals(Dinero.CERO, gasto.sugerido)
        assertEquals(0, gasto.mesesEnElLibro)
        assertEquals(0, gasto.mesesPasados(Dinero.pesos(100)))
    }

    @Test
    fun cuenta_cuantos_meses_se_habrian_pasado_sin_los_de_antes_de_usar_la_app() {
        val hoy = LocalDate(2026, 12, 24)
        val porMes = listOf(7 to 1_150L, 8 to 980L, 9 to 1_420L, 10 to 1_060L, 11 to 1_310L)
        val completo = porMes.map { (mes, monto) -> Registro.gasto(LocalDate(2026, mes, 5), Dinero.pesos(monto), efectivo, comida) }

        val gasto = AnalizadorTopes.gastosPorCategoria(cuentas, completo, hoy).getValue(comida.id)
        assertEquals(porMes.map { (mes, monto) -> MesDeGasto(LocalDate(2026, mes, 1), Dinero.pesos(monto)) }, gasto.anteriores)
        assertEquals(Dinero.pesos(1_184), gasto.promedio)
        assertEquals(5, gasto.mesesEnElLibro)
        assertEquals(2, gasto.mesesPasados(Dinero.pesos(1_200)))
        assertEquals(5, gasto.mesesPasados(Dinero.pesos(950)))
        assertEquals(0, gasto.mesesPasados(Dinero.pesos(1_420)))

        // Empezó a usar la app en octubre con otro gasto: antes de eso no hay con qué comparar.
        val desdeOctubre = listOf(
            Registro.gasto(LocalDate(2026, 10, 2), Dinero.pesos(50), efectivo, super_),
            Registro.gasto(LocalDate(2026, 11, 5), Dinero.pesos(1_310), efectivo, comida),
        )
        val reciente = AnalizadorTopes.gastosPorCategoria(cuentas, desdeOctubre, hoy).getValue(comida.id)
        assertEquals(5, reciente.anteriores.size)
        assertEquals(2, reciente.mesesEnElLibro)
        assertEquals(1, reciente.mesesPasados(Dinero.pesos(1_200)))
    }

    @Test
    fun dice_cuanto_se_ha_gastado_de_mas_o_de_menos_para_el_dia() {
        val hoy = LocalDate(2026, 12, 24)
        fun adelantado(tope: Long, gastado: Long) = AnalizadorTopes.analizar(
            listOf(TopeCategoria(comida.id, Dinero.pesos(tope))),
            cuentas,
            listOf(Registro.gasto(LocalDate(2026, 12, 3), Dinero.pesos(gastado), efectivo, comida)),
            hoy,
        ).topes.single().adelantado

        // $2,400 × 24 / 31 = $1,858.06.
        assertEquals(Dinero(15_194), adelantado(tope = 2_400, gastado = 2_010))
        assertEquals(Dinero(-35_806), adelantado(tope = 2_400, gastado = 1_500))
        assertEquals(Dinero.CERO, adelantado(tope = 3_100, gastado = 2_400))
    }

    @Test
    fun lo_que_queda_no_se_compensa_con_lo_que_se_paso() {
        val hoy = LocalDate(2026, 12, 24)
        val movimientos = listOf(
            Registro.gasto(LocalDate(2026, 12, 3), Dinero.pesos(2_180), efectivo, comida),
            Registro.gasto(LocalDate(2026, 12, 3), Dinero.pesos(2_010), efectivo, super_),
        )
        val topes = listOf(TopeCategoria(comida.id, Dinero.pesos(2_000)), TopeCategoria(super_.id, Dinero.pesos(2_400)))
        val resumen = AnalizadorTopes.analizar(topes, cuentas, movimientos, hoy)
        assertEquals(Dinero.pesos(390), resumen.totalRestante)
        assertEquals(Dinero.pesos(180), resumen.totalExcedente)
        assertEquals(listOf(comida), resumen.pasados.map { it.categoria })
    }

    @Test
    fun el_fondo_de_emergencia_son_tres_meses_de_gastos_terminados() {
        val hoy = LocalDate(2026, 12, 24)
        val movimientos = listOf(
            Registro.gasto(LocalDate(2026, 10, 3), Dinero.pesos(1_000), efectivo, comida),
            Registro.gasto(LocalDate(2026, 11, 3), Dinero.pesos(2_010), nu, comida),
            Registro.gasto(LocalDate(2026, 11, 9), Dinero.pesos(3_000), debito, super_),
            Registro.gasto(LocalDate(2026, 12, 3), Dinero.pesos(9_000), debito, super_),
        )
        // $6,010 en dos meses son $9,015 en tres.
        assertEquals(Dinero.pesos(9_100), AnalizadorTopes.fondoDeEmergencia(cuentas, movimientos, hoy))
        assertEquals(null, AnalizadorTopes.fondoDeEmergencia(cuentas, movimientos.takeLast(1), hoy))
    }

    @Test
    fun sin_topes_devuelve_resumen_vacio_sin_division_por_cero() {
        val resumen = AnalizadorTopes.analizar(emptyList(), cuentas, emptyList(), LocalDate(2026, 11, 22))
        assertTrue(resumen.topes.isEmpty())
        assertEquals(Dinero.CERO, resumen.totalRestante)
        assertEquals(Dinero.CERO, resumen.totalExcedente)
    }

    @Test
    fun en_enero_los_meses_anteriores_son_del_anio_pasado() {
        val movimientos = listOf(Registro.gasto(LocalDate(2026, 12, 18), Dinero.pesos(1_850), efectivo, comida))
        val topes = listOf(TopeCategoria(comida.id, Dinero.pesos(2_000)))

        val analisis = AnalizadorTopes.analizar(topes, cuentas, movimientos, LocalDate(2027, 1, 10)).topes.single()
        assertEquals(MesDeGasto(LocalDate(2026, 12, 1), Dinero.pesos(1_850)), analisis.gasto.anteriores.last())
        assertEquals(LocalDate(2026, 8, 1), analisis.gasto.anteriores.first().mes)
        assertEquals(Dinero.CERO, analisis.gasto.esteMes)
    }

    @Test
    fun frontera_exacta_del_margen_de_ritmo_no_da_falso_ritmo_alto() {
        // Día 3 de 30 = 10% exacto; gasto 18% exacto ($180 de $1,000) cae justo en 10% + 8% -> EN_RITMO.
        val hoy = LocalDate(2026, 11, 3)
        val movimientos = listOf(
            Registro.gasto(LocalDate(2026, 11, 2), Dinero.pesos(180), efectivo, comida),
        )
        val resumen = AnalizadorTopes.analizar(
            listOf(TopeCategoria(comida.id, Dinero.pesos(1_000))),
            cuentas,
            movimientos,
            hoy,
        )
        assertEquals(EstadoRitmoTope.EN_RITMO, resumen.topes.single().ritmo)
    }

    @Test
    fun lo_gastado_sin_tope_se_cuenta_aparte() {
        val movimientos = listOf(
            Registro.gasto(LocalDate(2026, 10, 5), Dinero.pesos(2_500), efectivo, super_),
            Registro.gasto(LocalDate(2026, 11, 2), Dinero.pesos(800), efectivo, super_),
            Registro.gasto(LocalDate(2026, 11, 3), Dinero.pesos(100), efectivo, comida),
        )
        val resumen = AnalizadorTopes.analizar(listOf(TopeCategoria(comida.id, Dinero.pesos(2_000))), cuentas, movimientos, LocalDate(2026, 11, 15))
        assertEquals(Dinero.pesos(800), resumen.gastadoSinTope)
    }

    @Test
    fun con_saldo_restante_el_porcentaje_no_se_redondea_a_100() {
        // $2,997 de $3,000 = 99.9 %: quedan $3, así que no puede decir 100 %.
        val hoy = LocalDate(2026, 11, 28)
        val topes = listOf(TopeCategoria(comida.id, Dinero.pesos(3_000)))
        val resumenCasi = AnalizadorTopes.analizar(
            topes, cuentas, listOf(Registro.gasto(LocalDate(2026, 11, 4), Dinero.pesos(2_997), debito, comida)), hoy,
        )
        assertEquals(99, resumenCasi.topes.single().porcentajeEntero)

        val resumenJusto = AnalizadorTopes.analizar(
            topes, cuentas, listOf(Registro.gasto(LocalDate(2026, 11, 4), Dinero.pesos(3_000), debito, comida)), hoy,
        )
        assertEquals(100, resumenJusto.topes.single().porcentajeEntero)
    }

    @Test
    fun el_analisis_el_tope_propuesto_y_el_aviso_cuentan_los_mismos_gastos() {
        val hoy = LocalDate(2026, 12, 22)
        val movimientos = listOf(
            // Cuentan: efectivo y tarjeta, del primer al último día del mes.
            Registro.gasto(LocalDate(2026, 12, 1), Dinero.pesos(300), efectivo, comida),
            Registro.gasto(LocalDate(2026, 12, 31), Dinero.pesos(400), nu, comida),
            // No cuentan: otra categoría, un pago de tarjeta y el mismo mes de otro año.
            Registro.gasto(LocalDate(2026, 12, 5), Dinero.pesos(90), efectivo, super_),
            Registro.pagoDeTarjeta(LocalDate(2026, 12, 6), Dinero.pesos(400), debito, nu),
            Registro.gasto(LocalDate(2025, 12, 5), Dinero.pesos(5_000), efectivo, comida),
        )
        val tope = TopeCategoria(comida.id, Dinero.pesos(1_000))
        val porId = cuentas.associateBy { it.id }

        val analisis = AnalizadorTopes.analizar(listOf(tope), cuentas, movimientos, hoy)
        val gasto = AnalizadorTopes.gastosPorCategoria(cuentas, movimientos, hoy).getValue(comida.id)
        val aviso = AnalizadorTopes.avisar(tope, comida, Dinero.pesos(100), hoy, movimientos.asSequence().map { it.resumir(porId) })

        assertEquals(Dinero.pesos(700), analisis.topes.single().gasto.esteMes)
        assertEquals(Dinero.pesos(90), analisis.gastadoSinTope)
        assertEquals(Dinero.pesos(700), gasto.promedio)
        // 700 + 100 = 80 % justo: ya avisa, y quedarían 200.
        assertEquals(AvisoTope("Comida fuera", restante = Dinero.pesos(200)), aviso)
    }

    @Test
    fun el_tope_de_una_categoria_archivada_ya_no_vigila_nada() {
        val hoy = LocalDate(2026, 11, 15)
        val movimientos = listOf(Registro.gasto(LocalDate(2026, 11, 3), Dinero.pesos(300), efectivo, comida))
        val conArchivada = cuentas.map { if (it.id == comida.id) it.copy(archivada = true) else it }

        val resumen = AnalizadorTopes.analizar(listOf(TopeCategoria(comida.id, Dinero.pesos(200))), conArchivada, movimientos, hoy)

        assertTrue(resumen.topes.isEmpty())
        assertEquals(Dinero.CERO, resumen.totalExcedente)
        assertEquals(Dinero.pesos(300), resumen.gastadoSinTope)
    }
}
