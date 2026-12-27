package io.github.joako601.finanzas.ui.componentes

import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import io.github.joako601.finanzas.core.domain.dinero.Dinero

/** Cómo se rellena una parte de un total: igual en la barra y en su renglón. */
internal class RellenoDeParte(val fondo: Color, val orilla: Color = fondo)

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
