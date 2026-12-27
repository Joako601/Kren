package io.github.joako601.finanzas.ui.componentes

import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import io.github.joako601.finanzas.core.domain.dinero.Dinero

/** Cómo se rellena una parte de un total: igual en la barra y en su renglón. */
internal class RellenoDeParte(val fondo: Color, val orilla: Color = fondo)

/** La misma barra, pero cada parte se toca para verla sola; [nombres] es lo que lee TalkBack. */
@Composable
internal fun BarraDePartesQueSeToca(partes: List<Dinero>, nombres: List<String>, elegida: Int?, onTocar: (Int) -> Unit) {
    // Más ancho que en la que solo se ve: una parte muy chica no se podría tocar.
    val minimo = partes.sumOf { it.centavos } * 0.08f
    val colores = MaterialTheme.colorScheme
    val tonos = listOf(colores.onSurface, colores.onSurfaceVariant, colores.onSurfaceVariant.copy(alpha = 0.5f).compositeOver(colores.surfaceContainerLowest))
    Row(Modifier.fillMaxWidth().selectableGroup(), Arrangement.spacedBy(4.dp)) {
        partes.forEachIndexed { indice, monto ->
            val tono by animateColorAsState(
                when (elegida) {
                    null -> tonos[indice % tonos.size]
                    indice -> colores.onSurface
                    else -> colores.secondaryContainer
                },
                label = "parte",
            )
            Box(
                Modifier
                    .weight(maxOf(monto.centavos.toFloat(), minimo))
                    .height(48.dp)
                    .selectable(elegida == indice, remember { MutableInteractionSource() }, indication = null, role = Role.Button) { onTocar(indice) }
                    .semantics { contentDescription = nombres[indice] },
                Alignment.Center,
            ) { Muestra(RellenoDeParte(tono), Modifier.fillMaxWidth().height(14.dp)) }
        }
    }
}

/** Un total en una sola barra, repartido en partes. */
@Composable
internal fun BarraDePartes(partes: List<Pair<RellenoDeParte, Dinero>>) {
    // Con menos de 2 % una parte no se vería.
    val minimo = partes.sumOf { it.second.centavos } * 0.02f
    Row(Modifier.fillMaxWidth().padding(vertical = 4.dp).height(14.dp), Arrangement.spacedBy(4.dp)) {
        partes.forEach { (relleno, monto) -> Muestra(relleno, Modifier.weight(maxOf(monto.centavos.toFloat(), minimo)).fillMaxHeight()) }
    }
}

@Composable
internal fun RenglonDeParte(relleno: RellenoDeParte, nombre: String, detalle: String, monto: Dinero) {
    Row(
        Modifier.fillMaxWidth().heightIn(min = 60.dp).padding(vertical = 8.dp).semantics(mergeDescendants = true) {},
        Arrangement.spacedBy(12.dp),
        Alignment.CenterVertically,
    ) {
        Muestra(relleno, Modifier.size(12.dp))
        Column(Modifier.weight(1f)) {
            Text(nombre, style = MaterialTheme.typography.titleMedium)
            Text(
                detalle,
                style = MaterialTheme.typography.bodyMedium.copy(fontFeatureSettings = "tnum"),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        TextoDiscreto(monto.enPantalla(), style = MaterialTheme.typography.titleMedium)
    }
}

@Composable
private fun Muestra(relleno: RellenoDeParte, modifier: Modifier) {
    val forma = RoundedCornerShape(4.dp)
    Box(modifier.background(relleno.fondo, forma).border(1.5.dp, relleno.orilla, forma))
}
