package io.github.joako601.finanzas.ui.alta

import androidx.compose.ui.zIndex
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionOnScreen
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.DialogWindowProvider
import io.github.joako601.finanzas.R
import io.github.joako601.finanzas.core.domain.disponible.LineaDeTiempo
import io.github.joako601.finanzas.core.ui.BarraKren
import io.github.joako601.finanzas.core.ui.BotonPrincipal
import io.github.joako601.finanzas.core.ui.SelectorSegmentadoSeda
import io.github.joako601.finanzas.core.ui.cambioVertical
import io.github.joako601.finanzas.ui.componentes.AccionTexto
import io.github.joako601.finanzas.ui.componentes.ErrorAlGuardar
import io.github.joako601.finanzas.ui.componentes.LocalDineroEnCamino
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withTimeoutOrNull

private const val ESPERA_INICIO_MS = 300L

internal class AccionesPlastico(
    val editar: (DatosPlastico.() -> DatosPlastico) -> Unit,
    /** `null` = no se ofrece el otro tipo: al editar, o al agregar la cuenta con la que se paga algo. */
    val cambiarTipo: ((credito: Boolean) -> Unit)?,
    val guardar: () -> Unit,
    val cerrar: () -> Unit,
    val verMovimientos: (() -> Unit)? = null,
    val archivar: (() -> Unit)? = null,
)

/**
 * Agregar o editar una tarjeta de crédito o una cuenta de débito. Arriba el plástico, que es el
 * formulario; debajo, lo necesario para el dato que se tocó. "Siguiente" lleva al primero que falte.
 *
 * Con [saliendo] ya se guardó: todo se desvanece menos el plástico, que baja a su lugar en Inicio.
 */
