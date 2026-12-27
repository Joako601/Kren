package io.github.joako601.finanzas.ui.metas

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.verticalDrag
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.selection.selectable
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.setProgress
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import io.github.joako601.finanzas.R
import io.github.joako601.finanzas.core.domain.dinero.Dinero
import io.github.joako601.finanzas.core.domain.metas.GastoDeCategoria
import io.github.joako601.finanzas.core.domain.metas.MesDeGasto
import io.github.joako601.finanzas.ui.componentes.enPantalla
import io.github.joako601.finanzas.ui.formatoMes
import io.github.joako601.finanzas.ui.formatoMesCorto
import kotlin.math.roundToLong
import kotlinx.datetime.LocalDate

/** Los meses que se dibujan: los anteriores y, al final, el de [hoy]. */
internal fun GastoDeCategoria.meses(hoy: LocalDate): List<MesDeGasto> = anteriores + MesDeGasto(LocalDate(hoy.year, hoy.month, 1), esteMes)

private val GastoDeCategoria.mayor: Dinero get() = maxOf(anteriores.maxOf { it.gastado }, esteMes)

/** Hasta dónde llega la regla para poner un tope: un cuarto más que el mes más caro. Sin gastos, $2,000. */
internal fun techoDe(gasto: GastoDeCategoria): Dinero =
    if (gasto.mayor.esCero) Dinero.pesos(2_000) else maxOf(Dinero(gasto.mayor.centavos / 4 * 5), Dinero.pesos(100))

/** El tope donde está el dedo ([fraccion] de la regla, desde abajo): de $50 en $50, o de $10 en gastos chicos. Nunca cero. */
internal fun topeEnRegla(fraccion: Float, techo: Dinero): Dinero {
    val paso = if (techo >= Dinero.pesos(500)) 5_000L else 1_000L
    return Dinero((techo.centavos * fraccion.toDouble() / paso).roundToLong().coerceIn(1, techo.centavos / paso) * paso)
}

/** Los meses de [gasto] contra su tope. Tocar uno anterior lo elige; tocarlo otra vez, o el actual, vuelve a hoy. */
@Composable
internal fun MesesContraTope(gasto: GastoDeCategoria, limite: Dinero, hoy: LocalDate, elegido: Int?, onElegir: (Int?) -> Unit, modifier: Modifier = Modifier) {
    val meses = gasto.meses(hoy)
    val techo = Dinero(maxOf(gasto.mayor, limite).centavos / 25 * 28)
    Barras(meses, limite, techo, alto = 128.dp, elegido, conAsa = false, modifier) { indice ->
        val descripcion = stringResource(R.string.topes_mes_cd, meses[indice].mes.formatoMes(), meses[indice].gastado.enPantalla())
        Modifier
            .selectable(indice == (elegido ?: meses.lastIndex), interactionSource = null, indication = null, role = Role.Button) {
                onElegir(indice.takeIf { it != elegido && it != meses.lastIndex })
            }
            .semantics { contentDescription = descripcion }
    }
}

/** Los mismos meses, con la línea del tope suelta: se arrastra o se toca donde se quiere. TalkBack la sube y la baja. */
@Composable
internal fun ReglaDeTope(gasto: GastoDeCategoria, limite: Dinero, hoy: LocalDate, habilitada: Boolean, onCambio: (Dinero) -> Unit, modifier: Modifier = Modifier) {
    val techo = techoDe(gasto)
    val haptica = LocalHapticFeedback.current
    val mover by rememberUpdatedState { fraccion: Float ->
        val nuevo = topeEnRegla(fraccion, techo)
        if (habilitada && nuevo != limite) {
            // Se siente cada mes que la línea alcanza o suelta.
            if (gasto.mesesPasados(nuevo) != gasto.mesesPasados(limite)) haptica.performHapticFeedback(HapticFeedbackType.ContextClick)
            onCambio(nuevo)
        }
    }
    val descripcion = stringResource(R.string.topes_regla_cd)
    val estado = limite.enPantalla()
    val regla = Modifier
        .semantics {
            contentDescription = descripcion
            stateDescription = estado
            progressBarRangeInfo = ProgressBarRangeInfo((limite.centavos.toFloat() / techo.centavos).coerceIn(0f, 1f), 0f..1f)
            setProgress { fraccion ->
                mover(fraccion)
                habilitada
            }
        }
        .pointerInput(Unit) {
            awaitEachGesture {
                // Se consume desde el primer toque: si no, la hoja se baja con el dedo.
                val dedo = awaitFirstDown()
                dedo.consume()
                mover(1f - dedo.position.y / size.height)
                verticalDrag(dedo.id) {
                    it.consume()
                    mover(1f - it.position.y / size.height)
                }
            }
        }
    Barras(gasto.meses(hoy), limite, techo, alto = 152.dp, elegido = null, conAsa = true, modifier, regla) { Modifier.clearAndSetSemantics {} }
}

