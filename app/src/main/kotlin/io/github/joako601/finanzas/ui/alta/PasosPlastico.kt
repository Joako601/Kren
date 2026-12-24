package io.github.joako601.finanzas.ui.alta

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import io.github.joako601.finanzas.R
import io.github.joako601.finanzas.core.domain.disponible.LineaDeTiempo
import io.github.joako601.finanzas.core.domain.libro.Cuenta
import io.github.joako601.finanzas.core.domain.libro.clabeValida
import io.github.joako601.finanzas.ui.componentes.Campo
import io.github.joako601.finanzas.ui.componentes.TECLADO_MONTO
import io.github.joako601.finanzas.ui.componentes.TarjetaKren
import io.github.joako601.finanzas.ui.componentes.TextoDiscreto
import io.github.joako601.finanzas.ui.componentes.TextoMontoAnimado
import io.github.joako601.finanzas.ui.componentes.enPantalla
import io.github.joako601.finanzas.ui.componentes.limpiarMonto
import io.github.joako601.finanzas.ui.tarjetas.SelectorAcabado
import io.github.joako601.finanzas.ui.tema.TemaKren

private val TECLADO_DIGITOS = KeyboardOptions(keyboardType = KeyboardType.NumberPassword, imeAction = ImeAction.Done)

/** Al editar: el plástico es el que se toca; aquí queda lo que no es un dato. */
@Composable
internal fun PasoMenu(datos: DatosPlastico, onVerMovimientos: (() -> Unit)?, onArchivar: (() -> Unit)?) {
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text(
            stringResource(R.string.alta_editar_ayuda),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        val filas = listOfNotNull(
            onVerMovimientos?.let { R.string.ver_movimientos to it },
            onArchivar?.let { (if (datos.credito) R.string.archivar_tarjeta else R.string.archivar_cuenta) to it },
        )
        if (filas.isNotEmpty()) {
            TarjetaKren(Modifier.fillMaxWidth()) {
                filas.forEachIndexed { indice, (texto, alTocar) ->
                    if (indice > 0) HorizontalDivider(Modifier.padding(horizontal = 16.dp), color = MaterialTheme.colorScheme.outlineVariant)
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .clickable(enabled = !datos.guardando, role = Role.Button, onClick = alTocar)
                            .heightIn(min = 56.dp)
                            .padding(16.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(stringResource(texto), style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
                        Icon(
                            painterResource(R.drawable.ic_flecha_derecha),
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(20.dp),
                        )
                    }
                }
            }
        }
    }
}

@Composable
internal fun PasoBanco(datos: DatosPlastico, onEditar: (DatosPlastico.() -> DatosPlastico) -> Unit) {
    val sufijo = stringResource(if (datos.credito) R.string.sufijo_credito else R.string.sufijo_debito)
    val elegido = bancoDe(datos.nombre)
    val foco = remember { FocusRequester() }
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Pregunta(stringResource(R.string.alta_que_banco))
        Column(Modifier.selectableGroup(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            // El último, sin banco, es "Otro".
            (BANCOS.values + null).chunked(3).forEach { fila ->
                Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    fila.forEach { banco ->
                        BotonBanco(
                            texto = banco ?: stringResource(R.string.banco_otro),
                            elegido = if (banco == null) elegido == null && datos.nombre.isNotBlank() else banco == elegido,
                            habilitado = !datos.guardando,
                            modifier = Modifier.weight(1f).fillMaxHeight(),
                        ) {
                            if (banco != null) {
                                onEditar { copy(nombre = "$banco $sufijo") }
                            } else {
                                // Solo borra lo que puso un botón; "BBVA nómina" escrito a mano se queda.
                                if (datos.nombre == "$elegido $sufijo") onEditar { copy(nombre = "") }
                                foco.requestFocus()
                            }
                        }
                    }
                }
            }
        }
        Campo(
            valor = datos.nombre,
            onCambio = { texto -> onEditar { copy(nombre = texto.take(Cuenta.LARGO_MAXIMO_NOMBRE)) } },
            etiqueta = stringResource(R.string.alta_nombre),
            error = if (Dato.NOMBRE in datos.errores) stringResource(R.string.alta_error_nombre) else null,
            teclado = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences, imeAction = ImeAction.Done),
            modifier = Modifier.fillMaxWidth().focusRequester(foco),
        )
    }
}

