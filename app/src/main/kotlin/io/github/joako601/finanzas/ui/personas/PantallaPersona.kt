package io.github.joako601.finanzas.ui.personas

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import io.github.joako601.finanzas.R
import io.github.joako601.finanzas.ui.componentes.enFrase
import io.github.joako601.finanzas.core.domain.dinero.Dinero
import io.github.joako601.finanzas.core.domain.libro.MovimientoConPersona
import io.github.joako601.finanzas.core.domain.libro.MovimientoResumido
import io.github.joako601.finanzas.core.domain.libro.PasoConPersona
import io.github.joako601.finanzas.core.domain.libro.fecha
import io.github.joako601.finanzas.core.ui.BotonPrincipal
import io.github.joako601.finanzas.core.ui.BotonSecundario
import io.github.joako601.finanzas.ui.componentes.IconoEnCirculo
import io.github.joako601.finanzas.ui.componentes.PantallaConLista
import io.github.joako601.finanzas.ui.componentes.TarjetaKren
import io.github.joako601.finanzas.ui.componentes.TextoDiscreto
import io.github.joako601.finanzas.ui.componentes.TextoMontoAnimado
import io.github.joako601.finanzas.ui.componentes.TituloSeccion
import io.github.joako601.finanzas.ui.componentes.enPantalla
import io.github.joako601.finanzas.ui.formatoCercano
import kotlin.math.max
import kotlinx.datetime.LocalDate
import kotlinx.datetime.daysUntil

internal class AccionesPersona(
    val editar: () -> Unit,
    /** `true` = le doy dinero (prestarle o pagarle); `false` = me lo da. */
    val mover: (leDoy: Boolean) -> Unit,
    val tocar: (MovimientoResumido) -> Unit,
    val cerrar: () -> Unit,
)

/** Una persona: cuánto se deben, desde cuándo y cada préstamo y pago (D-042). */
@Composable
internal fun PantallaPersona(persona: Persona, hoy: LocalDate, acciones: AccionesPersona, avisos: SnackbarHostState? = null) {
    PantallaConLista(
        persona.cuenta.nombre,
        acciones.cerrar,
        acciones = {
            IconButton(acciones.editar) { Icon(painterResource(R.drawable.ic_escribir), stringResource(R.string.editar_persona)) }
        },
        avisos = avisos,
    ) {
        item(key = "saldo") { TarjetaDeSaldo(persona, hoy) }
        item(key = "mover") {
            Row(Modifier.fillMaxWidth().padding(top = 16.dp), Arrangement.spacedBy(12.dp)) {
                val saldo = persona.saldo
                if (saldo.esPositivo) {
                    BotonPrincipal(stringResource(R.string.persona_boton_me_pago), { acciones.mover(false) }, Modifier.weight(1f))
                    BotonSecundario(stringResource(R.string.persona_boton_le_preste), { acciones.mover(true) }, Modifier.weight(1f))
                } else {
                    val dar = if (saldo.esNegativo) R.string.persona_boton_le_pague else R.string.persona_boton_le_preste
                    BotonPrincipal(stringResource(dar), { acciones.mover(true) }, Modifier.weight(1f))
                    BotonSecundario(stringResource(R.string.persona_boton_me_presto), { acciones.mover(false) }, Modifier.weight(1f))
                }
            }
        }
        val movimientos = persona.trato.movimientos.asReversed()
        if (movimientos.isNotEmpty()) {
            item(key = "movimientos") {
                TituloSeccion(stringResource(R.string.persona_movimientos), Modifier.padding(start = 4.dp, top = 20.dp, bottom = 8.dp))
                TarjetaKren(Modifier.fillMaxWidth()) {
                    movimientos.forEachIndexed { indice, movimiento ->
                        if (indice > 0) HorizontalDivider(Modifier.padding(start = 72.dp, end = 16.dp), color = MaterialTheme.colorScheme.outlineVariant)
                        FilaConPersona(movimiento, hoy) { acciones.tocar(movimiento.resumen) }
                    }
                }
            }
        }
    }
}

