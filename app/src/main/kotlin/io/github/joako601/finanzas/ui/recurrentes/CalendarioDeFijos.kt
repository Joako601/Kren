package io.github.joako601.finanzas.ui.recurrentes

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.systemGestureExclusion
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.github.joako601.finanzas.R
import io.github.joako601.finanzas.core.domain.dinero.Dinero
import io.github.joako601.finanzas.core.domain.dinero.pesoFrenteA
import io.github.joako601.finanzas.core.domain.libro.ClaseRegistro
import io.github.joako601.finanzas.core.domain.recurrentes.EstadoFijo
import io.github.joako601.finanzas.core.domain.recurrentes.FechaDeFijo
import io.github.joako601.finanzas.core.domain.recurrentes.MesDeFijos
import io.github.joako601.finanzas.core.domain.recurrentes.MesPesado
import io.github.joako601.finanzas.core.domain.recurrentes.PanoramaFijos
import io.github.joako601.finanzas.core.domain.recurrentes.totalDe
import io.github.joako601.finanzas.ui.componentes.TarjetaKren
import io.github.joako601.finanzas.ui.componentes.TextoDiscreto
import io.github.joako601.finanzas.ui.componentes.TextoMontoAnimado
import io.github.joako601.finanzas.ui.componentes.enPantalla
import io.github.joako601.finanzas.ui.formatoCercano
import io.github.joako601.finanzas.ui.formatoMes
import io.github.joako601.finanzas.ui.tarjetas.EtiquetasEnLinea
import io.github.joako601.finanzas.ui.tema.TemaKren
import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.LocalDate
import kotlinx.datetime.plus
import kotlin.math.abs
import kotlin.math.roundToInt

/** El mes día por día: arriba lo que entra, abajo lo que sale. Se arrastra para leer un día. */
@Composable
internal fun CalendarioDeFijos(panorama: PanoramaFijos, hoy: LocalDate) {
    var indice by rememberSaveable { mutableIntStateOf(0) }
    var dia by rememberSaveable(indice) { mutableStateOf<Int?>(null) }
    val mes = panorama.meses[indice]
    val diaDeHoy = hoy.day.takeIf { indice == 0 }
    TarjetaKren(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(start = 20.dp, top = 8.dp, end = 20.dp, bottom = 4.dp)) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                CambiarMes(R.string.fijos_mes_anterior, giro = 180f, habilitado = indice > 0) { indice-- }
                Text(
                    stringResource(R.string.fijos_mes_y_anio, mes.primerDia.formatoMes(), mes.primerDia.year),
                    style = MaterialTheme.typography.titleMedium,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.weight(1f).semantics {
                        heading()
                        liveRegion = LiveRegionMode.Polite
                    },
                )
                CambiarMes(R.string.fijos_mes_siguiente, giro = 0f, habilitado = indice < panorama.meses.lastIndex) { indice++ }
            }
            Lectura(mes, dia, hoy)
            val descripcion = stringResource(R.string.fijos_dia_cd)
            val lectura = lecturaDe(mes, dia ?: diaDeHoy ?: 1, hoy)
            DiasDelMes(
                mes = mes,
                medida = panorama.mayorDeUnDia,
                hoy = diaDeHoy,
                elegido = dia,
                onElegir = { dia = it },
                modifier = Modifier.padding(top = 8.dp).semantics {
                    contentDescription = descripcion
                    stateDescription = lectura
                },
            )
            // "Hoy" va siempre; los números que chocan con él, no.
            val marcas = (listOf(1, 8, 15, 22, mes.dias).filter { diaDeHoy == null || abs(it - diaDeHoy) > 3 } + listOfNotNull(diaDeHoy)).sorted()
            EtiquetasEnLinea(marcas.map { (it - 1) / (mes.dias - 1f) }) {
                marcas.forEach {
                    Text(
                        if (it == diaDeHoy) stringResource(R.string.hoy) else it.toString(),
                        style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                        color = if (it == diaDeHoy) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            Text(
                stringResource(if (indice == 0) R.string.fijos_como_leer_hoy else R.string.fijos_como_leer),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(top = 8.dp, bottom = 12.dp),
            )
            panorama.pesado?.let { pesado ->
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                if (pesado.mes == mes) PorQuePesa(pesado, hoy) else IrAlMesPesado(pesado) { indice = panorama.meses.indexOf(pesado.mes) }
            }
        }
    }
}