@Composable
private fun BotonBanco(texto: String, elegido: Boolean, habilitado: Boolean, modifier: Modifier, onElegir: () -> Unit) {
    val colores = MaterialTheme.colorScheme
    val forma = MaterialTheme.shapes.small
    Box(
        modifier
            .heightIn(min = 56.dp)
            .clip(forma)
            .background(if (elegido) colores.primary else colores.surfaceContainerLowest)
            .border(1.dp, if (elegido) colores.primary else colores.outlineVariant, forma)
            .selectable(selected = elegido, enabled = habilitado, role = Role.RadioButton, onClick = onElegir)
            .padding(8.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            texto,
            style = MaterialTheme.typography.labelLarge,
            color = if (elegido) colores.onPrimary else colores.onSurface,
            textAlign = TextAlign.Center,
        )
    }
}

/** En débito la cifra se escribe en el propio plástico; en crédito son dos, y van aquí. */
@Composable
internal fun PasoMontos(
    datos: DatosPlastico,
    linea: LineaDeTiempo?,
    onEditar: (DatosPlastico.() -> DatosPlastico) -> Unit,
    onListo: () -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        when {
            datos.credito -> CeldasDeCredito(datos, onEditar, onListo)
            datos.editando -> Text(
                stringResource(R.string.editar_cuenta_ayuda),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            else -> Pregunta(stringResource(R.string.alta_cuanto_tienes))
        }
        val error = when {
            Dato.SALDO in datos.errores -> R.string.alta_error_saldo
            Dato.LINEA in datos.errores -> R.string.alta_error_linea
            Dato.DEUDA in datos.errores -> R.string.error_deuda_invalida
            else -> null
        }
        if (error != null) {
            TextoError(stringResource(error))
        } else {
            linea?.let(datos::cambioEn)?.let { RenglonDisponible(it) }
        }
    }
}

@Composable
private fun CeldasDeCredito(datos: DatosPlastico, onEditar: (DatosPlastico.() -> DatosPlastico) -> Unit, onListo: () -> Unit) {
    val foco = remember { FocusRequester() }
    LaunchedEffect(Unit) { foco.requestFocus() }
    Row(Modifier.height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        CeldaMonto(
            etiqueta = stringResource(R.string.linea_de_credito),
            valor = datos.linea,
            onCambio = { texto -> onEditar { copy(linea = texto) } },
            error = Dato.LINEA in datos.errores,
            accion = if (datos.editando) ImeAction.Done else ImeAction.Next,
            onListo = onListo,
            habilitado = !datos.guardando,
            modifier = Modifier.weight(1f).fillMaxHeight().focusRequester(foco),
        )
        // La deuda de una tarjeta guardada sale de sus movimientos: ahí no se escribe.
        if (!datos.editando) {
            CeldaMonto(
                etiqueta = stringResource(R.string.alta_debes_hoy),
                valor = datos.deuda,
                onCambio = { texto -> onEditar { copy(deuda = texto) } },
                error = Dato.DEUDA in datos.errores,
                accion = ImeAction.Done,
                onListo = onListo,
                habilitado = !datos.guardando,
                modifier = Modifier.weight(1f).fillMaxHeight(),
            )
        }
    }
}