@Composable
private fun TarjetaDeSaldo(persona: Persona, hoy: LocalDate) {
    val tramos = remember(persona.trato, hoy) { persona.trato.tramos(hoy) }
    var elegido by remember(tramos) { mutableStateOf<Int?>(null) }
    val visto = elegido?.let { tramos[it] }
    val gris = MaterialTheme.colorScheme.onSurfaceVariant
    val detalle = MaterialTheme.typography.bodyMedium.copy(fontFeatureSettings = "tnum")
    TarjetaKren(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(start = 20.dp, top = 20.dp, end = 20.dp, bottom = 16.dp), Arrangement.spacedBy(4.dp)) {
            Column(Modifier.semantics(mergeDescendants = true) { liveRegion = LiveRegionMode.Polite }, Arrangement.spacedBy(4.dp)) {
                Text(if (visto == null) situacion(persona.saldo) else situacionEn(visto, hoy), style = detalle, color = gris)
                TextoMontoAnimado((visto?.queda ?: persona.saldo).absoluto(), MaterialTheme.typography.displayLarge)
                TextoDiscreto(if (visto == null) desdeCuando(persona.trato.desde, hoy) else quePaso(visto), color = gris, style = detalle)
            }
            // Con un solo tramo sería una barra que repite la cifra.
            if (tramos.size > 1) {
                Escalera(tramos, hoy, elegido, { elegido = it }, Modifier.padding(top = 12.dp))
                Row(Modifier.fillMaxWidth().padding(top = 4.dp), Arrangement.SpaceBetween) {
                    val pie = MaterialTheme.typography.bodySmall.copy(fontFeatureSettings = "tnum")
                    Text(tramos.first().fecha.formatoCercano(hoy), style = pie, color = gris)
                    Text(stringResource(R.string.hoy), style = pie, color = gris)
                }
                val dosLados = tramos.any { it.queda.esPositivo } && tramos.any { it.queda.esNegativo }
                Text(
                    stringResource(
                        when {
                            visto != null -> R.string.persona_escalera_volver
                            dosLados -> R.string.persona_escalera_dos_lados
                            else -> R.string.persona_escalera_linea
                        },
                    ),
                    Modifier.padding(top = 4.dp),
                    style = MaterialTheme.typography.bodySmall,
                    color = gris,
                )
            }
        }
    }
}

@Composable
private fun situacion(saldo: Dinero): String =
    stringResource(if (saldo.esPositivo) R.string.te_debe else if (saldo.esNegativo) R.string.le_debes else R.string.a_mano)

@Composable
private fun situacionEn(tramo: MovimientoConPersona, hoy: LocalDate): String = stringResource(
    if (tramo.queda.esPositivo) R.string.persona_el_dia_te_debia else if (tramo.queda.esNegativo) R.string.persona_el_dia_le_debias else R.string.persona_el_dia_a_mano,
    tramo.fecha.formatoCercano(hoy),
)

@Composable
private fun desdeCuando(desde: LocalDate?, hoy: LocalDate): String {
    if (desde == null) return stringResource(R.string.persona_sin_movimientos)
    val dias = desde.daysUntil(hoy)
    val fecha = enFrase(desde, hoy)
    return if (dias > 0) pluralStringResource(R.plurals.persona_desde_hace, dias, fecha, dias) else stringResource(R.string.persona_desde, fecha)
}

/** "Te pagó $300.00 en Efectivo." */
@Composable
private fun quePaso(movimiento: MovimientoConPersona): String {
    val paso = nombreDe(movimiento.paso)
    val monto = movimiento.cambio.absoluto().enPantalla()
    val cuenta = movimiento.cuentaPropia ?: return stringResource(R.string.persona_paso_monto, paso, monto)
    return stringResource(if (movimiento.cambio.esPositivo) R.string.persona_paso_de else R.string.persona_paso_en, paso, monto, cuenta)
}

private val MovimientoConPersona.cuentaPropia: String?
    get() = listOfNotNull(resumen.cuenta, resumen.contraparte).firstOrNull { it != resumen.persona }?.nombre

@Composable
private fun nombreDe(paso: PasoConPersona): String = stringResource(
    when (paso) {
        PasoConPersona.LE_PRESTASTE -> R.string.persona_le_prestaste
        PasoConPersona.LE_PAGASTE -> R.string.persona_le_pagaste
        PasoConPersona.TE_PAGO -> R.string.persona_te_pago
        PasoConPersona.TE_PRESTO -> R.string.persona_te_presto
        PasoConPersona.YA_TE_DEBIA -> R.string.persona_ya_te_debia
        PasoConPersona.YA_LE_DEBIAS -> R.string.persona_ya_le_debias
        PasoConPersona.AJUSTE -> R.string.ajuste_de_saldo
    },
)

