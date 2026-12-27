package io.github.joako601.finanzas.ui.metas

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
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
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.BiasAlignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import io.github.joako601.finanzas.R
import io.github.joako601.finanzas.ui.componentes.cuerpoConCifras
import io.github.joako601.finanzas.ui.componentes.CifraConNota
import io.github.joako601.finanzas.ui.componentes.SeparadorDeFila
import io.github.joako601.finanzas.ui.componentes.diaDe
import io.github.joako601.finanzas.core.domain.dinero.Dinero
import io.github.joako601.finanzas.core.domain.metas.AnalisisMetaAhorro
import io.github.joako601.finanzas.core.domain.metas.EstadoMetaAhorro
import io.github.joako601.finanzas.core.domain.metas.HistoriaDeMeta
import io.github.joako601.finanzas.core.domain.metas.MetaAhorro
import io.github.joako601.finanzas.core.domain.metas.PasoDeMeta
import io.github.joako601.finanzas.core.ui.BotonPrincipal
import io.github.joako601.finanzas.core.ui.BotonSecundario
import io.github.joako601.finanzas.ui.componentes.ErrorAlGuardar
import io.github.joako601.finanzas.ui.componentes.IconoEnCirculo
import io.github.joako601.finanzas.ui.componentes.PantallaConLista
import io.github.joako601.finanzas.ui.componentes.TarjetaKren
import io.github.joako601.finanzas.ui.componentes.TextoDiscreto
import io.github.joako601.finanzas.ui.componentes.TituloSeccion
import io.github.joako601.finanzas.ui.componentes.enPantalla
import io.github.joako601.finanzas.ui.formatoCercano
import io.github.joako601.finanzas.ui.formatoMesEnFrase
import kotlin.math.max
import kotlinx.datetime.LocalDate
import kotlinx.datetime.daysUntil

internal class AccionesMeta(
    val editar: () -> Unit,
    val mover: (saca: Boolean) -> Unit,
    val reactivar: () -> Unit,
    val cerrar: () -> Unit,
)

/** Una meta: lo que llevas, a dónde vas a ese paso y cada vez que apartaste o sacaste (D-043). */
@Composable
internal fun PantallaMeta(analisis: AnalisisMetaAhorro, historia: HistoriaDeMeta, hoy: LocalDate, errorAlReactivar: Boolean, acciones: AccionesMeta) {
    PantallaConLista(
        analisis.meta.nombre,
        acciones.cerrar,
        acciones = {
            IconButton(acciones.editar) { Icon(painterResource(R.drawable.ic_escribir), stringResource(R.string.ahorro_editar)) }
        },
    ) {
        item(key = "avance") { TarjetaDeMeta(analisis, historia, hoy) }
        item(key = "mover") {
            Column(Modifier.padding(top = 16.dp), Arrangement.spacedBy(8.dp)) {
                BotonesDeMeta(analisis, acciones)
                ErrorAlGuardar(errorAlReactivar)
            }
        }
        if (historia.movimientos.isNotEmpty()) {
            item(key = "movimientos") {
                TituloSeccion(stringResource(R.string.ahorro_lo_que_has_apartado), Modifier.padding(start = 4.dp, top = 20.dp, bottom = 8.dp))
                TarjetaKren(Modifier.fillMaxWidth()) {
                    historia.movimientos.asReversed().forEachIndexed { indice, paso ->
                        if (indice > 0) SeparadorDeFila()
                        FilaDePaso(paso, hoy)
                    }
                }
            }
        }
    }
}

@Composable
private fun BotonesDeMeta(analisis: AnalisisMetaAhorro, acciones: AccionesMeta) {
    val junta = analisis.estado == EstadoMetaAhorro.COMPLETADA
    Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(12.dp)) {
        val mitad = Modifier.weight(1f)
        when {
            analisis.meta.archivada -> BotonPrincipal(stringResource(R.string.ahorro_reactivar), acciones.reactivar, mitad)
            junta -> BotonPrincipal(stringResource(R.string.ahorro_usarla), { acciones.mover(true) }, mitad)
            else -> BotonPrincipal(stringResource(R.string.ahorro_apartar), { acciones.mover(false) }, mitad)
        }
        when {
            junta && !analisis.meta.archivada -> BotonSecundario(stringResource(R.string.ahorro_apartar_mas), { acciones.mover(false) }, mitad)
            analisis.meta.apartado.esPositivo -> BotonSecundario(stringResource(R.string.ahorro_sacar), { acciones.mover(true) }, mitad)
        }
    }
}

