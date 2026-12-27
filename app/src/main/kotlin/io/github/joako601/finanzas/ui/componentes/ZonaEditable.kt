package io.github.joako601.finanzas.ui.componentes

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import io.github.joako601.finanzas.R
import io.github.joako601.finanzas.core.ui.toqueTactil

private val FormaZona = RoundedCornerShape(12.dp)

/**
 * Una parte de un formulario que se toca ahí mismo. La que se edita lleva [aro] y a la que le falta
 * algo se le pone [fondo]. [alTocar] nulo: ahí mismo se está escribiendo, o la base trabaja.
 */
@Composable
internal fun ZonaEditable(
    activa: Boolean,
    aro: Color,
    fondo: Color,
    alTocar: (() -> Unit)?,
    modifier: Modifier = Modifier,
    margen: PaddingValues = PaddingValues(horizontal = 12.dp, vertical = 4.dp),
    contenido: @Composable ColumnScope.() -> Unit,
) {
    val interaccion = remember { MutableInteractionSource() }
    Column(
        modifier
            .then(if (alTocar == null) Modifier else Modifier.toqueTactil(interaccion))
            .clip(FormaZona)
            .background(fondo)
            .border(2.dp, aro, FormaZona)
            .then(
                if (alTocar == null) {
                    Modifier
                } else {
                    Modifier
                        .clickable(interaccion, indication = null, role = Role.Button, onClickLabel = stringResource(R.string.alta_cambiar), onClick = alTocar)
                        .semantics { selected = activa }
                },
            )
            .heightIn(min = 48.dp)
            .padding(margen),
        verticalArrangement = Arrangement.Center,
        content = contenido,
    )
}
