package io.github.joako601.finanzas.ui.componentes

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import io.github.joako601.finanzas.R
import io.github.joako601.finanzas.core.domain.dinero.Dinero

/** Las cifras que siguen al dedo no pueden rodar despacio. */
private const val SIGUE_AL_DEDO = 620f

/** El monto de un registro, en grande. Se toca para escribirlo; la cifra se queda hasta la primera tecla. */
@Composable
internal fun CifraEditable(
    texto: String,
    monto: Dinero,
    escribiendo: Boolean,
    habilitada: Boolean,
    onEscribir: (Boolean) -> Unit,
    onCambio: (String) -> Unit,
    error: String?,
    centrada: Boolean = true,
) {
    Column(Modifier.fillMaxWidth(), horizontalAlignment = if (centrada) Alignment.CenterHorizontally else Alignment.Start) {
        if (escribiendo) {
            CampoDeCifra(texto, habilitada, centrada, onListo = { onEscribir(false) }, onCambio)
        } else {
            Box(
                Modifier
                    .clip(MaterialTheme.shapes.small)
                    .clickable(habilitada, onClickLabel = stringResource(R.string.pago_escribir_monto), role = Role.Button) { onEscribir(true) }
                    .heightIn(min = 60.dp)
                    .padding(horizontal = if (centrada) 12.dp else 0.dp),
                contentAlignment = Alignment.Center,
            ) { TextoMontoAnimado(monto, MaterialTheme.typography.displayLarge, rigidez = SIGUE_AL_DEDO) }
        }
        if (error != null) {
            TextoDiscreto(
                error,
                style = MaterialTheme.typography.bodyMedium.copy(fontFeatureSettings = "tnum"),
                color = MaterialTheme.colorScheme.error,
                modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
            )
        }
    }
}

@Composable
private fun CampoDeCifra(texto: String, habilitado: Boolean, centrada: Boolean, onListo: () -> Unit, onCambio: (String) -> Unit) {
    val foco = remember { FocusRequester() }
    var enfocado by remember { mutableStateOf(false) }
    // Todo seleccionado: la primera tecla reemplaza la cifra.
    var campo by remember { mutableStateOf(TextFieldValue(texto, TextRange(0, texto.length))) }
    val estilo = MaterialTheme.typography.displayLarge.copy(
        color = MaterialTheme.colorScheme.onBackground,
        fontFeatureSettings = "tnum",
        textAlign = if (centrada) TextAlign.Center else TextAlign.Start,
    )
    val etiqueta = stringResource(R.string.monto)
    LaunchedEffect(Unit) { foco.requestFocus() }
    BasicTextField(
        value = campo,
        onValueChange = {
            // Mismo filtro que al guardar: si quitó algo, el campo no debe seguir mostrándolo.
            val limpio = limpiarMonto(it.text)
            campo = if (limpio == it.text) it else TextFieldValue(limpio, TextRange(limpio.length))
            onCambio(limpio)
        },
        enabled = habilitado,
        textStyle = estilo,
        singleLine = true,
        cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
        visualTransformation = PrefijoPesos,
        keyboardOptions = TECLADO_MONTO.copy(imeAction = ImeAction.Done),
        keyboardActions = KeyboardActions(onDone = { onListo() }),
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 60.dp)
            .focusRequester(foco)
            .onFocusChanged {
                if (enfocado && !it.isFocused) onListo()
                enfocado = it.isFocused
            }
            .semantics { contentDescription = etiqueta },
        decorationBox = { interno ->
            Box(contentAlignment = if (centrada) Alignment.Center else Alignment.CenterStart) {
                if (campo.text.isEmpty()) Text("$0", style = estilo.copy(color = MaterialTheme.colorScheme.onSurfaceVariant))
                interno()
            }
        },
    )
}