@Composable
internal fun PantallaPlastico(
    datos: DatosPlastico,
    linea: LineaDeTiempo?,
    acciones: AccionesPlastico,
    saliendo: Boolean = false,
    onSalio: () -> Unit = {},
) {
    var paso by rememberSaveable { mutableStateOf(if (datos.editando) Paso.MENU else Paso.BANCO) }
    var pagoElegido by rememberSaveable { mutableStateOf(datos.editando) }
    // Al guardar, Inicio ya cuenta lo nuevo: con esa línea se sumaría dos veces mientras se cierra.
    var lineaAntes by remember { mutableStateOf(linea) }
    if (!datos.guardando) lineaAntes = linea

    val falta = datos.faltante()?.paso
    val regresar: () -> Unit = {
        val pasos = Paso.entries.filter { it != Paso.MENU && (datos.credito || it != Paso.FECHAS) }
        val anterior = if (datos.editando) Paso.MENU.takeIf { paso != it } else pasos.getOrNull(pasos.indexOf(paso) - 1)
        if (anterior != null) paso = anterior else acciones.cerrar()
    }
    val seguir: () -> Unit = {
        val aqui = paso
        if (falta != null) paso = falta
        // Pasar al siguiente no es un error; quedarse en el mismo, sí: guardar marca lo que falta.
        if (falta == null || falta == aqui || falta == Paso.DETALLES || datos.editando) acciones.guardar()
    }

    val salida = remember { Animatable(0f) }
    val camino = LocalDineroEnCamino.current
    var arriba by remember { mutableFloatStateOf(0f) }
    LaunchedEffect(saliendo) {
        if (!saliendo) return@LaunchedEffect
        // Un momento para que Inicio dibuje lo nuevo y diga dónde quedó; si no está a la vista, solo se desvanece.
        withTimeoutOrNull(ESPERA_INICIO_MS) { snapshotFlow { camino.lugarCreada }.filterNotNull().first() }
        salida.animateTo(1f, spring(dampingRatio = 0.94f, stiffness = 250f, visibilityThreshold = 0.001f))
        onSalio()
    }

    Dialog(
        onDismissRequest = regresar,
        properties = DialogProperties(dismissOnClickOutside = false, usePlatformDefaultWidth = false, decorFitsSystemWindows = false),
    ) {
        val vista = LocalView.current
        // Al desvanecerse se ve Inicio tal cual, sin el velo oscuro de los diálogos.
        SideEffect { (vista.parent as? DialogWindowProvider)?.window?.setDimAmount(0f) }
        val fondo = MaterialTheme.colorScheme.background
        val velo = Modifier.graphicsLayer { alpha = (1f - 2f * salida.value).coerceIn(0f, 1f) }
        Surface(
            Modifier.fillMaxSize().drawBehind { drawRect(fondo, alpha = (1f - 2f * salida.value).coerceIn(0f, 1f)) },
            color = Color.Transparent,
            contentColor = MaterialTheme.colorScheme.onBackground,
        ) {
            Box(Modifier.fillMaxSize().imePadding(), contentAlignment = Alignment.TopCenter) {
                Column(Modifier.widthIn(max = 480.dp).fillMaxSize()) {
                    Box(velo) { Barra(datos, regresar) }
                    Column(
                        Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(start = 20.dp, end = 20.dp, bottom = 12.dp),
                        verticalArrangement = Arrangement.spacedBy(16.dp),
                    ) {
                        acciones.cambiarTipo?.let { cambiar ->
                            SelectorSegmentadoSeda(
                                opciones = listOf(false, true),
                                seleccionada = datos.credito,
                                etiqueta = { stringResource(if (it) R.string.credito else R.string.debito) },
                                onSeleccionar = { credito ->
                                    if (credito != datos.credito && !datos.guardando) {
                                        if (paso == Paso.FECHAS) paso = Paso.MONTOS
                                        cambiar(credito)
                                    }
                                },
                                modifier = velo,
                            )
                        }
                        PlasticoVivo(
                            datos,
                            paso.takeUnless { saliendo },
                            AccionesCara(ir = { paso = it }, editar = acciones.editar, seguir = seguir),
                            Modifier
                                .zIndex(1f)
                                .onGloballyPositioned { arriba = it.positionOnScreen().y }
                                .graphicsLayer {
                                    translationY = salida.value * (camino.lugarCreada?.minus(arriba) ?: 0f)
                                    alpha = ((1f - salida.value) / 0.4f).coerceIn(0f, 1f)
                                },
                        )
                        val recorrido = with(LocalDensity.current) { 24.dp.roundToPx() }
                        AnimatedContent(
                            targetState = paso,
                            transitionSpec = { cambioVertical(adelante = targetState > initialState, recorrido) },
                            modifier = velo,
                            label = "pasoPlastico",
                        ) { mostrado ->
                            when (mostrado) {
                                Paso.MENU -> PasoMenu(datos, acciones.verMovimientos, acciones.archivar)
                                Paso.BANCO -> PasoBanco(datos, acciones.editar)
                                Paso.MONTOS -> PasoMontos(datos, lineaAntes, acciones.editar, seguir)
                                Paso.FECHAS -> PasoFechas(datos, pagoElegido, { pagoElegido = true }, acciones.editar)
                                Paso.DETALLES -> PasoDetalles(datos, acciones.editar)
                            }
                        }
                    }
                    Pie(datos, completo = falta == null || falta == Paso.DETALLES, paso, { paso = Paso.DETALLES }, seguir, velo)
                }
            }
        }
    }
}

@Composable
private fun Barra(datos: DatosPlastico, regresar: () -> Unit) {
    val titulo = if (!datos.editando) R.string.alta_titulo else if (datos.credito) R.string.editar_tarjeta else R.string.editar_cuenta
    BarraKren(
        stringResource(titulo),
        volver = {
            IconButton(onClick = regresar) {
                Icon(painterResource(R.drawable.ic_volver), contentDescription = stringResource(R.string.perfil_volver))
            }
        },
    )
}

@Composable
private fun Pie(datos: DatosPlastico, completo: Boolean, paso: Paso, onDetalles: () -> Unit, onSeguir: () -> Unit, modifier: Modifier) {
    Column(
        modifier.fillMaxWidth().navigationBarsPadding().padding(start = 20.dp, end = 20.dp, bottom = 20.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        ErrorAlGuardar(datos.errorAlGuardar)
        if (completo && !datos.editando && paso != Paso.DETALLES) {
            AccionTexto(
                stringResource(if (datos.credito) R.string.alta_mas_credito else R.string.alta_mas_debito),
                onDetalles,
                habilitado = !datos.guardando,
            )
        }
        BotonPrincipal(
            texto = stringResource(
                when {
                    datos.editando -> R.string.guardar
                    !completo -> R.string.bienvenida_siguiente
                    datos.credito -> R.string.alta_crear_tarjeta
                    else -> R.string.alta_crear_cuenta
                },
            ),
            onClick = onSeguir,
            habilitado = !datos.guardando,
        )
    }
}
