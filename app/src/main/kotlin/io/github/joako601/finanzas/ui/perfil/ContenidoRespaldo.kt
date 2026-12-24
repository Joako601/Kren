package io.github.joako601.finanzas.ui.perfil

import io.github.joako601.finanzas.core.domain.recordatorios.PlanRecordatorios.DIAS_RESPALDO_RECIENTE
import android.text.format.Formatter
import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.joako601.finanzas.R
import io.github.joako601.finanzas.core.data.respaldo.ResumenRespaldo
import io.github.joako601.finanzas.core.ui.BotonPrincipal
import io.github.joako601.finanzas.core.ui.BotonSecundario
import io.github.joako601.finanzas.ui.componentes.OpcionesEnFila
import io.github.joako601.finanzas.ui.formatoCorto
import io.github.joako601.finanzas.ui.formatoDiaYMes
import io.github.joako601.finanzas.ui.respaldo.DatosRespaldo
import io.github.joako601.finanzas.ui.respaldo.EstadoRespaldo
import io.github.joako601.finanzas.ui.respaldo.PeriodoCsv
import io.github.joako601.finanzas.ui.respaldo.RespaldoHecho
import io.github.joako601.finanzas.ui.tema.TemaKren
import kotlinx.datetime.LocalDate
import kotlinx.datetime.daysUntil

