package io.github.joako601.finanzas.ui.perfil

import android.content.Context
import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleResumeEffect
import io.github.joako601.finanzas.KrenApp
import io.github.joako601.finanzas.R
import io.github.joako601.finanzas.core.domain.recordatorios.Recordatorio
import io.github.joako601.finanzas.core.domain.recordatorios.TipoRecordatorio
import io.github.joako601.finanzas.core.ui.BotonPrincipal
import io.github.joako601.finanzas.recordatorios.abrirAjustesDeAvisos
import io.github.joako601.finanzas.recordatorios.dispararProgramadorAvisos
import io.github.joako601.finanzas.ui.componentes.AccionTexto
import io.github.joako601.finanzas.ui.componentes.IconoEnCirculo
import io.github.joako601.finanzas.ui.componentes.OpcionesEnFila
import io.github.joako601.finanzas.ui.componentes.TextoDiscreto
import io.github.joako601.finanzas.ui.componentes.enPantalla
import io.github.joako601.finanzas.ui.formatoDiaYMes
import io.github.joako601.finanzas.ui.formatoMesCorto
import io.github.joako601.finanzas.ui.hoy
import io.github.joako601.finanzas.ui.intentar
import io.github.joako601.finanzas.ui.tarjetas.EstadoAvisos
import io.github.joako601.finanzas.ui.tarjetas.recordarAvisos
import io.github.joako601.finanzas.ui.tema.TemaKren
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.datetime.LocalDateTime

private const val PROXIMOS_VISIBLES = 4

/** Los siguientes avisos del plan real; se recalculan al volver a la app y cuando cambia [clave]. `null` = calculando. */
@Composable
internal fun recordarProximosAvisos(cuantos: Int, clave: Any? = null): List<Recordatorio>? {
    val contexto = LocalContext.current
    var regresos by remember { mutableIntStateOf(0) }
    var proximos by remember { mutableStateOf<List<Recordatorio>?>(null) }
    LifecycleResumeEffect(Unit) {
        regresos++
        onPauseOrDispose { }
    }
    LaunchedEffect(regresos, clave) {
        // Si la base falla se queda lo que había: es informativo, el envío va por su lado.
        intentar {
            proximos = withContext(Dispatchers.Default) {
                (contexto.applicationContext as KrenApp).contenedor.programador.proximos(cuantos)
            }
        }
    }
    return proximos
}

/** Recordatorios: si llegan, cuáles siguen, de qué avisar y a qué hora. Cada cambio reprograma la alarma. */
@Composable
internal fun ContenidoAvisos() {
    val contexto = LocalContext.current
    val avisos = recordarAvisos()
    val preferencias = remember { PreferenciasApp(contexto) }
    var ajustes by remember { mutableStateOf(preferencias.ajustesAviso()) }
    val proximos = recordarProximosAvisos(PROXIMOS_VISIBLES, ajustes)
    val cambiar = { cambio: PreferenciasApp.() -> Unit ->
        preferencias.cambio()
        ajustes = preferencias.ajustesAviso()
        dispararProgramadorAvisos(contexto)
    }

    EstadoDeAvisos(avisos, proximos)
    if (!proximos.isNullOrEmpty()) {
        Grupo(if (avisos.activos) R.string.avisos_proximos else R.string.avisos_proximos_apagados, filas = true) {
            proximos.forEachIndexed { i, aviso -> FilaAviso(aviso, conDivisor = i < proximos.lastIndex) }
        }
    }
    Grupo(R.string.avisos_que, filas = true) {
        TIPOS.forEachIndexed { i, (tipo, titulo, ayuda) ->
            if (i > 0) HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            FilaInterruptor(titulo, ayuda, activo = tipo !in ajustes.apagados, habilitado = avisos.activos) { activo ->
                cambiar { avisar(tipo, activo) }
            }
        }
    }
    if (avisos.activos) {
        Grupo(R.string.avisos_cuando) {
            Column(verticalArrangement = Arrangement.spacedBy(20.dp)) {
                Eleccion(R.string.avisos_manana, R.string.avisos_manana_ayuda, HORAS_DIA, ajustes.horas.dia.hour, { stringResource(R.string.avisos_hora, it) }) {
                    cambiar { horaDia = it }
                }
                Eleccion(R.string.avisos_noche, R.string.avisos_noche_ayuda, HORAS_NOCHE, ajustes.horas.noche.hour, { stringResource(R.string.avisos_hora, it) }) {
                    cambiar { horaNoche = it }
                }
                Eleccion(
                    R.string.avisos_dias, R.string.avisos_dias_ayuda, DIAS_ANTES_DE_PAGAR, ajustes.diasAntesDePagar.max(),
                    { stringResource(if (it == 5) R.string.avisos_dias_5 else if (it == 3) R.string.avisos_dias_3 else R.string.avisos_dias_1) },
                ) { cambiar { diasAntesDePagar = it } }
            }
        }
    }
}

