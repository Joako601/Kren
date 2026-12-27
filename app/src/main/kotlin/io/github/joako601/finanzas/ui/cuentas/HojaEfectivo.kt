package io.github.joako601.finanzas.ui.cuentas

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import io.github.joako601.finanzas.R
import io.github.joako601.finanzas.core.domain.dinero.Dinero
import io.github.joako601.finanzas.ui.componentes.CifraEditable
import io.github.joako601.finanzas.ui.componentes.ErrorAlGuardar
import io.github.joako601.finanzas.ui.componentes.HojaFormulario
import io.github.joako601.finanzas.ui.componentes.OtraAccion
import io.github.joako601.finanzas.ui.componentes.TextoDiscreto
import io.github.joako601.finanzas.ui.componentes.enPantalla

/** Corregir cuánto efectivo hay (D-042): dice la diferencia antes de guardar. [efectivo] siempre es una edición. */
@Composable
internal fun HojaEfectivo(
    efectivo: NuevaCuenta,
    onCambiar: (String) -> Unit,
    onGuardar: () -> Unit,
    onCerrar: () -> Unit,
    /** Cierra la hoja y abre el historial filtrado; `null` = no se ofrece. */
    onVerMovimientos: (() -> Unit)?,
) {
    var escribiendo by rememberSaveable { mutableStateOf(false) }
    val gris = MaterialTheme.colorScheme.onSurfaceVariant
    val antes = efectivo.editando?.saldo ?: Dinero.CERO
    val ahora = efectivo.saldoEscrito ?: antes
    HojaFormulario(
        titulo = efectivo.nombre,
        textoAccion = stringResource(R.string.guardar),
        onAccion = onGuardar,
        onCerrar = onCerrar,
        trabajando = efectivo.guardando,
        detalle = { Text(stringResource(R.string.efectivo_cuanto_tienes), style = MaterialTheme.typography.bodyMedium, color = gris) },
        otras = onVerMovimientos?.let { ver -> { Row(Modifier.fillMaxWidth()) { OtraAccion(R.string.ver_movimientos, !efectivo.guardando, ver) } } },
    ) {
        Column {
            CifraEditable(
                texto = efectivo.saldoTexto,
                monto = ahora,
                escribiendo = escribiendo,
                habilitada = !efectivo.guardando,
                onEscribir = { escribiendo = it },
                onCambio = onCambiar,
                error = if (efectivo.errorSaldo) stringResource(R.string.error_saldo_invalido) else null,
                centrada = false,
            )
            val cambio = ahora - antes
            TextoDiscreto(
                when {
                    cambio.esCero -> stringResource(R.string.efectivo_igual)
                    cambio.esNegativo -> stringResource(R.string.efectivo_menos, cambio.absoluto().enPantalla())
                    else -> stringResource(R.string.efectivo_mas, cambio.enPantalla())
                },
                style = MaterialTheme.typography.bodyMedium.copy(fontFeatureSettings = "tnum"),
                color = gris,
            )
        }
        ErrorAlGuardar(efectivo.errorAlGuardar)
    }
}
