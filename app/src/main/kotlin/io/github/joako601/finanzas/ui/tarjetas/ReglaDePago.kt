package io.github.joako601.finanzas.ui.tarjetas

import androidx.annotation.StringRes
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Canvas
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
import androidx.compose.foundation.systemGestureExclusion
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import io.github.joako601.finanzas.R
import io.github.joako601.finanzas.core.domain.dinero.Dinero
import io.github.joako601.finanzas.core.domain.tarjetas.AnalisisTarjeta
import io.github.joako601.finanzas.core.ui.toqueTactil
import io.github.joako601.finanzas.ui.componentes.TextoDiscreto
import io.github.joako601.finanzas.ui.componentes.enPantalla
import kotlin.math.abs
import kotlin.math.roundToLong

/** Un pago que se elige de un toque. */
internal class MarcaDePago(@StringRes val nombre: Int, val monto: Dinero)

/** Mínimo, sin intereses y todo; sin las que valen cero ni las que repiten a otra. */
internal fun marcasDe(analisis: AnalisisTarjeta): List<MarcaDePago> = listOf(
    MarcaDePago(R.string.pago_marca_todo, analisis.desglose.deudaTotal),
    MarcaDePago(R.string.pago_marca_sin_intereses, analisis.desglose.exigibleCorteActual),
    MarcaDePago(R.string.pago_marca_minimo, analisis.progresoCiclo?.restanteMinimo ?: Dinero.CERO),
).filter { it.monto.esPositivo }.distinctBy { it.monto }.reversed()

/** Qué tan cerca de una marca se pega el dedo, sobre el largo de la barra. */
private const val IMAN = 0.018

/** El monto donde está el dedo ([fraccion] de la barra): se pega a las [marcas] y si no, va de $10 en $10 (de $1 en deudas chicas). */
internal fun montoEnRegla(fraccion: Float, total: Dinero, marcas: List<Dinero>): Dinero {
    val centavos = total.centavos * fraccion.toDouble()
    marcas.minByOrNull { abs(it.centavos - centavos) }?.takeIf { abs(it.centavos - centavos) < total.centavos * IMAN }?.let { return it }
    val paso = if (total >= Dinero.pesos(1_000)) 1_000 else 100
    return minOf(Dinero((centavos / paso).roundToLong() * paso), total)
}

/** La barra de lo que se debe, que se cubre de tinta hasta lo que se va a pagar. Es la misma del detalle, en grande. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun ReglaDePago(analisis: AnalisisTarjeta, aMeses: Dinero, monto: Dinero, habilitada: Boolean, onElegir: (Dinero) -> Unit) {
    val total = analisis.desglose.deudaTotal
    val marcas = marcasDe(analisis).map { it.monto }
    val partes = partesDe(analisis, aMeses)
    val minimo = analisis.progresoCiclo?.restanteMinimo ?: Dinero.CERO
    val haptica = LocalHapticFeedback.current
    fun fraccion(m: Dinero) = (m.centavos / total.centavos.toFloat()).coerceIn(0f, 1f)
    // Dónde empieza y dónde termina cada parte.
    val bordes = partes.runningFold(Dinero.CERO) { suma, parte -> suma + parte.monto }.map(::fraccion)
    val lleno by animateFloatAsState(fraccion(monto), spring(dampingRatio = 0.95f, stiffness = 900f), label = "pago")

    val descripcion = stringResource(R.string.pago_cuanto_cd)
    val estado = monto.enPantalla()
    val colores = MaterialTheme.colorScheme
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Slider(
            value = fraccion(monto),
            onValueChange = {
                val nuevo = montoEnRegla(it, total, marcas)
                if (nuevo != monto) {
                    if (nuevo in marcas) haptica.performHapticFeedback(HapticFeedbackType.ContextClick)
                    onElegir(nuevo)
                }
            },
            enabled = habilitada,
            modifier = Modifier.fillMaxWidth().systemGestureExclusion().semantics {
                contentDescription = descripcion
                stateDescription = estado
            },
            thumb = {},
            track = {
                Canvas(Modifier.fillMaxWidth().height(72.dp).clip(MaterialTheme.shapes.large)) {
                    val raya = 3.dp.toPx()
                    drawRect(colores.surfaceVariant)
                    drawRect(colores.primary, size = Size(size.width * lleno, size.height))
                    bordes.drop(1).dropLast(1).forEach {
                        drawRect(colores.background, Offset(size.width * it - raya / 2, 0f), Size(raya, size.height))
                    }
                    if (minimo.esPositivo) {
                        val alto = 20.dp.toPx()
                        drawRoundRect(
                            if (monto >= minimo) colores.onPrimary else colores.onSurface,
                            Offset(size.width * fraccion(minimo) - raya / 2, size.height - alto),
                            Size(raya, alto),
                            CornerRadius(raya / 2),
                        )
                    }
                    val asa = Size(4.dp.toPx(), 32.dp.toPx())
                    val cabe = size.width * lleno > 24.dp.toPx()
                    drawRoundRect(
                        if (cabe) colores.onPrimary else colores.onSurface,
                        Offset(size.width * lleno + if (cabe) -12.dp.toPx() else 8.dp.toPx(), (size.height - asa.height) / 2),
                        asa,
                        CornerRadius(asa.width / 2),
                    )
                }
            },
        )
        EtiquetasEnLinea(bordes.zipWithNext { desde, hasta -> (desde + hasta) / 2 }) {
            partes.forEach {
                Text(
                    stringResource(nombreDe(it.cual, analisis.sinSeparar)),
                    style = MaterialTheme.typography.labelSmall,
                    color = colores.onSurfaceVariant,
                )
            }
        }
    }
}

@Composable
internal fun MarcasDePago(marcas: List<MarcaDePago>, monto: Dinero?, habilitadas: Boolean, onElegir: (Dinero) -> Unit) {
    Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min).selectableGroup(), Arrangement.spacedBy(8.dp)) {
        marcas.forEach { marca ->
            val activa = marca.monto == monto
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
                        .selectable(activa, interaccion, indication = null, enabled = habilitadas, role = Role.RadioButton) { onElegir(marca.monto) }
                        .heightIn(min = 60.dp)
                        .padding(horizontal = 4.dp, vertical = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(2.dp, Alignment.CenterVertically),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Text(stringResource(marca.nombre), style = MaterialTheme.typography.labelSmall, textAlign = TextAlign.Center)
                    TextoDiscreto(marca.monto.enPantalla(), style = MaterialTheme.typography.titleSmall.copy(fontFeatureSettings = "tnum"), maxLines = 1)
                }
            }
        }
    }
}
