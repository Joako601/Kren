package io.github.joako601.finanzas.core.domain.tarjetas

import io.github.joako601.finanzas.core.domain.dinero.Dinero
import io.github.joako601.finanzas.core.domain.libro.Cuenta
import io.github.joako601.finanzas.core.domain.libro.CuentaId
import io.github.joako601.finanzas.core.domain.libro.TipoCuenta
import kotlinx.datetime.LocalDate
import kotlinx.datetime.daysUntil
import kotlin.test.Test
import kotlin.test.assertEquals

class HistorialTarjetaTest {

    // Corta el 8 y se paga el 28.
    private val nu = Tarjeta(Cuenta(CuentaId(4), "Nu crédito", TipoCuenta.PASIVO), Dinero.pesos(35_000), diaDeCorte = 8, diaLimite = 28)

    private fun fecha(texto: String) = LocalDate.parse(texto)

    private fun estado(corte: String, limite: String, pide: Long, minimo: Long = 0) = EstadoDeCuenta(
        id = null, tarjeta = nu.id, fechaCorte = fecha(corte), fechaLimite = fecha(limite),
        pagoSinIntereses = Dinero.pesos(pide), pagoMinimo = Dinero.pesos(minimo), cortePredicho = null, limitePredicho = null,
    )

    private fun pago(dia: String, monto: Long) = PagoATarjeta(nu.id, fecha(dia), Dinero.pesos(monto))

    private fun analizar(hoy: String, deuda: Long, estados: List<EstadoDeCuenta>, pagos: List<PagoATarjeta> = emptyList()) =
        AnalizadorTarjeta.analizar(nu, Dinero.pesos(deuda), estados, pagos, fecha(hoy))

    private val septiembre = estado("2026-09-08", "2026-09-28", 3_900)
    private val octubre = estado("2026-10-08", "2026-10-28", 6_100)
    private val noviembre = estado("2026-11-08", "2026-11-28", 4_350)
    private val diciembre = estado("2026-12-08", "2026-12-28", 5_200, minimo = 640)

    @Test
    fun cada_corte_dice_cuanto_pedian_cuanto_se_pago_y_si_fue_a_tiempo() {
        val cortes = analizar(
            hoy = "2026-12-23",
            deuda = 10_480,
            estados = listOf(septiembre, diciembre, octubre, noviembre),
            pagos = listOf(pago("2026-09-30", 3_900), pago("2026-10-28", 2_500), pago("2026-11-20", 350), pago("2026-11-26", 4_000)),
        ).cortes

        assertEquals(listOf(diciembre, noviembre, octubre, septiembre), cortes.map { it.estado })
        assertEquals(
            listOf(
                ResultadoCorte.EnCurso(5),
                ResultadoCorte.ATiempo(fecha("2026-11-26")),
                ResultadoCorte.Incompleto(Dinero.pesos(3_600)),
                ResultadoCorte.Tarde(fecha("2026-09-30"), 2),
            ),
            cortes.map { it.resultado },
        )
        assertEquals(listOf(0L, 4_350L, 2_500L, 3_900L).map(Dinero::pesos), cortes.map { it.pagado })
    }

    @Test
    fun el_dia_limite_todavia_es_a_tiempo_y_al_dia_siguiente_ya_vencio() {
        assertEquals(ResultadoCorte.EnCurso(0), analizar("2026-12-28", 5_200, listOf(diciembre)).cortes.single().resultado)
        assertEquals(ResultadoCorte.Vencido(1), analizar("2026-12-29", 5_200, listOf(diciembre)).cortes.single().resultado)
        assertEquals(
            ResultadoCorte.ATiempo(fecha("2026-12-28")),
            analizar("2026-12-30", 0, listOf(diciembre), listOf(pago("2026-12-28", 5_200))).cortes.single().resultado,
        )
    }

    @Test
    fun lo_pagado_el_dia_del_siguiente_corte_todavia_es_del_anterior() {
        // S4: un pago del mismo día del corte ya viene descontado en ese estado de cuenta.
        val cortes = analizar("2026-12-23", 5_200, listOf(noviembre, diciembre), listOf(pago("2026-12-08", 4_350))).cortes
        assertEquals(ResultadoCorte.Tarde(fecha("2026-12-08"), 10), cortes.last().resultado)
        assertEquals(Dinero.CERO, cortes.first().pagado)
    }

    @Test
    fun una_devolucion_que_deja_la_tarjeta_sin_deuda_cubre_el_ultimo_corte() {
        assertEquals(ResultadoCorte.Cubierto, analizar("2026-12-23", 0, listOf(diciembre)).cortes.single().resultado)
        // Si ya no pedían nada, no hay pago que esperar.
        assertEquals(ResultadoCorte.Cubierto, analizar("2026-12-23", 900, listOf(estado("2026-12-08", "2026-12-28", 0))).cortes.single().resultado)
    }

    @Test
    fun el_ultimo_corte_dice_lo_mismo_que_la_ficha() {
        // La devolución baja lo que falta: el corte no puede pedir más que la deuda.
        val analisis = analizar("2026-12-23", 1_000, listOf(diciembre), listOf(pago("2026-12-10", 2_000)))
        assertEquals(analisis.progresoCiclo?.restanteSinIntereses, Dinero.pesos(1_000))
        assertEquals(ResultadoCorte.EnCurso(5), analisis.cortes.single().resultado)
    }

    @Test
    fun el_ciclo_va_del_ultimo_corte_al_pago_del_siguiente() {
        val ciclo = analizar("2026-12-23", 0, emptyList()).ciclo
        assertEquals(CicloTarjeta(fecha("2026-12-08"), fecha("2026-12-28"), fecha("2027-01-08"), fecha("2027-01-28")), ciclo)
    }

    @Test
    fun el_dia_del_corte_lo_que_compras_todavia_entra_en_el() {
        val ciclo = analizar("2027-01-08", 0, emptyList()).ciclo
        assertEquals(fecha("2026-12-08"), ciclo.corte)
        assertEquals(fecha("2027-01-08"), ciclo.proximoCorte)
    }

    @Test
    fun con_el_estado_capturado_el_ciclo_usa_sus_fechas_reales() {
        val recorrido = estado("2026-12-09", "2026-12-30", 5_200)
        val ciclo = analizar("2026-12-23", 5_200, listOf(recorrido, noviembre)).ciclo
        assertEquals(fecha("2026-12-09") to fecha("2026-12-30"), ciclo.corte to ciclo.limite)
        assertEquals(fecha("2027-01-08"), ciclo.proximoCorte)
    }

    @Test
    fun comprar_un_dia_despues_del_corte_da_un_mes_mas_para_pagar() {
        val calendario = CalendarioBancario.NINGUNO
        fun dias(compra: String) = fecha(compra).let { it.daysUntil(calendario.pagoDeCompra(nu, it)) }
        assertEquals(36, dias("2026-12-23"))
        assertEquals(20, dias("2027-01-08"))
        assertEquals(50, dias("2027-01-09"))
    }

    @Test
    fun el_pago_de_una_compra_respeta_el_dia_habil_que_eligio_el_usuario() {
        // 28 de febrero de 2027 es domingo.
        val calendario = CalendarioBancario(emptySet(), mapOf(nu.id to AjusteInhabil.SIGUIENTE))
        assertEquals(fecha("2027-03-01"), calendario.pagoDeCompra(nu, fecha("2027-01-09")))
    }
}
