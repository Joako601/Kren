package io.github.joako601.finanzas.ui.recurrentes

import androidx.compose.animation.AnimatedContent
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.material3.HorizontalDivider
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
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.github.joako601.finanzas.R
import io.github.joako601.finanzas.core.domain.dinero.Dinero
import io.github.joako601.finanzas.core.domain.disponible.LineaDeTiempo
import io.github.joako601.finanzas.core.domain.libro.ClaseRegistro
import io.github.joako601.finanzas.core.ui.BotonPrincipal
import io.github.joako601.finanzas.core.ui.SelectorSegmentadoSeda
import io.github.joako601.finanzas.core.ui.cambioVertical
import io.github.joako601.finanzas.ui.componentes.ErrorAlGuardar
import io.github.joako601.finanzas.ui.componentes.IconoEnCirculo
import io.github.joako601.finanzas.ui.componentes.PantallaCompleta
import io.github.joako601.finanzas.ui.componentes.TECLADO_MONTO
import io.github.joako601.finanzas.ui.componentes.TarjetaKren
import io.github.joako601.finanzas.ui.componentes.TextoDiscreto
import io.github.joako601.finanzas.ui.componentes.TextoMontoAnimado
import io.github.joako601.finanzas.ui.componentes.ZonaEditable
import io.github.joako601.finanzas.ui.componentes.enPantalla
import io.github.joako601.finanzas.ui.componentes.iconoDeCategoria
import io.github.joako601.finanzas.ui.formatoCercano
import io.github.joako601.finanzas.ui.tema.TemaKren

/**
 * Agregar o editar un pago o ingreso fijo: el renglón, como se verá en la lista, es el formulario
 * (D-040). Se toca una parte y abajo sale lo necesario para ella; "Siguiente" va a la primera que falte.
 */
@Composable
internal fun AltaDeFijo(
    nuevo: NuevoRecurrente,
    estado: EstadoRecurrentes,
    linea: LineaDeTiempo?,
    onEditar: (NuevoRecurrente.() -> NuevoRecurrente) -> Unit,
    onGuardar: () -> Unit,
    onCerrar: () -> Unit,
) {
    var paso by rememberSaveable { mutableStateOf(if (nuevo.editando != null) PasoFijo.MONTO else nuevo.faltante() ?: PasoFijo.NOMBRE) }
    // Al guardar, Inicio ya cuenta lo nuevo: con esa línea se sumaría dos veces mientras se cierra.
    var lineaAntes by remember { mutableStateOf(linea) }
    if (!nuevo.guardando) lineaAntes = linea
    val falta = nuevo.faltante()
    val seguir = {
        // Pasar a la siguiente no es un error; quedarse en la misma, sí: guardar marca lo que falta.
        if (falta != null && falta != paso) paso = falta else onGuardar()
    }
    PantallaCompleta(
        titulo = stringResource(if (nuevo.editando != null) R.string.editar_recurrente else R.string.nuevo_recurrente),
        onRegresar = { if (!nuevo.guardando) onCerrar() },
        pie = {
            lineaAntes?.let { EfectoEnDisponible(nuevo, estado, it) }
            ErrorAlGuardar(nuevo.errorAlGuardar)
            BotonPrincipal(
                texto = stringResource(
                    if (falta != null) R.string.bienvenida_siguiente else if (nuevo.editando != null) R.string.guardar else R.string.crear,
                ),
                onClick = seguir,
                habilitado = !nuevo.guardando,
            )
        },
    ) {
        SelectorSegmentadoSeda(
            opciones = ClaseRegistro.entries,
            seleccionada = nuevo.clase,
            etiqueta = { stringResource(if (it == ClaseRegistro.GASTO) R.string.pago else R.string.ingreso) },
            onSeleccionar = { clase ->
                if (clase != nuevo.clase && !nuevo.guardando) {
                    onEditar {
                        val cambiado = copy(clase = clase)
                        // En blanco, cada clase empieza con su frecuencia de siempre.
                        if (nombre.isBlank() && editando == null) cambiado.conFrecuencia(frecuenciaComun(clase), estado.hoy) else cambiado
                    }
                }
            },
        )
        Renglon(nuevo, estado, paso, ir = { paso = it }, onEditar, seguir)
        val recorrido = with(LocalDensity.current) { 24.dp.roundToPx() }
        AnimatedContent(
            targetState = paso,
            transitionSpec = { cambioVertical(adelante = targetState > initialState, recorrido) },
            label = "pasoFijo",
        ) { mostrado ->
            when (mostrado) {
                PasoFijo.NOMBRE -> PasoNombre(nuevo, estado, onEditar) { paso = PasoFijo.MONTO }
                PasoFijo.CATEGORIA -> PasoCategoria(nuevo, estado, onEditar)
                PasoFijo.MONTO -> PasoMonto(nuevo)
                PasoFijo.CUANDO -> PasoCuando(nuevo, estado, onEditar)
                PasoFijo.CUENTA -> PasoCuenta(nuevo, estado, onEditar)
            }
        }
    }
}

