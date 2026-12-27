package io.github.joako601.finanzas.ui.tarjetas

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.systemGestureExclusion
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.dp
import io.github.joako601.finanzas.R
import io.github.joako601.finanzas.core.domain.dinero.Dinero
import io.github.joako601.finanzas.core.domain.tarjetas.AnalisisTarjeta
import io.github.joako601.finanzas.ui.componentes.AtajoDeMonto
import io.github.joako601.finanzas.ui.componentes.enPantalla
import kotlin.math.abs
import kotlin.math.roundToLong

/** Mínimo, sin intereses y todo; sin las que valen cero ni las que repiten a otra. */
internal fun marcasDe(analisis: AnalisisTarjeta): List<AtajoDeMonto> = listOf(
    AtajoDeMonto(R.string.pago_marca_todo, analisis.desglose.deudaTotal),
    AtajoDeMonto(R.string.pago_marca_sin_intereses, analisis.desglose.exigibleCorteActual),
    AtajoDeMonto(R.string.pago_marca_minimo, analisis.progresoCiclo?.restanteMinimo ?: Dinero.CERO),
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
