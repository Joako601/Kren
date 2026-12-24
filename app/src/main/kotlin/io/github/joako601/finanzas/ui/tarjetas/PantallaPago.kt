package io.github.joako601.finanzas.ui.tarjetas

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import io.github.joako601.finanzas.R
import io.github.joako601.finanzas.core.domain.dinero.Dinero
import io.github.joako601.finanzas.core.domain.disponible.LineaDeTiempo
import io.github.joako601.finanzas.core.domain.libro.CuentaId
import io.github.joako601.finanzas.core.domain.libro.ErrorRegistro
import io.github.joako601.finanzas.core.domain.tarjetas.AnalisisTarjeta
import io.github.joako601.finanzas.core.domain.tarjetas.AnalizadorTarjeta
import io.github.joako601.finanzas.core.domain.tarjetas.CategoriaSimulacionPago
import io.github.joako601.finanzas.core.domain.tarjetas.SimulacionPagoTarjeta
import io.github.joako601.finanzas.core.ui.BotonPrincipal
import io.github.joako601.finanzas.ui.componentes.AccionTexto
import io.github.joako601.finanzas.ui.componentes.DialogoCalendario
import io.github.joako601.finanzas.ui.componentes.ERRORES_MONTO
import io.github.joako601.finanzas.ui.componentes.ErrorAlGuardar
import io.github.joako601.finanzas.ui.componentes.OpcionesEnFila
import io.github.joako601.finanzas.ui.componentes.PantallaCompleta
import io.github.joako601.finanzas.ui.componentes.PrefijoPesos
import io.github.joako601.finanzas.ui.componentes.TECLADO_MONTO
import io.github.joako601.finanzas.ui.componentes.TarjetaKren
import io.github.joako601.finanzas.ui.componentes.TextoDiscreto
import io.github.joako601.finanzas.ui.componentes.TextoMontoAnimado
import io.github.joako601.finanzas.ui.componentes.TituloSeccion
import io.github.joako601.finanzas.ui.componentes.enPantalla
import io.github.joako601.finanzas.ui.componentes.limpiarMonto
import io.github.joako601.finanzas.ui.componentes.textoEditable
import io.github.joako601.finanzas.ui.formatoCercano
import io.github.joako601.finanzas.ui.hoy
import io.github.joako601.finanzas.ui.tema.TemaKren
import kotlinx.datetime.LocalDate

/** Tasas anuales que cubren de una tarjeta barata a una de tienda. */
private val TASAS_REFERENCIA = listOf(45, 60, 85)

/** Las cifras que siguen al dedo no pueden rodar despacio. */
private const val SIGUE_AL_DEDO = 620f

class AccionesPago(
    val editar: (PagoTarjeta.() -> PagoTarjeta) -> Unit,
    val guardar: () -> Unit,
    val cerrar: () -> Unit,
    val agregarCuenta: () -> Unit,
    /** Solo al corregir un pago ya guardado. */
    val eliminar: (() -> Unit)?,
)

/**
 * Pagar una tarjeta o corregir un pago (D-039). Al pagar, la barra de lo que se debe es el control: se
 * cubre hasta el monto y debajo se ve cuánto costaría, cuánto se seguiría debiendo y cómo queda el
 * disponible. Al corregir no hay barra: la deuda de hoy ya descuenta ese pago.
 */
