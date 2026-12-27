package io.github.joako601.finanzas.ui.metas

import io.github.joako601.finanzas.core.domain.dinero.Dinero
import io.github.joako601.finanzas.core.domain.metas.GastoDeCategoria
import io.github.joako601.finanzas.core.domain.metas.MesDeGasto
import kotlinx.datetime.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Test

class ReglaDeTopeTest {

    private fun gasto(vararg pesos: Long, esteMes: Long = 0) =
        GastoDeCategoria(pesos.mapIndexed { i, p -> MesDeGasto(LocalDate(2026, 7 + i, 1), Dinero.pesos(p)) }, Dinero.pesos(esteMes), pesos.size)

    @Test
    fun la_regla_llega_un_cuarto_arriba_del_mes_mas_caro() {
        assertEquals(Dinero.pesos(2_500), techoDe(gasto(800, 2_000, 1_200)))
        assertEquals(Dinero.pesos(5_000), techoDe(gasto(800, 2_000, esteMes = 4_000)))
        assertEquals(Dinero.pesos(2_000), techoDe(gasto(0, 0)))
        assertEquals(Dinero.pesos(100), techoDe(gasto(20)))
    }

    @Test
    fun el_tope_va_de_cincuenta_en_cincuenta_y_nunca_es_cero() {
        val techo = Dinero.pesos(2_480)
        assertEquals(Dinero.pesos(1_250), topeEnRegla(0.5f, techo))
        assertEquals(Dinero.pesos(50), topeEnRegla(-0.3f, techo))
        assertEquals(Dinero.pesos(2_450), topeEnRegla(1.4f, techo))
        // En gastos chicos, de diez en diez.
        assertEquals(Dinero.pesos(130), topeEnRegla(0.5f, Dinero.pesos(250)))
    }
}
