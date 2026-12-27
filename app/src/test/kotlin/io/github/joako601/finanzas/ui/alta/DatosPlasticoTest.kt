package io.github.joako601.finanzas.ui.alta

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.luminance
import io.github.joako601.finanzas.core.domain.dinero.Dinero
import io.github.joako601.finanzas.core.domain.disponible.LineaDeTiempo
import io.github.joako601.finanzas.core.domain.libro.ClaseRegistro
import io.github.joako601.finanzas.core.domain.libro.Cuenta
import io.github.joako601.finanzas.core.domain.libro.CuentaId
import io.github.joako601.finanzas.core.domain.libro.TipoCuenta
import io.github.joako601.finanzas.core.domain.recurrentes.Periodicidad
import io.github.joako601.finanzas.core.domain.recurrentes.Recurrente
import io.github.joako601.finanzas.core.domain.recurrentes.RecurrenteId
import io.github.joako601.finanzas.core.domain.tarjetas.CalendarioTarjeta
import io.github.joako601.finanzas.core.domain.tarjetas.ServicioTarjetas
import io.github.joako601.finanzas.ui.cuentas.NuevaCuenta
import io.github.joako601.finanzas.ui.cuentas.SaldoCuenta
import io.github.joako601.finanzas.ui.tarjetas.AcabadoTarjeta
import io.github.joako601.finanzas.ui.tarjetas.NuevaTarjeta
import io.github.joako601.finanzas.ui.tarjetas.TarjetasDePrueba
import io.github.joako601.finanzas.ui.tarjetas.TarjetasFalso
import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.LocalDate
import kotlinx.datetime.daysUntil
import kotlinx.datetime.plus
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class DatosPlasticoTest {

    private val hoy = LocalDate(2026, 11, 19)
    private val debito = Cuenta(CuentaId(1), "Débito", TipoCuenta.ACTIVO)

    private fun linea(vararg fijos: Recurrente) = LineaDeTiempo.calcular(
        cuentas = listOf(debito), saldos = mapOf(debito.id to Dinero.pesos(12_400)), tarjetas = emptyList(),
        estados = emptyList(), pagos = emptyList(), recurrentes = fijos.toList(), hoy = hoy, compras = emptyList(),
    )

    private val quincena = LocalDate(2026, 11, 30).let {
        Recurrente(RecurrenteId(1), "Quincena", ClaseRegistro.INGRESO, Dinero.pesos(6_000), CuentaId(9), Periodicidad.QUINCENAL, it, it)
    }

    private val credito = NuevaTarjeta(nombre = "Nu crédito", linea = "35000", deuda = "3500").datos()

    // ---- Qué falta ----

    @Test
    fun siguiente_lleva_al_primer_dato_que_falta_y_los_opcionales_no_detienen() {
        val vacia = NuevaTarjeta().datos()
        assertEquals(Dato.NOMBRE, vacia.faltante())
        assertEquals(Dato.LINEA, vacia.copy(nombre = "Nu crédito").faltante())
        assertEquals(Dato.LINEA, credito.copy(linea = "0").faltante())
        assertEquals(Dato.DEUDA, credito.copy(deuda = "1.2.3").faltante())
        assertEquals(Dato.FECHAS, credito.faltante())
        assertEquals(Dato.FECHAS, credito.copy(corte = 3).faltante())
        assertNull(credito.copy(corte = 3, limite = 23).faltante())

        val cuenta = NuevaCuenta(nombre = "Nu débito").datos()
        assertEquals(Dato.SALDO, cuenta.faltante())
        // En ceros es una cuenta válida.
        assertNull(cuenta.copy(saldo = "0").faltante())
        assertEquals(Dato.TERMINACION, cuenta.copy(saldo = "0", terminacion = "12").faltante())
        assertEquals(Dato.CLABE, cuenta.copy(saldo = "0", clabe = "638180012345678902").faltante())
    }

    /** Si la pantalla ofrece "Crear" es porque el servicio lo aceptará, y al revés. */
    @Test
    fun lo_que_falta_en_pantalla_es_lo_que_rechaza_el_servicio() {
        val libro = TarjetasDePrueba.libro(emptyList())
        val servicio = ServicioTarjetas(libro, TarjetasFalso(emptyList(), emptyList()))
        for (nombre in listOf("", "Nu crédito")) for (linea in listOf("", "0", "35000", "1,2.3.4")) for (deuda in listOf("", "0", "3500", "..")) {
            for (corte in listOf("", "3")) for (limite in listOf("", "23")) {
                val nueva = NuevaTarjeta(nombre, linea, corte, limite, deuda)
                val rechaza = servicio.validarAlta(nombre, linea, corte, limite, deuda).isNotEmpty()
                assertEquals("$nueva", rechaza, nueva.datos().faltante() != null)
            }
        }
    }

    @Test
    fun lo_escrito_va_y_vuelve_sin_cambiar() {
        val nueva = NuevaTarjeta("Nu crédito", "35000", "3", "23", "3500", "0917", AcabadoTarjeta.BRONCE)
        assertEquals(nueva, NuevaTarjeta().con(nueva.datos()))
    }

    // ---- Disponible real antes de crear ----

    @Test
    fun el_saldo_de_una_cuenta_nueva_se_suma_y_al_editar_solo_cuenta_la_diferencia() {
        val nueva = NuevaCuenta(nombre = "Nu débito", saldoTexto = "9200").datos()
        assertEquals(CambioDisponible(Dinero.pesos(12_400), Dinero.pesos(21_600)), nueva.cambioEn(linea()))

        val guardada = NuevaCuenta(nombre = "Nu débito", saldoTexto = "9000", editando = SaldoCuenta(debito, Dinero.pesos(9_200))).datos()
        assertEquals(Dinero.pesos(12_200), guardada.cambioEn(linea())?.despues)
        // Mientras se borra para escribir otro, no se enseña una cifra inventada.
        assertEquals(Dinero.pesos(12_400), guardada.copy(saldo = "").cambioEn(linea())?.despues)
        assertEquals(Dinero.pesos(3_100), guardada.copy(saldo = "-100").cambioEn(linea())?.despues)
    }

    @Test
    fun sin_fechas_se_resta_toda_la_deuda_y_se_avisa_si_un_ingreso_puede_cambiarlo() {
        assertEquals(CambioDisponible(Dinero.pesos(12_400), Dinero.pesos(8_900), exacto = true), credito.cambioEn(linea()))
        assertEquals(CambioDisponible(Dinero.pesos(12_400), Dinero.pesos(8_900), exacto = false), credito.cambioEn(linea(quincena)))
        // Con fechas ya se sabe: la quincena del 30 entra antes de pagar el 5.
        val conFechas = credito.copy(corte = 15, limite = 5)
        assertEquals(CambioDisponible(Dinero.pesos(12_400), Dinero.pesos(12_400)), conFechas.cambioEn(linea(quincena)))
        assertEquals(Dinero.pesos(8_900), conFechas.cambioEn(linea())?.despues)
    }

    // ---- Fechas y bancos ----

    @Test
    fun el_pago_propuesto_y_el_plazo_salen_del_calendario_de_la_tarjeta() {
        assertEquals(23, pagoPropuesto(3))
        assertEquals(30, pagoPropuesto(10))
        assertEquals(1, pagoPropuesto(11))
        assertEquals(21, pagoPropuesto(31))
        assertEquals(50, diasParaPagar(3, 23))
        assertEquals(60, diasParaPagar(5, 5))
        // Con menos de 5 días entre corte y pago, un mes corto los junta y el pago salta al siguiente: no pasa en una tarjeta real.
        for (corte in 1..31) for (limite in (1..31).filter { (it - corte).mod(31) >= 5 }) {
            // Comprar al día siguiente del corte de enero se paga en el límite del corte de febrero.
            val tarjeta = credito.comoTarjeta(corte, limite)
            val enero = CalendarioTarjeta.siguienteCorteDesde(tarjeta, LocalDate(2026, 1, 1))
            val siguiente = CalendarioTarjeta.siguienteCorteDesde(tarjeta, enero.plus(1, DateTimeUnit.DAY))
            val real = enero.daysUntil(CalendarioTarjeta.limiteParaCorte(tarjeta, siguiente))
            assertTrue("corte $corte, límite $limite: $real", kotlin.math.abs(real - diasParaPagar(corte, limite)) <= 3)
        }
    }

    @Test
    fun el_banco_se_reconoce_por_el_nombre_completo() {
        assertEquals("Nu", bancoDe("Nu crédito"))
        assertEquals("Banco Azteca", bancoDe("Banco Azteca"))
        assertNull(bancoDe("Nuestra casa"))
        assertEquals("Nu", BANCOS["638180012345678901".take(3)])
        assertTrue(BANCOS.keys.all { it.length == 3 })
    }

    // ---- Se lee en los dos temas ----

    private fun contraste(a: Color, b: Color): Double {
        val (claro, oscuro) = listOf(a.luminance(), b.luminance()).sortedDescending()
        return (claro + 0.05) / (oscuro + 0.05)
    }

    @Test
    fun el_texto_del_plastico_tiene_contraste_aa_tambien_en_una_zona_vacia() {
        val fondos = listOf(Papel to FondoPapel) + AcabadoTarjeta.entries.flatMap { listOf(TintaDeTarjeta to it.inicio, TintaDeTarjeta to it.fin) }
        for ((material, fondo) in fondos) {
            for (color in listOf(material.texto, material.secundario, material.error)) {
                assertTrue("$color sobre $fondo", contraste(color, fondo) >= 4.5)
            }
            assertTrue("vacía sobre $fondo", contraste(material.secundario, material.hueco.compositeOver(fondo)) >= 4.5)
        }
    }
}
