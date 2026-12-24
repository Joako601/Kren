package io.github.joako601.finanzas.ui.tarjetas

import androidx.annotation.StringRes
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.dp
import io.github.joako601.finanzas.R
import io.github.joako601.finanzas.core.domain.dinero.Dinero
import io.github.joako601.finanzas.core.domain.tarjetas.AnalisisTarjeta
import io.github.joako601.finanzas.core.domain.tarjetas.SituacionTarjeta
import io.github.joako601.finanzas.ui.componentes.TarjetaKren
import io.github.joako601.finanzas.ui.componentes.TextoDiscreto
import io.github.joako601.finanzas.ui.componentes.enPantalla
import io.github.joako601.finanzas.ui.formatoCercano
import kotlinx.datetime.LocalDate

/** Una parte de lo que se debe, según cuándo toca pagarla. */
internal class ParteDeuda(val cual: Cual, val monto: Dinero) {
    enum class Cual { CORTE, NUEVAS, MESES }
}

/** Lo que se debe, en el orden en que toca pagarlo y sin las partes en cero. Suma la deuda total. */
internal fun partesDe(analisis: AnalisisTarjeta, aMeses: Dinero): List<ParteDeuda> = listOf(
    ParteDeuda(ParteDeuda.Cual.CORTE, analisis.desglose.exigibleCorteActual),
    ParteDeuda(ParteDeuda.Cual.NUEVAS, analisis.desglose.comprasNuevoCiclo - aMeses),
    ParteDeuda(ParteDeuda.Cual.MESES, aMeses),
).filter { it.monto.esPositivo }

/** Ya cortó y falta capturarlo: no se sabe cuánto es de ese corte y cuánto es nuevo. */
internal val AnalisisTarjeta.sinSeparar: Boolean get() = situacion is SituacionTarjeta.CapturaPendiente

@StringRes
internal fun nombreDe(parte: ParteDeuda.Cual, sinSeparar: Boolean): Int = when (parte) {
    ParteDeuda.Cual.CORTE -> R.string.deuda_este_corte
    ParteDeuda.Cual.NUEVAS -> if (sinSeparar) R.string.deuda_sin_separar else R.string.deuda_compras_nuevas
    ParteDeuda.Cual.MESES -> R.string.deuda_a_meses
}