@Composable
internal fun PantallaPago(
    pago: PagoTarjeta,
    cuentas: CuentasParaPagar,
    /** Para decir cómo queda el disponible; `null` mientras carga. */
    linea: LineaDeTiempo?,
    acciones: AccionesPago,
    hoy: LocalDate = hoy(),
) {
    val monto = remember(pago.montoTexto) { Dinero.parsear(pago.montoTexto) }
    var escribiendo by rememberSaveable { mutableStateOf(false) }
    val elegir: (Dinero) -> Unit = {
        escribiendo = false
        acciones.editar { copy(montoTexto = if (it.esCero) "" else it.textoEditable()) }
    }
    val analisis = pago.analisis
    PantallaCompleta(
        titulo = stringResource(if (pago.editando != null) R.string.editar_pago_tarjeta else R.string.pagar_tarjeta, pago.tarjeta.cuenta.nombre),
        onRegresar = { if (!pago.guardando) acciones.cerrar() },
        acciones = { Fecha(pago, hoy, acciones) },
        pie = { Pie(pago, monto, cuentas, acciones.guardar) },
    ) {
        CifraDelPago(pago, monto, escribiendo, { escribiendo = it }, acciones.editar)
        if (analisis != null) {
            if (analisis.desglose.deudaTotal.esPositivo) {
                ReglaDePago(analisis, pago.aMeses, monto ?: Dinero.CERO, habilitada = !pago.guardando, elegir)
                MarcasDePago(marcasDe(analisis), monto, habilitadas = !pago.guardando, elegir)
            }
            Consecuencias(pago, analisis, monto ?: Dinero.CERO, linea, hoy) { tasa -> acciones.editar { copy(tasaAnualPorcentaje = tasa) } }
        }
        SaleDe(pago, cuentas, monto, acciones)
        if (acciones.eliminar != null) {
            AccionTexto(stringResource(R.string.eliminar), acciones.eliminar, habilitado = !pago.guardando, color = MaterialTheme.colorScheme.error)
        }
    }
}

@Composable
private fun Fecha(pago: PagoTarjeta, hoy: LocalDate, acciones: AccionesPago) {
    var calendario by rememberSaveable { mutableStateOf(false) }
    val dia = pago.fecha.formatoCercano(hoy)
    val descripcion = stringResource(R.string.pago_fecha_cd, dia)
    TextButton(
        onClick = { calendario = true },
        enabled = !pago.guardando,
        modifier = Modifier.padding(end = 8.dp).semantics { contentDescription = descripcion },
    ) {
        Text(
            if (pago.fecha == hoy) stringResource(R.string.pago_fecha_hoy, dia) else dia,
            style = MaterialTheme.typography.labelLarge.copy(fontFeatureSettings = "tnum"),
        )
    }
    if (calendario) DialogoCalendario(pago.fecha, onElegir = { f -> acciones.editar { copy(fecha = f) } }, onCerrar = { calendario = false })
}

/** Lo que se va a pagar. Se toca para escribirlo; la cifra se queda hasta la primera tecla. */
@Composable
private fun CifraDelPago(
    pago: PagoTarjeta,
    monto: Dinero?,
    escribiendo: Boolean,
    onEscribir: (Boolean) -> Unit,
    onEditar: (PagoTarjeta.() -> PagoTarjeta) -> Unit,
) {
    val estilo = MaterialTheme.typography.displayLarge
    Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
        if (escribiendo) {
            CampoDelPago(pago.montoTexto, !pago.guardando, onListo = { onEscribir(false) }) { texto -> onEditar { copy(montoTexto = texto) } }
        } else {
            Box(
                Modifier
                    .clip(MaterialTheme.shapes.small)
                    .clickable(!pago.guardando, onClickLabel = stringResource(R.string.pago_escribir_monto), role = Role.Button) { onEscribir(true) }
                    .heightIn(min = 60.dp)
                    .padding(horizontal = 12.dp),
                contentAlignment = Alignment.Center,
            ) { TextoMontoAnimado(monto ?: Dinero.CERO, estilo, rigidez = SIGUE_AL_DEDO) }
        }
        val error = when {
            pago.disponible != null -> stringResource(R.string.error_sin_fondos_cuanto, pago.disponible.enPantalla())
            pago.errores.any { it in ERRORES_MONTO } -> stringResource(R.string.error_monto_pago)
            else -> null
        }
        if (error != null) {
            TextoDiscreto(
                error,
                style = MaterialTheme.typography.bodyMedium.copy(fontFeatureSettings = "tnum"),
                color = MaterialTheme.colorScheme.error,
                modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
            )
        }
    }
}