private val TIPOS = listOf(
    Triple(TipoRecordatorio.PAGO_PROXIMO, R.string.avisos_tipo_pago, R.string.avisos_tipo_pago_ayuda),
    Triple(TipoRecordatorio.ANTES_DEL_CORTE, R.string.avisos_tipo_corte, R.string.avisos_tipo_corte_ayuda),
    Triple(TipoRecordatorio.CAPTURAR_ESTADO, R.string.avisos_tipo_capturar, R.string.avisos_tipo_capturar_ayuda),
    Triple(TipoRecordatorio.PAGO_RECURRENTE, R.string.avisos_tipo_fijo, R.string.avisos_tipo_fijo_ayuda),
    Triple(TipoRecordatorio.INGRESO_ESPERADO, R.string.avisos_tipo_ingreso, R.string.avisos_tipo_ingreso_ayuda),
    Triple(TipoRecordatorio.TOPE_POR_AGOTARSE, R.string.avisos_tipo_tope, R.string.avisos_tipo_tope_ayuda),
    Triple(TipoRecordatorio.RESPALDO, R.string.avisos_tipo_respaldo, R.string.avisos_tipo_respaldo_ayuda),
    Triple(TipoRecordatorio.REGISTRAR_DIA, R.string.avisos_tipo_dia, R.string.avisos_tipo_dia_ayuda),
)

@Composable
private fun EstadoDeAvisos(avisos: EstadoAvisos, proximos: List<Recordatorio>?) {
    val contexto = LocalContext.current
    val siguiente = proximos?.firstOrNull()
    Grupo(titulo = null) {
        Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
            IconoEnCirculo(R.drawable.ic_avisos)
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    stringResource(if (avisos.activos) R.string.avisos_activos_titulo else R.string.avisos_apagados_titulo),
                    style = MaterialTheme.typography.titleMedium,
                )
                Text(
                    text = when {
                        !avisos.activos -> stringResource(R.string.avisos_apagados_texto)
                        siguiente != null -> stringResource(
                            R.string.avisos_siguiente, siguiente.momento.date.formatoDiaYMes(hoy()), siguiente.momento.hora(),
                        )
                        // Calculando: el renglón ya ocupa su lugar.
                        proximos == null -> ""
                        else -> stringResource(R.string.avisos_sin_siguiente)
                    },
                    style = MaterialTheme.typography.bodyMedium.copy(fontFeatureSettings = "tnum"),
                    color = if (avisos.activos) MaterialTheme.colorScheme.onSurfaceVariant else TemaKren.colores.aviso,
                )
                if (avisos.activos) {
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(28.dp)) {
                        AccionTexto(stringResource(R.string.avisos_probar), { probarAviso(contexto) })
                        AccionTexto(stringResource(R.string.avisos_ajustes_android), { abrirAjustesDeAvisos(contexto) })
                    }
                }
            }
        }
        if (!avisos.activos) {
            BotonPrincipal(
                texto = stringResource(if (avisos.abreAjustes) R.string.activar_avisos_abrir_ajustes else R.string.activar_avisos_boton),
                onClick = avisos.activar,
            )
        }
    }
}

