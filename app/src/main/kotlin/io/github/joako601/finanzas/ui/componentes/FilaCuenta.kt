package io.github.joako601.finanzas.ui.componentes

import androidx.compose.ui.unit.Dp
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.selectable
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.compose.ui.res.stringResource
import io.github.joako601.finanzas.R
import io.github.joako601.finanzas.core.domain.dinero.Dinero

/** Con cuánto quedaría una cuenta que tiene [saldo] si [monto] sale de ella o le llega; en [alcance], lo que sí puede dar. */
@Composable
internal fun notaDeCuenta(saldo: Dinero, monto: Dinero?, sale: Boolean, alcance: Dinero = saldo): String = when {
    monto?.esPositivo != true -> stringResource(R.string.fijo_tiene, saldo.enPantalla())
    sale && alcance < monto -> stringResource(R.string.fijo_no_alcanza_tiene, alcance.enPantalla())
    else -> stringResource(R.string.pago_quedarian, (if (sale) saldo - monto else saldo + monto).enPantalla())
}

/** Una cuenta entre varias, con lo que tiene y cómo quedaría. */
@Composable
internal fun FilaCuenta(
    nombre: String,
    saldo: String,
    nota: String?,
    elegida: Boolean,
    habilitada: Boolean,
    /** 20 dentro de una tarjeta; 0 en una hoja, que ya trae el suyo. */
    margen: Dp = 20.dp,
    onElegir: () -> Unit,
) {
    Row(
        Modifier
            .fillMaxWidth()
            .selectable(elegida, enabled = habilitada, role = Role.RadioButton, onClick = onElegir)
            .heightIn(min = 64.dp)
            .padding(horizontal = margen, vertical = 8.dp),
        Arrangement.spacedBy(12.dp),
        Alignment.CenterVertically,
    ) {
        RadioButton(selected = elegida, onClick = null)
        Column(Modifier.weight(1f)) {
            Text(nombre, style = MaterialTheme.typography.titleMedium)
            if (nota != null) {
                TextoDiscreto(
                    nota,
                    style = MaterialTheme.typography.bodyMedium.copy(fontFeatureSettings = "tnum"),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        TextoDiscreto(saldo, style = MaterialTheme.typography.titleMedium)
    }
}
