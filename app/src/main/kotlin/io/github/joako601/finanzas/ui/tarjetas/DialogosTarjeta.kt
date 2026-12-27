package io.github.joako601.finanzas.ui.tarjetas

import io.github.joako601.finanzas.ui.componentes.TextoDiscreto
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import io.github.joako601.finanzas.R
import io.github.joako601.finanzas.core.domain.tarjetas.ErrorEstadoDeCuenta
import io.github.joako601.finanzas.ui.componentes.HojaFormulario
import io.github.joako601.finanzas.ui.componentes.Campo
import io.github.joako601.finanzas.ui.componentes.ErrorAlGuardar
import io.github.joako601.finanzas.ui.componentes.SelectorFecha
import io.github.joako601.finanzas.ui.componentes.TECLADO_MONTO
import io.github.joako601.finanzas.ui.componentes.limpiarMonto
import io.github.joako601.finanzas.ui.formatoCorto
import io.github.joako601.finanzas.ui.componentes.DialogoConfirmarEliminar

/** Captura de los datos impresos en el estado de cuenta (D-011). */
@Composable
fun DialogoEstadoDeCuenta(
    captura: CapturaEstadoDeCuenta,
    onEditar: (CapturaEstadoDeCuenta.() -> CapturaEstadoDeCuenta) -> Unit,
    onGuardar: () -> Unit,
    onCerrar: () -> Unit,
    onPedirEliminar: () -> Unit = {},
    onCancelarEliminar: () -> Unit = {},
    onEliminar: () -> Unit = {},
) {
    val corteOriginal = captura.fechaCorteOriginal
    if (corteOriginal != null && captura.confirmandoEliminar) {
        DialogoConfirmarEliminar(
            titulo = stringResource(R.string.eliminar_estado_pregunta, corteOriginal.formatoCorto()),
            texto = stringResource(R.string.eliminar_estado_ayuda),
            onConfirmar = onEliminar,
            onCancelar = onCancelarEliminar,
            trabajando = captura.guardando,
            errorAlGuardar = captura.errorAlGuardar,
        )
        return
    }
    HojaFormulario(
        titulo = stringResource(R.string.capturar_estado_titulo, captura.tarjeta.cuenta.nombre),
        textoAccion = stringResource(R.string.guardar),
        onAccion = onGuardar,
        onCerrar = onCerrar,
        trabajando = captura.guardando,
    ) {
        Text(stringResource(R.string.ayuda_estado_de_cuenta), style = MaterialTheme.typography.bodySmall)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            SelectorFecha(
                fecha = captura.fechaCorte,
                onCambiar = { f -> onEditar { copy(fechaCorte = f) } },
                etiqueta = stringResource(R.string.fecha_de_corte),
            )
            SelectorFecha(
                fecha = captura.fechaLimite,
                onCambiar = { f -> onEditar { copy(fechaLimite = f) } },
                etiqueta = stringResource(R.string.fecha_limite),
            )
        }
        if (ErrorEstadoDeCuenta.LIMITE_NO_POSTERIOR_AL_CORTE in captura.errores) {
            Text(stringResource(R.string.error_limite_antes_del_corte), color = MaterialTheme.colorScheme.error)
        }
        Campo(
            valor = captura.pagoSinIntereses,
            onCambio = { v -> onEditar { copy(pagoSinIntereses = limpiarMonto(v)) } },
            etiqueta = stringResource(R.string.pago_sin_intereses),
            prefijo = "$",
            error = if (ErrorEstadoDeCuenta.PAGO_SIN_INTERESES_INVALIDO in captura.errores) {
                stringResource(R.string.error_pago_invalido)
            } else {
                null
            },
            teclado = TECLADO_MONTO,
        )
        Campo(
            valor = captura.pagoMinimo,
            onCambio = { v -> onEditar { copy(pagoMinimo = limpiarMonto(v)) } },
            etiqueta = stringResource(R.string.pago_minimo),
            prefijo = "$",
            error = when {
                ErrorEstadoDeCuenta.PAGO_MINIMO_INVALIDO in captura.errores ->
                    stringResource(R.string.error_pago_invalido)
                ErrorEstadoDeCuenta.MINIMO_MAYOR_A_SIN_INTERESES in captura.errores ->
                    stringResource(R.string.error_minimo_mayor_sin_intereses)
                else -> null
            },
            teclado = TECLADO_MONTO.copy(imeAction = ImeAction.Done),
        )
        if (corteOriginal != null) {
            TextButton(
                onClick = onPedirEliminar,
                enabled = !captura.guardando,
                modifier = Modifier.heightIn(min = 48.dp),
            ) { Text(stringResource(R.string.eliminar_estado), color = MaterialTheme.colorScheme.error) }
        }
        ErrorAlGuardar(captura.errorAlGuardar)
    }
}

@Composable
internal fun FilaDatoDetalle(
    etiqueta: String,
    valor: String,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        TextoDiscreto(
            text = etiqueta,
            style = MaterialTheme.typography.bodyMedium.copy(fontFeatureSettings = "tnum"),
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            // Una etiqueta larga baja de renglón en vez de aplastar el monto.
            modifier = Modifier.weight(1f).padding(end = 12.dp),
        )
        TextoDiscreto(
            text = valor,
            style = MaterialTheme.typography.titleSmall.copy(
                fontFeatureSettings = "tnum",
            ),
            color = MaterialTheme.colorScheme.onSurface,
        )
    }
}