private fun probarAviso(contexto: Context) = (contexto.applicationContext as KrenApp).contenedor.avisos.probar()

@Composable
internal fun LocalDateTime.hora(): String = stringResource(R.string.avisos_hora, hour)

/** Un aviso por llegar: el día a la izquierda, de qué es y a qué hora. */
@Composable
private fun FilaAviso(aviso: Recordatorio, conDivisor: Boolean) {
    val fecha = aviso.momento.date
    val hora = aviso.momento.hora()
    val monto = aviso.monto?.enPantalla().orEmpty()
    val referencia = aviso.fechaReferencia.formatoDiaYMes(hoy())
    val (titulo, detalle) = when (aviso.tipo) {
        TipoRecordatorio.PAGO_PROXIMO ->
            stringResource(R.string.avisos_fila_pago, aviso.nombre) to stringResource(R.string.avisos_fila_pago_detalle, hora, monto, referencia)
        TipoRecordatorio.ANTES_DEL_CORTE ->
            stringResource(R.string.avisos_fila_corte, aviso.nombre) to stringResource(R.string.avisos_fila_corte_detalle, hora, referencia)
        TipoRecordatorio.CAPTURAR_ESTADO ->
            stringResource(R.string.avisos_fila_capturar, aviso.nombre) to stringResource(R.string.avisos_fila_capturar_detalle, hora)
        TipoRecordatorio.PAGO_RECURRENTE ->
            stringResource(R.string.avisos_fila_fijo, aviso.nombre) to stringResource(R.string.avisos_fila_fijo_detalle, hora, monto, referencia)
        TipoRecordatorio.INGRESO_ESPERADO ->
            stringResource(R.string.avisos_fila_ingreso, aviso.nombre) to stringResource(R.string.avisos_fila_ingreso_detalle, hora, monto)
        TipoRecordatorio.TOPE_POR_AGOTARSE ->
            stringResource(R.string.avisos_fila_tope, aviso.nombre) to stringResource(R.string.avisos_fila_tope_detalle, hora, aviso.porcentaje ?: 0)
        TipoRecordatorio.RESPALDO ->
            stringResource(R.string.avisos_tipo_respaldo) to stringResource(R.string.avisos_fila_respaldo_detalle, hora)
        TipoRecordatorio.REGISTRAR_DIA ->
            stringResource(R.string.avisos_tipo_dia) to stringResource(R.string.avisos_fila_dia_detalle, hora)
    }
    val tabular = "tnum"
    Column(Modifier.semantics(mergeDescendants = true) { }) {
        Row(
            Modifier.fillMaxWidth().padding(vertical = 12.dp),
            horizontalArrangement = Arrangement.spacedBy(16.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.width(40.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                Text(fecha.day.toString(), style = MaterialTheme.typography.headlineSmall.copy(fontFeatureSettings = tabular), maxLines = 1, softWrap = false)
                Text(fecha.formatoMesCorto(), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(titulo, style = MaterialTheme.typography.titleMedium)
                TextoDiscreto(
                    detalle,
                    style = MaterialTheme.typography.bodyMedium.copy(fontFeatureSettings = tabular),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        if (conDivisor) HorizontalDivider(Modifier.padding(start = 56.dp), color = MaterialTheme.colorScheme.outlineVariant)
    }
}

/** Un ajuste con nombre, ayuda y sus opciones en un renglón. */
@Composable
private fun Eleccion(
    @StringRes titulo: Int,
    @StringRes ayuda: Int,
    opciones: List<Int>,
    elegida: Int,
    etiqueta: @Composable (Int) -> String,
    onElegir: (Int) -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(stringResource(titulo), style = MaterialTheme.typography.titleMedium)
        Text(stringResource(ayuda), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        OpcionesEnFila(opciones, elegida, etiqueta, onElegir)
    }
}