@Composable
private fun CambiarMes(descripcion: Int, giro: Float, habilitado: Boolean, onClick: () -> Unit) {
    IconButton(onClick, enabled = habilitado) {
        Icon(painterResource(R.drawable.ic_flecha_derecha), stringResource(descripcion), Modifier.size(24.dp).rotate(giro))
    }
}

/** Sin día elegido, el total del mes; con uno, qué cae ese día. */
@Composable
private fun Lectura(mes: MesDeFijos, dia: Int?, hoy: LocalDate) {
    val delDia = dia?.let { mes.porDia[it].orEmpty() }
    val fijo = MaterialTheme.typography.titleMedium
    Row(Modifier.fillMaxWidth().padding(top = 4.dp), Arrangement.spacedBy(12.dp)) {
        Column(Modifier.weight(1f), Arrangement.spacedBy(2.dp)) {
            Etiqueta(if (dia == null) stringResource(R.string.fijos_salen) else mes.fecha(dia).formatoCercano(hoy, conDia = true).replaceFirstChar(Char::uppercase))
            when {
                delDia == null -> TextoMontoAnimado(mes.sale, fijo)
                else -> Text(
                    if (delDia.isEmpty()) stringResource(R.string.fijos_nada_ese_dia) else nombres(delDia.map { it.fijo }),
                    style = fijo,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        Column(horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(2.dp)) {
            if (delDia == null) {
                Etiqueta(stringResource(R.string.fijos_entran))
                TextoMontoAnimado(mes.entra, fijo)
            } else if (delDia.isNotEmpty()) {
                val neto = neto(delDia)
                Etiqueta(stringResource(if (neto.esNegativo) R.string.fijos_sale else R.string.fijos_entra))
                TextoDiscreto(
                    (if (neto.esNegativo) "−" else "+") + neto.absoluto().enPantalla(),
                    style = fijo,
                    color = if (neto.esNegativo) TemaKren.colores.gasto else TemaKren.colores.ingreso,
                )
            }
        }
    }
}

@Composable
private fun Etiqueta(texto: String) = Text(
    texto,
    style = MaterialTheme.typography.bodySmall.copy(fontFeatureSettings = "tnum"),
    color = MaterialTheme.colorScheme.onSurfaceVariant,
)

private fun neto(fechas: List<FechaDeFijo>): Dinero = fechas.totalDe(ClaseRegistro.INGRESO) - fechas.totalDe(ClaseRegistro.GASTO)

private fun MesDeFijos.fecha(dia: Int): LocalDate = primerDia.plus(dia - 1, DateTimeUnit.DAY)

/** Lo que oye TalkBack al recorrer los días. */
@Composable
private fun lecturaDe(mes: MesDeFijos, dia: Int, hoy: LocalDate): String {
    val fecha = mes.fecha(dia).formatoCercano(hoy, conDia = true)
    val delDia = mes.porDia[dia] ?: return stringResource(R.string.fijos_dia_nada_cd, fecha)
    val neto = neto(delDia)
    return stringResource(
        if (neto.esNegativo) R.string.fijos_dia_sale_cd else R.string.fijos_dia_entra_cd,
        fecha, nombres(delDia.map { it.fijo }), neto.absoluto().enPantalla(),
    )
}

/**
 * Al arrastrar rápido, el dedo cae junto a un día con algo más seguido que sobre él: a un día de
 * distancia, se va con ese. De uno en uno (TalkBack o el teclado) no se salta ninguno.
 */
internal fun diaConIman(dia: Int, anterior: Int, conAlgo: Set<Int>): Int =
    if (dia in conAlgo || abs(dia - anterior) <= 1) dia else listOf(dia - 1, dia + 1).firstOrNull { it in conAlgo } ?: dia

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun DiasDelMes(mes: MesDeFijos, medida: Dinero, hoy: Int?, elegido: Int?, onElegir: (Int) -> Unit, modifier: Modifier) {
    val haptica = LocalHapticFeedback.current
    val tinta = MaterialTheme.colorScheme.primary
    val gris = MaterialTheme.colorScheme.onSurfaceVariant
    val suave = MaterialTheme.colorScheme.surfaceVariant
    val pendiente = MaterialTheme.colorScheme.error
    val ingreso = TemaKren.colores.ingreso
    val valor = elegido ?: hoy ?: 1
    fun color(fechas: List<FechaDeFijo>, porVenir: Color) = when {
        fechas.any { it.estado == EstadoFijo.PENDIENTE } -> pendiente
        fechas.all { it.estado == EstadoFijo.YA_PASO } -> gris
        else -> porVenir
    }
    Slider(
        value = valor.toFloat(),
        onValueChange = {
            val dia = diaConIman(it.roundToInt(), valor, mes.porDia.keys)
            if (dia != elegido) {
                haptica.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                onElegir(dia)
            }
        },
        valueRange = 1f..mes.dias.toFloat(),
        steps = mes.dias - 2,
        modifier = modifier.fillMaxWidth().systemGestureExclusion(),
        thumb = {},
        track = {
            Canvas(Modifier.fillMaxWidth().height(134.dp)) {
                val ancho = 8.dp.toPx()
                val medio = size.height / 2
                val aire = 7.dp.toPx()
                fun x(dia: Int) = ancho / 2 + (size.width - ancho) * (dia - 1) / (mes.dias - 1)
                fun barra(dia: Int, monto: Dinero, color: Color, arriba: Boolean) {
                    if (!monto.esPositivo) return
                    val alto = (60.dp.toPx() * monto.pesoFrenteA(medida)).coerceAtLeast(ancho)
                    val y = if (arriba) medio - aire - alto else medio + aire
                    drawRoundRect(color, Offset(x(dia) - ancho / 2, y), Size(ancho, alto), CornerRadius(ancho / 2))
                }
                elegido?.let {
                    val franja = 14.dp.toPx()
                    drawRoundRect(suave, Offset(x(it) - franja / 2, 0f), Size(franja, size.height), CornerRadius(franja / 2))
                }
                for (dia in 1..mes.dias) {
                    drawCircle(if (dia == hoy) tinta else gris, if (dia == hoy) 3.dp.toPx() else 1.dp.toPx(), Offset(x(dia), medio))
                    val delDia = mes.porDia[dia] ?: continue
                    val (entran, salen) = delDia.partition { it.fijo.clase == ClaseRegistro.INGRESO }
                    barra(dia, entran.totalDe(ClaseRegistro.INGRESO), color(entran, ingreso), arriba = true)
                    barra(dia, salen.totalDe(ClaseRegistro.GASTO), color(salen, tinta), arriba = false)
                }
            }
        },
    )
}

@Composable
private fun IrAlMesPesado(pesado: MesPesado, onVer: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().clickable(role = Role.Button, onClick = onVer).heightIn(min = 64.dp).padding(vertical = 8.dp),
        Arrangement.spacedBy(12.dp),
        Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(stringResource(R.string.fijos_mes_pesado, pesado.mes.primerDia.formatoMes()), style = MaterialTheme.typography.titleMedium)
            Detalle(stringResource(R.string.fijos_mes_pesado_por, pesado.mes.sale.enPantalla(), pesado.por.fijo.nombre))
        }
        Icon(painterResource(R.drawable.ic_flecha_derecha), null, Modifier.size(20.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun PorQuePesa(pesado: MesPesado, hoy: LocalDate) {
    val cuando = pesado.por.fecha.formatoCercano(hoy)
    val porCobro = pesado.porCobro
    Column(Modifier.fillMaxWidth().padding(vertical = 12.dp)) {
        Text(
            stringResource(if (porCobro == null) R.string.fijos_pesa else R.string.fijos_pesa_aparta, pesado.por.fijo.nombre),
            style = MaterialTheme.typography.titleMedium,
        )
        Detalle(
            if (porCobro == null) {
                stringResource(R.string.fijos_pesa_cuando, cuando)
            } else {
                pluralStringResource(R.plurals.fijos_pesa_cobros, pesado.cobrosAntes, pesado.cobrosAntes, cuando, porCobro.enPantalla())
            },
        )
    }
}

@Composable
private fun Detalle(texto: String) = TextoDiscreto(
    texto,
    style = MaterialTheme.typography.bodyMedium.copy(fontFeatureSettings = "tnum"),
    color = MaterialTheme.colorScheme.onSurfaceVariant,
)
