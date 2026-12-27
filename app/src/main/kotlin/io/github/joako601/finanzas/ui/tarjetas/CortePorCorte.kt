package io.github.joako601.finanzas.ui.tarjetas

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import io.github.joako601.finanzas.R
import io.github.joako601.finanzas.core.domain.dinero.Dinero
import io.github.joako601.finanzas.core.domain.tarjetas.AnalisisTarjeta
import io.github.joako601.finanzas.core.domain.tarjetas.CorteDeTarjeta
import io.github.joako601.finanzas.core.domain.tarjetas.EstadoDeCuenta
import io.github.joako601.finanzas.core.domain.tarjetas.ResultadoCorte
import io.github.joako601.finanzas.core.domain.tarjetas.SituacionTarjeta
import io.github.joako601.finanzas.ui.componentes.TarjetaKren
import io.github.joako601.finanzas.ui.componentes.TextoDiscreto
import io.github.joako601.finanzas.ui.componentes.TituloSeccion
import io.github.joako601.finanzas.ui.componentes.enPantalla
import io.github.joako601.finanzas.ui.formatoCercano
import io.github.joako601.finanzas.ui.formatoCorto
import io.github.joako601.finanzas.ui.tema.TemaKren
import kotlinx.datetime.LocalDate

private const val CORTES_A_LA_VISTA = 6
private const val PAGOS_A_LA_VISTA = 5

/** Cuánto pedía cada corte, cuánto se pagó y si fue a tiempo. Tocar uno abre su captura para corregirlo. */
@Composable
internal fun CortePorCorte(analisis: AnalisisTarjeta, hoy: LocalDate, onCapturar: () -> Unit, onCorregir: (EstadoDeCuenta) -> Unit) {
    val cortes = analisis.cortes.take(CORTES_A_LA_VISTA)
    val sinCapturar = analisis.situacion as? SituacionTarjeta.CapturaPendiente
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        TituloSeccion(stringResource(R.string.cortes_titulo), Modifier.padding(start = 4.dp, top = 12.dp))
        TarjetaKren(Modifier.fillMaxWidth()) {
            if (sinCapturar != null) {
                CorteSinCapturar(sinCapturar.cortePredicho.formatoCercano(hoy), onCapturar)
                if (cortes.isNotEmpty()) Linea()
            }
            val mayor = cortes.maxOfOrNull { it.estado.pagoSinIntereses } ?: Dinero.CERO
            cortes.forEachIndexed { i, corte ->
                if (i > 0) Linea()
                Corte(corte, hoy, mayor) { onCorregir(corte.estado) }
            }
            if (cortes.isEmpty() && sinCapturar == null) {
                Text(
                    stringResource(R.string.cortes_vacio),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(20.dp),
                )
            }
        }
        // Sin ningún corte capturado, los pagos no tienen dónde ir: se listan aparte.
        if (cortes.isEmpty() && analisis.pagosPropios.isNotEmpty()) {
            TituloSeccion(stringResource(R.string.cortes_pagos_realizados), Modifier.padding(start = 4.dp, top = 12.dp))
            TarjetaKren(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(20.dp), Arrangement.spacedBy(12.dp)) {
                    analisis.pagosPropios.take(PAGOS_A_LA_VISTA).forEach { FilaDatoDetalle(it.fecha.formatoCorto(), it.monto.enPantalla()) }
                }
            }
        }
    }
}

@Composable
private fun Linea() = HorizontalDivider(Modifier.padding(horizontal = 20.dp), color = MaterialTheme.colorScheme.outlineVariant)

@Composable
private fun Corte(corte: CorteDeTarjeta, hoy: LocalDate, mayor: Dinero, onCorregir: () -> Unit) {
    val pide = corte.estado.pagoSinIntereses
    val textos = textosDe(corte, hoy)
    Renglon(stringResource(R.string.corregir_estado), onCorregir) {
        Encabezado(corte.estado.fechaCorte.formatoCercano(hoy), textos.estado, textos.color)
        // Lo que mide la barra es lo que pedían; lo lleno, lo que se pagó.
        Box(
            Modifier
                .fillMaxWidth(pide.frenteA(mayor).coerceAtLeast(0.06f))
                .height(8.dp)
                .clip(CircleShape)
                .background(MaterialTheme.colorScheme.surfaceVariant),
        ) {
            val pagado = if (corte.resultado == ResultadoCorte.Cubierto) 1f else corte.pagado.frenteA(pide)
            Box(Modifier.fillMaxWidth(pagado).fillMaxHeight().background(MaterialTheme.colorScheme.primary, CircleShape))
        }
        Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(12.dp)) {
            Detalle(textos.pide, Modifier.weight(1f))
            Detalle(textos.pagado)
        }
    }
}