/** Lo que se debe en una sola barra: lleno lo que toca ahora, gris lo que sigue y hueco lo que todavía no se cobra. */
@Composable
internal fun LoQueDebes(resumen: ResumenTarjeta, hoy: LocalDate) {
    val analisis = resumen.analisis
    val partes = partesDe(analisis, resumen.aMeses)
    val aFavor = analisis.desglose.saldoAFavor
    TarjetaKren(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(start = 20.dp, top = 20.dp, end = 20.dp, bottom = if (resumen.compras.isEmpty()) 12.dp else 4.dp)) {
            Row(Modifier.fillMaxWidth().padding(bottom = 8.dp), Arrangement.spacedBy(12.dp)) {
                Text(
                    stringResource(if (aFavor.esPositivo) R.string.saldo_a_favor else R.string.deuda_titulo),
                    style = MaterialTheme.typography.titleMedium,
                    modifier = Modifier.weight(1f).alignByBaseline().semantics { heading() },
                )
                TextoDiscreto(
                    (if (aFavor.esPositivo) aFavor else analisis.desglose.deudaTotal).enPantalla(),
                    style = MaterialTheme.typography.headlineSmall.copy(fontFeatureSettings = "tnum"),
                    modifier = Modifier.alignByBaseline(),
                )
            }
            if (partes.isNotEmpty()) {
                Row(Modifier.fillMaxWidth().padding(vertical = 4.dp).height(14.dp), Arrangement.spacedBy(4.dp)) {
                    // Con menos de 2 % una parte no se vería.
                    val minimo = analisis.desglose.deudaTotal.centavos * 0.02f
                    partes.forEach { Muestra(it.cual, Modifier.weight(maxOf(it.monto.centavos.toFloat(), minimo)).fillMaxHeight()) }
                }
            }
            partes.forEach { parte ->
                Row(
                    Modifier.fillMaxWidth().heightIn(min = 60.dp).padding(vertical = 8.dp).semantics(mergeDescendants = true) {},
                    Arrangement.spacedBy(12.dp),
                    Alignment.CenterVertically,
                ) {
                    Muestra(parte.cual, Modifier.size(12.dp))
                    Column(Modifier.weight(1f)) {
                        Text(stringResource(nombreDe(parte.cual, analisis.sinSeparar)), style = MaterialTheme.typography.titleMedium)
                        Text(
                            cuandoSePaga(parte.cual, analisis, hoy),
                            style = MaterialTheme.typography.bodyMedium.copy(fontFeatureSettings = "tnum"),
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    TextoDiscreto(parte.monto.enPantalla(), style = MaterialTheme.typography.titleMedium)
                }
            }
            if (resumen.compras.isNotEmpty()) {
                val cuantas = resumen.compras.size
                Desplegable(pluralStringResource(R.plurals.deuda_ver_compras, cuantas, cuantas)) {
                    Column(Modifier.padding(top = 4.dp, bottom = 16.dp), Arrangement.spacedBy(16.dp)) {
                        resumen.compras.forEach { CompraConPasos(it, analisis.ultimoCorte) }
                    }
                }
            }
        }
    }
}

@Composable
private fun cuandoSePaga(parte: ParteDeuda.Cual, analisis: AnalisisTarjeta, hoy: LocalDate): String = when (parte) {
    ParteDeuda.Cual.CORTE -> stringResource(
        if (analisis.progresoCiclo?.estaVencido == true) R.string.deuda_se_pagaba else R.string.deuda_se_paga,
        (analisis.progresoCiclo?.estado?.fechaLimite ?: analisis.ciclo.limite).formatoCercano(hoy),
    )
    ParteDeuda.Cual.NUEVAS -> if (analisis.sinSeparar) {
        stringResource(R.string.deuda_falta_capturar)
    } else {
        stringResource(R.string.deuda_se_pagan, analisis.ciclo.proximoLimite.formatoCercano(hoy))
    }
    ParteDeuda.Cual.MESES -> stringResource(R.string.deuda_todavia_no)
}

/** El relleno de una parte: el mismo en la barra y en su renglón. */
@Composable
private fun Muestra(parte: ParteDeuda.Cual, modifier: Modifier) {
    val forma = RoundedCornerShape(4.dp)
    val gris = MaterialTheme.colorScheme.onSurfaceVariant
    val fondo = when (parte) {
        ParteDeuda.Cual.CORTE -> MaterialTheme.colorScheme.primary
        ParteDeuda.Cual.NUEVAS -> gris
        ParteDeuda.Cual.MESES -> Color.Transparent
    }
    Box(modifier.background(fondo, forma).border(1.5.dp, if (parte == ParteDeuda.Cual.MESES) gris else fondo, forma))
}

/** Un renglón que abre y cierra lo que lleva debajo. */
@Composable
internal fun Desplegable(texto: String, conLinea: Boolean = true, contenido: @Composable () -> Unit) {
    var abierto by rememberSaveable { mutableStateOf(false) }
    val giro by animateFloatAsState(if (abierto) -90f else 90f, label = "flecha")
    val estado = stringResource(if (abierto) R.string.desplegable_abierto else R.string.desplegable_cerrado)
    if (conLinea) HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
    RenglonConFlecha(texto, giro, Modifier.semantics { stateDescription = estado }) { abierto = !abierto }
    AnimatedVisibility(abierto) { contenido() }
}

@Composable
internal fun RenglonConFlecha(texto: String, giro: Float, modifier: Modifier = Modifier, onClick: () -> Unit) {
    Row(
        modifier.fillMaxWidth().clickable(role = Role.Button, onClick = onClick).heightIn(min = 56.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(texto, style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
        Spacer(Modifier.size(12.dp))
        Icon(
            painterResource(R.drawable.ic_flecha_derecha),
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(20.dp).rotate(giro),
        )
    }
}
