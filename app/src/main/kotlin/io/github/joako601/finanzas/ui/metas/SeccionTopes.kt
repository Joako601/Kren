package io.github.joako601.finanzas.ui.metas

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.key
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import io.github.joako601.finanzas.R
import io.github.joako601.finanzas.ui.componentes.cuerpoConCifras
import io.github.joako601.finanzas.ui.componentes.CifraConNota
import io.github.joako601.finanzas.ui.componentes.TituloConAccion
import io.github.joako601.finanzas.ui.componentes.SeparadorDeFila
import io.github.joako601.finanzas.ui.componentes.FilaConIcono
import io.github.joako601.finanzas.core.domain.metas.AnalisisTope
import io.github.joako601.finanzas.core.domain.metas.ResumenTopesMes
import io.github.joako601.finanzas.ui.componentes.AccionTexto
import io.github.joako601.finanzas.ui.componentes.TarjetaKren
import io.github.joako601.finanzas.ui.componentes.TextoDiscreto
import io.github.joako601.finanzas.ui.componentes.enPantalla
import io.github.joako601.finanzas.ui.componentes.iconoDeCategoria
import io.github.joako601.finanzas.ui.componentes.tarjetaCompartida
import io.github.joako601.finanzas.ui.formatoMesEnFrase

/** Pestaña Topes: cuánto queda entre todos y cómo va cada uno (D-043). */
@Composable
internal fun SeccionTopes(estado: EstadoTopes, topes: TopesViewModel) {
    val resumen = estado.resumen
    if (resumen == null || resumen.topes.isEmpty()) {
        TarjetaParaEmpezar(stringResource(R.string.topes_que_cuidar), stringResource(R.string.topes_que_es), Modifier.tarjetaCompartida()) {
            CategoriasPorCuidar(estado.sinTope.take(4), onElegir = topes::abrirNuevo)
            if (estado.sinTope.size > 4) {
                AccionTexto(stringResource(R.string.ver_todas_categorias, estado.sinTope.size), topes::elegirCategoria, Modifier.padding(start = 72.dp, bottom = 8.dp))
            }
        }
        return
    }
    LoQueQueda(resumen)
    Column {
        TituloConAccion(stringResource(R.string.topes_tus_topes), onAccion = topes::elegirCategoria.takeIf { estado.sinTope.isNotEmpty() })
        TarjetaKren(Modifier.fillMaxWidth()) {
            resumen.topes.forEachIndexed { indice, analisis ->
                // Con llave: si el gasto cambia el orden, cada barra sigue siendo la de su categoría.
                key(analisis.categoria.id) {
                    if (indice > 0) SeparadorDeFila()
                    FilaDeTope(analisis, resumen) { topes.abrir(analisis.categoria.id) }
                }
            }
        }
        Text(
            stringResource(R.string.topes_rayita),
            Modifier.padding(start = 4.dp, top = 12.dp, end = 4.dp),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

/** Lo que resta entre los topes que van bien. Si todos se pasaron, por cuánto. */
@Composable
private fun LoQueQueda(resumen: ResumenTopesMes) {
    val rojo = MaterialTheme.colorScheme.error
    val pasados = resumen.pasados
    val total = resumen.topes.size
    val bien = total - pasados.size
    val hasta = stringResource(R.string.topes_fin_de_mes, resumen.diasDelMes, resumen.hoy.formatoMesEnFrase())
    TarjetaKren(Modifier.fillMaxWidth().tarjetaCompartida()) {
        Column(Modifier.padding(20.dp)) {
            CifraConNota(
                titulo = stringResource(if (bien > 0) R.string.topes_te_quedan else R.string.topes_te_pasaste),
                monto = if (bien > 0) resumen.totalRestante else resumen.totalExcedente,
                nota = if (bien in 1 until total) {
                    stringResource(R.string.topes_en_algunos, bien, total, hasta)
                } else {
                    pluralStringResource(R.plurals.topes_en_tus, total, total, resumen.topes.first().categoria.nombre, hasta)
                },
                color = if (bien > 0) MaterialTheme.colorScheme.onSurface else rojo,
            )
            if (bien > 0 && pasados.isNotEmpty()) {
                val cuanto = resumen.totalExcedente.enPantalla()
                TextoDiscreto(
                    pasados.singleOrNull()?.let { stringResource(R.string.topes_pasado_en, cuanto, it.categoria.nombre) }
                        ?: stringResource(R.string.topes_pasados_en, cuanto, pasados.size),
                    Modifier.padding(top = 12.dp),
                    style = cuerpoConCifras,
                    color = rojo,
                )
            }
            // Lo que ningún tope vigila: ayuda a decidir si falta uno.
            if (resumen.gastadoSinTope.esPositivo) {
                TextoDiscreto(
                    stringResource(R.string.topes_sin_tope, resumen.gastadoSinTope.enPantalla()),
                    Modifier.padding(top = 4.dp),
                    style = cuerpoConCifras,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

@Composable
private fun FilaDeTope(analisis: AnalisisTope, resumen: ResumenTopesMes, onAbrir: () -> Unit) {
    val pasado = analisis.excedente.esPositivo
    FilaConBarra(
        icono = iconoDeCategoria(analisis.categoria),
        nombre = analisis.categoria.nombre,
        detalle = when {
            pasado -> stringResource(R.string.topes_te_pasaste)
            analisis.restante.esCero -> stringResource(R.string.topes_justo)
            resumen.diasRestantes == 1 -> stringResource(R.string.topes_ultimo_dia)
            else -> stringResource(R.string.topes_al_dia, analisis.disponiblePorDiaRestante.enPantalla())
        },
        monto = if (pasado) analisis.excedente else analisis.restante,
        de = stringResource(R.string.topes_de, analisis.tope.limiteMensual.enPantalla()),
        onAbrir = onAbrir,
        color = if (pasado) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface,
    ) {
        BarraTopeConRitmo(
            fraccionConsumida = analisis.fraccionConsumida,
            fraccionMes = resumen.fraccionMesTranscurrido,
            ritmo = analisis.ritmo,
            porcentajeEntero = analisis.porcentajeEntero,
            diaDelMes = resumen.diaDelMes,
            diasDelMes = resumen.diasDelMes,
        )
    }
}

/** Categorías sin tope con lo que se gasta en cada una. */
@Composable
internal fun CategoriasPorCuidar(categorias: List<CategoriaSinTope>, margen: Dp = 16.dp, onElegir: (CategoriaSinTope) -> Unit) {
    categorias.forEachIndexed { indice, sinTope ->
        if (indice > 0) SeparadorDeFila(margen + 56.dp)
        val promedio = sinTope.gasto.promedio
        FilaConIcono(
            iconoDeCategoria(sinTope.categoria),
            sinTope.categoria.nombre,
            if (promedio.esPositivo) stringResource(R.string.topes_cerca_de, promedio.enPantalla()) else stringResource(R.string.topes_sin_gastos),
            margen,
        ) { onElegir(sinTope) }
    }
}
