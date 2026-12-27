package io.github.joako601.finanzas.ui.metas

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.systemGestureExclusion
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.background
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import io.github.joako601.finanzas.R
import io.github.joako601.finanzas.ui.componentes.cuerpoConCifras
import io.github.joako601.finanzas.core.domain.dinero.Dinero
import io.github.joako601.finanzas.core.ui.FilaInterruptor
import io.github.joako601.finanzas.ui.componentes.AccionTexto
import io.github.joako601.finanzas.ui.componentes.Campo
import io.github.joako601.finanzas.ui.componentes.CifraEditable
import io.github.joako601.finanzas.ui.componentes.DialogoCalendario
import io.github.joako601.finanzas.ui.componentes.ErrorAlGuardar
import io.github.joako601.finanzas.ui.componentes.HojaFormulario
import io.github.joako601.finanzas.ui.componentes.IconoEnCirculo
import io.github.joako601.finanzas.ui.componentes.OtraAccion
import io.github.joako601.finanzas.ui.componentes.TextoDiscreto
import io.github.joako601.finanzas.ui.componentes.enPantalla
import io.github.joako601.finanzas.ui.formatoCercano
import io.github.joako601.finanzas.ui.tema.TemaKren
import kotlin.math.roundToInt
import kotlinx.datetime.LocalDate
import kotlinx.datetime.daysUntil

/** Lo que alcanza la barra de la fecha: dos años. Más lejos se elige en el calendario. */
private const val MESES_EN_LA_BARRA = 24

/** Crear una meta o corregirla: al mover la fecha se ve cuánto pide cada quincena y si cabe en el mes. */
@Composable
internal fun HojaMeta(editor: EditorMeta, ahorro: AhorroViewModel) {
    val libre = !editor.guardando
    val editando = editor.editando
    var escribiendo by rememberSaveable { mutableStateOf(false) }
    HojaFormulario(
        titulo = stringResource(if (editando == null) R.string.ahorro_nueva else R.string.ahorro_editar),
        textoAccion = stringResource(if (editando == null) R.string.ahorro_crear else R.string.guardar),
        onAccion = ahorro::guardarMeta,
        onCerrar = ahorro::cerrarEditor,
        trabajando = editor.guardando,
        habilitada = editor.nombre.isNotBlank() && editor.objetivo != null,
        otras = editando?.let { meta ->
            {
                Row(Modifier.fillMaxWidth()) {
                    if (!meta.archivada) OtraAccion(R.string.archivar, libre, ahorro::archivar)
                    OtraAccion(R.string.eliminar, libre, { ahorro.pedirEliminar(meta) }, MaterialTheme.colorScheme.error)
                }
            }
        },
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            IconoEnCirculo(iconoDeMeta(editor.nombre), 48.dp)
            Campo(
                valor = editor.nombre,
                onCambio = { texto -> ahorro.editar { copy(nombre = texto) } },
                etiqueta = stringResource(R.string.ahorro_nombre),
                error = null,
                teclado = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences, imeAction = ImeAction.Done),
                modifier = Modifier.weight(1f),
            )
        }
        Column {
            CifraEditable(
                texto = editor.objetivoTexto,
                monto = editor.objetivo ?: Dinero.CERO,
                escribiendo = escribiendo,
                habilitada = libre,
                onEscribir = { escribiendo = it },
                onCambio = { texto -> ahorro.editar { copy(objetivoTexto = texto) } },
                error = null,
                centrada = false,
            )
            Text(
                stringResource(R.string.ahorro_cifra_ayuda),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Column {
            Cuando(editor, libre) { fecha -> ahorro.editar { copy(fecha = fecha) } }
            BarraDeMeses(editor.meses, libre) { meses -> ahorro.editar { enMeses(meses) } }
            AccionTexto(
                stringResource(if (editor.fecha == null) R.string.ahorro_ponerle_fecha else R.string.ahorro_quitar_fecha),
                { ahorro.editar { if (fecha == null) enMeses(MESES_PROPUESTOS) else copy(fecha = null) } },
                habilitado = libre,
            )
        }
        if (editor.objetivo != null) {
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            Plan(editor)
        }
        if (editando != null) {
            Column {
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                FilaInterruptor(
                    titulo = stringResource(R.string.ahorro_restar),
                    texto = stringResource(R.string.ahorro_restar_ayuda),
                    activo = editor.reservarDeDisponible,
                    habilitado = libre,
                    onCambiar = { activo -> ahorro.editar { copy(reservarDeDisponible = activo) } },
                )
            }
        }
        ErrorAlGuardar(editor.errorAlGuardar)
    }
}

