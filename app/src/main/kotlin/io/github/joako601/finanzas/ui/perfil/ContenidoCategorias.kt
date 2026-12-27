package io.github.joako601.finanzas.ui.perfil

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import io.github.joako601.finanzas.R
import io.github.joako601.finanzas.core.domain.libro.Cuenta
import io.github.joako601.finanzas.core.domain.libro.CuentaId
import io.github.joako601.finanzas.core.domain.libro.TipoCuenta
import io.github.joako601.finanzas.core.domain.libro.UsoReciente
import io.github.joako601.finanzas.core.ui.SelectorSegmentadoSeda
import io.github.joako601.finanzas.ui.componentes.CifraConNota
import io.github.joako601.finanzas.ui.componentes.ErrorAlGuardar
import io.github.joako601.finanzas.ui.componentes.FilaConIcono
import io.github.joako601.finanzas.ui.componentes.TarjetaKren
import io.github.joako601.finanzas.ui.componentes.TextoDiscreto
import io.github.joako601.finanzas.ui.componentes.TituloConAccion
import io.github.joako601.finanzas.ui.componentes.enPantalla
import io.github.joako601.finanzas.ui.componentes.iconoDeCategoria
import io.github.joako601.finanzas.ui.formatoMesEnFrase

/**
 * Categorías (D-044): las que se usan, de la que más pesa a la que menos, y las que solo estorban al registrar, que se
 * pueden archivar juntas. Archivar no borra: los movimientos conservan su categoría.
 */
@Composable
internal fun ContenidoCategorias(
    onVerMovimientos: (CuentaId) -> Unit,
    viewModel: CategoriasViewModel = viewModel(factory = CategoriasViewModel.Fabrica),
) {
    val estado by viewModel.estado.collectAsStateWithLifecycle()
    val uso = viewModel.uso.collectAsStateWithLifecycle().value ?: return
    val topes by viewModel.topes.collectAsStateWithLifecycle()
    val editor by viewModel.editor.collectAsStateWithLifecycle()
    val error by viewModel.error.collectAsStateWithLifecycle()
    DisposableEffect(Unit) { onDispose(viewModel::consumirError) }
    var tipo by rememberSaveable { mutableStateOf(TipoCuenta.GASTO) }
    var archivando by rememberSaveable { mutableStateOf(false) }

    val ingresos = tipo == TipoCuenta.INGRESO
    val lista = if (ingresos) estado.deIngreso else estado.deGasto
    val (usadas, sinUsar) = lista.partition { uso.de(it.id).veces > 0 }

    Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
        SelectorSegmentadoSeda(
            opciones = listOf(TipoCuenta.GASTO, TipoCuenta.INGRESO),
            seleccionada = tipo,
            etiqueta = { stringResource(if (it == TipoCuenta.GASTO) R.string.categorias_gastos else R.string.categorias_ingresos) },
            onSeleccionar = { tipo = it },
        )
        ErrorAlGuardar(error)
        if (usadas.isNotEmpty()) {
            TarjetaKren(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(20.dp)) {
                    CifraConNota(
                        titulo = tituloDeUso(uso, ingresos),
                        monto = if (ingresos) uso.recibido else uso.gastado,
                        nota = stringResource(R.string.categorias_en_uso, usadas.size, lista.size),
                    )
                }
            }
        }
        Column {
            // Sin historial no hay "las que usas": es la lista de siempre, con Agregar.
            TituloConAccion(stringResource(if (usadas.isEmpty()) R.string.categorias_todas else R.string.categorias_las_que_usas)) { viewModel.abrirNueva(tipo) }
            if (usadas.isEmpty()) {
                TarjetaDeFilas(sinUsar) { FilaSinUsar(it, uso) { viewModel.abrirEditar(it) } }
            } else {
                TarjetaDeFilas(usadas.sortedByDescending { uso.de(it.id).monto }) {
                    val suyo = uso.de(it.id)
                    FilaConIcono(iconoDeCategoria(it), it.nombre, textoDeUso(suyo, uso.hoy).orEmpty(), derecha = {
                        TextoDiscreto(suyo.monto.enPantalla(), style = MaterialTheme.typography.titleMedium)
                    }) { viewModel.abrirEditar(it) }
                }
            }
        }
        if (usadas.isNotEmpty() && sinUsar.isNotEmpty()) {
            Column {
                TituloConAccion(
                    stringResource(if (uso.completo) R.string.categorias_sin_usar_90 else R.string.categorias_sin_usar),
                    R.string.categorias_archivar_varias,
                ) { archivando = true }
                TarjetaDeFilas(sinUsar) { FilaSinUsar(it, uso) { viewModel.abrirEditar(it) } }
            }
        }
        key(tipo) {
            Archivadas(
                estado.archivadas.filter { it.tipo == tipo },
                icono = { iconoDeCategoria(it) },
                nombre = { it.nombre },
                detalle = { textoDeUso(uso.de(it.id), uso.hoy) ?: ultimaVez(it, uso) },
                onReactivar = viewModel::reactivar,
            )
        }
        if (archivando) {
            HojaArchivarCategorias(sinUsar, total = lista.size, topes, onCerrar = { archivando = false }) {
                viewModel.archivar(it)
                archivando = false
            }
        }
    }

    editor?.let { actual ->
        HojaCategoria(
            editor = actual,
            uso = uso,
            tope = actual.editando?.let { topes[it.id] },
            // La última de su tipo se queda: sin ninguna no se podría registrar.
            sePuedeArchivar = estado.activas.count { it.tipo == actual.tipo } > 1,
            viewModel = viewModel,
            onVerMovimientos = onVerMovimientos,
        )
    }
}

@Composable
private fun FilaSinUsar(categoria: Cuenta, uso: UsoReciente, onTocar: () -> Unit) =
    FilaConIcono(iconoDeCategoria(categoria), categoria.nombre, ultimaVez(categoria, uso), onElegir = onTocar)

/** "Última vez en agosto" o "Nunca la has usado". */
@Composable
internal fun ultimaVez(categoria: Cuenta, uso: UsoReciente): String =
    uso.de(categoria.id).ultima?.let { stringResource(R.string.uso_ultima_vez, it.formatoMesEnFrase(uso.hoy)) } ?: stringResource(R.string.uso_nunca)
