package io.github.joako601.finanzas.ui.componentes

import androidx.compose.material3.SnackbarHostState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import io.github.joako601.finanzas.R
import io.github.joako601.finanzas.core.ui.BarraKren

/**
 * Pantalla completa que se abre encima de una pestaña: barra con flecha, cuerpo que se desplaza y, si hay
 * [pie], fijo abajo y sobre el teclado. Atrás y la flecha hacen lo mismo.
 */
@Composable
internal fun PantallaCompleta(
    titulo: String,
    onRegresar: () -> Unit,
    acciones: @Composable RowScope.() -> Unit = {},
    pie: (@Composable ColumnScope.() -> Unit)? = null,
    avisos: SnackbarHostState? = null,
    contenido: @Composable ColumnScope.() -> Unit,
) = Marco(titulo, onRegresar, acciones, avisos) {
    Column(
        Modifier
            .weight(1f)
            .verticalScroll(rememberScrollState())
            .then(if (pie == null) Modifier.navigationBarsPadding() else Modifier)
            .padding(start = 20.dp, end = 20.dp, bottom = 20.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
        content = contenido,
    )
    if (pie != null) {
        Column(
            Modifier.fillMaxWidth().navigationBarsPadding().padding(start = 20.dp, top = 12.dp, end = 20.dp, bottom = 16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            content = pie,
        )
    }
}

/** La misma pantalla para una lista larga: solo se dibuja lo que se ve. Los espacios los pone cada elemento. */
@Composable
internal fun PantallaConLista(
    titulo: String,
    onRegresar: () -> Unit,
    acciones: @Composable RowScope.() -> Unit = {},
    avisos: SnackbarHostState? = null,
    contenido: LazyListScope.() -> Unit,
) = Marco(titulo, onRegresar, acciones, avisos) {
    val abajo = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    LazyColumn(Modifier.weight(1f), contentPadding = PaddingValues(start = 20.dp, end = 20.dp, bottom = abajo + 20.dp), content = contenido)
}

@Composable
private fun Marco(
    titulo: String,
    onRegresar: () -> Unit,
    acciones: @Composable RowScope.() -> Unit,
    avisos: SnackbarHostState?,
    cuerpo: @Composable ColumnScope.() -> Unit,
) {
    Dialog(
        onDismissRequest = onRegresar,
        properties = DialogProperties(dismissOnClickOutside = false, usePlatformDefaultWidth = false, decorFitsSystemWindows = false),
    ) {
        Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
            Box(Modifier.fillMaxSize().imePadding(), contentAlignment = Alignment.TopCenter) {
                Column(Modifier.widthIn(max = 480.dp).fillMaxSize()) {
                    BarraKren(
                        titulo,
                        volver = {
                            IconButton(onClick = onRegresar) {
                                Icon(painterResource(R.drawable.ic_volver), contentDescription = stringResource(R.string.perfil_volver))
                            }
                        },
                        acciones = acciones,
                    )
                    cuerpo()
                }
                avisos?.let { AvisosKren(it, Modifier.align(Alignment.BottomCenter).navigationBarsPadding()) }
            }
        }
    }
}
