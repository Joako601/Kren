package io.github.joako601.finanzas.ui.perfil

import android.appwidget.AppWidgetManager
import android.content.ComponentName
import androidx.compose.material3.HorizontalDivider
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.style.TextOverflow
import io.github.joako601.finanzas.KrenApp
import io.github.joako601.finanzas.core.ui.BotonSecundario
import io.github.joako601.finanzas.ui.componentes.TextoDiscreto
import io.github.joako601.finanzas.ui.intentar
import io.github.joako601.finanzas.widget.WidgetDisponible
import io.github.joako601.finanzas.widget.paraWidget
import androidx.compose.material3.Icon
import androidx.compose.ui.res.colorResource
import androidx.compose.ui.res.painterResource
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.selectable
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.joako601.finanzas.R
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.SolidColor
import io.github.joako601.finanzas.ui.tema.EsquemaClaro
import io.github.joako601.finanzas.ui.tema.EsquemaOscuro
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.border

/** Tema de la app (se aplica al instante), qué secciones se ven en Inicio y el widget. */
@Composable
internal fun ContenidoApariencia() {
    val contexto = LocalContext.current
    val preferencias = remember { PreferenciasApp(contexto) }
    val tema by PreferenciasApp.tema.collectAsStateWithLifecycle()
    Column {
        TituloGrupo(R.string.apariencia_tema)
        Row(
            Modifier
                .height(IntrinsicSize.Min)
                .selectableGroup(),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            ModoTema.entries.forEach { modo -> OpcionTema(modo, elegido = modo == tema) { preferencias.tema = modo } }
        }
        NotaGrupo(R.string.apariencia_ayuda)
    }

    var ocultas by remember { mutableStateOf(preferencias.seccionesOcultas()) }
    Grupo(R.string.apariencia_inicio, filas = true, nota = R.string.apariencia_inicio_nota) {
        SECCIONES.forEachIndexed { i, (seccion, titulo, ayuda) ->
            if (i > 0) HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            FilaInterruptor(titulo, ayuda, activo = seccion !in ocultas) {
                preferencias.mostrar(seccion, it)
                ocultas = preferencias.seccionesOcultas()
            }
        }
    }

    // Hay lanzadores que no dejan poner widgets desde una app: ahí el botón no haría nada.
    val widgets = remember { AppWidgetManager.getInstance(contexto) }
    if (widgets?.isRequestPinAppWidgetSupported == true) {
        Grupo(R.string.apariencia_widget) {
            MuestraWidget()
            Text(
                stringResource(R.string.apariencia_widget_texto),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            BotonSecundario(
                texto = stringResource(R.string.apariencia_widget_poner),
                onClick = { widgets.requestPinAppWidget(ComponentName(contexto, WidgetDisponible::class.java), null, null) },
            )
        }
    }
}

private val SECCIONES = listOf(
    Triple(SeccionInicio.TARJETAS, R.string.apariencia_inicio_tarjetas, R.string.apariencia_inicio_tarjetas_ayuda),
    Triple(SeccionInicio.PAGOS_FIJOS, R.string.apariencia_inicio_fijos, R.string.apariencia_inicio_fijos_ayuda),
    Triple(SeccionInicio.PERSONAS, R.string.apariencia_inicio_personas, R.string.apariencia_inicio_personas_ayuda),
)

/** El widget como se vería ahora, con el Disponible real y tapado si así se eligió en Privacidad. */
@Composable
private fun MuestraWidget() {
    val contexto = LocalContext.current
    val visible = remember { PreferenciasPrivacidad(contexto).montosEnWidget }
    val disponible by produceState(stringResource(R.string.widget_sin_dato)) {
        // Si no se puede leer se ve como en el widget: sin cifra.
        if (visible) intentar { (contexto.applicationContext as KrenApp).contenedor.calculoAlDia().paraWidget(oculto = false)?.let { value = it.disponible } }
    }
    val tinta = colorResource(R.color.widget_texto)
    Box(
        Modifier
            .fillMaxWidth()
            .clip(MaterialTheme.shapes.small)
            .background(MaterialTheme.colorScheme.surfaceVariant)
            .padding(horizontal = 16.dp, vertical = 20.dp)
            // Es un dibujo: sus botones no se tocan y el texto de abajo lo explica.
            .clearAndSetSemantics { },
    ) {
        Row(
            Modifier
                .fillMaxWidth()
                .clip(MaterialTheme.shapes.extraLarge)
                .background(colorResource(R.color.widget_fondo))
                .padding(start = 20.dp, end = 12.dp, top = 12.dp, bottom = 12.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(Modifier.size(24.dp).background(colorResource(R.color.widget_verde), CircleShape))
            Box(Modifier.weight(1f)) {
                if (visible) {
                    TextoDiscreto(
                        disponible,
                        style = MaterialTheme.typography.headlineLarge.copy(fontFeatureSettings = "tnum"),
                        color = tinta,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                } else {
                    Box(Modifier.size(width = 140.dp, height = 32.dp).background(tinta, CircleShape))
                }
            }
            Box(Modifier.size(56.dp).background(colorResource(R.color.widget_verde), CircleShape), contentAlignment = Alignment.Center) {
                Icon(painterResource(R.drawable.ic_agregar), contentDescription = null, tint = colorResource(R.color.widget_tinta))
            }
        }
    }
}

/** Una opción de tema con su miniatura: así se ve Kren en claro, en oscuro o partida (Sistema). */
@Composable
private fun RowScope.OpcionTema(modo: ModoTema, elegido: Boolean, onElegir: () -> Unit) {
    val muestra = if (modo == ModoTema.OSCURO) EsquemaOscuro else EsquemaClaro
    val fondo = if (modo == ModoTema.SISTEMA) {
        val claro = EsquemaClaro.background
        val oscuro = EsquemaOscuro.background
        Brush.linearGradient(0f to claro, 0.5f to claro, 0.5f to oscuro, 1f to oscuro)
    } else {
        SolidColor(muestra.background)
    }
    val forma = MaterialTheme.shapes.large
    val formaMuestra = RoundedCornerShape(14.dp)
    Column(
        modifier = Modifier
            .weight(1f)
            .fillMaxHeight()
            .clip(forma)
            .background(MaterialTheme.colorScheme.surfaceContainerLowest)
            .border(
                width = if (elegido) 2.dp else 1.dp,
                color = if (elegido) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant,
                shape = forma,
            )
            .selectable(selected = elegido, role = Role.RadioButton, onClick = onElegir)
            .padding(horizontal = 8.dp, vertical = 12.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Column(
            Modifier
                .size(width = 64.dp, height = 104.dp)
                .clip(formaMuestra)
                .background(fondo)
                .border(1.dp, MaterialTheme.colorScheme.outlineVariant, formaMuestra)
                .padding(horizontal = 7.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(5.dp),
        ) {
            Box(Modifier.fillMaxWidth(0.6f).height(8.dp).clip(CircleShape).background(muestra.onBackground))
            Box(Modifier.fillMaxWidth().height(30.dp).clip(RoundedCornerShape(7.dp)).background(muestra.surfaceContainerLowest))
            repeat(2) {
                Box(Modifier.fillMaxWidth().height(14.dp).clip(RoundedCornerShape(5.dp)).background(muestra.surfaceContainerLowest))
            }
        }
        Text(
            stringResource(
                when (modo) {
                    ModoTema.SISTEMA -> R.string.apariencia_sistema
                    ModoTema.CLARO -> R.string.apariencia_claro
                    ModoTema.OSCURO -> R.string.apariencia_oscuro
                },
            ),
            style = MaterialTheme.typography.labelLarge,
        )
        RadioButton(selected = elegido, onClick = null)
    }
}