/** "Para el 24 oct 2027 … En 10 meses". Al tocarlo se elige el día exacto. */
@Composable
private fun Cuando(editor: EditorMeta, habilitado: Boolean, onElegir: (LocalDate) -> Unit) {
    var calendario by rememberSaveable { mutableStateOf(false) }
    val fecha = editor.fecha
    Row(
        Modifier
            .fillMaxWidth()
            .clickable(habilitado, onClickLabel = stringResource(R.string.ahorro_elegir_dia), role = Role.Button) { calendario = true }
            .heightIn(min = 48.dp),
        Arrangement.spacedBy(12.dp),
        Alignment.CenterVertically,
    ) {
        Text(
            if (fecha == null) stringResource(R.string.ahorro_sin_fecha) else stringResource(R.string.ahorro_para_el, fecha.formatoCercano(editor.hoy)),
            Modifier.weight(1f),
            style = MaterialTheme.typography.titleMedium,
        )
        val meses = editor.meses
        if (fecha != null && meses != null) {
            Text(
                if (fecha <= editor.hoy) stringResource(R.string.ahorro_ya_paso) else pluralStringResource(R.plurals.ahorro_en_meses, meses, meses),
                style = cuerpoConCifras,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
    if (calendario) DialogoCalendario(fecha ?: editor.enMeses(MESES_PROPUESTOS).fecha ?: editor.hoy, onElegir, onCerrar = { calendario = false })
}

/** De uno a [MESES_EN_LA_BARRA] meses. Sin fecha se ve apagada; al moverla se le pone una. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun BarraDeMeses(meses: Int?, habilitada: Boolean, onElegir: (Int) -> Unit) {
    val haptica = LocalHapticFeedback.current
    val colores = MaterialTheme.colorScheme
    val valor = (meses ?: 1).coerceIn(1, MESES_EN_LA_BARRA)
    val descripcion = stringResource(R.string.ahorro_meses_cd)
    val estado = if (meses == null) stringResource(R.string.ahorro_sin_fecha) else pluralStringResource(R.plurals.ahorro_en_meses, meses, meses)
    Slider(
        value = valor.toFloat(),
        onValueChange = {
            val nuevo = it.roundToInt()
            if (nuevo != meses) {
                haptica.performHapticFeedback(HapticFeedbackType.SegmentFrequentTick)
                onElegir(nuevo)
            }
        },
        enabled = habilitada,
        valueRange = 1f..MESES_EN_LA_BARRA.toFloat(),
        steps = MESES_EN_LA_BARRA - 2,
        modifier = Modifier.fillMaxWidth().height(48.dp).alpha(if (meses == null) 0.4f else 1f).systemGestureExclusion().semantics {
            contentDescription = descripcion
            stateDescription = estado
        },
        thumb = { Box(Modifier.size(28.dp).background(colores.onSurface, CircleShape)) },
        track = { BarraDeAvance(if (meses == null) 0f else (valor - 1f) / (MESES_EN_LA_BARRA - 1), colores.onSurface, alto = 8.dp) },
    )
}

/** Cuánto pide la meta por quincena y si cabe en lo que dejan los pagos fijos. */
@Composable
private fun Plan(editor: EditorMeta) {
    val plan = editor.plan
    val falta = editor.falta ?: Dinero.CERO
    val fecha = editor.fecha
    val quedan = fecha?.let { editor.hoy.daysUntil(it) }
    Column(Modifier.semantics(mergeDescendants = true) { liveRegion = LiveRegionMode.Polite }, Arrangement.spacedBy(4.dp)) {
        TextoDiscreto(
            when {
                plan != null -> stringResource(R.string.ahorro_plan, plan.porQuincena.enPantalla())
                falta.esCero -> stringResource(R.string.ahorro_plan_junta)
                quedan != null -> stringResource(R.string.ahorro_plan_faltan, falta.enPantalla())
                else -> stringResource(R.string.ahorro_plan_a_tu_paso)
            },
            style = MaterialTheme.typography.headlineSmall.copy(fontFeatureSettings = "tnum"),
        )
        TextoDiscreto(
            when {
                plan != null -> {
                    val alMes = plan.alMes.enPantalla()
                    val queda = plan.quedaAlMes
                    when {
                        queda == null -> stringResource(R.string.ahorro_plan_al_mes, alMes)
                        !queda.esPositivo -> stringResource(R.string.ahorro_plan_sin_margen, alMes)
                        plan.cabe -> stringResource(R.string.ahorro_plan_cabe, alMes, queda.enPantalla())
                        else -> stringResource(R.string.ahorro_plan_no_cabe, alMes, queda.enPantalla())
                    }
                }
                falta.esCero -> stringResource(R.string.ahorro_plan_llevas, (editor.editando?.apartado ?: Dinero.CERO).enPantalla())
                quedan == null -> stringResource(R.string.ahorro_plan_sin_fecha)
                quedan <= 0 -> stringResource(R.string.ahorro_plan_ya_paso)
                else -> pluralStringResource(R.plurals.ahorro_quedan_dias, quedan, quedan)
            },
            style = cuerpoConCifras,
            color = if (plan?.cabe == false) TemaKren.colores.aviso else MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}
