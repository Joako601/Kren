package io.github.joako601.finanzas.ui.personas

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import io.github.joako601.finanzas.R
import io.github.joako601.finanzas.ui.componentes.enFrase
import io.github.joako601.finanzas.core.domain.dinero.Dinero
import io.github.joako601.finanzas.core.domain.libro.Cuenta
import io.github.joako601.finanzas.core.ui.SelectorSegmentadoSeda
import io.github.joako601.finanzas.ui.componentes.Campo
import io.github.joako601.finanzas.ui.componentes.CifraEditable
import io.github.joako601.finanzas.ui.componentes.ErrorAlGuardar
import io.github.joako601.finanzas.ui.componentes.FilaCuenta
import io.github.joako601.finanzas.ui.componentes.HojaFormulario
import io.github.joako601.finanzas.ui.componentes.OtraAccion
import io.github.joako601.finanzas.ui.componentes.RenglonFecha
import io.github.joako601.finanzas.ui.componentes.TextoDiscreto
import io.github.joako601.finanzas.ui.componentes.TituloSeccion
import io.github.joako601.finanzas.ui.componentes.enPantalla
import io.github.joako601.finanzas.ui.componentes.notaDeCuenta
import io.github.joako601.finanzas.ui.cuentas.ConfirmarArchivar
import io.github.joako601.finanzas.ui.cuentas.SaldoCuenta
import kotlinx.datetime.LocalDate

