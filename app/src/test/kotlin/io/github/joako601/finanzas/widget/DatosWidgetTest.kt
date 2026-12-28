package io.github.joako601.finanzas.widget

import io.github.joako601.finanzas.core.domain.dinero.Dinero
import io.github.joako601.finanzas.core.domain.disponible.LineaDeTiempo
import io.github.joako601.finanzas.core.domain.libro.ClaseRegistro
import io.github.joako601.finanzas.core.domain.libro.Cuenta
import io.github.joako601.finanzas.core.domain.metas.MetaAhorro
import io.github.joako601.finanzas.core.domain.recurrentes.Periodicidad
import io.github.joako601.finanzas.core.domain.recurrentes.Recurrente
import io.github.joako601.finanzas.core.domain.recurrentes.RecurrenteId
import io.github.joako601.finanzas.core.domain.tarjetas.EstadoDeCuenta
import io.github.joako601.finanzas.core.domain.tarjetas.Tarjeta
import io.github.joako601.finanzas.core.ui.MONTO_OCULTO
import io.github.joako601.finanzas.ui.disponible.CalculoLinea
import io.github.joako601.finanzas.ui.disponible.EstadoLineaDeTiempo
import io.github.joako601.finanzas.ui.movimientos.DePrueba
import kotlinx.datetime.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Test

class DatosWidgetTest {

    private val hoy = DePrueba.hoy
    private val nu = Tarjeta(DePrueba.nu, Dinero.pesos(30_000), diaDeCorte = 1, diaLimite = 21)
    private val estadoNu = EstadoDeCuenta(1, nu.id, LocalDate(2026, 11, 1), LocalDate(2026, 11, 21), Dinero.pesos(3_000), Dinero.pesos(300), null, null)

    private fun fijo(id: Long, nombre: String, clase: ClaseRegistro, monto: Dinero, fecha: LocalDate) =
        Recurrente(RecurrenteId(id), nombre, clase, monto, DePrueba.super_.id, Periodicidad.MENSUAL, fecha, fecha)

    private fun calculo(
        cuentas: List<Cuenta> = listOf(DePrueba.debito, DePrueba.nu, DePrueba.super_),
        recurrentes: List<Recurrente> = listOf(
            fijo(1, "Internet", ClaseRegistro.GASTO, Dinero.pesos(549, 50), LocalDate(2026, 11, 20)),
            fijo(2, "Quincena", ClaseRegistro.INGRESO, Dinero.pesos(9_500), LocalDate(2026, 11, 29)),
        ),
        metas: List<MetaAhorro> = listOf(
            MetaAhorro(nombre = "Lejana", objetivo = Dinero.pesos(500), apartado = Dinero.pesos(10)),
            MetaAhorro(nombre = "Viaje", objetivo = Dinero.pesos(9_000), apartado = Dinero.pesos(2_400), fechaLimite = LocalDate(2027, 4, 15)),
        ),
    ): CalculoLinea {
        val saldos = mapOf(DePrueba.debito.id to Dinero.pesos(10_000), DePrueba.nu.id to -Dinero.pesos(3_000))
        val linea = LineaDeTiempo.calcular(
            cuentas = cuentas, saldos = saldos, tarjetas = listOf(nu), estados = listOf(estadoNu), pagos = emptyList(),
            recurrentes = recurrentes, hoy = hoy, compras = emptyList(),
        )
        return CalculoLinea(EstadoLineaDeTiempo(linea), linea, cuentas, emptyList(), saldos, metas, recurrentes, hoy)
    }

    @Test
    fun ensena_lo_mismo_que_inicio_sin_centavos_de_sobra() {
        val datos = calculo().paraWidget(oculto = false)!!
        assertEquals("$10,000", datos.enCuentas)
        assertEquals("$6,450.50", datos.disponible)
        assertEquals("$3,549.50", datos.apartado)
        // $6,450.50 entre los 10 días que faltan para la quincena, a pesos cerrados.
        assertEquals("$645", datos.paraHoy)
        assertEquals(1f, datos.barraTienes, 0f)
        assertEquals(0.355f, datos.barraApartado, 0.001f)
        assertEquals(listOf("Internet" to "$549.50", "Nu" to "$3,000", "Quincena" to "+$9,500"), datos.proximos.take(3).map { it.nombre to it.monto })
        assertEquals(TarjetaWidget(nu.id.valor, "Nu", dias = 2, vencida = false, avance = 94), datos.tarjeta)
        assertEquals(MetaWidget("Viaje", LocalDate(2027, 4, 15), "$2,400"), datos.meta)
    }

    @Test
    fun oculto_no_deja_salir_ninguna_cifra_ni_su_proporcion() {
        val datos = calculo().paraWidget(oculto = true)!!
        val montos = listOfNotNull(datos.enCuentas, datos.disponible, datos.apartado, datos.paraHoy, datos.meta?.monto) + datos.proximos.map { it.monto }
        assertEquals(setOf(MONTO_OCULTO), montos.toSet())
        assertEquals(1f, datos.barraApartado, 0f)
        assertFalse(datos.toString().contains(Regex("\\$\\d")))
    }

    @Test
    fun sin_cuentas_no_inventa_un_cero_y_sin_ingreso_no_hay_cifra_para_hoy() {
        assertNull(calculo(cuentas = listOf(DePrueba.super_)).paraWidget(oculto = false))
        val solo = calculo(recurrentes = emptyList(), metas = emptyList()).paraWidget(oculto = false)!!
        assertNull(solo.paraHoy)
        assertNull(solo.meta)
    }
}
