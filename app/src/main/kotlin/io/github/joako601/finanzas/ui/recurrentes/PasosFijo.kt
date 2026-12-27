package io.github.joako601.finanzas.ui.recurrentes

import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import io.github.joako601.finanzas.R
import io.github.joako601.finanzas.core.domain.dinero.Dinero
import io.github.joako601.finanzas.core.domain.libro.ClaseRegistro
import io.github.joako601.finanzas.core.domain.libro.Cuenta
import io.github.joako601.finanzas.core.domain.recurrentes.ErrorRecurrente
import io.github.joako601.finanzas.core.domain.recurrentes.Periodicidad
import io.github.joako601.finanzas.core.domain.recurrentes.Recurrente
import io.github.joako601.finanzas.core.domain.recurrentes.inicioConDia
import io.github.joako601.finanzas.core.domain.recurrentes.porDiaDelMes
import io.github.joako601.finanzas.core.ui.rememberAnimacionesDesactivadas
import io.github.joako601.finanzas.ui.componentes.Campo
import io.github.joako601.finanzas.ui.componentes.CuadriculaDeDias
import io.github.joako601.finanzas.ui.componentes.FilaCuenta
import io.github.joako601.finanzas.ui.componentes.SeccionCategorias
import io.github.joako601.finanzas.ui.componentes.TarjetaKren
import io.github.joako601.finanzas.ui.componentes.TituloSeccion
import io.github.joako601.finanzas.ui.componentes.enPantalla
import io.github.joako601.finanzas.ui.formatoCercano
import io.github.joako601.finanzas.ui.formatoDiaSemana
import io.github.joako601.finanzas.ui.formatoMesCorto
import io.github.joako601.finanzas.ui.tema.TemaKren
import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.LocalDate
import kotlinx.datetime.isoDayNumber
import kotlinx.datetime.number
import kotlinx.datetime.plus

private typealias Editar = (NuevoRecurrente.() -> NuevoRecurrente) -> Unit

internal fun etiquetaDe(periodicidad: Periodicidad): Int = Frecuencia.de(periodicidad)?.etiqueta ?: R.string.frecuencia_otra

@Composable
internal fun PasoNombre(nuevo: NuevoRecurrente, estado: EstadoRecurrentes, onEditar: Editar, onSugerida: () -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Campo(
            valor = nuevo.nombre,
            onCambio = { texto -> onEditar { copy(nombre = texto.take(Cuenta.LARGO_MAXIMO_NOMBRE)) } },
            etiqueta = stringResource(R.string.fijo_como_se_llama),
            error = if (ErrorRecurrente.NOMBRE_VACIO in nuevo.errores) stringResource(R.string.error_nombre_vacio) else null,
            teclado = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences, imeAction = ImeAction.Done),
            modifier = Modifier.fillMaxWidth(),
        )
        val libres = SugerenciaFijo.entries.sinUsar(estado.recurrentes.map { it.recurrente }).take(SUGERENCIAS_VISIBLES)
        if (nuevo.editando == null && libres.isNotEmpty()) {
            TituloSeccion(stringResource(R.string.fijo_o_toca_uno), Modifier.padding(start = 4.dp))
            val nombres = libres.associateWith { stringResource(it.nombre) }
            Sugerencias(libres, habilitadas = !nuevo.guardando) { elegida ->
                onEditar { copy(clase = elegida.clase, nombre = nombres.getValue(elegida)).conFrecuencia(elegida.frecuencia, estado.hoy) }
                onSugerida()
            }
        }
    }
}

private const val SUGERENCIAS_VISIBLES = 6

