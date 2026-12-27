package io.github.joako601.finanzas.ui.movimientos

import androidx.annotation.StringRes
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import io.github.joako601.finanzas.R
import io.github.joako601.finanzas.core.domain.dinero.Dinero
import io.github.joako601.finanzas.core.domain.dinero.fraccionDe
import io.github.joako601.finanzas.core.domain.libro.ClaseMovimiento
import io.github.joako601.finanzas.core.domain.libro.Cuenta
import io.github.joako601.finanzas.core.domain.libro.CuentaId
import io.github.joako601.finanzas.core.domain.libro.MesDeHistorial
import io.github.joako601.finanzas.core.domain.libro.MovimientoResumido
import io.github.joako601.finanzas.core.domain.libro.ResumenHistorial
import io.github.joako601.finanzas.core.domain.libro.primerDiaDelMes
import io.github.joako601.finanzas.core.ui.BotonSecundario
import io.github.joako601.finanzas.core.ui.CargandoKren
import io.github.joako601.finanzas.core.ui.rememberTinta
import io.github.joako601.finanzas.ui.componentes.LogoEnDuda
import io.github.joako601.finanzas.ui.componentes.PantallaConLista
import io.github.joako601.finanzas.ui.componentes.TarjetaKren
import io.github.joako601.finanzas.ui.componentes.TextoDiscreto
import io.github.joako601.finanzas.ui.componentes.TextoMontoAnimado
import io.github.joako601.finanzas.ui.componentes.enPantalla
import io.github.joako601.finanzas.ui.formatoMesCorto
import io.github.joako601.finanzas.ui.formatoMesEnFrase
import io.github.joako601.finanzas.ui.tema.TemaKren
import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.LocalDate
import kotlinx.datetime.minus

internal class AccionesHistorial(
    val cambiar: (Filtro.() -> Filtro) -> Unit,
    val tocar: (MovimientoResumido) -> Unit,
    val cerrar: () -> Unit,
)

private enum class ParteDelFiltro(@StringRes val nombre: Int) {
    TIPO(R.string.filtro_tipo), CATEGORIA(R.string.categoria), CUENTA(R.string.cuenta)
}

/**
 * Todos los movimientos, por mes, y la búsqueda (D-041). [estado] es `null` mientras se arma; [filtro] va
 * aparte para que lo escrito nunca espere al resultado.
 */
@Composable
internal fun PantallaHistorial(filtro: Filtro, estado: EstadoHistorial?, acciones: AccionesHistorial, avisos: SnackbarHostState? = null) {
    PantallaConLista(stringResource(R.string.respaldo_movimientos), acciones.cerrar, avisos = avisos) {
        if (estado == null) {
            item(key = "cargando") { Box(Modifier.fillMaxWidth().padding(32.dp), Alignment.Center) { CargandoKren() } }
            return@PantallaConLista
        }
        if (estado.resumen.meses.isEmpty()) {
            item(key = "vacio") { SinMovimientos() }
            return@PantallaConLista
        }
        item(key = "buscar") { Buscador(filtro, estado.opciones, acciones.cambiar) }
        if (estado.encontrados == 0) {
            item(key = "nada") { SinResultados(filtro, onVerTodos = { acciones.cambiar { Filtro() } }) }
            return@PantallaConLista
        }
        item(key = "resumen") { Resumen(estado, filtro, acciones.cambiar) }
        items(estado.dias, key = { "dia-${it.fecha}" }, contentType = { "dia" }) { dia ->
            // Al buscar, la lista cambia con cada letra: ahí nada se mueve.
            TarjetaDeDia(dia, estado.hoy, onTocar = acciones.tocar, animar = !filtro.filtra)
        }
    }
}

