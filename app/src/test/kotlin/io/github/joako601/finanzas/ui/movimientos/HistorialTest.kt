package io.github.joako601.finanzas.ui.movimientos

import io.github.joako601.finanzas.core.domain.dinero.Dinero
import io.github.joako601.finanzas.core.domain.libro.ClaseMovimiento
import io.github.joako601.finanzas.core.domain.libro.Cuenta
import io.github.joako601.finanzas.core.domain.libro.CuentaId
import io.github.joako601.finanzas.core.domain.libro.Registro
import io.github.joako601.finanzas.core.domain.libro.TipoCuenta
import io.github.joako601.finanzas.ui.movimientos.DePrueba.comida
import io.github.joako601.finanzas.ui.movimientos.DePrueba.debito
import io.github.joako601.finanzas.ui.movimientos.DePrueba.efectivo
import io.github.joako601.finanzas.ui.movimientos.DePrueba.hoy
import io.github.joako601.finanzas.ui.movimientos.DePrueba.super_
import org.junit.Assert.assertEquals
import org.junit.Test

class HistorialTest {

    @Test
    fun las_opciones_van_de_la_mas_usada_a_la_menos_y_pagar_la_tarjeta_es_transferir() {
        val nu = Cuenta(CuentaId(900), "Nu", TipoCuenta.PASIVO)
        val dias = diasDe(
            listOf(
                Registro.gasto(hoy, Dinero.pesos(300), efectivo, super_, ""),
                Registro.gasto(hoy, Dinero.pesos(120), efectivo, comida, ""),
                Registro.gasto(hoy, Dinero.pesos(80), debito, comida, ""),
                Registro.pagoDeTarjeta(hoy, Dinero.pesos(500), debito, nu),
            ),
            listOf(efectivo, debito, super_, comida, nu).associateBy { it.id },
        )
        val opciones = armarHistorial(dias, Filtro(), hoy).opciones
        assertEquals(listOf(comida to 2, super_ to 1), opciones.categorias)
        assertEquals(listOf(ClaseMovimiento.GASTO to 3, ClaseMovimiento.TRANSFERENCIA to 1), opciones.clases)

        val movido = armarHistorial(dias, Filtro(clase = ClaseMovimiento.TRANSFERENCIA), hoy)
        assertEquals(1, movido.encontrados)
        assertEquals(emptyList<Pair<Cuenta, Int>>(), movido.opciones.categorias)
    }
}
