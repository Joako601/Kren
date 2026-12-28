package io.github.joako601.finanzas.lectura

import io.github.joako601.finanzas.core.domain.aviso.AvisoBancario
import io.github.joako601.finanzas.core.domain.aviso.AvisoPendiente
import io.github.joako601.finanzas.core.domain.aviso.LectorAvisos
import io.github.joako601.finanzas.core.domain.dinero.Dinero
import io.github.joako601.finanzas.core.domain.libro.ClaseRegistro
import io.github.joako601.finanzas.core.domain.libro.ServicioLibro
import io.github.joako601.finanzas.core.domain.recurrentes.Periodicidad
import io.github.joako601.finanzas.core.domain.recurrentes.Recurrente
import io.github.joako601.finanzas.core.domain.recurrentes.RecurrenteId
import io.github.joako601.finanzas.ui.recurrentes.RecurrentesFalso
import io.github.joako601.finanzas.ui.dictado.PalabrasDictado
import io.github.joako601.finanzas.ui.movimientos.AvisosEnMemoria
import io.github.joako601.finanzas.ui.movimientos.DePrueba
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import kotlinx.datetime.LocalDateTime
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AvisosDeCompraTest {

    private val libro = DePrueba.libro()
    private val cuentas = CuentasPorBanco.EnMemoria()
    private val fijos = RecurrentesFalso(emptyList())
    private val salida = SalidaFalsa()

    private fun compra(comercio: String?, pesos: Long = 238) = AvisoPendiente(
        id = 7,
        paquete = LectorAvisos.PAQUETE_NU,
        aviso = AvisoBancario(ClaseRegistro.GASTO, Dinero.pesos(pesos), comercio, LocalDateTime(2026, 11, 19, 9, 0), verificado = true),
        recibidoMillis = 0,
    )

    private val pendientes = AvisosEnMemoria(listOf(compra("SUPER LA ESQUINA")))

    private fun avisos(repositorio: AvisosEnMemoria = pendientes) =
        AvisosDeCompra(libro, ServicioLibro(libro), repositorio, fijos, cuentas, PalabrasDictado.EnMemoria(), salida)

    @Test
    fun con_cuenta_aprendida_y_categoria_conocida_se_puede_guardar() = runTest {
        cuentas.guardar(LectorAvisos.PAQUETE_NU, DePrueba.debito.id)
        avisos().preguntar(7)
        val pregunta = salida.preguntas.single()
        assertEquals(DePrueba.debito, pregunta.cuenta)
        assertEquals(DePrueba.super_, pregunta.categoria)
        assertTrue(pregunta.sePuedeGuardar)
    }

    @Test
    fun si_falta_la_cuenta_o_la_categoria_solo_se_revisa() = runTest {
        avisos().preguntar(7)
        assertNull(salida.preguntas.single().cuenta)
        assertFalse(salida.preguntas.single().sePuedeGuardar)

        cuentas.guardar(LectorAvisos.PAQUETE_NU, DePrueba.debito.id)
        avisos(AvisosEnMemoria(listOf(compra("XYZ")))).preguntar(7)
        assertNull(salida.preguntas.last().categoria)
        assertFalse(salida.preguntas.last().sePuedeGuardar)
    }

    @Test
    fun un_pago_fijo_se_confirma_en_la_app() = runTest {
        cuentas.guardar(LectorAvisos.PAQUETE_NU, DePrueba.debito.id)
        fijos.lista.value = listOf(
            Recurrente(
                RecurrenteId(1), "Despensa", ClaseRegistro.GASTO, Dinero.pesos(238), DePrueba.super_.id, Periodicidad.MENSUAL, DePrueba.hoy, DePrueba.hoy,
            ),
        )
        avisos().preguntar(7)
        assertEquals("Despensa", salida.preguntas.single().fijo?.nombre)
        assertFalse(salida.preguntas.single().sePuedeGuardar)
    }

    @Test
    fun guardar_registra_una_sola_vez_y_quita_el_aviso() = runTest {
        avisos().guardar(7, DePrueba.debito.id, DePrueba.super_.id)
        avisos().guardar(7, DePrueba.debito.id, DePrueba.super_.id)
        val movimiento = libro.observarMovimientos().first().single()
        assertEquals("SUPER LA ESQUINA", movimiento.descripcion)
        assertEquals(DePrueba.hoy, movimiento.fecha)
        assertTrue(pendientes.observarPendientes().first().isEmpty())
        assertTrue(salida.sinGuardar.isEmpty())
    }

    @Test
    fun si_no_alcanza_no_guarda_y_la_deja_para_revisar() = runTest {
        val cara = AvisosEnMemoria(listOf(compra("SUPER LA ESQUINA", pesos = 50_000)))
        avisos(cara).guardar(7, DePrueba.debito.id, DePrueba.super_.id)
        assertTrue(libro.observarMovimientos().first().isEmpty())
        assertEquals(1, cara.observarPendientes().first().size)
        assertEquals(listOf(7L), salida.sinGuardar)
    }

    @Test
    fun decir_que_no_la_descarta_sin_registrar() = runTest {
        avisos().descartar(7)
        assertTrue(pendientes.observarPendientes().first().isEmpty())
        assertTrue(libro.observarMovimientos().first().isEmpty())
    }

    private class SalidaFalsa : SalidaDeCompras {
        val preguntas = mutableListOf<SugerenciaDeCompra>()
        val sinGuardar = mutableListOf<Long>()
        override fun preguntarCompra(sugerencia: SugerenciaDeCompra) {
            preguntas += sugerencia
        }
        override fun compraSinGuardar(id: Long) {
            sinGuardar += id
        }
        override fun quitarCompra(id: Long) = Unit
    }
}
