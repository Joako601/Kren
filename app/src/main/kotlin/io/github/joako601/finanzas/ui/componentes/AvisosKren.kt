package io.github.joako601.finanzas.ui.componentes

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Snackbar
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier

/** Los avisos con "Deshacer". Una pantalla completa es otra ventana y taparía los de abajo: enseña los mismos. */
@Composable
internal fun AvisosKren(avisos: SnackbarHostState, modifier: Modifier = Modifier) {
    SnackbarHost(avisos, modifier) { datos ->
        // Tinta sobre papel: el tema no define los colores inverse* y saldrían los morados de Material.
        Snackbar(
            datos,
            shape = MaterialTheme.shapes.medium,
            containerColor = MaterialTheme.colorScheme.onSurface,
            contentColor = MaterialTheme.colorScheme.surface,
            actionColor = MaterialTheme.colorScheme.surface,
        )
    }
}
