package io.github.joako601.finanzas.ui.movimientos

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.joako601.finanzas.ui.cuentas.CuentasViewModel
import io.github.joako601.finanzas.core.domain.disponible.LineaDeTiempo
import io.github.joako601.finanzas.core.domain.libro.MovimientoId
import io.github.joako601.finanzas.ui.componentes.LocalDineroEnCamino
import io.github.joako601.finanzas.ui.disponible.AccionesLineaDeTiempo
import io.github.joako601.finanzas.ui.disponible.EstadoLineaDeTiempo
import io.github.joako601.finanzas.ui.disponible.HojaLineaDeTiempo
import io.github.joako601.finanzas.ui.recurrentes.AccionesRegistroRecurrente
import io.github.joako601.finanzas.ui.recurrentes.DialogoNuevoRecurrente
import io.github.joako601.finanzas.ui.recurrentes.DialogoRegistroRecurrente
import io.github.joako601.finanzas.ui.recurrentes.RecurrentesViewModel
import io.github.joako601.finanzas.ui.tarjetas.AccionesPago
import io.github.joako601.finanzas.ui.tarjetas.EstadoTarjetas
import io.github.joako601.finanzas.ui.tarjetas.PagoTarjetaViewModel
import io.github.joako601.finanzas.ui.tarjetas.PantallaPago

/**
 * La hoja de la línea de tiempo y lo que se abre desde ella: pagos fijos y pago de tarjeta.
 * Inicio y Análisis usan este mismo; quien lo llama pone después [DialogoDeCuenta], que se abre
 * encima con "+ Agregar cuenta".
 */
@Composable
internal fun DialogosDePagos(
    /** `null` = la hoja está cerrada. */
    linea: EstadoLineaDeTiempo?,
    onCerrarLinea: () -> Unit,
    recurrentesViewModel: RecurrentesViewModel,
    pagoViewModel: PagoTarjetaViewModel,
    cuentasViewModel: CuentasViewModel,
    estadoTarjetas: EstadoTarjetas,
    /** La línea de tiempo de siempre, para decir cómo queda el disponible al pagar. */
    disponible: LineaDeTiempo?,
    /** Solo se ofrece al corregir un pago ya guardado. */
    onEliminarPago: (MovimientoId) -> Unit = {},
) {
    val recurrentes by recurrentesViewModel.estado.collectAsStateWithLifecycle()
    val nuevoRecurrente by recurrentesViewModel.nuevo.collectAsStateWithLifecycle()
    val registroRecurrente by recurrentesViewModel.registro.collectAsStateWithLifecycle()
    val pago by pagoViewModel.pago.collectAsStateWithLifecycle()
    val cuentasParaPagar by pagoViewModel.cuentasParaPagar.collectAsStateWithLifecycle()
    val camino = LocalDineroEnCamino.current

    if (linea != null) {
        // Al tocar algo se cierra la hoja y se abre el diálogo que corresponde.
        HojaLineaDeTiempo(
            estado = linea,
            acciones = AccionesLineaDeTiempo(
                tocarFijo = { id ->
                    // Se abre desde la hoja y no desde su fila: la píldora no puede nacer de ahí.
                    camino.filaTocada = null
                    recurrentes.recurrentes.firstOrNull { it.recurrente.id == id }?.let {
                        onCerrarLinea()
                        recurrentesViewModel.abrirRegistro(it)
                    }
                },
                tocarTarjeta = { id, monto ->
                    estadoTarjetas.tarjetas.firstOrNull { it.tarjeta.id == id }?.let {
                        onCerrarLinea()
                        pagoViewModel.abrir(it, monto)
                    }
                },
                agregarFijo = {
                    onCerrarLinea()
                    recurrentesViewModel.abrirNuevo()
                },
                cerrar = onCerrarLinea,
            ),
        )
    }

    nuevoRecurrente?.let { actual ->
        DialogoNuevoRecurrente(
            nuevo = actual,
            categorias = recurrentes.categoriasDe(actual.clase),
            cuentas = recurrentes.cuentasPara(actual.clase),
            onEditar = recurrentesViewModel::editarNuevo,
            onGuardar = recurrentesViewModel::guardarNuevo,
            onCerrar = recurrentesViewModel::cerrarNuevo,
        )
    }

    registroRecurrente?.let { actual ->
        DialogoRegistroRecurrente(
            registro = actual,
            cuentas = recurrentes.cuentasPara(actual.resumen.recurrente.clase),
            acciones = AccionesRegistroRecurrente(
                editar = recurrentesViewModel::editarRegistro,
                registrar = {
                    camino.fijoEnPago = actual.resumen.recurrente.id
                    recurrentesViewModel.guardarRegistro()
                },
                omitir = {
                    camino.fijoEnPago = null
                    recurrentesViewModel.omitir()
                },
                eliminar = recurrentesViewModel::eliminar,
                cerrar = {
                    camino.fijoEnPago = null
                    recurrentesViewModel.cerrarRegistro()
                },
                // Cambiarle la fecha no es pagarlo: no se tacha.
                editarSerie = {
                    camino.fijoEnPago = null
                    recurrentesViewModel.abrirEdicionDesdeRegistro()
                },
                pedirEliminar = recurrentesViewModel::pedirConfirmarEliminar,
                cancelarEliminar = recurrentesViewModel::cancelarConfirmarEliminar,
                agregarCuenta = cuentasViewModel::abrirNuevaCuenta,
            ),
        )
    }

    pago?.let { actual ->
        PantallaPago(
            pago = actual,
            cuentas = cuentasParaPagar,
            linea = disponible,
            acciones = AccionesPago(
                editar = pagoViewModel::editar,
                guardar = pagoViewModel::guardar,
                cerrar = pagoViewModel::cerrar,
                agregarCuenta = cuentasViewModel::abrirNuevaCuenta,
                eliminar = actual.editando?.let { id -> { onEliminarPago(id) } },
            ),
        )
    }
}
