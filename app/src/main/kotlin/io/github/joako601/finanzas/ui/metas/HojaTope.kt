package io.github.joako601.finanzas.ui.metas

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import io.github.joako601.finanzas.R
import io.github.joako601.finanzas.ui.componentes.cuerpoConCifras
import io.github.joako601.finanzas.core.domain.dinero.Dinero
import io.github.joako601.finanzas.ui.componentes.CifraEditable
import io.github.joako601.finanzas.ui.componentes.ErrorAlGuardar
import io.github.joako601.finanzas.ui.componentes.HojaFormulario
import io.github.joako601.finanzas.ui.componentes.OtraAccion
import io.github.joako601.finanzas.ui.componentes.TextoDiscreto
import io.github.joako601.finanzas.ui.componentes.enPantalla
import io.github.joako601.finanzas.ui.componentes.rememberEstadoHoja
import io.github.joako601.finanzas.ui.componentes.textoEditable
import io.github.joako601.finanzas.ui.formatoMesEnFrase
import kotlinx.datetime.LocalDate

/** El primer paso de un tope nuevo: qué categoría, de la que más se gasta a la que menos. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun HojaQueCuidar(categorias: List<CategoriaSinTope>, onElegir: (CategoriaSinTope) -> Unit, onCerrar: () -> Unit) {
    ModalBottomSheet(
        onDismissRequest = onCerrar,
        sheetState = rememberEstadoHoja(trabajando = false),
        containerColor = MaterialTheme.colorScheme.surfaceContainerLowest,
    ) {
        Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(bottom = 20.dp)) {
            Column(Modifier.padding(start = 20.dp, end = 20.dp, bottom = 8.dp), Arrangement.spacedBy(4.dp)) {
                Text(stringResource(R.string.topes_que_cuidar), Modifier.semantics { heading() }, style = MaterialTheme.typography.titleLarge)
                Text(
                    stringResource(R.string.topes_de_mas_a_menos),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            CategoriasPorCuidar(categorias, margen = 20.dp, onElegir)
        }
    }
}

/** Poner un tope o cambiarlo: la línea se arrastra sobre los últimos meses, y arriba se lee en cuántos se habría pasado. */
@Composable
internal fun HojaTope(editor: EditorTope, hoy: LocalDate, topes: TopesViewModel) {
    val libre = !editor.guardando
    val limite = editor.limite ?: Dinero.CERO
    var escribiendo by rememberSaveable { mutableStateOf(false) }
    HojaFormulario(
        titulo = stringResource(if (editor.editando) R.string.topes_editar_de else R.string.topes_nuevo_para, editor.categoria.nombre),
        textoAccion = stringResource(if (editor.editando) R.string.guardar else R.string.topes_poner),
        onAccion = topes::guardar,
        onCerrar = topes::cerrarEditor,
        trabajando = editor.guardando,
        habilitada = editor.limite != null,
        otras = {
            Row(Modifier.fillMaxWidth()) {
                if (editor.editando) {
                    OtraAccion(R.string.topes_quitar, libre, topes::quitar, MaterialTheme.colorScheme.error)
                } else {
                    OtraAccion(R.string.topes_elegir_otra, libre, topes::elegirCategoria)
                }
            }
        },
    ) {
        Column {
            CifraEditable(
                texto = editor.montoTexto,
                monto = limite,
                escribiendo = escribiendo,
                habilitada = libre,
                onEscribir = { escribiendo = it },
                onCambio = topes::cambiarMonto,
                error = null,
                centrada = false,
            )
            Text(
                efectoDe(editor),
                Modifier.semantics { liveRegion = LiveRegionMode.Polite },
                style = cuerpoConCifras,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        ReglaDeTope(
            editor.gasto,
            limite,
            hoy,
            habilitada = libre,
            onCambio = {
                escribiendo = false
                topes.cambiarMonto(it.textoEditable())
            },
            // La línea y su asa pueden quedar hasta arriba.
            Modifier.padding(top = 16.dp),
        )
        TextoDiscreto(loQueSeGasta(editor, hoy), style = cuerpoConCifras, color = MaterialTheme.colorScheme.onSurfaceVariant)
        ErrorAlGuardar(editor.errorAlGuardar)
    }
}

@Composable
private fun efectoDe(editor: EditorTope): String {
    val limite = editor.limite ?: return stringResource(R.string.topes_escribe)
    val meses = editor.gasto.mesesEnElLibro
    val pasados = editor.gasto.mesesPasados(limite)
    return when {
        meses == 0 -> stringResource(R.string.topes_primer_mes)
        meses == 1 -> stringResource(if (pasados == 1) R.string.topes_mes_pasado_si else R.string.topes_mes_pasado_no)
        pasados == 0 -> stringResource(R.string.topes_ningun_mes, meses)
        pasados == meses -> stringResource(R.string.topes_todos_los_meses, meses)
        else -> stringResource(R.string.topes_algunos_meses, pasados, meses)
    }
}

/** Sin meses anteriores el promedio sería lo de este mes, dicho dos veces. */
@Composable
private fun loQueSeGasta(editor: EditorTope, hoy: LocalDate): String {
    val gasto = editor.gasto
    val mes = hoy.formatoMesEnFrase()
    val lleva = gasto.esteMes.enPantalla()
    return if (gasto.anteriores.any { it.gastado.esPositivo }) {
        stringResource(R.string.topes_gastas_cerca, gasto.promedio.enPantalla(), mes, lleva)
    } else {
        stringResource(R.string.topes_en_mes_llevas, mes, lleva)
    }
}
