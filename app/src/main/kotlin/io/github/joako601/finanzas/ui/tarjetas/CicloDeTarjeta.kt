package io.github.joako601.finanzas.ui.tarjetas

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.systemGestureExclusion
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import io.github.joako601.finanzas.R
import io.github.joako601.finanzas.ui.componentes.TarjetaKren
import io.github.joako601.finanzas.ui.formatoCercano
import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.LocalDate
import kotlinx.datetime.daysUntil
import kotlinx.datetime.plus
import kotlin.math.roundToInt

/**
 * El ciclo en una línea, del último corte al pago del siguiente. El punto empieza en hoy y se arrastra:
 * la barra llega hasta el día en que se pagaría lo que se compre ese día.
 */
@Composable
internal fun CicloDeTarjeta(resumen: ResumenTarjeta, hoy: LocalDate) {
    val ciclo = resumen.analisis.ciclo
    val largo = ciclo.corte.daysUntil(ciclo.proximoLimite)
    val diaDeHoy = ciclo.corte.daysUntil(hoy).coerceIn(0, largo)
    var elegido by rememberSaveable(ciclo.corte.toString(), diaDeHoy) { mutableIntStateOf(diaDeHoy) }
    val compra = ciclo.corte.plus(elegido, DateTimeUnit.DAY)
    val pago = resumen.calendario.pagoDeCompra(resumen.tarjeta, compra)
    val dias = compra.daysUntil(pago)
    val cuando = if (elegido == diaDeHoy) stringResource(R.string.hoy) else compra.formatoCercano(hoy)

    TarjetaKren(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(20.dp)) {
            Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(12.dp), Alignment.Bottom) {
                Column(Modifier.weight(1f), Arrangement.spacedBy(4.dp)) {
                    Text(
                        if (elegido == diaDeHoy) stringResource(R.string.ciclo_compras_hoy) else stringResource(R.string.ciclo_compras_el, cuando),
                        style = MaterialTheme.typography.bodyMedium.copy(fontFeatureSettings = "tnum"),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Text(pago.formatoCercano(hoy), style = MaterialTheme.typography.headlineSmall.copy(fontFeatureSettings = "tnum"))
                }
                Text(pluralStringResource(R.plurals.ciclo_en_dias, dias, dias), style = MaterialTheme.typography.titleMedium)
            }
            val descripcion = stringResource(R.string.ciclo_que_compras_cd)
            val estado = stringResource(R.string.ciclo_se_paga_cd, cuando, pago.formatoCercano(hoy))
            EtiquetasEnLinea(listOf(elegido / largo.toFloat()), Modifier.padding(top = 12.dp)) {
                Text(cuando, style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold, fontFeatureSettings = "tnum"))
            }
            val hitos = listOf(ciclo.corte, ciclo.limite, ciclo.proximoCorte, ciclo.proximoLimite)
            LineaDelCiclo(
                hitos = hitos.map { ciclo.corte.daysUntil(it) },
                hoy = diaDeHoy,
                elegido = elegido,
                pago = ciclo.corte.daysUntil(pago),
                onElegir = { elegido = it },
                modifier = Modifier.semantics {
                    contentDescription = descripcion
                    stateDescription = estado
                },
            )
            EtiquetasEnLinea(hitos.map { ciclo.corte.daysUntil(it) / largo.toFloat() }) {
                hitos.forEachIndexed { i, fecha ->
                    Column(
                        horizontalAlignment = when (i) {
                            0 -> Alignment.Start
                            hitos.lastIndex -> Alignment.End
                            else -> Alignment.CenterHorizontally
                        },
                    ) {
                        Text(fecha.formatoCercano(hoy), style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"))
                        Text(
                            stringResource(if (i % 2 == 0) R.string.fecha_de_corte else R.string.pago),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
            val manana = ciclo.proximoCorte.plus(1, DateTimeUnit.DAY)
            val mejores = manana.daysUntil(resumen.calendario.pagoDeCompra(resumen.tarjeta, manana))
            Text(
                pluralStringResource(R.plurals.ciclo_ayuda, mejores, manana.formatoCercano(hoy), mejores),
                style = MaterialTheme.typography.bodySmall.copy(fontFeatureSettings = "tnum"),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(top = 12.dp),
            )
        }
    }
}

/** Todo en días desde el último corte. Si [pago] queda después del último hito, la barra sale por la orilla. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun LineaDelCiclo(hitos: List<Int>, hoy: Int, elegido: Int, pago: Int, onElegir: (Int) -> Unit, modifier: Modifier) {
    val largo = hitos.last()
    val haptica = LocalHapticFeedback.current
    val punto by animateFloatAsState(elegido / largo.toFloat(), spring(dampingRatio = 0.95f, stiffness = 900f), label = "punto")
    val tinta = MaterialTheme.colorScheme.primary
    val papel = MaterialTheme.colorScheme.onPrimary
    val gris = MaterialTheme.colorScheme.onSurfaceVariant
    val suave = MaterialTheme.colorScheme.surfaceVariant
    val tarjeta = MaterialTheme.colorScheme.surfaceContainerLowest
    Slider(
        value = elegido.toFloat(),
        onValueChange = {
            val dia = it.roundToInt().coerceAtLeast(hoy)
            if (dia != elegido) {
                haptica.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                onElegir(dia)
            }
        },
        valueRange = 0f..largo.toFloat(),
        steps = largo - 1,
        modifier = modifier.fillMaxWidth().systemGestureExclusion(),
        thumb = {},
        track = {
            Canvas(Modifier.fillMaxWidth().height(48.dp)) {
                fun x(fraccion: Float) = Offset(size.width * fraccion, size.height / 2)
                fun tramo(color: Color, desde: Float, hasta: Offset, grosor: Float) = drawLine(color, x(desde), hasta, grosor, StrokeCap.Round)
                tramo(suave, 0f, x(1f), 4.dp.toPx())
                tramo(gris, 0f, x(hoy / largo.toFloat()), 4.dp.toPx())
                val fin = if (pago > largo) x(1f) + Offset(20.dp.toPx(), 0f) else x(pago / largo.toFloat())
                tramo(tinta, punto, fin, 10.dp.toPx())
                hitos.forEach { drawCircle(if (it > elegido) papel else gris, 3.dp.toPx(), x(it / largo.toFloat())) }
                drawCircle(tinta, 14.dp.toPx(), x(punto))
                drawCircle(tarjeta, 12.dp.toPx(), x(punto))
                drawCircle(tinta, 8.dp.toPx(), x(punto))
            }
        },
    )
}

/** Cada etiqueta centrada en su punto de la línea (de 0 a 1) sin salirse; si dos chocan, la segunda baja un renglón. */
@Composable
internal fun EtiquetasEnLinea(puntos: List<Float>, modifier: Modifier = Modifier, contenido: @Composable () -> Unit) {
    Layout(contenido, modifier.fillMaxWidth()) { medibles, limites ->
        val hijos = medibles.map { it.measure(Constraints(maxWidth = limites.maxWidth)) }
        val alto = hijos.maxOfOrNull { it.height } ?: 0
        val aire = 4.dp.roundToPx()
        // Dónde termina lo último que se puso en cada renglón.
        val finales = mutableListOf<Int>()
        val lugares = hijos.mapIndexed { i, hijo ->
            val x = (puntos[i] * limites.maxWidth - hijo.width / 2f).roundToInt().coerceIn(0, limites.maxWidth - hijo.width)
            val renglon = finales.indexOfFirst { it + aire <= x }.takeIf { it >= 0 } ?: finales.size.also { finales += 0 }
            finales[renglon] = x + hijo.width
            IntOffset(x, renglon * alto)
        }
        layout(limites.maxWidth, finales.size * alto) { hijos.forEachIndexed { i, hijo -> hijo.place(lugares[i]) } }
    }
}
