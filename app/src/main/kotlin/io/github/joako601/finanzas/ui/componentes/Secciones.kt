package io.github.joako601.finanzas.ui.componentes

import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import io.github.joako601.finanzas.R
import io.github.joako601.finanzas.core.domain.dinero.Dinero
import io.github.joako601.finanzas.ui.formatoCercano
import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.LocalDate
import kotlinx.datetime.minus

/** El cuerpo de 15 con cifras parejas: para un texto que trae un monto o una fecha. */
internal val cuerpoConCifras: TextStyle
    @Composable get() = MaterialTheme.typography.bodyMedium.copy(fontFeatureSettings = "tnum")

/** Lo principal de una tarjeta: qué es, cuánto y una frase que lo explica. TalkBack lo lee junto y al cambiar. */
@Composable
internal fun CifraConNota(titulo: String, monto: Dinero, nota: String, color: Color = Color.Unspecified, colorNota: Color = MaterialTheme.colorScheme.onSurfaceVariant) {
    Column(Modifier.semantics(mergeDescendants = true) { liveRegion = LiveRegionMode.Polite }, Arrangement.spacedBy(4.dp)) {
        Text(titulo, style = cuerpoConCifras, color = MaterialTheme.colorScheme.onSurfaceVariant)
        TextoMontoAnimado(monto, MaterialTheme.typography.displayLarge, color = color)
        TextoDiscreto(nota, style = cuerpoConCifras, color = colorNota)
    }
}

/** "Tus topes … Agregar"; sin [onAccion] solo el título. */
@Composable
internal fun TituloConAccion(titulo: String, @StringRes accion: Int = R.string.agregar_recurrente, onAccion: (() -> Unit)?) {
    Row(Modifier.fillMaxWidth().padding(start = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        TituloSeccion(titulo, Modifier.weight(1f).padding(vertical = if (onAccion == null) 12.dp else 0.dp))
        if (onAccion != null) TextButton(onAccion) { Text(stringResource(accion)) }
    }
}

@Composable
internal fun SeparadorDeFila(inicio: Dp = 72.dp) =
    HorizontalDivider(Modifier.padding(start = inicio, end = 16.dp), color = MaterialTheme.colorScheme.outlineVariant)

/** Ícono, nombre y una nota; toda la fila se toca. A la derecha, una flecha o lo que diga [derecha]. */
@Composable
internal fun FilaConIcono(
    @DrawableRes icono: Int,
    nombre: String,
    nota: String,
    margen: Dp = 16.dp,
    derecha: @Composable () -> Unit = {
        Icon(painterResource(R.drawable.ic_flecha_derecha), null, Modifier.size(20.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
    },
    onElegir: () -> Unit,
) {
    Row(
        Modifier.fillMaxWidth().clickable(role = Role.Button, onClick = onElegir).padding(horizontal = margen, vertical = 12.dp),
        Arrangement.spacedBy(16.dp),
        Alignment.CenterVertically,
    ) {
        IconoEnCirculo(icono)
        Column(Modifier.weight(1f), Arrangement.spacedBy(2.dp)) {
            Text(nombre, style = MaterialTheme.typography.titleMedium)
            TextoDiscreto(nota, style = cuerpoConCifras, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        derecha()
    }
}

/** "Hoy", "Ayer" o "22 dic". */
@Composable
internal fun diaDe(fecha: LocalDate, hoy: LocalDate): String = when (fecha) {
    hoy -> stringResource(R.string.hoy)
    hoy.minus(1, DateTimeUnit.DAY) -> stringResource(R.string.ayer)
    else -> fecha.formatoCercano(hoy)
}

/** "hoy" o "el 3 nov", para decir desde cuándo. */
@Composable
internal fun enFrase(fecha: LocalDate, hoy: LocalDate): String =
    if (fecha == hoy) stringResource(R.string.persona_hoy) else stringResource(R.string.persona_el_dia, fecha.formatoCercano(hoy))