@Composable
private fun TarjetaDeMeta(analisis: AnalisisMetaAhorro, historia: HistoriaDeMeta, hoy: LocalDate) {
    val meta = analisis.meta
    val dias = historia.dias
    val junta = analisis.estado == EstadoMetaAhorro.COMPLETADA
    // El logo se arma solo si se junta mientras se ve la pantalla; si ya estaba junta, no hay nada que celebrar.
    val yaEstaba = rememberSaveable { junta }
    var elegido by remember(dias) { mutableStateOf<Int?>(null) }
    val visto = elegido?.let { dias[it] }
    TarjetaKren(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(20.dp)) {
            CifraConNota(
                titulo = when {
                    visto != null -> stringResource(R.string.ahorro_el_dia_llevabas, visto.fecha.formatoCercano(hoy))
                    junta -> stringResource(R.string.ahorro_ya_la_juntaste)
                    else -> stringResource(R.string.ahorro_llevas)
                },
                monto = visto?.lleva ?: meta.apartado,
                nota = when {
                    visto != null -> stringResource(
                        if (visto.monto.esNegativo) R.string.ahorro_ese_dia_sacaste else R.string.ahorro_ese_dia_apartaste,
                        visto.monto.absoluto().enPantalla(),
                    )
                    junta -> stringResource(R.string.ahorro_nota_junta, meta.objetivo.enPantalla())
                    else -> stringResource(R.string.ahorro_nota, meta.objetivo.enPantalla(), analisis.faltante.enPantalla())
                },
            )
            if (junta && !yaEstaba) {
                BarraProgresoMeta(analisis.fraccionAvance, analisis.estado, analisis.porcentajeEntero, Modifier.padding(top = 16.dp), reciente = true)
            }
            // Con un solo día sería una barra que repite la cifra.
            if (dias.size > 1) {
                EscaleraDeMeta(dias, meta, hoy, elegido, { elegido = it }, Modifier.padding(top = 20.dp))
                Text(
                    stringResource(if (visto == null) R.string.ahorro_escalera_linea else R.string.persona_escalera_volver),
                    Modifier.padding(top = 8.dp),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            if (!junta && !meta.archivada) TextoDiscreto(aDondeVas(analisis, historia, hoy), Modifier.padding(top = 16.dp), style = cuerpoConCifras)
        }
    }
}

/** Lo que pide la fecha y a dónde se llega al paso que se lleva; lo que no se sabe no se dice. */
@Composable
private fun aDondeVas(analisis: AnalisisMetaAhorro, historia: HistoriaDeMeta, hoy: LocalDate): String {
    val ritmo = historia.ritmo
    val fecha = analisis.meta.fechaLimite
    if (fecha == null) {
        ritmo ?: return stringResource(R.string.ahorro_paso_falta)
        return stringResource(R.string.ahorro_paso_sin_fecha, ritmo.alMes.enPantalla(), ritmo.llegaria.formatoMesEnFrase(hoy))
    }
    val quedan = hoy.daysUntil(fecha)
    if (quedan <= 0) return stringResource(R.string.ahorro_paso_vencida, fecha.formatoCercano(hoy))
    val cuota = analisis.cuotaQuincenal?.enPantalla()
    val pide = when {
        cuota == null -> pluralStringResource(R.plurals.ahorro_quedan_dias, quedan, quedan)
        ritmo == null -> stringResource(R.string.ahorro_llegas_el, cuota, fecha.formatoCercano(hoy))
        else -> stringResource(R.string.ahorro_llegas_a_tiempo, cuota)
    }
    val lleva = ritmo?.llegaria?.let {
        stringResource(if (it > fecha) R.string.ahorro_paso_despues else R.string.ahorro_paso_antes, it.formatoMesEnFrase(hoy))
    }
    return listOfNotNull(pide, lleva).joinToString(" ")
}

/**
 * Lo apartado a lo largo del tiempo, con la meta como línea de arriba y, si tiene fecha, el camino que
 * falta en puntos. Al tocar un tramo se ve cuánto se llevaba; TalkBack lee lo mismo en la lista de abajo.
 */
@Composable
private fun EscaleraDeMeta(dias: List<PasoDeMeta>, meta: MetaAhorro, hoy: LocalDate, elegido: Int?, onElegir: (Int?) -> Unit, modifier: Modifier) {
    val inicio = dias.first().fecha
    val fin = meta.fechaLimite?.takeIf { it > hoy && meta.apartado < meta.objetivo }
    val largo = max(1, inicio.daysUntil(fin ?: hoy)).toFloat()
    val enHoy = inicio.daysUntil(hoy) / largo
    // Dónde empieza cada tramo, de 0 a 1; el último termina hoy.
    val orillas = remember(dias, enHoy) { dias.map { inicio.daysUntil(it.fecha) / largo } + enHoy }
    val techo = max(meta.objetivo.centavos, dias.maxOf { it.lleva.centavos }).toFloat()
    val colores = MaterialTheme.colorScheme
    val descripcion = stringResource(R.string.ahorro_escalera_cd)
    Column(modifier.fillMaxWidth(), Arrangement.spacedBy(8.dp)) {
        Canvas(
            Modifier
                .fillMaxWidth()
                .height(116.dp)
                .semantics { contentDescription = descripcion }
                .pointerInput(dias, elegido, enHoy) {
                    detectTapGestures { toque ->
                        val x = toque.x / size.width
                        val tocado = if (x > enHoy) null else dias.indices.last { it == 0 || orillas[it] <= x }
                        onElegir(tocado.takeIf { it != elegido })
                    }
                },
        ) {
            val filo = 3.dp.toPx()
            val base = size.height - filo / 2
            fun x(fraccion: Float) = fraccion * size.width
            fun y(monto: Dinero) = base - monto.centavos / techo * (base - filo / 2)
            val camino = Path().apply {
                // Lo apartado antes de que hubiera historial ya estaba ahí.
                moveTo(0f, y(dias.first().lleva - dias.first().monto))
                dias.forEachIndexed { i, dia ->
                    lineTo(x(orillas[i]), y(dia.lleva))
                    lineTo(x(orillas[i + 1]), y(dia.lleva))
                }
            }
            dias.forEachIndexed { i, dia ->
                val ancho = max(filo, x(orillas[i + 1]) - x(orillas[i]))
                drawRect(if (i == elegido) colores.onSurface else colores.surfaceVariant, Offset(x(orillas[i]), y(dia.lleva)), Size(ancho, base - y(dia.lleva)))
            }
            val raya = 2.dp.toPx()
            drawLine(colores.outlineVariant, Offset(0f, base), Offset(size.width, base), raya)
            drawLine(colores.onSurfaceVariant, Offset(0f, y(meta.objetivo)), Offset(size.width, y(meta.objetivo)), raya)
            val hoyAqui = Offset(x(enHoy), y(dias.last().lleva))
            if (fin != null) {
                val puntos = PathEffect.dashPathEffect(floatArrayOf(2.dp.toPx(), 7.dp.toPx()))
                drawLine(colores.onSurfaceVariant, hoyAqui, Offset(size.width, y(meta.objetivo)), raya, StrokeCap.Round, puntos)
            }
            drawPath(camino, colores.onSurface, style = Stroke(filo, cap = StrokeCap.Round, join = StrokeJoin.Round))
            drawCircle(colores.surfaceContainerLowest, 7.dp.toPx(), hoyAqui)
            drawCircle(colores.onSurface, 5.dp.toPx(), hoyAqui)
        }
        val pie = MaterialTheme.typography.bodySmall.copy(fontFeatureSettings = "tnum")
        val hoyTexto = stringResource(R.string.hoy)
        Box(Modifier.fillMaxWidth()) {
            Text(inicio.formatoCercano(hoy), style = pie, color = colores.onSurfaceVariant)
            // Cerca de una orilla taparía su fecha.
            if (fin != null && enHoy in 0.25f..0.75f) {
                Text(hoyTexto, Modifier.align(BiasAlignment(2 * enHoy - 1, 0f)), style = pie, color = colores.onSurfaceVariant)
            }
            Text(fin?.formatoCercano(hoy) ?: hoyTexto, Modifier.align(Alignment.TopEnd), style = pie, color = colores.onSurfaceVariant)
        }
    }
}

/** Lo que se aparta llega por la izquierda y lo que se saca va por la derecha (D-030). */
@Composable
private fun FilaDePaso(paso: PasoDeMeta, hoy: LocalDate) {
    val saco = paso.monto.esNegativo
    ListItem(
        modifier = Modifier.semantics(mergeDescendants = true) {},
        colors = ListItemDefaults.colors(containerColor = Color.Transparent),
        leadingContent = { IconoEnCirculo(if (saco) R.drawable.ic_sale else R.drawable.ic_volver) },
        headlineContent = { Text(stringResource(if (saco) R.string.ahorro_sacaste else R.string.ahorro_apartaste), style = MaterialTheme.typography.titleMedium) },
        supportingContent = { Text(diaDe(paso.fecha, hoy), style = cuerpoConCifras) },
        trailingContent = {
            Column(horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(2.dp)) {
                TextoDiscreto(paso.monto.absoluto().enPantalla(), style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface)
                TextoDiscreto(
                    stringResource(R.string.ahorro_llevabas, paso.lleva.enPantalla()),
                    style = cuerpoConCifras,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        },
    )
}
