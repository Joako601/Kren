package io.github.joako601.finanzas.core.domain.recurrentes

import io.github.joako601.finanzas.core.domain.dinero.Dinero
import io.github.joako601.finanzas.core.domain.libro.ClaseRegistro
import io.github.joako601.finanzas.core.domain.libro.CuentaId
import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.LocalDate
import kotlinx.datetime.minus
import kotlinx.datetime.number
import kotlinx.datetime.plus
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class PanoramaFijosTest {

    private val hoy = LocalDate(2026, 12, 24)

    private fun fijo(
        nombre: String,
        monto: Long,
        periodicidad: Periodicidad,
        inicio: LocalDate,
        proxima: LocalDate = periodicidad.siguienteDespues(inicio, hoy.minus(1, DateTimeUnit.DAY)),
        clase: ClaseRegistro = ClaseRegistro.GASTO,
    ) = Recurrente(RecurrenteId(nombre.hashCode().toLong()), nombre, clase, Dinero.pesos(monto), CuentaId(1), periodicidad, inicio, proxima)

    private val quincena = fijo("Quincena", 9_000, Periodicidad.QUINCENAL, LocalDate(2026, 1, 15), clase = ClaseRegistro.INGRESO)
    private val renta = fijo("Renta", 6_500, Periodicidad.MENSUAL, LocalDate(2026, 1, 1))
    private val cfe = fijo("CFE", 840, Periodicidad.BIMESTRAL, LocalDate(2026, 1, 12))
    private val gimnasio = fijo("Gimnasio", 450, Periodicidad.MENSUAL, LocalDate(2026, 1, 22), proxima = LocalDate(2026, 12, 22))
    private val seguro = fijo("Seguro del coche", 7_200, Periodicidad.ANUAL, LocalDate(2026, 3, 20))
    private val todos = listOf(quincena, renta, cfe, gimnasio, seguro)

    @Test
    fun lo_que_no_es_mensual_se_reparte_por_mes() {
        assertEquals(Dinero.pesos(18_000), quincena.alMes)
        assertEquals(Dinero.pesos(6_500), renta.alMes)
        assertEquals(Dinero.pesos(420), cfe.alMes)
        assertEquals(Dinero.pesos(600), seguro.alMes)
        // 365.25 días entre 12 meses: 4.348 semanas y 2.174 catorcenas por mes, no 4 y 2.
        assertEquals(Dinero.pesos(434, 82), fijo("Semana", 100, Periodicidad.SEMANAL, hoy).alMes)
        assertEquals(Dinero.pesos(217, 41), fijo("Catorcena", 100, Periodicidad.CATORCENAL, hoy).alMes)
        // $100 al año son $8.333…: se redondea al centavo.
        assertEquals(Dinero.pesos(8, 33), fijo("Dominio", 100, Periodicidad.ANUAL, hoy).alMes)
    }

    @Test
    fun el_mes_normal_dice_cuanto_entra_cuanto_sale_y_cuanto_queda() {
        val panorama = panoramaFijos(todos, hoy)
        assertEquals(Dinero.pesos(18_000), panorama.entraAlMes)
        assertEquals(Dinero.pesos(7_970), panorama.saleAlMes)
        assertEquals(Dinero.pesos(10_030), panorama.quedaAlMes)
        assertEquals(listOf("Renta", "Gimnasio"), panorama.deCadaMes.map { it.nombre })
        assertEquals(listOf("Seguro del coche", "CFE"), panorama.deVezEnCuando.map { it.nombre })
    }

    @Test
    fun cada_mes_trae_sus_fechas_con_lo_que_ya_paso_y_lo_pendiente() {
        val diciembre = panoramaFijos(todos, hoy).meses.first()
        assertEquals(LocalDate(2026, 12, 1), diciembre.primerDia)
        assertEquals(31, diciembre.dias)
        assertEquals(
            listOf(
                Triple("Renta", 1, EstadoFijo.YA_PASO),
                Triple("Quincena", 15, EstadoFijo.YA_PASO),
                Triple("Gimnasio", 22, EstadoFijo.PENDIENTE),
                Triple("Quincena", 31, EstadoFijo.POR_VENIR),
            ),
            diciembre.fechas.map { Triple(it.fijo.nombre, it.fecha.day, it.estado) },
        )
        assertEquals(Dinero.pesos(6_950), diciembre.sale)
        assertEquals(Dinero.pesos(18_000), diciembre.entra)
    }

    @Test
    fun los_dias_ocupados_y_la_medida_salen_de_lo_que_cae_en_ellos() {
        val panorama = panoramaFijos(todos, hoy)
        assertEquals(Dinero.pesos(9_000), panorama.mayorDeUnDia)
        assertEquals(setOf(1, 15, 22, 31), panorama.meses.first().porDia.keys)
        val semanal = fijo("Semana", 100, Periodicidad.SEMANAL, hoy)
        val ocupados = (todos + semanal).porDiaDelMes().mapValues { (_, fijos) -> fijos.map { it.nombre } }
        assertEquals(setOf(1, 12, 15, 20, 22, 31), ocupados.keys)
        assertEquals(listOf("Quincena"), ocupados[15])
    }

    @Test
    fun los_doce_meses_suman_lo_mismo_que_un_mes_normal_por_doce() {
        val panorama = panoramaFijos(todos, hoy)
        assertEquals(12, panorama.meses.size)
        assertEquals((1..12).toSet(), panorama.meses.map { it.primerDia.month.number }.toSet())
        assertEquals(panorama.saleAlMes.centavos * 12, panorama.meses.sumOf { it.sale.centavos })
        assertEquals(panorama.entraAlMes.centavos * 12, panorama.meses.sumOf { it.entra.centavos })
    }

    @Test
    fun el_mes_mas_pesado_dice_que_lo_carga_y_cuanto_apartar_de_cada_cobro() {
        val pesado = panoramaFijos(todos, hoy).pesado!!
        assertEquals(LocalDate(2027, 3, 1), pesado.mes.primerDia)
        assertEquals("Seguro del coche", pesado.por.fijo.nombre)
        // 31 dic, 15 y 31 ene, 15 y 28 feb, 15 mar.
        assertEquals(6, pesado.cobrosAntes)
        assertEquals(Dinero.pesos(1_200), pesado.porCobro)
    }

    @Test
    fun apartar_de_cada_cobro_siempre_alcanza() {
        val pesado = panoramaFijos(listOf(quincena, renta, fijo("Predial", 7_000, Periodicidad.ANUAL, LocalDate(2026, 3, 20))), hoy).pesado!!
        assertEquals(Dinero.pesos(1_166, 67), pesado.porCobro)
        assertTrue(pesado.porCobro!!.centavos * pesado.cobrosAntes >= Dinero.pesos(7_000).centavos)
    }

    @Test
    fun sin_ingresos_el_mes_pesado_no_inventa_cobros() {
        val pesado = panoramaFijos(listOf(renta, seguro), hoy).pesado!!
        assertEquals(0, pesado.cobrosAntes)
        assertNull(pesado.porCobro)
    }

    @Test
    fun no_hay_mes_pesado_si_todos_se_parecen_o_si_ya_se_pago() {
        assertNull(panoramaFijos(listOf(quincena, renta), hoy).pesado)
        assertNull(panoramaFijos(listOf(renta, fijo("Agua", 100, Periodicidad.BIMESTRAL, LocalDate(2026, 1, 5))), hoy).pesado)
        // El seguro de diciembre ya se registró: la siguiente vez queda fuera de los doce meses.
        val pagado = fijo("Tenencia", 7_200, Periodicidad.ANUAL, LocalDate(2025, 12, 20), proxima = LocalDate(2027, 12, 20))
        assertNull(panoramaFijos(listOf(renta, pagado), hoy).pesado)
        assertNull(panoramaFijos(emptyList(), hoy).pesado)
    }

    @Test
    fun el_dia_elegido_cae_en_la_primera_fecha_que_no_ha_pasado() {
        fun siguiente(meses: Int, dia: Int, mes: Int? = null, desde: LocalDate = hoy): LocalDate {
            val cada = Periodicidad.CadaMeses(meses)
            return cada.siguienteDespues(cada.inicioConDia(dia, mes, desde), desde.minus(1, DateTimeUnit.DAY))
        }
        assertEquals(LocalDate(2026, 12, 24), siguiente(1, 24))
        assertEquals(LocalDate(2027, 1, 23), siguiente(1, 23))
        // Enero toca en los meses nones; febrero, en los pares.
        assertEquals(LocalDate(2027, 1, 5), siguiente(2, 5, mes = 3))
        assertEquals(LocalDate(2027, 2, 5), siguiente(2, 5, mes = 12))
        assertEquals(LocalDate(2027, 12, 20), siguiente(12, 20, mes = 12))
        assertEquals(LocalDate(2027, 3, 20), siguiente(12, 20, mes = 3))
        assertEquals(LocalDate(2027, 2, 28), siguiente(12, 31, mes = 2))
    }

    @Test
    fun elegir_el_31_en_un_mes_corto_no_pierde_el_31() {
        val febrero = LocalDate(2027, 2, 10)
        val inicio = Periodicidad.CadaMeses(1).inicioConDia(31, null, febrero)
        assertEquals(31, inicio.day)
        val primera = Periodicidad.MENSUAL.siguienteDespues(inicio, febrero.minus(1, DateTimeUnit.DAY))
        assertEquals(LocalDate(2027, 2, 28), primera)
        assertEquals(LocalDate(2027, 3, 31), Periodicidad.MENSUAL.siguienteDespues(inicio, primera))
    }

    /** Cualquier día y mes, desde cualquier fecha: nunca en el pasado y nunca se salta la primera que tocaba. */
    @Test
    fun el_dia_elegido_nunca_cae_en_el_pasado_ni_se_salta_una_vuelta() {
        for (meses in listOf(1, 2, 12)) for (dia in 1..31) for (mes in listOf(null, 1, 2, 7)) for (salto in 0..400 step 23) {
            val desde = hoy.plus(salto, DateTimeUnit.DAY)
            val cada = Periodicidad.CadaMeses(meses)
            val inicio = cada.inicioConDia(dia, mes, desde)
            val proxima = cada.siguienteDespues(inicio, desde.minus(1, DateTimeUnit.DAY))
            assertTrue(proxima >= desde)
            assertTrue(proxima.minus(meses, DateTimeUnit.MONTH) < desde, "$meses $dia $mes $desde → $proxima")
            if (mes != null) assertEquals(0, (proxima.month.number - mes).mod(meses))
        }
    }
}
