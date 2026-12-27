package io.github.joako601.finanzas.ui.tarjetas

import io.github.joako601.finanzas.R
import io.github.joako601.finanzas.core.domain.dinero.Dinero
import io.github.joako601.finanzas.core.domain.dinero.sumar
import io.github.joako601.finanzas.core.domain.tarjetas.AnalizadorTarjeta
import io.github.joako601.finanzas.core.domain.tarjetas.EstadoDeCuenta
import io.github.joako601.finanzas.core.domain.tarjetas.PagoATarjeta
import io.github.joako601.finanzas.ui.tarjetas.TarjetasDePrueba.nu
import kotlinx.datetime.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Test

/** La barra con la que se elige cuánto pagar: sus partes, sus botones y el monto bajo el dedo. */
class ReglaDePagoTest {

    private val corte = LocalDate(2026, 10, 15)

    private fun analisis(deuda: Long, pide: Long = 5_200, minimo: Long = 640, pagado: Long = 0) = AnalizadorTarjeta.analizar(
        tarjeta = nu,
        deuda = Dinero.pesos(deuda),
        estados = listOf(EstadoDeCuenta(1, nu.id, corte, LocalDate(2026, 11, 5), Dinero.pesos(pide), Dinero.pesos(minimo), null, null)),
        pagos = if (pagado > 0) listOf(PagoATarjeta(nu.id, LocalDate(2026, 10, 20), Dinero.pesos(pagado))) else emptyList(),
        hoy = LocalDate(2026, 11, 1),
    )

    private fun marcas(deuda: Long, pide: Long = 5_200, minimo: Long = 640, pagado: Long = 0) =
        marcasDe(analisis(deuda, pide, minimo, pagado)).map { it.nombre to it.monto }

    @Test
    fun las_partes_suman_la_deuda_y_las_vacias_no_salen() {
        val partes = partesDe(analisis(10_480), aMeses = Dinero.pesos(3_600))
        assertEquals(listOf(5_200L, 1_680L, 3_600L).map(Dinero::pesos), partes.map { it.monto })
        assertEquals(Dinero.pesos(10_480), partes.map { it.monto }.sumar())
        assertEquals(listOf(ParteDeuda.Cual.CORTE), partesDe(analisis(5_200), aMeses = Dinero.CERO).map { it.cual })
        assertEquals(emptyList<ParteDeuda>(), partesDe(analisis(0), aMeses = Dinero.CERO))
    }

    @Test
    fun los_botones_van_de_menos_a_mas_y_no_se_repiten() {
        val minimo = R.string.pago_marca_minimo
        val sinIntereses = R.string.pago_marca_sin_intereses
        val todo = R.string.pago_marca_todo
        assertEquals(listOf(minimo to Dinero.pesos(640), sinIntereses to Dinero.pesos(5_200), todo to Dinero.pesos(10_480)), marcas(10_480))
        // Solo se debe este corte: "Sin intereses" y "Todo" serían lo mismo.
        assertEquals(listOf(minimo to Dinero.pesos(640), todo to Dinero.pesos(5_200)), marcas(5_200))
        // El mínimo ya se cubrió.
        assertEquals(listOf(sinIntereses to Dinero.pesos(3_200), todo to Dinero.pesos(8_480)), marcas(8_480, pagado = 2_000))
        // El corte ya se pagó.
        assertEquals(listOf(todo to Dinero.pesos(1_680)), marcas(1_680, pagado = 5_200))
    }

    @Test
    fun el_dedo_se_pega_a_las_marcas_y_entre_ellas_va_de_diez_en_diez() {
        val total = Dinero.pesos(10_480)
        val marcas = listOf(640L, 5_200L, 10_480L).map(Dinero::pesos)
        fun en(pesos: Double) = montoEnRegla((pesos / 10_480).toFloat(), total, marcas)
        assertEquals(Dinero.pesos(5_200), en(5_100.0))
        assertEquals(Dinero.pesos(3_000), en(3_003.0))
        assertEquals(Dinero.pesos(640), en(500.0))
        assertEquals(Dinero.CERO, en(0.0))
        assertEquals(total, en(10_480.0))
    }

    @Test
    fun una_deuda_chica_va_de_peso_en_peso_y_nunca_pasa_de_lo_que_se_debe() {
        val total = Dinero(8_550)
        assertEquals(Dinero.pesos(30), montoEnRegla(30f / 85.5f, total, listOf(total)))
        assertEquals(total, montoEnRegla(1f, total, emptyList()))
    }
}
