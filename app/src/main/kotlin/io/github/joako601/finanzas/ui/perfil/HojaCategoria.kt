package io.github.joako601.finanzas.ui.perfil

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.InputChip
import androidx.compose.material3.InputChipDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import io.github.joako601.finanzas.R
import io.github.joako601.finanzas.core.domain.dinero.Dinero
import io.github.joako601.finanzas.core.domain.libro.Cuenta
import io.github.joako601.finanzas.core.domain.libro.CuentaId
import io.github.joako601.finanzas.core.domain.libro.ErrorCategoria
import io.github.joako601.finanzas.core.domain.libro.TipoCuenta
import io.github.joako601.finanzas.core.domain.libro.UsoReciente
import io.github.joako601.finanzas.ui.componentes.Campo
import io.github.joako601.finanzas.ui.componentes.ErrorAlGuardar
import io.github.joako601.finanzas.ui.componentes.HojaFormulario
import io.github.joako601.finanzas.ui.componentes.IconoEnCirculo
import io.github.joako601.finanzas.ui.componentes.OtraAccion
import io.github.joako601.finanzas.ui.componentes.TextoDiscreto
import io.github.joako601.finanzas.ui.componentes.cuerpoConCifras
import io.github.joako601.finanzas.ui.componentes.enPantalla
import io.github.joako601.finanzas.ui.componentes.iconoDeCategoria
import io.github.joako601.finanzas.ui.componentes.iconosElegibles
import io.github.joako601.finanzas.ui.componentes.iconosPorNombre
import io.github.joako601.finanzas.ui.cuentas.ConfirmarArchivar
import io.github.joako601.finanzas.ui.tema.TemaKren

private const val COLUMNAS_ICONOS = 7

/** Las del catálogo traen más de veinte palabras: se ven estas y el resto se pide. */
private const val PALABRAS_A_LA_VISTA = 8

/** Crear o editar una categoría: ícono y nombre en un renglón, cuánto se usa y con qué palabras se dicta. */
@Composable
internal fun HojaCategoria(
    editor: EditorCategoria,
    uso: UsoReciente,
    tope: Dinero?,
    sePuedeArchivar: Boolean,
    viewModel: CategoriasViewModel,
    onVerMovimientos: (CuentaId) -> Unit,
) {
    val editando = editor.editando
    if (editando != null && editor.confirmandoArchivar && tope != null) {
        ConfirmarArchivar(
            nombre = editando.nombre,
            ayuda = stringResource(R.string.categorias_archivar_con_tope, tope.enPantalla()),
            trabajando = editor.guardando,
            error = editor.errorAlGuardar,
            onArchivar = viewModel::archivarEditada,
            onCancelar = { viewModel.editar { copy(confirmandoArchivar = false) } },
        )
        return
    }
    val libre = !editor.guardando
    val conHistorial = editando != null && uso.de(editando.id).ultima != null
    var eligiendoIcono by rememberSaveable { mutableStateOf(false) }
    HojaFormulario(
        titulo = stringResource(
            when {
                editando != null -> R.string.categorias_editar
                editor.tipo == TipoCuenta.GASTO -> R.string.categorias_nueva_gasto
                else -> R.string.categorias_nueva_ingreso
            },
        ),
        textoAccion = stringResource(if (editando != null) R.string.guardar else R.string.crear),
        onAccion = viewModel::guardar,
        onCerrar = viewModel::cerrarEditor,
        trabajando = editor.guardando,
        otras = editando?.takeIf { conHistorial || sePuedeArchivar }?.let { categoria ->
            {
                Row {
                    if (conHistorial) {
                        OtraAccion(R.string.ver_movimientos, libre, {
                            viewModel.cerrarEditor()
                            onVerMovimientos(categoria.id)
                        })
                    }
                    if (sePuedeArchivar) OtraAccion(R.string.archivar, libre, viewModel::archivarEditada)
                }
            }
        },
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                val cambiar = stringResource(R.string.categorias_cambiar_icono)
                Box(
                    Modifier
                        .clip(CircleShape)
                        .clickable(role = Role.Button) { eligiendoIcono = !eligiendoIcono }
                        .semantics { contentDescription = cambiar },
                ) { IconoEnCirculo(editor.dibujo, tamano = 48.dp) }
                Campo(
                    valor = editor.nombre,
                    onCambio = { texto -> viewModel.editar { copy(nombre = texto.take(Cuenta.LARGO_MAXIMO_NOMBRE)) } },
                    etiqueta = stringResource(R.string.categorias_nombre),
                    error = when (editor.error) {
                        ErrorCategoria.NOMBRE_VACIO -> stringResource(R.string.error_nombre_vacio)
                        ErrorCategoria.NOMBRE_REPETIDO -> stringResource(R.string.categorias_error_repetida)
                        null -> null
                    },
                    teclado = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences, imeAction = ImeAction.Done),
                    modifier = Modifier.weight(1f),
                )
            }
            TextoDiscreto(
                if (editando == null) stringResource(R.string.categorias_icono_del_nombre) else resumenDe(editando, uso),
                style = cuerpoConCifras,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        if (eligiendoIcono) {
            CuadriculaDeIconos(editor.claveDeIcono) { clave ->
                viewModel.editar { copy(icono = clave) }
                eligiendoIcono = false
            }
        }
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
        PalabrasAlDictar(editor, viewModel)
        ErrorAlGuardar(editor.errorAlGuardar)
    }
}