/**
 * Lo que se han debido, a lo largo del tiempo: arriba de la línea te debe, abajo le debes. Al tocar un
 * tramo se ve cuánto era; TalkBack lee lo mismo en la lista de abajo.
 */
@Composable
private fun Escalera(tramos: List<MovimientoConPersona>, hoy: LocalDate, elegido: Int?, onElegir: (Int?) -> Unit, modifier: Modifier) {
    val inicio = tramos.first().fecha
    val dias = inicio.daysUntil(hoy).toFloat()
    // Dónde empieza cada tramo, de 0 a 1; el último termina hoy.
    val orillas = remember(tramos, hoy) { tramos.map { inicio.daysUntil(it.fecha) / dias } + 1f }
    val arriba = max(0L, tramos.maxOf { it.queda.centavos }).toFloat()
    val abajo = max(0L, -tramos.minOf { it.queda.centavos }).toFloat()
    val tinta = MaterialTheme.colorScheme.onSurface
    val suave = MaterialTheme.colorScheme.surfaceVariant
    val linea = MaterialTheme.colorScheme.outline
    val descripcion = stringResource(R.string.persona_escalera_cd)
    Canvas(
        modifier
            .fillMaxWidth()
            .height(92.dp)
            .semantics { contentDescription = descripcion }
            .pointerInput(tramos, elegido) {
                detectTapGestures { toque ->
                    val tocado = tramos.indices.last { it == 0 || orillas[it] <= toque.x / size.width }
                    onElegir(tocado.takeIf { it != elegido })
                }
            },
    ) {
        val filo = 3.dp.toPx()
        val escala = (size.height - filo) / (arriba + abajo)
        val cero = filo / 2 + arriba * escala
        tramos.forEachIndexed { i, tramo ->
            val x = orillas[i] * size.width
            val ancho = max(filo, orillas[i + 1] * size.width - x)
            val y = cero - tramo.queda.centavos * escala
            drawRect(if (i == elegido) tinta else suave, Offset(x, minOf(y, cero)), Size(ancho, kotlin.math.abs(y - cero)))
            drawRect(tinta, Offset(x, y - filo / 2), Size(ancho, filo))
        }
        drawLine(linea, Offset(0f, cero), Offset(size.width, cero), 1.dp.toPx(), StrokeCap.Round)
    }
}

@Composable
private fun FilaConPersona(movimiento: MovimientoConPersona, hoy: LocalDate, onTocar: () -> Unit) {
    val fecha = if (movimiento.fecha == hoy) stringResource(R.string.hoy) else movimiento.fecha.formatoCercano(hoy)
    val cuenta = movimiento.cuentaPropia
    // Un saldo inicial o un ajuste traen un texto propio que repetiría el nombre.
    val nota = movimiento.resumen.movimiento.descripcion.takeIf { cuenta != null && it.isNotBlank() }
    val icono = when (movimiento.paso) {
        PasoConPersona.LE_PRESTASTE, PasoConPersona.LE_PAGASTE -> R.drawable.ic_sale
        PasoConPersona.TE_PAGO, PasoConPersona.TE_PRESTO -> R.drawable.ic_volver
        PasoConPersona.YA_TE_DEBIA, PasoConPersona.YA_LE_DEBIAS, PasoConPersona.AJUSTE -> R.drawable.ic_guion
    }
    val queda = movimiento.queda
    ListItem(
        modifier = Modifier.clickable(onClick = onTocar),
        colors = ListItemDefaults.colors(containerColor = Color.Transparent),
        leadingContent = { IconoEnCirculo(icono) },
        headlineContent = { Text(nombreDe(movimiento.paso), style = MaterialTheme.typography.titleMedium) },
        supportingContent = {
            Text(
                listOfNotNull(listOfNotNull(fecha, cuenta).joinToString(" · "), nota).joinToString("\n"),
                style = MaterialTheme.typography.bodyMedium.copy(fontFeatureSettings = "tnum"),
            )
        },
        trailingContent = {
            Column(horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(2.dp)) {
                TextoDiscreto(movimiento.cambio.absoluto().enPantalla(), style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface)
                TextoDiscreto(
                    when {
                        queda.esCero -> stringResource(R.string.persona_quedo_a_mano)
                        queda.esPositivo -> stringResource(R.string.persona_debia, queda.enPantalla())
                        else -> stringResource(R.string.persona_debias, queda.absoluto().enPantalla())
                    },
                    style = MaterialTheme.typography.bodyMedium.copy(fontFeatureSettings = "tnum"),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        },
    )
}