/** De dos en dos, cada una con su frecuencia. */
@Composable
internal fun Sugerencias(sugerencias: List<SugerenciaFijo>, habilitadas: Boolean, onElegir: (SugerenciaFijo) -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        sugerencias.chunked(2).forEach { fila ->
            Row(Modifier.height(IntrinsicSize.Min), Arrangement.spacedBy(8.dp)) {
                fila.forEach { sugerencia ->
                    OutlinedCard(
                        onClick = { onElegir(sugerencia) },
                        enabled = habilitadas,
                        shape = MaterialTheme.shapes.small,
                        modifier = Modifier.weight(1f).fillMaxHeight().heightIn(min = 60.dp),
                    ) {
                        Column(Modifier.padding(horizontal = 12.dp, vertical = 8.dp)) {
                            Text(stringResource(sugerencia.nombre), style = MaterialTheme.typography.titleMedium)
                            Text(
                                stringResource(sugerencia.frecuencia.etiqueta),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
                repeat(2 - fila.size) { Spacer(Modifier.weight(1f)) }
            }
        }
    }
}

@Composable
internal fun PasoCategoria(nuevo: NuevoRecurrente, estado: EstadoRecurrentes, onEditar: Editar) = SeccionCategorias(
    clase = nuevo.clase,
    categorias = estado.categoriasDe(nuevo.clase),
    elegida = nuevo.categoriaId,
    onElegir = { id -> onEditar { copy(categoriaId = id, categoriaAMano = true) } },
    animar = !rememberAnimacionesDesactivadas(),
    error = if (ErrorRecurrente.SIN_CATEGORIA in nuevo.errores) stringResource(R.string.error_sin_categoria) else null,
)

@Composable
internal fun PasoMonto(nuevo: NuevoRecurrente) {
    val error = ErrorRecurrente.MONTO_INVALIDO in nuevo.errores
    Nota(stringResource(if (error) R.string.error_monto_pago else R.string.fijo_monto_ayuda), error)
}

/** Cada cuánto y qué día. Los días que ya tienen algo fijo llevan un punto. */
@Composable
internal fun PasoCuando(nuevo: NuevoRecurrente, estado: EstadoRecurrentes, onEditar: Editar) {
    val hoy = estado.hoy
    val cada = nuevo.periodicidad
    val ocupados = remember(estado.recurrentes, nuevo.editando) {
        estado.recurrentes.map { it.recurrente }.filter { it.id != nuevo.editando }.porDiaDelMes()
    }
    fun empezar(inicio: LocalDate) = onEditar { copy(inicio = inicio) }
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Opciones(Frecuencia.entries, nuevo.frecuencia.takeIf { nuevo.periodicidadPersonalizada == null }, columnas = 3, !nuevo.guardando, { stringResource(it.etiqueta) }) {
            onEditar { conFrecuencia(it, hoy) }
        }
        when {
            nuevo.periodicidadPersonalizada != null || cada is Periodicidad.DosVecesAlMes -> Unit
            cada is Periodicidad.CadaMeses -> DiaDelMes(cada, nuevo, ocupados, hoy, ::empezar)
            // Semanal: de lunes a domingo, con la próxima fecha de cada uno. Catorcenal: los catorce días que siguen.
            cada is Periodicidad.CadaDias -> CuadriculaDeDias(cada.dias) { n ->
                val faltan = if (cada.dias == 7) (n - hoy.dayOfWeek.isoDayNumber + 7) % 7 else n - 1
                val fecha = hoy.plus(faltan, DateTimeUnit.DAY)
                CeldaDia(
                    texto = if (cada.dias == 7) fecha.formatoDiaSemana() else fecha.day.toString(),
                    voz = fecha.formatoCercano(hoy, conDia = true),
                    elegido = nuevo.proxima(hoy) == fecha,
                    habilitado = !nuevo.guardando,
                    modifier = Modifier.weight(1f),
                ) { empezar(fecha) }
            }
        }
        NotaDeFecha(nuevo, ocupados, hoy)
    }
}

/** Con bimestral y anual se elige además el mes: los que tocan, no la fecha del siguiente. */
@Composable
private fun DiaDelMes(cada: Periodicidad.CadaMeses, nuevo: NuevoRecurrente, ocupados: Map<Int, List<Recurrente>>, hoy: LocalDate, empezar: (LocalDate) -> Unit) {
    val elegido = nuevo.inicio
    // Se puede tocar el mes antes que el día; hasta tener los dos no hay fecha.
    var mesTocado by rememberSaveable(cada.meses) { mutableStateOf<Int?>(null) }
    val mes = elegido?.month?.number ?: mesTocado
    if (cada.meses > 1) {
        val meses = (1..cada.meses).toList()
        Opciones(
            opciones = meses,
            elegida = mes?.let { (it - 1) % cada.meses + 1 },
            columnas = if (cada.meses == 2) 2 else 6,
            habilitadas = !nuevo.guardando,
            etiqueta = { primero ->
                if (cada.meses == 2) stringResource(if (primero == 1) R.string.fijo_meses_nones else R.string.fijo_meses_pares) else mesCorto(primero)
            },
        ) { tocado ->
            mesTocado = tocado
            if (elegido != null) empezar(cada.inicioConDia(elegido.day, tocado, hoy))
        }
    }
    CuadriculaDeDias { dia ->
        val ahi = ocupados[dia].orEmpty()
        CeldaDia(
            texto = dia.toString(),
            voz = if (ahi.isEmpty()) stringResource(R.string.alta_dia, dia) else stringResource(R.string.fijo_dia_con, dia, nombres(ahi)),
            elegido = elegido?.day == dia,
            habilitado = !nuevo.guardando,
            modifier = Modifier.weight(1f),
            punto = when {
                ahi.isEmpty() -> Color.Transparent
                ahi.any { it.clase == ClaseRegistro.INGRESO } -> TemaKren.colores.ingreso
                else -> MaterialTheme.colorScheme.onSurfaceVariant
            },
        ) { empezar(cada.inicioConDia(dia, mes.takeIf { cada.meses > 1 }, hoy)) }
    }
}

private fun mesCorto(mes: Int): String = LocalDate(2026, mes, 1).formatoMesCorto().replaceFirstChar(Char::uppercase)

@Composable
private fun NotaDeFecha(nuevo: NuevoRecurrente, ocupados: Map<Int, List<Recurrente>>, hoy: LocalDate) {
    val cada = nuevo.periodicidad
    val inicio = nuevo.inicio
    val proxima = nuevo.proxima(hoy)
    if (inicio == null || proxima == null) {
        val error = ErrorRecurrente.SIN_FECHA in nuevo.errores
        val texto = when {
            error -> R.string.fijo_error_dia
            cada == Periodicidad.CATORCENAL -> R.string.fijo_cuando_catorcenal
            cada == Periodicidad.SEMANAL -> R.string.fijo_cuando_semanal
            else -> R.string.fijo_dias_con_punto
        }
        Nota(stringResource(texto), error)
        return
    }
    val cuando = proxima.formatoCercano(hoy, conDia = true)
    val porDia = cada is Periodicidad.CadaMeses
    val tambien = if (porDia) ocupados[inicio.day].orEmpty() else emptyList()
    val frases = listOfNotNull(
        if (cada == Periodicidad.QUINCENAL) stringResource(R.string.fijo_quincenal) else null,
        stringResource(if (proxima < hoy) R.string.fijo_sigue_pendiente else R.string.fijo_el_siguiente, cuando),
        when {
            tambien.isEmpty() -> null
            tambien.all { it.clase == ClaseRegistro.GASTO } -> stringResource(R.string.fijo_tambien_sale, nombres(tambien))
            tambien.all { it.clase == ClaseRegistro.INGRESO } -> stringResource(R.string.fijo_tambien_entra, nombres(tambien))
            else -> stringResource(R.string.fijo_tambien_tienes, nombres(tambien))
        },
        if (porDia && inicio.day > 28) stringResource(R.string.fijo_meses_cortos) else null,
    )
    Nota(frases.joinToString(" "))
}

@Composable
internal fun PasoCuenta(nuevo: NuevoRecurrente, estado: EstadoRecurrentes, onEditar: Editar) {
    val esPago = nuevo.clase == ClaseRegistro.GASTO
    TarjetaKren(Modifier.fillMaxWidth()) {
        Column(Modifier.selectableGroup()) {
            FilaCuenta(
                nombre = stringResource(R.string.elegir_al_registrar),
                saldo = "",
                nota = stringResource(if (esPago) R.string.fijo_cada_vez_sale else R.string.fijo_cada_vez_llega),
                elegida = nuevo.cuentaId == null,
                habilitada = !nuevo.guardando,
            ) { onEditar { copy(cuentaId = null) } }
            estado.cuentasPara(nuevo.clase).forEach { cuenta ->
                val esTarjeta = cuenta in estado.tarjetas
                HorizontalDivider(Modifier.padding(horizontal = 20.dp), color = MaterialTheme.colorScheme.outlineVariant)
                FilaCuenta(
                    nombre = cuenta.nombre,
                    saldo = "",
                    nota = if (esTarjeta) {
                        stringResource(R.string.fijo_se_suma_a_lo_que_pagas)
                    } else {
                        stringResource(R.string.fijo_tiene, (estado.saldos[cuenta.id] ?: Dinero.CERO).enPantalla())
                    },
                    elegida = nuevo.cuentaId == cuenta.id,
                    habilitada = !nuevo.guardando,
                ) { onEditar { copy(cuentaId = cuenta.id) } }
            }
        }
    }
}

@Composable
private fun <T> Opciones(
    opciones: List<T>,
    elegida: T?,
    columnas: Int,
    habilitadas: Boolean,
    etiqueta: @Composable (T) -> String,
    onElegir: (T) -> Unit,
) {
    val colores = MaterialTheme.colorScheme
    val forma = MaterialTheme.shapes.small
    Column(Modifier.selectableGroup(), Arrangement.spacedBy(8.dp)) {
        opciones.chunked(columnas).forEach { fila ->
            Row(Modifier.height(IntrinsicSize.Min), Arrangement.spacedBy(8.dp)) {
                fila.forEach { opcion ->
                    val activa = opcion == elegida
                    Box(
                        Modifier
                            .weight(1f)
                            .fillMaxHeight()
                            .heightIn(min = 48.dp)
                            .clip(forma)
                            .background(if (activa) colores.primary else colores.surfaceContainerLowest)
                            .border(1.dp, if (activa) colores.primary else colores.outlineVariant, forma)
                            .selectable(activa, enabled = habilitadas, role = Role.RadioButton) { if (!activa) onElegir(opcion) }
                            .padding(4.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            etiqueta(opcion),
                            style = MaterialTheme.typography.labelLarge,
                            color = if (activa) colores.onPrimary else colores.onSurface,
                            textAlign = TextAlign.Center,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun CeldaDia(
    texto: String,
    voz: String,
    elegido: Boolean,
    habilitado: Boolean,
    modifier: Modifier,
    punto: Color = Color.Transparent,
    onElegir: () -> Unit,
) {
    val colores = MaterialTheme.colorScheme
    Box(
        modifier
            .height(48.dp)
            .clip(MaterialTheme.shapes.small)
            .background(if (elegido) colores.primary else Color.Transparent)
            .selectable(elegido, enabled = habilitado, role = Role.RadioButton, onClick = onElegir),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            texto,
            style = MaterialTheme.typography.bodyMedium.copy(fontFeatureSettings = "tnum"),
            color = if (elegido) colores.onPrimary else colores.onSurface,
            maxLines = 1,
            modifier = Modifier.clearAndSetSemantics { contentDescription = voz },
        )
        Box(
            Modifier
                .align(Alignment.BottomCenter)
                .offset(y = (-5).dp)
                .size(5.dp)
                .background(if (elegido && punto != Color.Transparent) colores.onPrimary else punto, CircleShape),
        )
    }
}

/** Lo que cambia al tocar se anuncia solo: TalkBack sigue en lo que se tocó. */
@Composable
private fun Nota(texto: String, error: Boolean = false) = Text(
    texto,
    style = MaterialTheme.typography.bodyMedium.copy(fontFeatureSettings = "tnum"),
    color = if (error) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
    modifier = Modifier.padding(horizontal = 4.dp).semantics { liveRegion = LiveRegionMode.Polite },
)