@Composable
private fun CampoDelPago(texto: String, habilitado: Boolean, onListo: () -> Unit, onCambio: (String) -> Unit) {
    val foco = remember { FocusRequester() }
    var enfocado by remember { mutableStateOf(false) }
    // Todo seleccionado: la primera tecla reemplaza la cifra.
    var campo by remember { mutableStateOf(TextFieldValue(texto, TextRange(0, texto.length))) }
    val estilo = MaterialTheme.typography.displayLarge.copy(
        color = MaterialTheme.colorScheme.onBackground,
        fontFeatureSettings = "tnum",
        textAlign = TextAlign.Center,
    )
    val etiqueta = stringResource(R.string.monto)
    LaunchedEffect(Unit) { foco.requestFocus() }
    BasicTextField(
        value = campo,
        onValueChange = {
            // Mismo filtro que al guardar: si quitó algo, el campo no debe seguir mostrándolo.
            val limpio = limpiarMonto(it.text)
            campo = if (limpio == it.text) it else TextFieldValue(limpio, TextRange(limpio.length))
            onCambio(limpio)
        },
        enabled = habilitado,
        textStyle = estilo,
        singleLine = true,
        cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
        visualTransformation = PrefijoPesos,
        keyboardOptions = TECLADO_MONTO.copy(imeAction = ImeAction.Done),
        keyboardActions = KeyboardActions(onDone = { onListo() }),
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 60.dp)
            .focusRequester(foco)
            .onFocusChanged {
                if (enfocado && !it.isFocused) onListo()
                enfocado = it.isFocused
            }
            .semantics { contentDescription = etiqueta },
        decorationBox = { interno ->
            Box(contentAlignment = Alignment.Center) {
                if (campo.text.isEmpty()) Text("$0", style = estilo.copy(color = MaterialTheme.colorScheme.onSurfaceVariant))
                interno()
            }
        },
    )
}

/** Lo que cuesta pagar ese monto y cómo quedan la deuda y el disponible. Las cuentas son de [AnalizadorTarjeta.simularPago]. */
@Composable
private fun Consecuencias(pago: PagoTarjeta, analisis: AnalisisTarjeta, monto: Dinero, linea: LineaDeTiempo?, hoy: LocalDate, onCambiarTasa: (Int) -> Unit) {
    val simulacion = remember(analisis, monto, pago.tasaAnualPorcentaje) { AnalizadorTarjeta.simularPago(analisis, monto, pago.tasaAnualPorcentaje) }
    val corte = analisis.progresoCiclo?.estado?.fechaCorte ?: analisis.ciclo.corte
    // Un pago del día del corte o de antes ya venía descontado en ese estado de cuenta (S4).
    val yaVenia = monto.esPositivo && pago.fecha <= corte
    val cuerpo = MaterialTheme.typography.bodyMedium.copy(fontFeatureSettings = "tnum")
    val gris = MaterialTheme.colorScheme.onSurfaceVariant
    val interes = if (yaVenia) {
        TextosInteres(stringResource(R.string.pago_por_confirmar), stringResource(R.string.pago_ya_venia, corte.formatoCercano(hoy)))
    } else {
        textosInteres(simulacion, analisis, hoy)
    }
    TarjetaKren(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(20.dp)) {
            Text(stringResource(R.string.pago_interes_estimado), style = cuerpo, color = gris)
            TextoDiscreto(
                interes.monto,
                style = MaterialTheme.typography.headlineSmall.copy(fontFeatureSettings = "tnum"),
                color = if (interes.cuesta) TemaKren.colores.gasto else Color.Unspecified,
                modifier = Modifier.padding(top = 4.dp).semantics { liveRegion = LiveRegionMode.Polite },
            )
            TextoDiscreto(interes.frase, style = cuerpo, modifier = Modifier.padding(top = 8.dp))
            if (interes.cuesta) {
                Text(stringResource(R.string.pago_depende), style = MaterialTheme.typography.bodySmall, color = gris, modifier = Modifier.padding(top = 4.dp))
                Row(Modifier.fillMaxWidth().padding(top = 8.dp), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
                    Text(stringResource(R.string.pago_tasa_sin_iva), style = MaterialTheme.typography.bodySmall, color = gris, modifier = Modifier.weight(1f))
                    Box(Modifier.width(196.dp)) {
                        OpcionesEnFila(TASAS_REFERENCIA, pago.tasaAnualPorcentaje, { stringResource(R.string.pago_tasa_opcion, it) }, onCambiarTasa)
                    }
                }
            }
            if (monto.esPositivo) {
                HorizontalDivider(Modifier.padding(vertical = 16.dp), color = MaterialTheme.colorScheme.outlineVariant)
                FilaDatoDetalle(stringResource(R.string.pago_seguiras_debiendo), simulacion.deudaRestanteTrasPago.enPantalla())
                // Con otra fecha el pago no cubre lo apartado y la cuenta sería otra.
                if (linea != null && !yaVenia) {
                    val despues = linea.disponibleAlPagar(pago.tarjeta.id, monto)
                    val baja = linea.disponible - despues
                    Column(Modifier.padding(top = 8.dp), Arrangement.spacedBy(2.dp)) {
                        FilaDatoDetalle(stringResource(R.string.disponible_real), despues.enPantalla())
                        TextoDiscreto(
                            if (baja.esPositivo) stringResource(R.string.pago_disponible_baja, baja.enPantalla()) else stringResource(R.string.pago_disponible_igual),
                            style = MaterialTheme.typography.bodySmall.copy(fontFeatureSettings = "tnum"),
                            color = gris,
                        )
                    }
                }
            }
        }
    }
}