/** El ícono que se ve: el elegido, el del catálogo o el que sale del nombre. */
private val EditorCategoria.dibujo: Int
    get() = claveDeIcono?.let(iconosElegibles::get) ?: iconoDeCategoria(editando)

@Composable
private fun resumenDe(categoria: Cuenta, uso: UsoReciente): String {
    val suyo = uso.de(categoria.id)
    if (suyo.veces == 0) return stringResource(R.string.uso_punto, ultimaVez(categoria, uso))
    val alMes = uso.alMes(suyo)
    return if (alMes == null) {
        stringResource(R.string.uso_punto, textoDeUso(suyo, uso.hoy).orEmpty())
    } else {
        pluralStringResource(R.plurals.categorias_uso_al_mes, suyo.veces, suyo.veces, alMes.enPantalla())
    }
}

@Composable
private fun CuadriculaDeIconos(elegida: String?, onElegir: (String) -> Unit) {
    Column(Modifier.selectableGroup()) {
        iconosElegibles.entries.chunked(COLUMNAS_ICONOS).forEach { fila ->
            Row(Modifier.fillMaxWidth()) {
                fila.forEach { (clave, icono) ->
                    val activo = clave == elegida
                    // TalkBack lee la categoría del catálogo que usa ese ícono ("Salud").
                    val nombre = iconosPorNombre.entries.firstOrNull { it.value == icono }?.key ?: clave
                    Box(
                        Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                            .selectable(activo, role = Role.RadioButton) { onElegir(clave) }
                            .semantics { contentDescription = nombre },
                        Alignment.Center,
                    ) {
                        Box(
                            Modifier.size(40.dp).background(if (activo) MaterialTheme.colorScheme.primary else TemaKren.colores.fondoIcono, CircleShape),
                            Alignment.Center,
                        ) {
                            Icon(painterResource(icono), null, Modifier.size(20.dp), tint = if (activo) MaterialTheme.colorScheme.onPrimary else TemaKren.colores.icono)
                        }
                    }
                }
                repeat(COLUMNAS_ICONOS - fila.size) { Spacer(Modifier.weight(1f)) }
            }
        }
    }
}

/** Con qué palabras el dictado elige esta categoría. Una que ya es de otra se dice, y se puede traer. */
@Composable
private fun PalabrasAlDictar(editor: EditorCategoria, viewModel: CategoriasViewModel) {
    val frase = if (editor.tipo == TipoCuenta.GASTO) R.string.categorias_dictado_gasto else R.string.categorias_dictado_ingreso
    val ejemplo = editor.palabras.firstOrNull() ?: editor.nombre.trim().lowercase()
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(stringResource(R.string.categorias_al_dictar), style = MaterialTheme.typography.titleMedium)
        Text(
            if (ejemplo.isEmpty()) stringResource(R.string.categorias_dictado_vacio) else stringResource(frase, ejemplo),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
    var todas by rememberSaveable { mutableStateOf(false) }
    if (editor.palabras.isNotEmpty()) {
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            // Esconder una sola no ahorra nada.
            val seVen = if (todas || editor.palabras.size <= PALABRAS_A_LA_VISTA + 1) editor.palabras else editor.palabras.take(PALABRAS_A_LA_VISTA)
            seVen.forEach { palabra ->
                val quitar = stringResource(R.string.categorias_palabra_quitar, palabra)
                InputChip(
                    selected = false,
                    onClick = { viewModel.quitarPalabra(palabra) },
                    label = { Text(palabra, style = MaterialTheme.typography.bodyMedium) },
                    trailingIcon = { Icon(painterResource(R.drawable.ic_cerrar), contentDescription = null, Modifier.size(16.dp)) },
                    shape = CircleShape,
                    colors = InputChipDefaults.inputChipColors(
                        containerColor = MaterialTheme.colorScheme.secondaryContainer,
                        labelColor = MaterialTheme.colorScheme.onSurface,
                    ),
                    border = null,
                    modifier = Modifier.semantics { contentDescription = quitar },
                )
            }
            if (seVen.size < editor.palabras.size) {
                TextButton(onClick = { todas = true }) { Text(stringResource(R.string.categorias_palabras_ver_todas, editor.palabras.size)) }
            }
        }
    }
    val ocupada = editor.ocupada
    Column {
        OutlinedTextField(
            value = editor.palabraNueva,
            onValueChange = viewModel::escribirPalabra,
            modifier = Modifier.fillMaxWidth(),
            label = { Text(stringResource(R.string.categorias_palabra_nueva)) },
            singleLine = true,
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
            keyboardActions = KeyboardActions(onDone = { viewModel.agregarPalabra() }),
            trailingIcon = {
                TextButton(viewModel::agregarPalabra, enabled = editor.palabraNueva.isNotBlank() && ocupada == null) {
                    Text(stringResource(R.string.agregar_recurrente))
                }
            },
        )
        if (ocupada != null) {
            Row(Modifier.fillMaxWidth().heightIn(min = 48.dp), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
                Text(
                    stringResource(R.string.categorias_palabra_ocupada, ocupada.palabra, ocupada.duena.nombre),
                    Modifier.weight(1f).semantics { liveRegion = LiveRegionMode.Polite },
                    style = MaterialTheme.typography.bodyMedium,
                    color = TemaKren.colores.aviso,
                )
                if (ocupada.sePuedeMover) TextButton(viewModel::moverPalabra) { Text(stringResource(R.string.categorias_palabra_mover)) }
            }
        }
    }
}
