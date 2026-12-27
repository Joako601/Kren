package io.github.joako601.finanzas.ui.cuentas

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import io.github.joako601.finanzas.R
import io.github.joako601.finanzas.core.ui.llegaDelDedo
import io.github.joako601.finanzas.ui.componentes.ErrorAlGuardar

/**
 * Confirmación de archivar una cuenta, una tarjeta o una persona. No es borrar: los movimientos se conservan;
 * por eso el botón no va en rojo.
 */
@Composable
internal fun ConfirmarArchivar(
    nombre: String,
    ayuda: String,
    trabajando: Boolean,
    error: Boolean,
    onArchivar: () -> Unit,
    onCancelar: () -> Unit,
) {
    AlertDialog(
        modifier = Modifier.llegaDelDedo(),
        onDismissRequest = { if (!trabajando) onCancelar() },
        title = { Text(stringResource(R.string.archivar_pregunta, nombre)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(ayuda, style = MaterialTheme.typography.bodyMedium)
                ErrorAlGuardar(error)
            }
        },
        confirmButton = {
            TextButton(onClick = onArchivar, enabled = !trabajando) { Text(stringResource(R.string.archivar)) }
        },
        dismissButton = {
            TextButton(onClick = onCancelar, enabled = !trabajando) { Text(stringResource(R.string.cancelar)) }
        },
    )
}
