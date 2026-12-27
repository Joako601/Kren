package io.github.joako601.finanzas.ui.personas

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import io.github.joako601.finanzas.R
import io.github.joako601.finanzas.core.domain.libro.CuentaId
import io.github.joako601.finanzas.core.domain.libro.TotalConPersonas
import io.github.joako601.finanzas.core.domain.libro.totalConPersonas
import io.github.joako601.finanzas.ui.componentes.TarjetaKren
import io.github.joako601.finanzas.ui.componentes.TextoDiscreto
import io.github.joako601.finanzas.ui.componentes.TituloSeccion
import io.github.joako601.finanzas.ui.componentes.enPantalla
import io.github.joako601.finanzas.ui.formatoCercano
import io.github.joako601.finanzas.ui.tema.TemaKren
import kotlinx.datetime.LocalDate

/** Lo que se puede hacer con "Me deben / Debo" desde Inicio. */
class AccionesPersonas(
    val agregar: () -> Unit = {},
    val abrir: (CuentaId) -> Unit = {},
)

/** Con quién hay préstamos, cuánto y desde cuándo. Los montos van sin signo ni color: no son gasto ni ingreso. */
@Composable
internal fun SeccionPersonas(personas: List<Persona>, hoy: LocalDate, acciones: AccionesPersonas) {
    Column(
        modifier = Modifier.fillMaxWidth().padding(start = 20.dp, end = 20.dp, top = 16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Row(Modifier.fillMaxWidth().padding(start = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            TituloSeccion(stringResource(R.string.personas_titulo), Modifier.weight(1f))
            TextButton(onClick = acciones.agregar) { Text(stringResource(R.string.agregar_recurrente)) }
        }
        TarjetaKren(Modifier.fillMaxWidth()) {
            totalConPersonas(personas.map { it.saldo })?.let { total ->
                TextoDiscreto(
                    textoDe(total),
                    Modifier.padding(start = 16.dp, top = 16.dp, end = 16.dp, bottom = 4.dp),
                    MaterialTheme.colorScheme.onSurfaceVariant,
                    MaterialTheme.typography.bodyMedium.copy(fontFeatureSettings = "tnum"),
                )
            }
            personas.forEachIndexed { indice, persona ->
                if (indice > 0) HorizontalDivider(Modifier.padding(start = 72.dp, end = 16.dp), color = MaterialTheme.colorScheme.outlineVariant)
                FilaPersona(persona, hoy, onAbrir = { acciones.abrir(persona.cuenta.id) })
            }
        }
    }
}

@Composable
private fun textoDe(total: TotalConPersonas): String = when {
    total.debes.esCero -> stringResource(R.string.persona_te_deben, total.teDeben.enPantalla())
    total.teDeben.esCero -> stringResource(R.string.persona_debes, total.debes.enPantalla())
    else -> stringResource(R.string.persona_te_deben_y_debes, total.teDeben.enPantalla(), total.debes.enPantalla())
}

@Composable
private fun FilaPersona(persona: Persona, hoy: LocalDate, onAbrir: () -> Unit) {
    val saldo = persona.saldo
    val desde = persona.trato.desde
    ListItem(
        modifier = Modifier.clickable(onClick = onAbrir),
        colors = ListItemDefaults.colors(containerColor = Color.Transparent),
        leadingContent = { InicialesEnCirculo(persona.cuenta.nombre) },
        headlineContent = { Text(persona.cuenta.nombre, style = MaterialTheme.typography.titleMedium) },
        supportingContent = {
            Text(
                when {
                    saldo.esCero || desde == null -> stringResource(R.string.a_mano)
                    saldo.esPositivo -> stringResource(R.string.persona_te_debe_desde, enFrase(desde, hoy))
                    else -> stringResource(R.string.persona_le_debes_desde, enFrase(desde, hoy))
                },
                style = MaterialTheme.typography.bodyMedium.copy(fontFeatureSettings = "tnum"),
            )
        },
        // Un $0.00 repetiría "Están a mano".
        trailingContent = if (saldo.esCero) null else {
            { TextoDiscreto(saldo.absoluto().enPantalla(), style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface) }
        },
    )
}

/** "hoy" o "el 3 nov", para decir desde cuándo. */
@Composable
internal fun enFrase(fecha: LocalDate, hoy: LocalDate): String =
    if (fecha == hoy) stringResource(R.string.persona_hoy) else stringResource(R.string.persona_el_dia, fecha.formatoCercano(hoy))

/** Las iniciales de sus dos primeros nombres; "?" mientras no hay ninguno. */
internal fun iniciales(nombre: String): String =
    nombre.split(' ').filter { it.isNotBlank() }.take(2).joinToString("") { it.substring(0, it.offsetByCodePoints(0, 1)).uppercase() }.ifEmpty { "?" }

@Composable
internal fun InicialesEnCirculo(nombre: String, tamano: Dp = 40.dp) {
    Box(Modifier.size(tamano).clip(CircleShape).background(TemaKren.colores.fondoIcono), contentAlignment = Alignment.Center) {
        // Decorativo: el nombre completo está al lado.
        Text(iniciales(nombre), Modifier.clearAndSetSemantics {}, color = TemaKren.colores.icono, maxLines = 1, style = MaterialTheme.typography.titleSmall)
    }
}