private class TextosInteres(val monto: String, val frase: String, val cuesta: Boolean = false)

@Composable
private fun textosInteres(simulacion: SimulacionPagoTarjeta, analisis: AnalisisTarjeta, hoy: LocalDate): TextosInteres {
    if (!simulacion.montoAPagar.esPositivo) {
        val como = if (analisis.desglose.deudaTotal.esPositivo) R.string.pago_elige_como else R.string.pago_sin_deuda
        return TextosInteres(stringResource(R.string.pago_elige_cuanto), stringResource(como))
    }
    val exigible = analisis.desglose.exigibleCorteActual
    val sinCosto = Dinero.CERO.enPantalla()
    val adelanto = (simulacion.montoAPagar - exigible).enPantalla()
    return when (simulacion.categoria) {
        CategoriaSimulacionPago.DEBAJO_DEL_MINIMO, CategoriaSimulacionPago.GENERA_INTERESES_ORDINARIOS -> {
            val desde = simulacion.interesSobreSaldoFinanciado
            val hasta = simulacion.interesSobreSaldoPromedioCorte
            TextosInteres(
                if (desde == hasta) desde.enPantalla() else stringResource(R.string.pago_interes_rango, desde.enPantalla(), hasta.enPantalla()),
                if (simulacion.faltanteParaMinimo.esPositivo) {
                    stringResource(R.string.pago_bajo_minimo, simulacion.faltanteParaMinimo.enPantalla())
                } else {
                    stringResource(R.string.pago_cubre_minimo, simulacion.saldoFinanciado.enPantalla())
                },
                cuesta = true,
            )
        }
        CategoriaSimulacionPago.SIN_ESTADO_CAPTURADO ->
            TextosInteres(stringResource(R.string.pago_por_confirmar), stringResource(R.string.pago_falta_capturar, analisis.ciclo.corte.formatoCercano(hoy)))
        // Ya venció: cubrirlo evita más intereses, no los que el banco ya haya cobrado.
        else if analisis.progresoCiclo?.estaVencido == true ->
            TextosInteres(stringResource(R.string.pago_por_confirmar), stringResource(R.string.pago_cubre_vencido))
        CategoriaSimulacionPago.SALDO_A_FAVOR ->
            TextosInteres(sinCosto, stringResource(R.string.pago_queda_a_favor, simulacion.excedenteSaldoAFavor.enPantalla()))
        CategoriaSimulacionPago.LIQUIDACION_TOTAL -> TextosInteres(sinCosto, stringResource(R.string.pago_en_ceros))
        CategoriaSimulacionPago.SIN_INTERESES -> TextosInteres(
            sinCosto,
            when {
                !exigible.esPositivo -> stringResource(R.string.pago_adelantas, adelanto)
                simulacion.montoAPagar == exigible -> stringResource(R.string.pago_cubre_corte)
                else -> stringResource(R.string.pago_cubre_y_adelanta, adelanto)
            },
        )
    }
}