@Composable
private fun Renglon(
    nuevo: NuevoRecurrente,
    estado: EstadoRecurrentes,
    paso: PasoFijo,
    ir: (PasoFijo) -> Unit,
    onEditar: (NuevoRecurrente.() -> NuevoRecurrente) -> Unit,
    onListo: () -> Unit,
) {
    val colores = MaterialTheme.colorScheme
    val hueco = colores.surfaceVariant
    val categoria = estado.categoriasDe(nuevo.clase).firstOrNull { it.id == nuevo.categoriaId }
    val cuenta = estado.cuentasPara(nuevo.clase).firstOrNull { it.id == nuevo.cuentaId }
    val esPago = nuevo.clase == ClaseRegistro.GASTO
    fun aro(de: PasoFijo) = if (paso == de) colores.primary else Color.Transparent
    fun tocar(de: PasoFijo) = { ir(de) }.takeIf { !nuevo.guardando }

    TarjetaKren(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(8.dp)) {
            Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min), Arrangement.spacedBy(4.dp)) {
                val voz = stringResource(R.string.fijo_categoria_cd, categoria?.nombre ?: stringResource(R.string.fijo_sin_elegir))
                ZonaEditable(
                    activa = paso == PasoFijo.CATEGORIA,
                    aro = aro(PasoFijo.CATEGORIA),
                    fondo = Color.Transparent,
                    alTocar = tocar(PasoFijo.CATEGORIA),
                    modifier = Modifier.width(56.dp).fillMaxHeight().semantics { contentDescription = voz },
                    margen = PaddingValues(8.dp),
                ) {
                    IconoEnCirculo(iconoDeCategoria(categoria), tinte = if (categoria == null) colores.onSurfaceVariant else TemaKren.colores.icono)
                }
                Column(Modifier.weight(1f), Arrangement.spacedBy(4.dp)) {
                    val sinNombre = nuevo.nombre.isBlank()
                    ZonaEditable(
                        activa = paso == PasoFijo.NOMBRE,
                        aro = aro(PasoFijo.NOMBRE),
                        fondo = if (sinNombre) hueco else Color.Transparent,
                        alTocar = tocar(PasoFijo.NOMBRE),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text(
                            nuevo.nombre.ifBlank { stringResource(R.string.fijo_nombre) },
                            style = MaterialTheme.typography.titleMedium,
                            color = if (sinNombre) colores.onSurfaceVariant else colores.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    val proxima = nuevo.proxima(estado.hoy)
                    val frecuencia = stringResource(etiquetaDe(nuevo.periodicidad))
                    ZonaEditable(
                        activa = paso == PasoFijo.CUANDO,
                        aro = aro(PasoFijo.CUANDO),
                        fondo = if (proxima == null) hueco else Color.Transparent,
                        alTocar = tocar(PasoFijo.CUANDO),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text(
                            stringResource(R.string.fijo_cada_cuando, frecuencia, proxima?.formatoCercano(estado.hoy) ?: stringResource(R.string.fijo_que_dia)),
                            style = MaterialTheme.typography.bodyMedium.copy(fontFeatureSettings = "tnum"),
                            color = if (proxima != null && proxima < estado.hoy) colores.error else colores.onSurfaceVariant,
                        )
                    }
                }
                val escribiendo = paso == PasoFijo.MONTO && !nuevo.guardando
                ZonaEditable(
                    activa = paso == PasoFijo.MONTO,
                    aro = aro(PasoFijo.MONTO),
                    fondo = if (nuevo.montoEstimado == null && !escribiendo) hueco else Color.Transparent,
                    alTocar = if (escribiendo) null else tocar(PasoFijo.MONTO),
                    modifier = Modifier.widthIn(max = 168.dp).fillMaxHeight(),
                    margen = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
                ) {
                    MontoDelRenglon(nuevo, escribiendo, onListo) { texto -> onEditar { copy(monto = texto) } }
                }
            }
            HorizontalDivider(Modifier.padding(start = 8.dp, top = 8.dp, end = 8.dp, bottom = 4.dp), color = colores.outlineVariant)
            ZonaEditable(
                activa = paso == PasoFijo.CUENTA,
                aro = aro(PasoFijo.CUENTA),
                fondo = Color.Transparent,
                alTocar = tocar(PasoFijo.CUENTA),
                modifier = Modifier.fillMaxWidth(),
                margen = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
            ) {
                Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(12.dp)) {
                    Text(
                        stringResource(if (esPago) R.string.pago_sale_de else R.string.llega_a),
                        style = MaterialTheme.typography.bodyMedium,
                        color = colores.onSurfaceVariant,
                    )
                    Text(
                        cuenta?.nombre ?: stringResource(R.string.elegir_al_registrar),
                        style = MaterialTheme.typography.bodyMedium,
                        textAlign = TextAlign.End,
                        modifier = Modifier.weight(1f),
                    )
                }
            }
        }
    }
}

