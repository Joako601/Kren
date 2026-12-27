package io.github.joako601.finanzas.ui.metas

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import io.github.joako601.finanzas.R
import io.github.joako601.finanzas.ui.componentes.cuerpoConCifras
import io.github.joako601.finanzas.ui.componentes.CifraConNota
import io.github.joako601.finanzas.ui.componentes.SeparadorDeFila
import io.github.joako601.finanzas.ui.componentes.diaDe
import io.github.joako601.finanzas.core.domain.dinero.Dinero
import io.github.joako601.finanzas.core.domain.libro.MovimientoResumido
import io.github.joako601.finanzas.core.domain.metas.AnalisisTope
import io.github.joako601.finanzas.core.domain.metas.ResumenTopesMes
import io.github.joako601.finanzas.ui.componentes.PantallaConLista
import io.github.joako601.finanzas.ui.componentes.TarjetaKren
import io.github.joako601.finanzas.ui.componentes.TextoDiscreto
import io.github.joako601.finanzas.ui.componentes.TituloSeccion
import io.github.joako601.finanzas.ui.componentes.enPantalla
import io.github.joako601.finanzas.ui.formatoCercano
import io.github.joako601.finanzas.ui.formatoMesEnFrase
import io.github.joako601.finanzas.ui.tema.TemaKren
import kotlinx.datetime.LocalDate

internal class AccionesTope(
    val editar: () -> Unit,
    /** Abre el gasto en Inicio para corregirlo. */
    val tocar: (MovimientoResumido) -> Unit,
    val cerrar: () -> Unit,
)

/** Un tope: lo que queda, cómo ha ido en los últimos meses y cada gasto de este (D-043). */
@Composable
internal fun PantallaTope(analisis: AnalisisTope, resumen: ResumenTopesMes, acciones: AccionesTope) {
    PantallaConLista(
        analisis.categoria.nombre,
        acciones.cerrar,
        acciones = {
            IconButton(acciones.editar) { Icon(painterResource(R.drawable.ic_escribir), stringResource(R.string.topes_editar)) }
        },
    ) {
        item(key = "tope") { TarjetaDeTope(analisis, resumen) }
        item(key = "gastos") {
            TituloSeccion(stringResource(R.string.topes_gastos_de, resumen.hoy.formatoMesEnFrase()), Modifier.padding(start = 4.dp, top = 20.dp, bottom = 8.dp))
            TarjetaKren(Modifier.fillMaxWidth()) {
                if (analisis.movimientosMesActual.isEmpty()) {
                    Text(
                        stringResource(R.string.topes_sin_movimientos),
                        Modifier.padding(20.dp),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                analisis.movimientosMesActual.forEachIndexed { indice, gasto ->
                    if (indice > 0) SeparadorDeFila(16.dp)
                    FilaDeGasto(gasto, resumen.hoy) { acciones.tocar(gasto) }
                }
            }
        }
    }
}

@Composable
private fun TarjetaDeTope(analisis: AnalisisTope, resumen: ResumenTopesMes) {
    val meses = remember(analisis.gasto, resumen.hoy) { analisis.gasto.meses(resumen.hoy) }
    var elegido by remember(meses) { mutableStateOf<Int?>(null) }
    val visto = elegido?.let { meses[it] }
    val pasado = analisis.excedente.esPositivo
    TarjetaKren(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(20.dp)) {
            CifraConNota(
                titulo = when {
                    visto != null -> stringResource(R.string.topes_en_mes_gastaste, visto.mes.formatoMesEnFrase())
                    pasado -> stringResource(R.string.topes_te_pasaste)
                    else -> stringResource(R.string.topes_te_quedan)
                },
                monto = visto?.gastado ?: if (pasado) analisis.excedente else analisis.restante,
                nota = if (visto != null) notaDelMes(visto.gastado, analisis.tope.limiteMensual) else notaDeHoy(analisis, resumen),
                color = if (visto == null && pasado) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface,
            )
            MesesContraTope(analisis.gasto, analisis.tope.limiteMensual, resumen.hoy, elegido, { elegido = it }, Modifier.padding(top = 20.dp))
            Text(
                if (visto == null) stringResource(R.string.topes_linea_toca) else stringResource(R.string.topes_linea_vuelve, resumen.hoy.formatoMesEnFrase()),
                Modifier.padding(top = 12.dp),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            if (visto == null && !pasado) TextoDiscreto(ritmoDe(analisis, resumen.diaDelMes), Modifier.padding(top = 12.dp), style = cuerpoConCifras)
        }
    }
}

@Composable
private fun notaDeHoy(analisis: AnalisisTope, resumen: ResumenTopesMes): String {
    val tope = analisis.tope.limiteMensual.enPantalla()
    val fin = LocalDate(resumen.hoy.year, resumen.hoy.month, resumen.diasDelMes)
    return when {
        analisis.excedente.esPositivo -> stringResource(R.string.topes_nota_pasado, analisis.gasto.esteMes.enPantalla(), tope)
        analisis.restante.esCero -> stringResource(R.string.topes_nota_justo, tope)
        resumen.diasRestantes == 1 -> stringResource(R.string.topes_nota_ultimo_dia, tope)
        else -> stringResource(R.string.topes_nota, tope, fin.formatoCercano(resumen.hoy), analisis.disponiblePorDiaRestante.enPantalla())
    }
}

@Composable
private fun notaDelMes(gastado: Dinero, tope: Dinero): String = when {
    gastado > tope -> stringResource(R.string.topes_mes_de_mas, (gastado - tope).enPantalla())
    gastado < tope -> stringResource(R.string.topes_mes_de_menos, (tope - gastado).enPantalla())
    else -> stringResource(R.string.topes_mes_igual)
}

/** Menos de un peso de diferencia es ir a la par. */
@Composable
private fun ritmoDe(analisis: AnalisisTope, dia: Int): String {
    val diferencia = analisis.adelantado.absoluto()
    if (diferencia < Dinero.pesos(1)) return stringResource(R.string.topes_a_la_par)
    return stringResource(if (analisis.adelantado.esPositivo) R.string.topes_de_mas_hoy else R.string.topes_de_menos_hoy, diferencia.enPantalla(), dia)
}

/** La nota del gasto o, si no tiene, su fecha: el nombre de la categoría ya es el título de la pantalla. */
@Composable
private fun FilaDeGasto(gasto: MovimientoResumido, hoy: LocalDate, onTocar: () -> Unit) {
    val dia = diaDe(gasto.movimiento.fecha, hoy)
    val nota = gasto.movimiento.descripcion.ifBlank { null }
    val detalle = listOfNotNull(dia.takeIf { nota != null }, gasto.cuenta?.nombre).joinToString(" · ")
    ListItem(
        modifier = Modifier.clickable(onClickLabel = stringResource(R.string.editar), role = Role.Button, onClick = onTocar),
        colors = ListItemDefaults.colors(containerColor = Color.Transparent),
        headlineContent = { Text(nota ?: dia, style = MaterialTheme.typography.titleMedium) },
        supportingContent = if (detalle.isEmpty()) null else {
            { Text(detalle, style = cuerpoConCifras) }
        },
        trailingContent = {
            TextoDiscreto("−" + gasto.monto.enPantalla(), style = MaterialTheme.typography.titleMedium, color = TemaKren.colores.gasto)
        },
    )
}