@Composable
private fun RenglonDisponible(cambio: CambioDisponible) {
    val gris = MaterialTheme.colorScheme.onSurfaceVariant
    val cambia = cambio.antes != cambio.despues
    Column(Modifier.semantics(mergeDescendants = true) {}, verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(stringResource(R.string.alta_tu_disponible), style = MaterialTheme.typography.bodySmall, color = gris)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            TextoDiscreto(cambio.antes.enPantalla(), style = MaterialTheme.typography.titleMedium, color = if (cambia) gris else Color.Unspecified)
            if (cambia) {
                Icon(
                    painterResource(R.drawable.ic_flecha_derecha),
                    contentDescription = stringResource(R.string.alta_pasa_a),
                    tint = gris,
                    modifier = Modifier.size(20.dp),
                )
                TextoMontoAnimado(
                    cambio.despues,
                    style = MaterialTheme.typography.titleMedium,
                    color = if (cambio.despues.esNegativo) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface,
                )
            }
        }
        if (cambia && !cambio.exacto) {
            Text(stringResource(R.string.alta_disponible_depende), style = MaterialTheme.typography.bodySmall, color = gris)
        }
    }
}

@Composable
private fun CeldaMonto(
    etiqueta: String,
    valor: String,
    onCambio: (String) -> Unit,
    error: Boolean,
    accion: ImeAction,
    onListo: () -> Unit,
    habilitado: Boolean,
    modifier: Modifier,
) {
    val colores = MaterialTheme.colorScheme
    val interaccion = remember { MutableInteractionSource() }
    val conFoco by interaccion.collectIsFocusedAsState()
    val forma = MaterialTheme.shapes.small
    CampoMonto(
        etiqueta = etiqueta,
        valor = valor,
        onCambio = { onCambio(limpiarMonto(it)) },
        estilo = MaterialTheme.typography.titleLarge,
        texto = colores.onSurface,
        secundario = colores.onSurfaceVariant,
        accion = accion,
        onListo = onListo,
        habilitado = habilitado,
        modifier = modifier,
        marco = Modifier
            .fillMaxHeight()
            .clip(forma)
            .background(colores.surfaceContainerLowest)
            .border(2.dp, if (error) colores.error else if (conFoco) colores.primary else colores.outlineVariant, forma)
            .padding(horizontal = 16.dp, vertical = 12.dp),
        interaccion = interaccion,
    )
}

/** Un monto que se escribe con su nombre arriba. [marco] va alrededor de los dos y también recibe el toque. */
@Composable
internal fun CampoMonto(
    etiqueta: String,
    valor: String,
    onCambio: (String) -> Unit,
    estilo: TextStyle,
    texto: Color,
    secundario: Color,
    accion: ImeAction,
    onListo: () -> Unit,
    habilitado: Boolean,
    modifier: Modifier = Modifier,
    marco: Modifier = Modifier,
    interaccion: MutableInteractionSource = remember { MutableInteractionSource() },
) {
    val cifra = estilo.copy(fontFeatureSettings = "tnum")
    BasicTextField(
        value = valor,
        onValueChange = onCambio,
        enabled = habilitado,
        textStyle = cifra.copy(color = texto),
        cursorBrush = SolidColor(texto),
        singleLine = true,
        keyboardOptions = TECLADO_MONTO.copy(imeAction = accion),
        keyboardActions = KeyboardActions(onDone = { onListo() }),
        interactionSource = interaccion,
        modifier = modifier,
        decorationBox = { interno ->
            Column(marco) {
                Text(etiqueta, style = MaterialTheme.typography.bodySmall, color = secundario)
                Row {
                    // El signo y el cero son dibujo: TalkBack lee el nombre y lo escrito.
                    Text("$", style = cifra, color = if (valor.isEmpty()) secundario else texto, modifier = Modifier.clearAndSetSemantics {})
                    Box {
                        if (valor.isEmpty()) Text("0", style = cifra, color = secundario, modifier = Modifier.clearAndSetSemantics {})
                        interno()
                    }
                }
            }
        },
    )
}

/**
 * Corte y pago en los días del mes. Al tocar el corte se propone el pago unos 20 días después,
 * hasta que el usuario elige el suyo ([pagoElegido]).
 */
