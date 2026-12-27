package io.github.joako601.finanzas.ui.componentes

import androidx.compose.material3.AssistChip
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.res.stringResource
import io.github.joako601.finanzas.R
import io.github.joako601.finanzas.ui.formatoCorto
import kotlinx.datetime.LocalDate
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import io.github.joako601.finanzas.ui.formatoCercano

private const val MILIS_POR_DIA = 86_400_000L

/**
 * Chip que muestra una fecha y abre el calendario de Material al tocarlo.
 */
@Composable
fun SelectorFecha(
    fecha: LocalDate,
    onCambiar: (LocalDate) -> Unit,
    etiqueta: String? = null,
    habilitado: Boolean = true,
) {
    var mostrarCalendario by rememberSaveable { mutableStateOf(false) }

    AssistChip(
        onClick = { mostrarCalendario = true },
        enabled = habilitado,
        label = {
            Text(
                text = listOfNotNull(etiqueta, fecha.formatoCorto()).joinToString(": "),
                style = LocalTextStyle.current.copy(fontFeatureSettings = "tnum"),
            )
        },
    )

    if (mostrarCalendario) {
        DialogoCalendario(fecha, onElegir = onCambiar, onCerrar = { mostrarCalendario = false })
    }
}

/** La fecha de un registro como renglón de una hoja: "Fecha … Hoy, 24 dic". */
@Composable
internal fun RenglonFecha(fecha: LocalDate, hoy: LocalDate, habilitado: Boolean, onCambiar: (LocalDate) -> Unit) {
    var calendario by rememberSaveable { mutableStateOf(false) }
    val dia = fecha.formatoCercano(hoy)
    Row(
        Modifier.fillMaxWidth().clickable(habilitado, role = Role.Button) { calendario = true }.heightIn(min = 56.dp),
        Arrangement.spacedBy(12.dp),
        Alignment.CenterVertically,
    ) {
        Text(stringResource(R.string.fecha), style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
        Text(
            if (fecha == hoy) stringResource(R.string.pago_fecha_hoy, dia) else dia,
            style = MaterialTheme.typography.bodyMedium.copy(fontFeatureSettings = "tnum"),
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
    if (calendario) DialogoCalendario(fecha, onElegir = onCambiar, onCerrar = { calendario = false })
}

/** El calendario de Material en un diálogo. Trabaja en milisegundos UTC a medianoche. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun DialogoCalendario(fecha: LocalDate, onElegir: (LocalDate) -> Unit, onCerrar: () -> Unit) {
    val estadoCalendario = rememberDatePickerState(initialSelectedDateMillis = fecha.toEpochDays() * MILIS_POR_DIA)
    DatePickerDialog(
        onDismissRequest = onCerrar,
        confirmButton = {
            TextButton(onClick = {
                estadoCalendario.selectedDateMillis?.let { millis ->
                    onElegir(LocalDate.fromEpochDays(Math.floorDiv(millis, MILIS_POR_DIA)))
                }
                onCerrar()
            }) { Text(stringResource(R.string.aceptar)) }
        },
        dismissButton = {
            TextButton(onClick = onCerrar) { Text(stringResource(R.string.cancelar)) }
        },
    ) {
        DatePicker(state = estadoCalendario)
    }
}