/** Un renglón para escribir y tres filtros; las opciones de uno se ven solo al tocarlo. */
@Composable
private fun Buscador(filtro: Filtro, opciones: OpcionesDeFiltro, cambiar: (Filtro.() -> Filtro) -> Unit) {
    var abierta by rememberSaveable { mutableStateOf<ParteDelFiltro?>(null) }
    val teclado = LocalSoftwareKeyboardController.current
    val clases = opciones.clases.map { (clase, conteo) -> Opcion(nombreDe(clase), conteo) { copy(clase = clase, categoriaId = null) } }
    val categorias = opciones.categorias.map { (cuenta, conteo) -> Opcion(cuenta.nombre, conteo) { copy(categoriaId = cuenta.id) } }
    val cuentas = opciones.cuentas.map { (cuenta, conteo) -> Opcion(cuenta.nombre, conteo) { copy(cuentaId = cuenta.id) } }
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        OutlinedTextField(
            value = filtro.texto,
            onValueChange = { texto ->
                abierta = null
                cambiar { copy(texto = texto) }
            },
            modifier = Modifier.fillMaxWidth(),
            placeholder = { Text(stringResource(R.string.buscar_nota_categoria_monto)) },
            leadingIcon = { Icon(painterResource(R.drawable.ic_buscar), contentDescription = null) },
            trailingIcon = if (filtro.texto.isEmpty()) {
                null
            } else {
                {
                    IconButton({ cambiar { copy(texto = "") } }) {
                        Icon(painterResource(R.drawable.ic_cerrar), stringResource(R.string.borrar_busqueda), Modifier.size(20.dp))
                    }
                }
            },
            singleLine = true,
            shape = MaterialTheme.shapes.small,
            colors = OutlinedTextFieldDefaults.colors(
                focusedContainerColor = MaterialTheme.colorScheme.surfaceContainerLowest,
                unfocusedContainerColor = MaterialTheme.colorScheme.surfaceContainerLowest,
            ),
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
            keyboardActions = KeyboardActions(onSearch = { teclado?.hide() }),
        )
        Row(Modifier.horizontalScroll(rememberScrollState()), Arrangement.spacedBy(8.dp)) {
            ParteDelFiltro.entries.forEach { parte ->
                val elegido = when (parte) {
                    ParteDelFiltro.TIPO -> filtro.clase?.let { nombreDe(it) }
                    ParteDelFiltro.CATEGORIA -> filtro.categoriaId?.let { id -> nombreEn(opciones.categorias, id) }
                    ParteDelFiltro.CUENTA -> filtro.cuentaId?.let { id -> nombreEn(opciones.cuentas, id) }
                }
                BotonDeFiltro(
                    nombre = stringResource(parte.nombre),
                    elegido = elegido,
                    abierto = abierta == parte,
                    // Una transferencia no tiene categoría: no hay nada que elegir.
                    habilitado = elegido != null || parte != ParteDelFiltro.CATEGORIA || categorias.isNotEmpty(),
                ) {
                    teclado?.hide()
                    if (elegido == null) {
                        abierta = parte.takeIf { it != abierta }
                    } else {
                        abierta = null
                        cambiar {
                            when (parte) {
                                ParteDelFiltro.TIPO -> copy(clase = null)
                                ParteDelFiltro.CATEGORIA -> copy(categoriaId = null)
                                ParteDelFiltro.CUENTA -> copy(cuentaId = null)
                            }
                        }
                    }
                }
            }
        }
        abierta?.let { parte ->
            TarjetaKren(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(vertical = 4.dp)) {
                    when (parte) {
                        ParteDelFiltro.TIPO -> clases
                        ParteDelFiltro.CATEGORIA -> categorias
                        ParteDelFiltro.CUENTA -> cuentas
                    }.forEach { opcion ->
                        FilaDeOpcion(opcion) {
                            abierta = null
                            cambiar(opcion.elegir)
                        }
                    }
                }
            }
        }
    }
}

private class Opcion(val nombre: String, val conteo: Int, val elegir: Filtro.() -> Filtro)

private fun nombreEn(opciones: List<Pair<Cuenta, Int>>, id: CuentaId): String = opciones.firstOrNull { it.first.id == id }?.first?.nombre.orEmpty()

@Composable
private fun nombreDe(clase: ClaseMovimiento): String = stringResource(
    when (clase) {
        ClaseMovimiento.GASTO -> R.string.categorias_gastos
        ClaseMovimiento.INGRESO -> R.string.categorias_ingresos
        else -> R.string.transferencias
    },
)

