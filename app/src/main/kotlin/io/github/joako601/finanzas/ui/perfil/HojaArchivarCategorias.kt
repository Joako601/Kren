package io.github.joako601.finanzas.ui.perfil

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.github.joako601.finanzas.R
import io.github.joako601.finanzas.core.domain.dinero.Dinero
import io.github.joako601.finanzas.core.domain.libro.Cuenta
import io.github.joako601.finanzas.core.domain.libro.CuentaId
import io.github.joako601.finanzas.core.ui.toqueTactil
import io.github.joako601.finanzas.ui.componentes.HojaFormulario
import io.github.joako601.finanzas.ui.componentes.TextoDiscreto
import io.github.joako601.finanzas.ui.componentes.cuerpoConCifras
import io.github.joako601.finanzas.ui.componentes.enPantalla
import io.github.joako601.finanzas.ui.componentes.iconoDeCategoria
import io.github.joako601.finanzas.ui.tema.TemaKren

/** Archivar de una vez las que no se usan. Ninguna viene marcada: algunas se usan una vez al año. */
@Composable
internal fun HojaArchivarCategorias(
    categorias: List<Cuenta>,
    /** Cuántas hay para elegir al registrar, contando las que sí se usan. */
    total: Int,
    topes: Map<CuentaId, Dinero>,
    onCerrar: () -> Unit,
    onArchivar: (List<CuentaId>) -> Unit,
) {
    var marcadas by rememberSaveable { mutableStateOf(longArrayOf()) }
    val elegidas = categorias.filter { it.id.valor in marcadas }
    HojaFormulario(
        titulo = stringResource(R.string.categorias_cuales_archivas),
        textoAccion = if (elegidas.isEmpty()) stringResource(R.string.archivar) else stringResource(R.string.categorias_archivar_n, elegidas.size),
        onAccion = { onArchivar(elegidas.map { it.id }) },
        onCerrar = onCerrar,
        habilitada = elegidas.isNotEmpty() && elegidas.size < total,
        detalle = {
            val quedan = total - elegidas.size
            Text(
                if (elegidas.isEmpty()) stringResource(R.string.categorias_toca_las_que_no) else pluralStringResource(R.plurals.categorias_verias, quedan, quedan, total),
                style = cuerpoConCifras,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        },
    ) {
        // Con letra grande, en cuatro columnas se partirían nombres como "Entretenimiento".
        val columnas = if (LocalDensity.current.fontScale > 1.15f) 3 else 4
        categorias.chunked(columnas).forEach { fila ->
            Row {
                fila.forEach { categoria ->
                    CeldaMarcable(categoria, categoria in elegidas, Modifier.weight(1f)) { marcar ->
                        marcadas = if (marcar) marcadas + categoria.id.valor else marcadas.filter { it != categoria.id.valor }.toLongArray()
                    }
                }
                repeat(columnas - fila.size) { Spacer(Modifier.weight(1f)) }
            }
        }
        elegidas.forEach { categoria ->
            topes[categoria.id]?.let { AvisoDeTope(categoria, it) }
        }
    }
}

@Composable
private fun AvisoDeTope(categoria: Cuenta, tope: Dinero) =
    TextoDiscreto(stringResource(R.string.categorias_tope_se_quita, categoria.nombre, tope.enPantalla()), style = cuerpoConCifras, color = TemaKren.colores.aviso)

/** El círculo se llena de tinta desde el centro al marcarla. */
@Composable
private fun CeldaMarcable(categoria: Cuenta, marcada: Boolean, modifier: Modifier, onMarcar: (Boolean) -> Unit) {
    val interaccion = remember { MutableInteractionSource() }
    val lleno by animateFloatAsState(if (marcada) 1f else 0f, spring(dampingRatio = 0.95f, stiffness = 520f), label = "marca")
    val base = TemaKren.colores.fondoIcono
    val tinta = MaterialTheme.colorScheme.primary
    Column(
        modifier
            .toqueTactil(interaccion)
            .toggleable(marcada, interaccion, indication = null, role = Role.Checkbox, onValueChange = onMarcar)
            .padding(vertical = 4.dp),
        Arrangement.spacedBy(8.dp),
        Alignment.CenterHorizontally,
    ) {
        Box(
            Modifier.size(52.dp).drawBehind {
                drawCircle(base)
                if (lleno > 0f) drawCircle(tinta, size.minDimension / 2 * lleno)
            },
            Alignment.Center,
        ) {
            Icon(
                painterResource(iconoDeCategoria(categoria)),
                contentDescription = null,
                Modifier.size(24.dp),
                tint = if (lleno > 0.5f) MaterialTheme.colorScheme.onPrimary else TemaKren.colores.icono,
            )
        }
        Text(categoria.nombre, style = MaterialTheme.typography.bodySmall, textAlign = TextAlign.Center, maxLines = 2, overflow = TextOverflow.Ellipsis)
    }
}
