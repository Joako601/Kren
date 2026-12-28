package io.github.joako601.finanzas.lectura

import io.github.joako601.finanzas.core.domain.aviso.AvisoBancario
import io.github.joako601.finanzas.core.domain.aviso.AvisoPendiente
import io.github.joako601.finanzas.core.domain.aviso.RepositorioAvisos
import io.github.joako601.finanzas.core.domain.libro.ClaseRegistro
import io.github.joako601.finanzas.core.domain.libro.Cuenta
import io.github.joako601.finanzas.core.domain.libro.CuentaId
import io.github.joako601.finanzas.core.domain.libro.RepositorioLibro
import io.github.joako601.finanzas.core.domain.libro.ResultadoRegistro
import io.github.joako601.finanzas.core.domain.libro.ServicioLibro
import io.github.joako601.finanzas.core.domain.libro.TipoCuenta
import io.github.joako601.finanzas.core.domain.recurrentes.Recurrente
import io.github.joako601.finanzas.core.domain.recurrentes.RepositorioRecurrentes
import io.github.joako601.finanzas.core.domain.recurrentes.fijoDelAviso
import io.github.joako601.finanzas.core.domain.voz.interpretarMovimiento
import io.github.joako601.finanzas.ui.componentes.textoEditable
import io.github.joako601.finanzas.ui.dictado.PalabrasDictado
import kotlinx.coroutines.flow.first
import kotlinx.datetime.LocalDate
import kotlinx.datetime.toKotlinLocalDate

/** Lo que se le pide a Android para preguntar por una compra. */
interface SalidaDeCompras {
    fun preguntarCompra(sugerencia: SugerenciaDeCompra)

    /** No se pudo guardar desde el aviso: la misma compra, para abrirla y corregirla. */
    fun compraSinGuardar(id: Long)

    fun quitarCompra(id: Long)
}

/** Lo que se adivinó de una compra que avisó el banco. */
data class SugerenciaDeCompra(val pendiente: AvisoPendiente, val cuenta: Cuenta?, val categoria: Cuenta?, val fijo: Recurrente?) {
    /**
     * Solo si no falta nada por elegir. Un pago fijo se confirma en la app: además de guardarse,
     * pasa a su siguiente fecha.
     */
    val sePuedeGuardar: Boolean get() = cuenta != null && categoria != null && fijo == null
}

/**
 * Pregunta en una notificación por cada compra que avisa el banco y la guarda desde ahí (D-046).
 * Nada llega al libro sin que el usuario toque "Sí, guardar", y se guarda en la cuenta y la categoría
 * que decía el aviso, aunque lo aprendido haya cambiado mientras tanto.
 */
class AvisosDeCompra(
    private val libro: RepositorioLibro,
    private val servicio: ServicioLibro,
    private val pendientes: RepositorioAvisos,
    private val recurrentes: RepositorioRecurrentes,
    private val cuentasPorBanco: CuentasPorBanco,
    private val palabras: PalabrasDictado,
    private val salida: SalidaDeCompras,
) {
    suspend fun preguntar(id: Long) {
        val pendiente = buscar(id) ?: return
        val aviso = pendiente.aviso
        val activas = libro.observarCuentas().first().filterNot { it.archivada }
        val esGasto = aviso.clase == ClaseRegistro.GASTO
        val categorias = activas.filter { it.tipo == if (esGasto) TipoCuenta.GASTO else TipoCuenta.INGRESO }
        val categoria = categoriaDelAviso(aviso, categorias, palabras)
        val aprendida = cuentasPorBanco.de(pendiente.paquete)
        salida.preguntarCompra(
            SugerenciaDeCompra(
                pendiente = pendiente,
                // Un ingreso no llega a una tarjeta.
                cuenta = activas.firstOrNull { it.id == aprendida && (it.tipo == TipoCuenta.ACTIVO || esGasto && it.tipo == TipoCuenta.PASIVO) },
                categoria = categorias.firstOrNull { it.id == categoria },
                fijo = fijoDelAviso(aviso, pendiente.fecha(), recurrentes.observarRecurrentes().first()),
            ),
        )
    }

    suspend fun guardar(id: Long, cuenta: CuentaId, categoria: CuentaId) {
        val pendiente = buscar(id) ?: return salida.quitarCompra(id)
        val activas = libro.observarCuentas().first().filterNot { it.archivada }
        val resultado = servicio.guardarCaptura(
            clase = pendiente.aviso.clase,
            montoTexto = pendiente.aviso.monto.textoEditable(),
            cuenta = activas.firstOrNull { it.id == cuenta },
            categoria = activas.firstOrNull { it.id == categoria },
            fecha = pendiente.fecha(),
            nota = pendiente.aviso.detalle.orEmpty(),
        ) { pendientes.atender(id) }
        if (resultado is ResultadoRegistro.Invalido) salida.compraSinGuardar(id)
    }

    suspend fun descartar(id: Long) {
        pendientes.quitar(id)
    }

    private suspend fun buscar(id: Long) = pendientes.observarPendientes().first().firstOrNull { it.id == id }
}

/**
 * Quita el aviso en la misma transacción que guarda su movimiento. Si ya no estaba, se guardó por otro
 * lado (la hoja abierta y el aviso a la vez) y la transacción se deshace para no registrarlo dos veces.
 */
internal suspend fun RepositorioAvisos.atender(id: Long) = check(quitar(id)) { "El aviso $id ya se había atendido" }

/** La categoría que parece por el comercio, con las palabras del dictado. */
internal fun categoriaDelAviso(aviso: AvisoBancario, categorias: List<Cuenta>, palabras: PalabrasDictado): CuentaId? =
    aviso.detalle?.let { detalle ->
        interpretarMovimiento(detalle, categorias, emptyList(), categorias.associate { it.id to palabras.de(it.nombre) }).categoriaId
    }

/** El día que trae el texto del aviso o, si no trae, el día local en que llegó. */
internal fun AvisoPendiente.fecha(): LocalDate = aviso.fecha?.date
    ?: java.time.Instant.ofEpochMilli(recibidoMillis).atZone(java.time.ZoneId.systemDefault()).toLocalDate().toKotlinLocalDate()