@Composable
private fun SaleDe(pago: PagoTarjeta, cuentas: CuentasParaPagar, monto: Dinero?, acciones: AccionesPago) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        TituloSeccion(stringResource(R.string.pago_sale_de), Modifier.padding(start = 4.dp, top = 4.dp))
        TarjetaKren(Modifier.fillMaxWidth()) {
            Column(Modifier.selectableGroup()) {
                (cuentas.cuentas + listOfNotNull(pago.origenArchivado)).forEach { cuenta ->
                    val saldo = cuentas.saldos[cuenta.id]
                    val nota = when {
                        // Al corregir, el saldo ya trae descontado este pago.
                        saldo == null || monto == null || pago.editando != null -> null
                        saldo < monto -> stringResource(R.string.pago_no_alcanza)
                        monto.esPositivo -> stringResource(R.string.pago_quedarian, (saldo - monto).enPantalla())
                        else -> null
                    }
                    FilaCuenta(cuenta.nombre, saldo?.enPantalla().orEmpty(), nota, pago.desdeId == cuenta.id, !pago.guardando) {
                        acciones.editar { copy(desdeId = cuenta.id) }
                    }
                    HorizontalDivider(Modifier.padding(horizontal = 20.dp), color = MaterialTheme.colorScheme.outlineVariant)
                }
            }
            AccionTexto(
                stringResource(R.string.chip_agregar_cuenta),
                acciones.agregarCuenta,
                Modifier.padding(horizontal = 20.dp, vertical = 4.dp),
                habilitado = !pago.guardando,
            )
        }
        if (ErrorRegistro.SIN_CUENTA in pago.errores) {
            Text(
                stringResource(R.string.error_sin_cuenta_pago),
                color = MaterialTheme.colorScheme.error,
                modifier = Modifier.padding(start = 4.dp).semantics { liveRegion = LiveRegionMode.Polite },
            )
        }
    }
}

@Composable
private fun FilaCuenta(nombre: String, saldo: String, nota: String?, elegida: Boolean, habilitada: Boolean, onElegir: () -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .selectable(elegida, enabled = habilitada, role = Role.RadioButton, onClick = onElegir)
            .heightIn(min = 64.dp)
            .padding(horizontal = 20.dp, vertical = 8.dp),
        Arrangement.spacedBy(12.dp),
        Alignment.CenterVertically,
    ) {
        RadioButton(selected = elegida, onClick = null)
        Column(Modifier.weight(1f)) {
            Text(nombre, style = MaterialTheme.typography.titleMedium)
            if (nota != null) {
                TextoDiscreto(
                    nota,
                    style = MaterialTheme.typography.bodyMedium.copy(fontFeatureSettings = "tnum"),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        TextoDiscreto(saldo, style = MaterialTheme.typography.titleMedium)
    }
}

@Composable
private fun Pie(pago: PagoTarjeta, monto: Dinero?, cuentas: CuentasParaPagar, onGuardar: () -> Unit) {
    val nuevo = pago.editando == null
    val origen = cuentas.cuentas.firstOrNull { it.id == pago.desdeId }
    val noAlcanza = nuevo && monto != null && origen != null && saldoDe(origen.id, cuentas) < monto
    ErrorAlGuardar(pago.errorAlGuardar)
    BotonPrincipal(
        texto = when {
            !nuevo -> stringResource(R.string.guardar)
            noAlcanza -> stringResource(R.string.pago_no_alcanza_en, origen.nombre)
            monto?.esPositivo == true -> stringResource(R.string.pago_registrar_de, monto.enPantalla())
            else -> stringResource(R.string.pago_registrar)
        },
        onClick = onGuardar,
        // Un texto que no es un monto sí se puede enviar: el error dice qué falta.
        habilitado = !pago.guardando && !noAlcanza && (!nuevo || (pago.montoTexto.isNotBlank() && monto?.esCero != true)),
    )
    if (nuevo) {
        Text(
            stringResource(R.string.pago_solo_anota),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
        )
    }
}

private fun saldoDe(cuenta: CuentaId, cuentas: CuentasParaPagar): Dinero = cuentas.saldos[cuenta] ?: Dinero.CERO