@Composable
private fun CorteSinCapturar(fecha: String, onCapturar: () -> Unit) {
    val gris = MaterialTheme.colorScheme.onSurfaceVariant
    Renglon(stringResource(R.string.pago_capturar_corte), onCapturar) {
        Encabezado(fecha, stringResource(R.string.corte_sin_capturar), TemaKren.colores.aviso)
        Box(
            Modifier.fillMaxWidth().height(8.dp).drawBehind {
                val guiones = PathEffect.dashPathEffect(floatArrayOf(4.dp.toPx(), 4.dp.toPx()))
                drawRoundRect(gris, cornerRadius = CornerRadius(size.height / 2), style = Stroke(1.5.dp.toPx(), pathEffect = guiones))
            },
        )
        Detalle(stringResource(R.string.corte_toca_para_escribir))
    }
}

@Composable
private fun Renglon(accion: String, onClick: () -> Unit, contenido: @Composable () -> Unit) {
    Column(
        Modifier.fillMaxWidth().clickable(onClickLabel = accion, role = Role.Button, onClick = onClick).padding(horizontal = 20.dp, vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) { contenido() }
}

@Composable
private fun Encabezado(fecha: String, estado: String, color: Color) {
    Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(12.dp)) {
        Text(fecha, style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f).alignByBaseline())
        Text(estado, style = MaterialTheme.typography.bodyMedium.copy(fontFeatureSettings = "tnum"), color = color, modifier = Modifier.alignByBaseline())
    }
}

@Composable
private fun Detalle(texto: String, modifier: Modifier = Modifier) {
    TextoDiscreto(
        texto,
        style = MaterialTheme.typography.bodyMedium.copy(fontFeatureSettings = "tnum"),
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = modifier,
    )
}

private class TextosCorte(val estado: String, val color: Color, val pide: String, val pagado: String)

@Composable
private fun textosDe(corte: CorteDeTarjeta, hoy: LocalDate): TextosCorte {
    val monto = corte.estado.pagoSinIntereses.enPantalla()
    val colores = TemaKren.colores
    @Composable fun abierto(estado: String, color: Color) =
        TextosCorte(estado, color, stringResource(R.string.corte_piden, monto), stringResource(R.string.corte_llevas, corte.pagado.enPantalla()))

    @Composable fun cerrado(estado: String, color: Color, pagado: String) = TextosCorte(estado, color, stringResource(R.string.corte_pedian, monto), pagado)

    return when (val resultado = corte.resultado) {
        is ResultadoCorte.EnCurso -> abierto(diasQueFaltan(resultado.dias), colores.aviso)
        is ResultadoCorte.Vencido -> abierto(pluralStringResource(R.plurals.corte_dias_tarde, resultado.dias, resultado.dias), colores.gasto)
        is ResultadoCorte.ATiempo ->
            cerrado(stringResource(R.string.corte_a_tiempo), colores.ingreso, stringResource(R.string.corte_pagaste_el, resultado.fecha.formatoCercano(hoy)))
        is ResultadoCorte.Tarde -> cerrado(
            pluralStringResource(R.plurals.corte_dias_tarde, resultado.dias, resultado.dias),
            colores.gasto,
            stringResource(R.string.corte_pagaste_el, resultado.fecha.formatoCercano(hoy)),
        )
        is ResultadoCorte.Incompleto -> cerrado(
            stringResource(if (corte.pagado.esPositivo) R.string.corte_una_parte else R.string.corte_sin_pago),
            colores.aviso,
            stringResource(R.string.corte_faltaron, resultado.falta.enPantalla()),
        )
        ResultadoCorte.Cubierto -> cerrado(stringResource(R.string.corte_cubierto), MaterialTheme.colorScheme.onSurfaceVariant, "")
    }
}

/** "Faltan 5 días" o "Vence hoy". */
@Composable
internal fun diasQueFaltan(dias: Int): String =
    if (dias == 0) stringResource(R.string.vence_hoy) else pluralStringResource(R.plurals.dias_restantes, dias, dias)

private fun Dinero.frenteA(total: Dinero): Float = if (total.esPositivo) (centavos / total.centavos.toFloat()).coerceIn(0f, 1f) else 0f