/** Dar de alta a alguien con su préstamo, o corregir su nombre y lo que se deben (D-042). */
@Composable
internal fun HojaPersona(formulario: FormularioPersona, cuentas: List<SaldoCuenta>, hoy: LocalDate, viewModel: PersonasViewModel) {
    val editando = formulario.editando
    if (editando != null && formulario.confirmandoArchivar) {
        ConfirmarArchivar(
            nombre = editando.cuenta.nombre,
            ayuda = avisoAlArchivar(editando.saldo),
            trabajando = formulario.guardando,
            error = formulario.errorAlGuardar,
            onArchivar = viewModel::archivar,
            onCancelar = viewModel::cancelarArchivar,
        )
        return
    }
    val libre = !formulario.guardando
    val sale = !formulario.leDebo
    val monto = formulario.monto
    val origen = cuentas.firstOrNull { it.cuenta == formulario.cuenta }
    val sinFondos = origen?.takeIf { editando == null && sale && monto != null && monto > it.saldo }
    var escribiendo by rememberSaveable { mutableStateOf(false) }
    HojaFormulario(
        titulo = stringResource(if (editando == null) R.string.nueva_persona else R.string.editar_persona),
        textoAccion = when {
            sinFondos != null -> stringResource(R.string.pago_no_alcanza_en, sinFondos.cuenta.nombre)
            editando == null -> stringResource(R.string.agregar_recurrente)
            else -> stringResource(R.string.guardar)
        },
        onAccion = viewModel::guardar,
        onCerrar = viewModel::cerrarFormulario,
        trabajando = formulario.guardando,
        habilitada = sinFondos == null,
        otras = editando?.let { { Row(Modifier.fillMaxWidth()) { OtraAccion(R.string.archivar, libre, viewModel::pedirArchivar) } } },
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            InicialesEnCirculo(formulario.nombre, 48.dp)
            Campo(
                valor = formulario.nombre,
                onCambio = { texto -> viewModel.editar { copy(nombre = texto) } },
                etiqueta = stringResource(R.string.persona_nombre),
                error = if (formulario.errorNombre) stringResource(R.string.error_nombre_vacio) else null,
                teclado = KeyboardOptions(capitalization = KeyboardCapitalization.Words, imeAction = ImeAction.Done),
                modifier = Modifier.weight(1f),
            )
        }
        SelectorSegmentadoSeda(
            opciones = listOf(false, true),
            seleccionada = formulario.leDebo,
            etiqueta = { leDebo -> stringResource(if (leDebo) R.string.le_debo else R.string.me_debe) },
            onSeleccionar = { leDebo -> viewModel.editar { copy(leDebo = leDebo) } },
        )
        Column {
            CifraEditable(
                texto = formulario.montoTexto,
                monto = monto ?: Dinero.CERO,
                escribiendo = escribiendo,
                habilitada = libre,
                onEscribir = { escribiendo = it },
                onCambio = { texto -> viewModel.editar { copy(montoTexto = texto) } },
                error = when {
                    formulario.errorMonto -> stringResource(R.string.error_saldo_invalido)
                    formulario.alcanza != null -> stringResource(R.string.error_sin_fondos_cuanto, formulario.alcanza.enPantalla())
                    else -> null
                },
                centrada = false,
            )
            TextoDiscreto(
                efectoDe(formulario, hoy),
                style = MaterialTheme.typography.bodyMedium.copy(fontFeatureSettings = "tnum"),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        // Sin monto no hay de dónde ni cuándo.
        if (editando == null && monto?.esPositivo == true) {
            CuentasDelPrestamo(
                cuentas = cuentas.map { it.cuenta to notaDeCuenta(it.saldo, monto, sale) },
                elegida = formulario.cuenta,
                sale = sale,
                habilitadas = libre,
                onElegir = { cuenta -> viewModel.editar { copy(cuenta = cuenta) } },
                sinCuenta = stringResource(if (sale) R.string.persona_ya_me_lo_debia else R.string.persona_ya_se_lo_debia),
            )
            RenglonFecha(formulario.fecha, hoy, libre) { fecha -> viewModel.editar { copy(fecha = fecha) } }
        }
        ErrorAlGuardar(formulario.errorAlGuardar)
    }
}

/**
 * De qué cuenta salió el dinero o a cuál llegó, con cómo quedaría cada una. [sinCuenta], si se da, es la
 * opción de que ya se lo debían: elige `null`.
 */
@Composable
internal fun CuentasDelPrestamo(
    cuentas: List<Pair<Cuenta, String>>,
    elegida: Cuenta?,
    sale: Boolean,
    habilitadas: Boolean,
    onElegir: (Cuenta?) -> Unit,
    sinCuenta: String? = null,
) {
    Column {
        TituloSeccion(stringResource(if (sale) R.string.persona_de_donde_salio else R.string.persona_a_donde_llego), Modifier.padding(top = 4.dp, bottom = 8.dp))
        Separador()
        Column(Modifier.selectableGroup()) {
            cuentas.forEach { (cuenta, nota) ->
                FilaCuenta(cuenta.nombre, saldo = "", nota, elegida = cuenta == elegida, habilitadas, margen = 0.dp) { onElegir(cuenta) }
                Separador()
            }
            if (sinCuenta != null) {
                FilaCuenta(sinCuenta, saldo = "", stringResource(R.string.persona_cuentas_no_cambian), elegida == null, habilitadas, margen = 0.dp) { onElegir(null) }
                Separador()
            }
        }
    }
}

@Composable
private fun Separador() = HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

@Composable
private fun efectoDe(formulario: FormularioPersona, hoy: LocalDate): String {
    val saldo = formulario.saldo ?: Dinero.CERO
    formulario.editando?.let { persona ->
        val ajuste = (saldo - persona.saldo).absoluto()
        return if (ajuste.esCero) stringResource(R.string.persona_sin_ajuste) else stringResource(R.string.persona_ajuste, ajuste.enPantalla())
    }
    if (saldo.esCero) return stringResource(R.string.persona_monto_opcional)
    val texto = when {
        formulario.cuenta == null -> if (saldo.esPositivo) R.string.persona_te_lo_debe else R.string.persona_se_lo_debes
        else -> if (saldo.esPositivo) R.string.persona_te_lo_deberia else R.string.persona_se_lo_deberias
    }
    return stringResource(texto, enFrase(formulario.fecha, hoy))
}

@Composable
private fun avisoAlArchivar(saldo: Dinero): String = when {
    saldo.esPositivo -> stringResource(R.string.persona_archivar_te_debe, saldo.enPantalla())
    saldo.esNegativo -> stringResource(R.string.persona_archivar_le_debes, saldo.absoluto().enPantalla())
    else -> stringResource(R.string.persona_archivar_a_mano)
}
