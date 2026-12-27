package io.github.joako601.finanzas.ui.metas

import androidx.annotation.DrawableRes
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import io.github.joako601.finanzas.ui.componentes.cuerpoConCifras
import io.github.joako601.finanzas.core.domain.dinero.Dinero
import io.github.joako601.finanzas.ui.componentes.IconoEnCirculo
import io.github.joako601.finanzas.ui.componentes.TarjetaKren
import io.github.joako601.finanzas.ui.componentes.TextoDiscreto
import io.github.joako601.finanzas.ui.componentes.TextoMontoAnimado

/** Un tope o una meta en su lista: ícono, nombre, cuánto y su [barra] debajo. Abre su pantalla. */
@Composable
internal fun FilaConBarra(
    @DrawableRes icono: Int,
    nombre: String,
    detalle: String,
    monto: Dinero,
    de: String,
    onAbrir: () -> Unit,
    color: Color = MaterialTheme.colorScheme.onSurface,
    barra: @Composable () -> Unit,
) {
    val gris = MaterialTheme.colorScheme.onSurfaceVariant
    Column(
        Modifier.fillMaxWidth().clickable(role = Role.Button, onClick = onAbrir).padding(start = 16.dp, top = 16.dp, end = 16.dp, bottom = 16.dp),
        Arrangement.spacedBy(8.dp),
    ) {
        Row(horizontalArrangement = Arrangement.spacedBy(16.dp), verticalAlignment = Alignment.Top) {
            IconoEnCirculo(icono)
            Column(Modifier.weight(1f), Arrangement.spacedBy(2.dp)) {
                Text(nombre, style = MaterialTheme.typography.titleMedium)
                TextoDiscreto(detalle, style = cuerpoConCifras, color = gris)
            }
            Column(horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(2.dp)) {
                TextoMontoAnimado(monto, MaterialTheme.typography.titleMedium, color = color)
                TextoDiscreto(de, style = cuerpoConCifras, color = gris)
            }
        }
        Column(Modifier.padding(start = 56.dp)) { barra() }
    }
}

/** Pestaña sin nada todavía: una pregunta y sus respuestas ([filas]). */
@Composable
internal fun TarjetaParaEmpezar(pregunta: String, ayuda: String, modifier: Modifier, filas: @Composable () -> Unit) {
    TarjetaKren(modifier.fillMaxWidth()) {
        Column(Modifier.padding(start = 20.dp, top = 20.dp, end = 20.dp, bottom = 8.dp), Arrangement.spacedBy(4.dp)) {
            Text(pregunta, Modifier.semantics { heading() }, style = MaterialTheme.typography.headlineSmall)
            Text(ayuda, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        filas()
    }
}

/** Una barra de [fraccion]; con [hasta], también lo que se sumaría o se quitaría, más claro. Decorativa: la cifra está al lado. */
@Composable
internal fun BarraDeAvance(fraccion: Float, color: Color, alto: Dp, modifier: Modifier = Modifier, hasta: Float = fraccion) {
    val resorte = spring<Float>(dampingRatio = 0.95f, stiffness = 230f)
    val lleno by animateFloatAsState(fraccion.coerceIn(0f, 1f), resorte, label = "avance")
    val cambio by animateFloatAsState(hasta.coerceIn(0f, 1f), resorte, label = "cambio")
    val pista = MaterialTheme.colorScheme.secondaryContainer
    val claro = MaterialTheme.colorScheme.onSurfaceVariant
    Spacer(
        modifier.fillMaxWidth().height(alto).drawBehind {
            fun tramo(tinta: Color, ancho: Float) {
                if (ancho > 0f) drawRoundRect(tinta, size = Size((size.width * ancho).coerceAtLeast(size.height), size.height), cornerRadius = CornerRadius(size.height / 2))
            }
            tramo(pista, 1f)
            if (cambio > lleno) tramo(claro, cambio)
            tramo(color, lleno)
        },
    )
}