@Composable
private fun FilaDeOpcion(opcion: Opcion, onElegir: () -> Unit) {
    val cuantos = pluralStringResource(R.plurals.filtro_conteo, opcion.conteo, opcion.conteo)
    Row(
        Modifier.fillMaxWidth().clickable(role = Role.Button, onClick = onElegir).heightIn(min = 48.dp).padding(horizontal = 20.dp, vertical = 8.dp),
        Arrangement.spacedBy(12.dp),
        Alignment.CenterVertically,
    ) {
        Text(opcion.nombre, Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
        Text(
            opcion.conteo.toString(),
            Modifier.semantics { contentDescription = cuantos },
            style = MaterialTheme.typography.bodyMedium.copy(fontFeatureSettings = "tnum"),
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

/** Sin elegir, abre sus opciones; con algo elegido, lo quita. */
@Composable
private fun BotonDeFiltro(nombre: String, elegido: String?, abierto: Boolean, habilitado: Boolean, onClick: () -> Unit) {
    val colores = MaterialTheme.colorScheme
    val quitar = stringResource(R.string.categorias_palabra_quitar, nombre)
    val estado = stringResource(if (abierto) R.string.filtro_abierto else R.string.filtro_cerrado)
    Surface(
        onClick = onClick,
        enabled = habilitado,
        shape = MaterialTheme.shapes.small,
        color = if (elegido != null) colores.primary else if (abierto) colores.surfaceVariant else colores.surfaceContainerLowest,
        contentColor = if (elegido != null) colores.onPrimary else if (habilitado) colores.onSurface else colores.onSurfaceVariant,
        border = if (elegido != null) null else BorderStroke(1.dp, colores.outlineVariant),
        modifier = Modifier.semantics {
            role = Role.Button
            if (elegido == null) stateDescription = estado else onClick(label = quitar, action = null)
        },
    ) {
        Row(Modifier.heightIn(min = 48.dp).padding(start = 16.dp, end = 12.dp), Arrangement.spacedBy(8.dp), Alignment.CenterVertically) {
            Text(elegido ?: nombre, style = MaterialTheme.typography.labelLarge)
            Icon(
                painterResource(if (elegido != null) R.drawable.ic_cerrar else R.drawable.ic_flecha_derecha),
                contentDescription = null,
                Modifier.size(18.dp).rotate(if (elegido != null) 0f else if (abierto) -90f else 90f),
            )
        }
    }
}

/** Cuánto salió, entró o se movió, y en qué meses. */
@Composable
private fun Resumen(estado: EstadoHistorial, filtro: Filtro, cambiar: (Filtro.() -> Filtro) -> Unit) {
    val resumen = estado.resumen
    val principal = resumen.suma.principal
    val gris = MaterialTheme.colorScheme.onSurfaceVariant
    TarjetaKren(Modifier.fillMaxWidth().padding(top = 16.dp)) {
        Column(Modifier.padding(start = 20.dp, top = 20.dp, end = 20.dp, bottom = 16.dp)) {
            Column(Modifier.semantics { liveRegion = LiveRegionMode.Polite }, Arrangement.spacedBy(4.dp)) {
                val mes = resumen.mes ?: resumen.desde
                if (mes != null) {
                    Text(
                        stringResource(tituloDe(resumen), mes.formatoMesEnFrase(estado.hoy)),
                        style = MaterialTheme.typography.bodyMedium,
                        color = gris,
                        modifier = Modifier.semantics { heading() },
                    )
                }
                if (principal != null) TextoMontoAnimado(resumen.suma.de(principal), MaterialTheme.typography.displayLarge)
                val nota = if (resumen.conteo == 0) "" else if (filtro.filtra || principal == null) notaDeBusqueda(resumen) else notaDelMes(resumen, estado.hoy)
                if (nota.isNotEmpty()) TextoDiscreto(nota, style = MaterialTheme.typography.bodyMedium.copy(fontFeatureSettings = "tnum"), color = gris)
            }
            // Con un solo mes no hay con qué comparar.
            if (resumen.meses.size > 1) {
                ColumnasPorMes(resumen, estado.hoy, Modifier.padding(top = 16.dp)) { elegido ->
                    cambiar { copy(mes = elegido.takeIf { it != mes || !filtra }) }
                }
                val conEntradas = resumen.meses.any { it.suma.entra.esPositivo }
                val conSalidas = resumen.meses.any { it.suma.sale.esPositivo }
                Text(
                    stringResource(
                        when {
                            conEntradas && conSalidas -> R.string.historial_leer_dos
                            resumen.mes == null -> R.string.historial_leer_uno
                            filtro.filtra -> R.string.historial_leer_todos
                            else -> R.string.historial_leer
                        },
                    ),
                    style = MaterialTheme.typography.bodySmall,
                    color = gris,
                    modifier = Modifier.padding(top = 8.dp),
                )
            }
        }
    }
}

private fun tituloDe(resumen: ResumenHistorial): Int {
    val desde = resumen.mes == null && resumen.variosMeses
    return when (resumen.suma.principal) {
        ClaseMovimiento.GASTO -> if (desde) R.string.historial_salio_desde else R.string.historial_salio_en
        ClaseMovimiento.INGRESO -> if (desde) R.string.historial_entro_desde else R.string.historial_entro_en
        ClaseMovimiento.TRANSFERENCIA -> if (desde) R.string.historial_se_movio_desde else R.string.historial_se_movio_en
        // Solo saldos iniciales o ajustes: hay movimientos, pero ningún monto que sumar.
        else -> if (resumen.conteo == 0) R.string.historial_nada_en else if (desde) R.string.historial_registrado_desde else R.string.historial_registrado_en
    }
}

@Composable
private fun notaDeBusqueda(resumen: ResumenHistorial): String {
    val conteo = stringResource(R.string.historial_conteo, pluralStringResource(R.plurals.filtro_conteo, resumen.conteo, resumen.conteo))
    val alMes = resumen.alMes
    return when {
        resumen.suma.sale.esPositivo && resumen.suma.entra.esPositivo -> conteo + " " + stringResource(R.string.historial_entraron, resumen.suma.entra.enPantalla())
        alMes != null -> conteo + " " + stringResource(R.string.historial_al_mes, alMes.enPantalla())
        else -> conteo
    }
}

@Composable
private fun notaDelMes(resumen: ResumenHistorial, hoy: LocalDate): String {
    val entraron = resumen.suma.entra.takeIf { it.esPositivo && resumen.suma.sale.esPositivo }?.let { stringResource(R.string.historial_entraron, it.enPantalla()) }
    val mes = resumen.mes
    val diferencia = resumen.contraElAnterior
    val comparado = if (mes == null || diferencia == null) {
        null
    } else {
        val enCurso = mes == hoy.primerDiaDelMes
        stringResource(
            when {
                diferencia.esNegativo -> if (enCurso) R.string.historial_vas_menos else R.string.historial_gastaste_menos
                else -> if (enCurso) R.string.historial_vas_mas else R.string.historial_gastaste_mas
            },
            diferencia.absoluto().enPantalla(),
            mes.minus(1, DateTimeUnit.MONTH).formatoMesEnFrase(hoy),
        )
    }
    return listOfNotNull(entraron, comparado).joinToString(" ")
}

/** Meses que caben a lo ancho; con más, la fila se desliza y empieza en el último. */
private const val MESES_A_LA_VISTA = 6

/** Un mes por columna: arriba lo que entró, abajo lo que salió, todo con la misma medida. */
@Composable
private fun ColumnasPorMes(resumen: ResumenHistorial, hoy: LocalDate, modifier: Modifier, onElegir: (LocalDate) -> Unit) {
    val hayEntradas = resumen.meses.any { it.suma.entra.esPositivo }
    val haySalidas = resumen.meses.any { it.suma.sale.esPositivo }
    // Si solo hubo transferencias o pagos de tarjeta, se dibujan esos.
    fun abajo(mes: MesDeHistorial) = if (hayEntradas || haySalidas) mes.suma.sale else mes.suma.movido
    val medida = resumen.meses.maxOf { maxOf(it.suma.entra, abajo(it)) }
    val alto = if (hayEntradas && haySalidas) 48.dp else 84.dp
    val elegido = resumen.meses.indexOfFirst { it.primerDia == resumen.mes }.takeIf { it >= 0 }
    // De "todos" a un mes, la mancha aparece en él: no llega desde otro.
    val tinta = key(elegido != null) { rememberTinta(elegido ?: 0) }
    val colores = MaterialTheme.colorScheme
    val desliza = rememberScrollState(Int.MAX_VALUE)
    BoxWithConstraints(modifier.fillMaxWidth()) {
        val ancho = maxWidth / MESES_A_LA_VISTA
        Row(
            Modifier.horizontalScroll(desliza).drawBehind {
                if (elegido == null) return@drawBehind
                val celda = tinta.rectangulo(Size(size.width, ALTO_MES.toPx()), resumen.meses.size, margen = 4.dp.toPx())
                drawRoundRect(colores.primary, Offset(celda.left, size.height - ALTO_MES.toPx() + celda.top), celda.size, CornerRadius(celda.height / 2))
            },
        ) {
            resumen.meses.forEachIndexed { i, mes ->
                val cubierto by remember(tinta, elegido != null) { derivedStateOf { elegido != null && tinta.cubre(i) } }
                val viva = elegido == null || elegido == i
                val voz = vozDe(mes, abajo(mes), hoy)
                Column(
                    Modifier
                        .width(ancho)
                        .clip(MaterialTheme.shapes.small)
                        .selectable(selected = elegido == i, role = Role.Button) { onElegir(mes.primerDia) }
                        .clearAndSetSemantics {
                            contentDescription = voz
                            selected = elegido == i
                            role = Role.Button
                            onClick { onElegir(mes.primerDia); true }
                        },
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    if (hayEntradas) {
                        Box(Modifier.height(alto), Alignment.BottomCenter) {
                            Barra(mes.suma.entra, medida, alto, if (viva) TemaKren.colores.ingreso else colores.onSurfaceVariant)
                        }
                        Spacer(Modifier.height(4.dp))
                    }
                    if (haySalidas || !hayEntradas) {
                        Box(Modifier.height(alto), if (hayEntradas) Alignment.TopCenter else Alignment.BottomCenter) {
                            Barra(abajo(mes), medida, alto, if (viva) colores.primary else colores.onSurfaceVariant)
                        }
                    }
                    Box(Modifier.padding(top = 4.dp).height(ALTO_MES), Alignment.Center) {
                        Text(
                            mes.primerDia.formatoMesCorto(),
                            style = MaterialTheme.typography.labelSmall,
                            color = if (cubierto) colores.onPrimary else colores.onSurfaceVariant,
                            maxLines = 1,
                        )
                    }
                }
            }
        }
    }
}

private val ALTO_MES = 36.dp

@Composable
private fun Barra(monto: Dinero, medida: Dinero, alto: Dp, color: Color) {
    if (!monto.esPositivo) return
    Box(Modifier.width(14.dp).height((alto * monto.fraccionDe(medida)).coerceAtLeast(4.dp)).background(color, RoundedCornerShape(5.dp)))
}

@Composable
private fun vozDe(mes: MesDeHistorial, abajo: Dinero, hoy: LocalDate): String {
    val nombre = mes.primerDia.formatoMesEnFrase(hoy)
    val partes = listOfNotNull(
        abajo.takeIf { it.esPositivo }?.let {
            stringResource(if (mes.suma.sale.esPositivo) R.string.historial_salio_en else R.string.historial_se_movio_en, nombre) + ", " + it.enPantalla()
        },
        mes.suma.entra.takeIf { it.esPositivo }?.let { stringResource(R.string.historial_entro_en, nombre) + ", " + it.enPantalla() },
    )
    return partes.joinToString(". ").ifEmpty { stringResource(R.string.historial_nada_en, nombre) }
}

/** Nada coincide: Kren también duda. */
@Composable
private fun SinResultados(filtro: Filtro, onVerTodos: () -> Unit) {
    TarjetaKren(Modifier.fillMaxWidth().padding(top = 16.dp)) {
        Column(Modifier.fillMaxWidth().padding(start = 20.dp, top = 28.dp, end = 20.dp, bottom = 20.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            LogoEnDuda()
            Text(
                if (filtro.texto.isBlank()) stringResource(R.string.historial_nada_filtros) else stringResource(R.string.historial_nada_con, filtro.texto.trim()),
                style = MaterialTheme.typography.headlineSmall,
                textAlign = TextAlign.Center,
                modifier = Modifier.padding(top = 16.dp).semantics {
                    heading()
                    liveRegion = LiveRegionMode.Polite
                },
            )
            Text(
                stringResource(if (filtro.conPartes) R.string.historial_quita_filtro else R.string.historial_menos_letras),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
                modifier = Modifier.padding(top = 8.dp, bottom = 16.dp),
            )
            BotonSecundario(stringResource(R.string.ver_todos), onVerTodos)
        }
    }
}