/** El monto con su signo. Mientras se edita se escribe aquí mismo, sin otro campo aparte. */
@Composable
private fun MontoDelRenglon(nuevo: NuevoRecurrente, escribiendo: Boolean, onListo: () -> Unit, onCambio: (String) -> Unit) {
    val esPago = nuevo.clase == ClaseRegistro.GASTO
    val estilo = MaterialTheme.typography.titleMedium
    val apagado = MaterialTheme.colorScheme.onSurfaceVariant
    val signo = if (esPago) "−" else "+"
    if (!escribiendo) {
        val monto = nuevo.montoEstimado
        TextoDiscreto(
            signo + (monto ?: Dinero.CERO).enPantalla(),
            style = estilo,
            color = if (monto == null) apagado else if (esPago) TemaKren.colores.gasto else TemaKren.colores.ingreso,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        return
    }
    val foco = remember { FocusRequester() }
    LaunchedEffect(Unit) { foco.requestFocus() }
    val nombre = stringResource(R.string.monto_aproximado)
    Row {
        Text("$signo$", style = estilo, color = if (nuevo.monto.isEmpty()) apagado else Color.Unspecified)
        BasicTextField(
            value = nuevo.monto,
            onValueChange = onCambio,
            textStyle = estilo.copy(color = MaterialTheme.colorScheme.onSurface),
            cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
            singleLine = true,
            keyboardOptions = TECLADO_MONTO.copy(imeAction = ImeAction.Next),
            keyboardActions = KeyboardActions(onNext = { onListo() }),
            modifier = Modifier.width(IntrinsicSize.Min).widthIn(min = 24.dp).focusRequester(foco).semantics { contentDescription = nombre },
        )
    }
}

/** Qué le hace a tu Disponible real, antes de guardarlo: sale del mismo cálculo que Inicio. */
@Composable
private fun EfectoEnDisponible(nuevo: NuevoRecurrente, estado: EstadoRecurrentes, linea: LineaDeTiempo) {
    val hoy = estado.hoy
    val tarjeta = estado.tarjetas.firstOrNull { it.id == nuevo.cuentaId }
    val fijo = nuevo.comoRecurrente(hoy)
    val despues = fijo?.let { linea.con(it, aTarjeta = tarjeta != null) }
    val dia = despues?.diaMasBajo?.formatoCercano(hoy)
    val cambio = despues?.let { it.disponible - linea.disponible }
    val nota = when {
        nuevo.montoEstimado == null -> stringResource(R.string.fijo_efecto_falta_monto)
        fijo == null || despues == null || cambio == null -> stringResource(R.string.fijo_efecto_falta_dia)
        cambio.esCero && tarjeta != null -> stringResource(R.string.fijo_efecto_tarjeta, tarjeta.nombre)
        cambio.esCero && fijo.proxima > linea.fin -> stringResource(R.string.fijo_efecto_despues, LineaDeTiempo.DIAS)
        cambio.esCero -> if (dia == null) stringResource(R.string.fijo_efecto_igual) else stringResource(R.string.fijo_efecto_igual_dia, dia)
        dia == null -> stringResource(R.string.fijo_efecto_sube, cambio.enPantalla())
        cambio.esPositivo -> stringResource(R.string.fijo_efecto_sube_dia, cambio.enPantalla(), dia)
        despues.diaMasBajo == linea.diaMasBajo -> stringResource(R.string.fijo_efecto_baja, cambio.absoluto().enPantalla(), dia)
        else -> stringResource(R.string.fijo_efecto_baja_pasa, cambio.absoluto().enPantalla(), dia)
    }
    val disponible = (despues ?: linea).disponible
    Column(
        Modifier.fillMaxWidth().padding(horizontal = 4.dp).semantics(mergeDescendants = true) { liveRegion = LiveRegionMode.Polite },
        Arrangement.spacedBy(2.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(stringResource(R.string.disponible_real), style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
            TextoMontoAnimado(
                disponible,
                MaterialTheme.typography.titleMedium,
                color = if (disponible.esNegativo) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface,
            )
        }
        TextoDiscreto(
            nota,
            style = MaterialTheme.typography.bodyMedium.copy(fontFeatureSettings = "tnum"),
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}
