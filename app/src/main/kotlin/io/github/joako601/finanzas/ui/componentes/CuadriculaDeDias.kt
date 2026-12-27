package io.github.joako601.finanzas.ui.componentes

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier

/** Del 1 al [dias] en renglones de siete, sin que las columnas sean días de la semana. */
@Composable
internal fun CuadriculaDeDias(dias: Int = 31, celda: @Composable RowScope.(Int) -> Unit) {
    Column {
        (1..dias).chunked(7).forEach { semana ->
            Row {
                semana.forEach { celda(it) }
                repeat(7 - semana.size) { Spacer(Modifier.weight(1f)) }
            }
        }
    }
}
