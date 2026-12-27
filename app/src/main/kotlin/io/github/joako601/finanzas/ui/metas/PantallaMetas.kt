package io.github.joako601.finanzas.ui.metas

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.background
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import io.github.joako601.finanzas.R
import io.github.joako601.finanzas.core.domain.libro.CuentaId
import io.github.joako601.finanzas.core.domain.libro.MovimientoId
import io.github.joako601.finanzas.core.ui.BarraKren
import io.github.joako601.finanzas.core.ui.CargandoKren
import io.github.joako601.finanzas.core.ui.PaginaKren
import io.github.joako601.finanzas.core.ui.SelectorSegmentadoSeda
import io.github.joako601.finanzas.ui.componentes.BotonModoDiscreto
import io.github.joako601.finanzas.ui.componentes.DialogoConfirmarEliminar
import kotlinx.datetime.LocalDate

/** Sub-pestañas dentro del apartado `Metas`. */
enum class SubPestanaMetas {
    TOPES,
    AHORRO,
}

/** Pestaña 3 ("Metas"): cuánto te permites gastar en cada categoría y lo que juntas para algo (D-043). */
@Composable
fun PantallaMetas(
    topes: TopesViewModel = viewModel(factory = TopesViewModel.Fabrica),
    ahorro: AhorroViewModel = viewModel(factory = AhorroViewModel.Fabrica),
    margenInferiorExtra: Dp = 0.dp,
    categoriaPedida: CuentaId? = null,
    onCategoriaAtendida: () -> Unit = {},
    /** "Sacar y registrar el gasto": lleva el monto y la nota a la captura de Inicio. */
    onRegistrarGasto: (GastoDesdeRetiro) -> Unit = {},
    onAlternarMontos: () -> Unit = {},
    /** Abre un gasto de un tope para editarlo en Inicio. */
    onEditarMovimiento: (MovimientoId) -> Unit = {},
) {
    var subPestana by rememberSaveable { mutableStateOf(SubPestanaMetas.TOPES) }
    val gastoDesdeRetiro by ahorro.gastoDesdeRetiro.collectAsStateWithLifecycle()
    LaunchedEffect(gastoDesdeRetiro) {
        gastoDesdeRetiro?.let {
            ahorro.consumirGastoDesdeRetiro()
            onRegistrarGasto(it)
        }
    }
    // Llegada desde una categoría de Análisis: abre su tope (o uno nuevo) una sola vez.
    LaunchedEffect(categoriaPedida) {
        if (categoriaPedida != null) {
            subPestana = SubPestanaMetas.TOPES
            topes.abrirTopeDeCategoria(categoriaPedida)
            onCategoriaAtendida()
        }
    }
    val estadoTopes by topes.estado.collectAsStateWithLifecycle()
    val estadoAhorro by ahorro.estado.collectAsStateWithLifecycle()

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            BarraKren(
                stringResource(R.string.nav_presupuesto),
                acciones = { BotonModoDiscreto(onAlternarMontos) },
            )
        },
    ) { margenes ->
        // Cada sub-pestaña espera solo a su propio cálculo.
        if (if (subPestana == SubPestanaMetas.TOPES) estadoTopes.cargando else estadoAhorro.cargando) {
            Box(Modifier.fillMaxSize().padding(margenes), contentAlignment = Alignment.Center) { CargandoKren() }
            return@Scaffold
        }
        PaginaKren(margenes, arriba = 12.dp, abajo = margenInferiorExtra + 28.dp, separacion = 16.dp) {
            SelectorSegmentadoSeda(
                opciones = SubPestanaMetas.entries,
                seleccionada = subPestana,
                etiqueta = { opcion ->
                    stringResource(
                        when (opcion) {
                            SubPestanaMetas.TOPES -> R.string.metas_tab_topes
                            SubPestanaMetas.AHORRO -> R.string.metas_tab_ahorro
                        },
                    )
                },
                onSeleccionar = { subPestana = it },
            )
            when (subPestana) {
                SubPestanaMetas.TOPES -> SeccionTopes(estadoTopes, topes)
                SubPestanaMetas.AHORRO -> SeccionAhorro(estadoAhorro, ahorro)
            }
        }
    }

    EncimaDeTopes(estadoTopes, estadoAhorro.hoy, topes, onEditarMovimiento)
    EncimaDeAhorro(estadoAhorro, ahorro)
}

/** La pantalla de un tope y, sobre ella, sus hojas. */
@Composable
private fun EncimaDeTopes(estado: EstadoTopes, hoy: LocalDate, topes: TopesViewModel, onEditarMovimiento: (MovimientoId) -> Unit) {
    val abierto by topes.abierto.collectAsStateWithLifecycle()
    val eligiendo by topes.eligiendo.collectAsStateWithLifecycle()
    val editor by topes.editor.collectAsStateWithLifecycle()
    val resumen = estado.resumen
    resumen?.topes?.firstOrNull { it.categoria.id == abierto }?.let { analisis ->
        PantallaTope(
            analisis,
            resumen,
            AccionesTope(
                editar = { topes.abrirEdicion(analisis) },
                tocar = { gasto ->
                    topes.cerrar()
                    gasto.movimiento.id?.let(onEditarMovimiento)
                },
                cerrar = topes::cerrar,
            ),
        )
    }
    if (eligiendo) HojaQueCuidar(estado.sinTope, topes::abrirNuevo, topes::cerrarEleccion)
    editor?.let { HojaTope(it, resumen?.hoy ?: hoy, topes) }
}

/** La pantalla de una meta y, sobre ella, sus hojas. */
@Composable
private fun EncimaDeAhorro(estado: EstadoAhorro, ahorro: AhorroViewModel) {
    val abierta by ahorro.abierta.collectAsStateWithLifecycle()
    val errorAlReactivar by ahorro.errorAlReactivar.collectAsStateWithLifecycle()
    val editor by ahorro.editor.collectAsStateWithLifecycle()
    val movimiento by ahorro.movimiento.collectAsStateWithLifecycle()
    val porEliminar by ahorro.porEliminar.collectAsStateWithLifecycle()
    estado.metaDe(abierta)?.let { analisis ->
        // Con llave: el logo de una meta que se junta no debe armarse en otra.
        key(abierta) {
            PantallaMeta(
                analisis,
                estado.historiaDe(analisis.meta),
                estado.hoy,
                errorAlReactivar,
                AccionesMeta(
                    editar = { ahorro.abrirEdicion(analisis.meta) },
                    mover = { saca -> ahorro.abrirMovimiento(analisis, saca) },
                    reactivar = { ahorro.reactivar(analisis.meta) },
                    cerrar = ahorro::cerrar,
                ),
            )
        }
    }
    editor?.let { HojaMeta(it, ahorro) }
    movimiento?.let { HojaApartar(it, estado.sinApartar, ahorro) }
    porEliminar?.let { actual ->
        DialogoConfirmarEliminar(
            titulo = stringResource(R.string.ahorro_eliminar_pregunta),
            texto = stringResource(R.string.ahorro_eliminar_texto, actual.meta.nombre),
            onConfirmar = ahorro::eliminar,
            onCancelar = ahorro::cancelarEliminar,
            trabajando = actual.eliminando,
            errorAlGuardar = actual.errorAlEliminar,
        )
    }
}