@Composable
private fun Barras(
    meses: List<MesDeGasto>,
    limite: Dinero,
    techo: Dinero,
    alto: Dp,
    elegido: Int?,
    conAsa: Boolean,
    modifier: Modifier,
    marco: Modifier = Modifier,
    porMes: @Composable (indice: Int) -> Modifier,
) {
    val colores = MaterialTheme.colorScheme
    val tinta = colores.onSurface
    val papel = colores.surfaceContainerLowest
    // Entre el fondo de una barra vacía y la tinta: se lee como dato sin competir con el mes elegido.
    val apagada = lerp(colores.surfaceVariant, colores.onSurfaceVariant, 0.35f)
    val rojo = colores.error
    val altura by animateFloatAsState((limite.centavos.toFloat() / techo.centavos).coerceIn(0f, 1f), spring(dampingRatio = 0.95f, stiffness = 900f), label = "tope")
    Column(modifier.fillMaxWidth(), Arrangement.spacedBy(4.dp)) {
        Row(
            marco.fillMaxWidth().height(alto).drawWithContent {
                drawContent()
                val y = size.height * (1f - altura)
                drawLine(tinta, Offset(0f, y), Offset(size.width, y), 2.dp.toPx(), StrokeCap.Round)
                if (conAsa) asa(Offset(size.width - 12.dp.toPx(), y), tinta, papel)
            },
            Arrangement.spacedBy(12.dp),
        ) {
            meses.forEachIndexed { indice, mes ->
                val activa = indice == (elegido ?: meses.lastIndex)
                val fraccion = mes.gastado.centavos.toFloat() / techo.centavos
                Spacer(porMes(indice).weight(1f).fillMaxHeight().drawBehind { barra(fraccion, altura, if (activa) tinta else apagada, rojo) })
            }
        }
        Row(Modifier.fillMaxWidth().clearAndSetSemantics {}, Arrangement.spacedBy(12.dp)) {
            meses.forEachIndexed { indice, mes ->
                Text(
                    mes.mes.formatoMesCorto(),
                    Modifier.weight(1f),
                    style = MaterialTheme.typography.labelSmall,
                    color = if (indice == (elegido ?: meses.lastIndex)) tinta else colores.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                    maxLines = 1,
                )
            }
        }
    }
}

/** Una barra hasta [fraccion]; lo que pasa de [linea] va en [exceso]. */
private fun DrawScope.barra(fraccion: Float, linea: Float, color: Color, exceso: Color) {
    val dentro = minOf(fraccion, linea) * size.height
    drawRect(color, Offset(0f, size.height - dentro), Size(size.width, dentro))
    if (fraccion <= linea) return
    val radio = CornerRadius(minOf(6.dp.toPx(), (fraccion - linea) * size.height))
    val fuera = RoundRect(0f, size.height * (1f - fraccion), size.width, size.height * (1f - linea), topLeftCornerRadius = radio, topRightCornerRadius = radio)
    drawPath(Path().apply { addRoundRect(fuera) }, exceso)
}

/** De donde se toma la línea: un círculo con una flecha hacia arriba y otra hacia abajo. */
private fun DrawScope.asa(centro: Offset, tinta: Color, papel: Color) {
    drawCircle(papel, 16.dp.toPx(), centro)
    drawCircle(tinta, 14.dp.toPx(), centro)
    val medio = 3.dp.toPx()
    for (lado in listOf(-1f, 1f)) {
        val punta = centro + Offset(0f, lado * 5.dp.toPx())
        for (orilla in listOf(-medio, medio)) {
            drawLine(papel, centro + Offset(orilla, lado * 2.dp.toPx()), punta, 1.75.dp.toPx(), StrokeCap.Round)
        }
    }
}
