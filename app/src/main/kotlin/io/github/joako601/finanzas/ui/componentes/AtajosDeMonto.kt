package io.github.joako601.finanzas.ui.componentes

import androidx.annotation.StringRes
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import io.github.joako601.finanzas.core.domain.dinero.Dinero
import io.github.joako601.finanzas.core.ui.toqueTactil

/** Un monto con nombre que se elige de un toque: "Mínimo", "Una quincena". */
internal class AtajoDeMonto(@StringRes val nombre: Int, val monto: Dinero)

/** Los montos que más se usan, uno junto a otro; el que coincide con [monto] va en tinta. */
@Composable
internal fun AtajosDeMonto(atajos: List<AtajoDeMonto>, monto: Dinero?, habilitados: Boolean, onElegir: (Dinero) -> Unit) {
    Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min).selectableGroup(), Arrangement.spacedBy(8.dp)) {
        atajos.forEach { atajo ->
            val activa = atajo.monto == monto
            val forma = MaterialTheme.shapes.small
            val interaccion = remember { MutableInteractionSource() }
            val borde = if (activa) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
            CompositionLocalProvider(LocalContentColor provides if (activa) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface) {
                Column(
                    Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .toqueTactil(interaccion)
                        .clip(forma)
                        .background(if (activa) MaterialTheme.colorScheme.primary else Color.Transparent)
                        .border(1.dp, borde, forma)
                        .selectable(activa, interaccion, indication = null, enabled = habilitados, role = Role.RadioButton) { onElegir(atajo.monto) }
                        .heightIn(min = 60.dp)
                        .padding(horizontal = 4.dp, vertical = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(2.dp, Alignment.CenterVertically),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Text(stringResource(atajo.nombre), style = MaterialTheme.typography.labelSmall, textAlign = TextAlign.Center)
                    TextoDiscreto(atajo.monto.enPantalla(), style = MaterialTheme.typography.titleSmall.copy(fontFeatureSettings = "tnum"), maxLines = 1)
                }
            }
        }
    }
}