@Composable
internal fun PasoFechas(
    datos: DatosPlastico,
    pagoElegido: Boolean,
    onElegirPago: () -> Unit,
    onEditar: (DatosPlastico.() -> DatosPlastico) -> Unit,
) {
    var tocaElPago by rememberSaveable { mutableStateOf(false) }
    val corte = datos.corte
    val limite = datos.limite
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Row(Modifier.height(IntrinsicSize.Min).selectableGroup(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            CeldaDia(stringResource(R.string.alta_corta_el_dia), corte, activa = !tocaElPago, Modifier.weight(1f)) { tocaElPago = false }
            CeldaDia(stringResource(R.string.alta_se_paga_el_dia), limite, activa = tocaElPago, Modifier.weight(1f)) { tocaElPago = true }
        }
        if (Dato.FECHAS in datos.errores) TextoError(stringResource(R.string.alta_error_fechas))
        Column {
            (1..31).chunked(7).forEach { semana ->
                Row {
                    semana.forEach { dia ->
                        Dia(dia, corte, limite, habilitado = !datos.guardando, Modifier.weight(1f)) {
                            if (tocaElPago) {
                                onElegirPago()
                                onEditar { copy(limite = dia) }
                            } else {
                                val pago = limite.takeIf { pagoElegido } ?: pagoPropuesto(dia)
                                onEditar { copy(corte = dia, limite = pago) }
                                tocaElPago = true
                            }
                        }
                    }
                    repeat(7 - semana.size) { Spacer(Modifier.weight(1f)) }
                }
            }
        }
        Text(
            if (corte == null || limite == null) {
                stringResource(R.string.alta_toca_el_corte)
            } else {
                val plazo = stringResource(R.string.alta_plazo, if (corte == 31) 1 else corte + 1, diasParaPagar(corte, limite))
                if (pagoElegido) plazo else stringResource(R.string.alta_pago_propuesto) + " " + plazo
            },
            style = MaterialTheme.typography.bodyMedium.copy(fontFeatureSettings = "tnum"),
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun CeldaDia(etiqueta: String, dia: Int?, activa: Boolean, modifier: Modifier, onElegir: () -> Unit) {
    val colores = MaterialTheme.colorScheme
    val forma = MaterialTheme.shapes.small
    Column(
        modifier
            .fillMaxHeight()
            .clip(forma)
            .background(colores.surfaceContainerLowest)
            .border(2.dp, if (activa) colores.primary else colores.outlineVariant, forma)
            .selectable(selected = activa, role = Role.RadioButton, onClick = onElegir)
            .padding(horizontal = 16.dp, vertical = 8.dp),
    ) {
        Text(etiqueta, style = MaterialTheme.typography.bodySmall, color = colores.onSurfaceVariant)
        Text(dia?.toString() ?: "—", style = MaterialTheme.typography.titleLarge)
    }
}

/** Un día de la cuadrícula. La banda une el corte con el pago, aunque cruce al mes siguiente. */
@Composable
private fun Dia(dia: Int, corte: Int?, limite: Int?, habilitado: Boolean, modifier: Modifier, onTocar: () -> Unit) {
    val colores = MaterialTheme.colorScheme
    val esCorte = dia == corte
    val esLimite = dia == limite
    val enBanda = when {
        corte == null || limite == null || corte == limite -> false
        corte < limite -> dia in corte..limite
        else -> dia >= corte || dia <= limite
    }
    val voz = stringResource(if (esCorte) R.string.alta_dia_corte else if (esLimite) R.string.alta_dia_pago else R.string.alta_dia, dia)
    val banda = colores.surfaceVariant
    val relleno = if (esCorte) colores.primary else if (esLimite) colores.surfaceContainerLowest else Color.Transparent
    val aro = if (esLimite && !esCorte) colores.primary else Color.Transparent
    Box(
        modifier
            .height(48.dp)
            .clickable(enabled = habilitado, role = Role.Button, onClick = onTocar)
            .semantics { selected = esCorte || esLimite }
            .drawBehind {
                val radio = 20.dp.toPx()
                if (enBanda) {
                    val empieza = if (esCorte || dia % 7 == 1) CornerRadius(radio) else CornerRadius.Zero
                    val termina = if (esLimite || dia == 31 || dia % 7 == 0) CornerRadius(radio) else CornerRadius.Zero
                    val tramo = RoundRect(
                        left = if (esCorte) center.x - radio else 0f,
                        top = center.y - radio,
                        right = if (esLimite) center.x + radio else size.width,
                        bottom = center.y + radio,
                        topLeftCornerRadius = empieza,
                        topRightCornerRadius = termina,
                        bottomRightCornerRadius = termina,
                        bottomLeftCornerRadius = empieza,
                    )
                    drawPath(Path().apply { addRoundRect(tramo) }, banda)
                }
                drawCircle(relleno, radio)
                drawCircle(aro, radio - 1.dp.toPx(), style = Stroke(2.dp.toPx()))
            },
        contentAlignment = Alignment.Center,
    ) {
        Text(
            dia.toString(),
            style = MaterialTheme.typography.bodyMedium.copy(
                fontFeatureSettings = "tnum",
                fontWeight = if (esCorte || esLimite) FontWeight.Bold else FontWeight.Normal,
            ),
            color = if (esCorte) colores.onPrimary else colores.onSurface,
            modifier = Modifier.clearAndSetSemantics { contentDescription = voz },
        )
    }
}

@Composable
internal fun PasoDetalles(datos: DatosPlastico, onEditar: (DatosPlastico.() -> DatosPlastico) -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        if (datos.credito) SelectorAcabado(datos.acabado) { nuevo -> onEditar { copy(acabado = nuevo) } }
        Campo(
            valor = datos.terminacion,
            onCambio = { texto -> onEditar { copy(terminacion = texto.filter(Char::isDigit).take(4)) } },
            etiqueta = stringResource(R.string.alta_digitos),
            error = if (Dato.TERMINACION in datos.errores) stringResource(R.string.error_terminacion) else null,
            teclado = TECLADO_DIGITOS,
            modifier = Modifier.fillMaxWidth(),
            ayuda = stringResource(R.string.alta_digitos_ayuda),
        )
        if (!datos.credito) CampoClabe(datos, onEditar)
    }
}

/** Dice cuántos dígitos van y, en cuanto está completa, si está bien escrita y de qué banco es. */
@Composable
private fun CampoClabe(datos: DatosPlastico, onEditar: (DatosPlastico.() -> DatosPlastico) -> Unit) {
    val completa = datos.clabe.length == 18
    val bien = completa && clabeValida(datos.clabe)
    val banco = BANCOS[datos.clabe.take(3)]
    Campo(
        valor = datos.clabe,
        onCambio = { texto -> onEditar { copy(clabe = texto.filter(Char::isDigit).take(18)) } },
        etiqueta = stringResource(R.string.alta_clabe),
        error = if (Dato.CLABE in datos.errores || (completa && !bien)) stringResource(R.string.error_clabe_invalida) else null,
        teclado = TECLADO_DIGITOS,
        modifier = Modifier.fillMaxWidth(),
        ayuda = when {
            datos.clabe.isEmpty() -> stringResource(R.string.alta_clabe_ayuda)
            !bien -> stringResource(R.string.alta_clabe_van, datos.clabe.length)
            banco != null -> stringResource(R.string.alta_clabe_banco, banco)
            else -> stringResource(R.string.alta_clabe_bien)
        },
        colorAyuda = if (bien) TemaKren.colores.ingreso else Color.Unspecified,
    )
}

@Composable
private fun Pregunta(texto: String) =
    Text(texto, style = MaterialTheme.typography.titleMedium, modifier = Modifier.semantics { heading() })

/** Se anuncia solo: tras tocar el botón, TalkBack sigue en el botón. */
@Composable
private fun TextoError(texto: String) = Text(
    texto,
    style = MaterialTheme.typography.bodyMedium,
    color = MaterialTheme.colorScheme.error,
    modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
)
