package io.github.joako601.finanzas.ui.cuentas

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import io.github.joako601.finanzas.R
import io.github.joako601.finanzas.core.domain.dinero.Dinero
import io.github.joako601.finanzas.ui.componentes.ErrorAlGuardar
import io.github.joako601.finanzas.ui.componentes.HojaFormulario
import io.github.joako601.finanzas.ui.componentes.OtraAccion
import io.github.joako601.finanzas.ui.componentes.TextoDiscreto
import io.github.joako601.finanzas.ui.componentes.cuerpoConCifras
import io.github.joako601.finanzas.ui.componentes.enPantalla

/** Cómo cambia el disponible al archivar una cuenta con dinero. */
internal class CambioAlArchivar(val antes: Dinero, val despues: Dinero)

/**
 * Confirmación de archivar una cuenta, una tarjeta, una persona o una categoría. No es borrar: los movimientos se
 * conservan; por eso el botón no va en rojo.
 */
@Composable
internal fun ConfirmarArchivar(
    nombre: String,
    ayuda: String,
    trabajando: Boolean,
    error: Boolean,
    onArchivar: () -> Unit,
    onCancelar: () -> Unit,
    cambio: CambioAlArchivar? = null,
) {
    HojaFormulario(
        titulo = stringResource(R.string.archivar_pregunta, nombre),
        textoAccion = stringResource(R.string.archivar),
        onAccion = onArchivar,
        onCerrar = onCancelar,
        trabajando = trabajando,
        detalle = { TextoDiscreto(ayuda, style = cuerpoConCifras, color = MaterialTheme.colorScheme.onSurfaceVariant) },
        otras = { Row { OtraAccion(R.string.cancelar, !trabajando, onCancelar) } },
    ) {
        if (cambio != null) {
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            Column(Modifier.semantics(mergeDescendants = true) {}, Arrangement.spacedBy(4.dp)) {
                Text(stringResource(R.string.archivar_disponible), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                    val estilo = MaterialTheme.typography.headlineSmall.copy(fontFeatureSettings = "tnum")
                    TextoDiscreto(cambio.antes.enPantalla(), style = estilo, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Icon(painterResource(R.drawable.ic_flecha_derecha), stringResource(R.string.archivar_a), tint = MaterialTheme.colorScheme.onSurfaceVariant)
                    TextoDiscreto(cambio.despues.enPantalla(), style = estilo)
                }
            }
        }
        ErrorAlGuardar(error)
    }
}
