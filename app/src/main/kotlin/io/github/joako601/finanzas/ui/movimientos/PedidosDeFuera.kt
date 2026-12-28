package io.github.joako601.finanzas.ui.movimientos

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.joako601.finanzas.core.domain.recurrentes.fijoDelAviso
import io.github.joako601.finanzas.lectura.fecha
import io.github.joako601.finanzas.ui.recurrentes.RecurrentesViewModel
import io.github.joako601.finanzas.ui.tarjetas.PagoTarjetaViewModel
import io.github.joako601.finanzas.ui.tarjetas.ResumenTarjeta
import io.github.joako601.finanzas.ui.tarjetas.TarjetasViewModel
import io.github.joako601.finanzas.widget.Accesos
import io.github.joako601.finanzas.widget.Pedido
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.mapNotNull
import kotlinx.coroutines.withTimeoutOrNull

/** Lo que tarda de sobra una lectura de la base; pasado esto, lo pedido ya no existe. */
private const val ESPERA_MS = 3_000L

/**
 * Abre lo que se pidió desde un widget, un atajo del ícono o un aviso (D-034, D-046). Si la tarjeta, el
 * pago fijo o la compra ya no existe, se queda en Inicio. Una captura a medias no se pisa.
 */
@Composable
internal fun AtenderPedidos(
    movimientos: MovimientosViewModel,
    tarjetas: TarjetasViewModel,
    pagos: PagoTarjetaViewModel,
    fijos: RecurrentesViewModel,
    onVerProximos: () -> Unit,
) {
    val pedido by Accesos.pedido.collectAsStateWithLifecycle()
    val verProximos by rememberUpdatedState(onVerProximos)
    LaunchedEffect(pedido) {
        val (accion, id) = pedido ?: return@LaunchedEffect
        val inicio = movimientos.estado.first { !it.cargando }
        val libre = movimientos.captura.value == null
        when (accion) {
            Accesos.REGISTRAR, Accesos.DICTAR, Accesos.FOTO ->
                if (libre) movimientos.abrirCaptura(porVoz = accion == Accesos.DICTAR, porFoto = accion == Accesos.FOTO)
            Accesos.PROXIMOS -> verProximos()
            Accesos.VER_TARJETA -> tarjetas.buscar(id)?.let(tarjetas::abrirDetalle)
            Accesos.PAGAR_TARJETA -> tarjetas.buscar(id)?.let { tarjeta ->
                // El pago propone la cuenta según sus saldos: sin ellos saldría vacía.
                if (inicio.cuentasDeDinero.isNotEmpty()) withTimeoutOrNull(ESPERA_MS) { pagos.cuentasParaPagar.first { it.cuentas.isNotEmpty() } }
                pagos.abrir(tarjeta)
            }
            Accesos.REGISTRAR_FIJO ->
                fijos.estado.first { !it.cargando }.recurrentes.firstOrNull { it.recurrente.id?.valor == id }?.let(fijos::abrirRegistro)
            Accesos.REVISAR_COMPRA -> withTimeoutOrNull(ESPERA_MS) {
                movimientos.avisosPendientes.mapNotNull { lista -> lista.firstOrNull { it.id == id } }.first()
            }?.takeIf { libre }?.let { pendiente ->
                val recurrentes = fijos.estado.first { !it.cargando }.recurrentes.map { it.recurrente }
                movimientos.revisarAviso(pendiente, fijoDelAviso(pendiente.aviso, pendiente.fecha(), recurrentes))
            }
        }
        // Si mientras tanto llegó otro pedido, ese sigue esperando su turno.
        Accesos.pedido.compareAndSet(Pedido(accion, id), null)
    }
}

private suspend fun TarjetasViewModel.buscar(id: Long?): ResumenTarjeta? =
    estado.first { !it.cargando }.tarjetas.firstOrNull { it.tarjeta.id.valor == id }