/** Respaldo y exportación: qué falta por respaldar, crear, comprobar o restaurar un archivo y el CSV por periodo. */
@Composable
internal fun ContenidoRespaldo(
    estado: EstadoRespaldo,
    datos: DatosRespaldo?,
    hoy: LocalDate,
    periodo: PeriodoCsv,
    onPeriodo: (PeriodoCsv) -> Unit,
    onCrear: () -> Unit,
    onComprobar: () -> Unit,
    onRestaurar: () -> Unit,
    onExportar: () -> Unit,
) {
    val libre = estado.tarea == null
    Grupo(titulo = null) {
        UltimoRespaldo(estado.ultimo, datos, hoy)
        Text(
            text = stringResource(R.string.explicacion_respaldo),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        BotonPrincipal(texto = stringResource(R.string.crear_respaldo), onClick = onCrear, habilitado = libre)
    }
    if (datos != null) {
        Grupo(R.string.respaldo_que_guarda) { QueGuarda(datos.resumen) }
    }
    Grupo(R.string.respaldo_archivo, filas = true) {
        FilaAjuste(
            icono = R.drawable.ic_palomita,
            titulo = stringResource(R.string.comprobar_respaldo),
            ayuda = stringResource(R.string.comprobar_respaldo_ayuda),
            onClick = onComprobar,
            habilitado = libre,
        )
        FilaAjuste(
            icono = R.drawable.ic_restaurar,
            titulo = stringResource(R.string.restaurar_respaldo),
            ayuda = stringResource(R.string.restaurar_respaldo_ayuda),
            onClick = onRestaurar,
            habilitado = libre,
            conDivisor = false,
        )
    }
    if (estado.hechos.isNotEmpty()) {
        Grupo(R.string.respaldo_hechos, filas = true, nota = R.string.respaldo_hechos_nota) {
            estado.hechos.forEachIndexed { i, hecho ->
                if (i > 0) HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                FilaRespaldo(hecho)
            }
        }
    }
    Grupo(R.string.exportar_titulo) {
        val cuantos = datos?.porPeriodo?.get(periodo) ?: 0
        OpcionesEnFila(
            opciones = PeriodoCsv.entries,
            elegida = periodo,
            etiqueta = {
                stringResource(
                    when (it) {
                        PeriodoCsv.MES -> R.string.exportar_mes
                        PeriodoCsv.ANIO -> R.string.exportar_anio
                        PeriodoCsv.TODO -> R.string.exportar_todo
                    },
                )
            },
            onElegir = onPeriodo,
        )
        Text(
            text = pluralStringResource(R.plurals.exportar_nota, cuantos, cuantos),
            style = MaterialTheme.typography.bodySmall.copy(fontFeatureSettings = "tnum"),
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        BotonSecundario(
            texto = stringResource(R.string.exportar_movimientos),
            onClick = onExportar,
            habilitado = libre && cuantos > 0,
        )
    }
}

@Composable
private fun UltimoRespaldo(ultimo: LocalDate?, datos: DatosRespaldo?, hoy: LocalDate) {
    Row(
        Modifier.semantics(mergeDescendants = true) { },
        horizontalArrangement = Arrangement.spacedBy(16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        AnilloRespaldo(ultimo?.daysUntil(hoy))
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(
                text = if (ultimo != null) {
                    stringResource(R.string.ultimo_respaldo, ultimo.formatoDiaYMes(hoy))
                } else {
                    stringResource(R.string.sin_respaldo)
                },
                style = MaterialTheme.typography.titleMedium,
            )
            val sinGuardar = datos?.nuevos ?: datos?.resumen?.movimientos?.takeIf { ultimo == null }
            val detalle = when {
                sinGuardar == null -> null
                ultimo == null -> if (sinGuardar > 0) pluralStringResource(R.plurals.respaldo_en_riesgo, sinGuardar, sinGuardar) else null
                sinGuardar == 0 -> stringResource(R.string.respaldo_sin_nuevos)
                else -> pluralStringResource(R.plurals.respaldo_nuevos, sinGuardar, sinGuardar)
            }
            if (detalle != null) {
                Text(
                    text = detalle,
                    style = MaterialTheme.typography.bodyMedium,
                    color = if (ultimo == null) TemaKren.colores.aviso else MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

@Composable
private fun QueGuarda(resumen: ResumenRespaldo) {
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Dato(R.string.respaldo_movimientos, resumen.movimientos)
        Dato(R.string.respaldo_cuentas, resumen.cuentas)
        Dato(R.string.respaldo_pagos_fijos, resumen.pagosFijos)
        Dato(R.string.respaldo_metas, resumen.metas)
    }
}

@Composable
private fun RowScope.Dato(@StringRes etiqueta: Int, cuantos: Int) {
    val estilo = MaterialTheme.typography.labelSmall
    Column(Modifier.weight(1f).semantics(mergeDescendants = true) { }, verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(
            text = stringResource(etiqueta),
            style = estilo,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            // Cuatro en un renglón: con la letra grande se achica lo justo en vez de cortarse.
            autoSize = TextAutoSize.StepBased(minFontSize = 9.sp, maxFontSize = estilo.fontSize),
        )
        Text(cuantos.toString(), style = MaterialTheme.typography.headlineSmall.copy(fontFeatureSettings = "tnum"), maxLines = 1)
    }
}

@Composable
private fun FilaRespaldo(hecho: RespaldoHecho) {
    Column(
        Modifier.fillMaxWidth().padding(vertical = 12.dp).semantics(mergeDescendants = true) { },
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        Text(hecho.fecha.formatoCorto(), style = MaterialTheme.typography.titleMedium)
        Text(
            stringResource(
                R.string.respaldo_detalle,
                pluralStringResource(R.plurals.filtro_conteo, hecho.movimientos, hecho.movimientos),
                Formatter.formatShortFileSize(LocalContext.current, hecho.bytes.toLong()),
            ),
            style = MaterialTheme.typography.bodyMedium.copy(fontFeatureSettings = "tnum"),
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

/** Días desde el último respaldo: el anillo se llena hacia el mes y pasa a aviso después. */
@Composable
internal fun AnilloRespaldo(dias: Int?, modifier: Modifier = Modifier) {
    val color = if (dias != null && dias <= DIAS_RESPALDO_RECIENTE) TemaKren.colores.ingreso else TemaKren.colores.aviso
    // Decorativo: la fecha escrita al lado dice lo mismo.
    Box(modifier.size(64.dp).clearAndSetSemantics { }, contentAlignment = Alignment.Center) {
        CircularProgressIndicator(
            progress = { ((dias ?: DIAS_RESPALDO_RECIENTE).toFloat() / DIAS_RESPALDO_RECIENTE).coerceIn(0f, 1f) },
            modifier = Modifier.fillMaxSize(),
            color = color,
            trackColor = MaterialTheme.colorScheme.surfaceVariant,
            strokeWidth = 5.dp,
        )
        Icon(painterResource(R.drawable.ic_respaldo), contentDescription = null, tint = color)
    }
}
