package io.github.joako601.finanzas.ui.movimientos

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import io.github.joako601.finanzas.R
import io.github.joako601.finanzas.core.domain.dinero.Dinero
import io.github.joako601.finanzas.core.domain.libro.Cuenta
import io.github.joako601.finanzas.core.domain.libro.CuentaConPersona
import io.github.joako601.finanzas.core.domain.libro.CuentaId
import io.github.joako601.finanzas.core.domain.libro.ErrorRegistro
import io.github.joako601.finanzas.core.domain.libro.PasoConPersona
import io.github.joako601.finanzas.core.domain.libro.Registro
import io.github.joako601.finanzas.core.domain.libro.ResultadoConPersona
import io.github.joako601.finanzas.core.domain.libro.cambioEn
import io.github.joako601.finanzas.core.domain.libro.pasoAlMover
import io.github.joako601.finanzas.core.domain.libro.resultadoAlMover
import io.github.joako601.finanzas.ui.componentes.Campo
import io.github.joako601.finanzas.ui.componentes.CifraEditable
import io.github.joako601.finanzas.ui.componentes.ERRORES_MONTO
import io.github.joako601.finanzas.ui.componentes.ErrorAlGuardar
import io.github.joako601.finanzas.ui.componentes.HojaFormulario
import io.github.joako601.finanzas.ui.componentes.OtraAccion
import io.github.joako601.finanzas.ui.componentes.RenglonFecha
import io.github.joako601.finanzas.ui.componentes.TextoDiscreto
import io.github.joako601.finanzas.ui.componentes.enPantalla
import io.github.joako601.finanzas.ui.componentes.notaDeCuenta
import io.github.joako601.finanzas.ui.componentes.textoError
import io.github.joako601.finanzas.ui.personas.CuentasDelPrestamo
import kotlinx.datetime.LocalDate

/** Registrar o corregir un préstamo o un pago con [persona] (D-042). [trato] es todo lo que se han dado. */
@Composable
internal fun HojaPrestamo(
    transferencia: Transferencia,
    persona: Cuenta,
    trato: CuentaConPersona,
    saldos: Map<CuentaId, Dinero>,
    hoy: LocalDate,
    acciones: AccionesTransferencia,
) {
    val leDoy = transferencia.haciaId == persona.id
    val libre = !transferencia.guardando
    val monto = remember(transferencia.montoTexto) { Dinero.parsear(transferencia.montoTexto) }
    // Al corregir uno, todo se cuenta como si ese no estuviera.
    val corregido = transferencia.editando?.let { id -> trato.movimientos.firstOrNull { it.resumen.movimiento.id == id } }
    val anterior = corregido?.resumen?.movimiento
    val saldo = trato.saldo - (corregido?.cambio ?: Dinero.CERO)
    val propias = transferencia.cuentas.filter { it != persona }
    val propia = if (leDoy) transferencia.desde else transferencia.hacia
    fun alcance(cuenta: Cuenta) = Registro.disponibleEn(cuenta, saldos[cuenta.id] ?: Dinero.CERO, linea = null, anterior) ?: Dinero.CERO
    val sinFondos = propia?.takeIf { leDoy && monto != null && monto > alcance(it) }
    val gris = MaterialTheme.colorScheme.onSurfaceVariant
    val detalle = MaterialTheme.typography.bodyMedium.copy(fontFeatureSettings = "tnum")
    var escribiendo by rememberSaveable { mutableStateOf(false) }
    HojaFormulario(
        titulo = tituloDe(pasoAlMover(corregido?.let { it.queda - it.cambio } ?: saldo, leDoy), persona.nombre),
        textoAccion = when {
            sinFondos != null -> stringResource(R.string.pago_no_alcanza_en, sinFondos.nombre)
            corregido != null -> stringResource(R.string.guardar)
            else -> stringResource(R.string.persona_registrar)
        },
        onAccion = acciones.guardar,
        onCerrar = acciones.cerrar,
        trabajando = transferencia.guardando,
        habilitada = sinFondos == null,
        detalle = { TextoDiscreto(comoEstan(trato.saldo), style = detalle, color = gris) },
        otras = acciones.eliminar?.let { eliminar ->
            {
                Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(4.dp)) {
                    acciones.repetirHoy?.let { OtraAccion(R.string.repetir_hoy, libre, it) }
                    OtraAccion(R.string.eliminar, libre, eliminar, MaterialTheme.colorScheme.error)
                }
            }
        },
    ) {
        Column {
            CifraEditable(
                texto = transferencia.montoTexto,
                monto = monto ?: Dinero.CERO,
                escribiendo = escribiendo,
                habilitada = libre,
                onEscribir = { escribiendo = it },
                onCambio = { texto -> acciones.editar { copy(montoTexto = texto) } },
                error = transferencia.errores.firstOrNull { it in ERRORES_MONTO }?.let { textoError(it, transferencia.disponible) },
                centrada = false,
            )
            TextoDiscreto(
                when {
                    monto?.esPositivo != true -> stringResource(R.string.persona_escribe_cuanto)
                    else -> comoQuedarian(saldo, if (leDoy) saldo + monto else saldo - monto, propuesto = corregido == null && !escribiendo)
                },
                style = detalle,
                color = gris,
            )
        }
        CuentasDelPrestamo(
            cuentas = propias.map { it to notaDeCuenta((saldos[it.id] ?: Dinero.CERO) - (anterior?.cambioEn(it.id) ?: Dinero.CERO), monto, leDoy, alcance(it)) },
            elegida = propia,
            sale = leDoy,
            habilitadas = libre,
            onElegir = { cuenta -> acciones.editar { if (leDoy) copy(desdeId = cuenta?.id) else copy(haciaId = cuenta?.id) } },
        )
        transferencia.errores.firstOrNull { it == ErrorRegistro.SIN_CUENTA || it == ErrorRegistro.SIN_DESTINO }
            ?.let { Text(textoError(it), color = MaterialTheme.colorScheme.error) }
        RenglonFecha(transferencia.fecha, hoy, libre) { fecha -> acciones.editar { copy(fecha = fecha) } }
        Campo(
            valor = transferencia.nota,
            onCambio = { texto -> acciones.editar { copy(nota = texto) } },
            etiqueta = stringResource(R.string.nota_opcional),
            error = transferencia.errores.firstOrNull { it == ErrorRegistro.NOTA_DEMASIADO_LARGA }?.let { textoError(it) },
            teclado = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences, imeAction = ImeAction.Done),
            modifier = Modifier.fillMaxWidth(),
        )
        ErrorAlGuardar(transferencia.errorAlGuardar)
    }
}

@Composable
private fun tituloDe(paso: PasoConPersona, nombre: String): String = stringResource(
    when (paso) {
        PasoConPersona.LE_PAGASTE -> R.string.persona_titulo_le_pagaste
        PasoConPersona.TE_PAGO -> R.string.persona_titulo_te_pago
        PasoConPersona.TE_PRESTO -> R.string.persona_titulo_te_presto
        else -> R.string.persona_titulo_le_prestaste
    },
    nombre,
)

@Composable
private fun comoEstan(saldo: Dinero): String = when {
    saldo.esPositivo -> stringResource(R.string.persona_te_debe_monto, saldo.enPantalla())
    saldo.esNegativo -> stringResource(R.string.persona_le_debes_monto, saldo.absoluto().enPantalla())
    else -> stringResource(R.string.persona_a_mano_punto)
}

@Composable
private fun comoQuedarian(antes: Dinero, queda: Dinero, propuesto: Boolean): String {
    val texto = when (resultadoAlMover(antes, queda)) {
        ResultadoConPersona.A_MANO -> return stringResource(if (propuesto) R.string.persona_quedan_a_mano_o_cambia else R.string.persona_quedan_a_mano)
        ResultadoConPersona.TE_DEBERIA -> R.string.persona_te_deberia
        ResultadoConPersona.TE_FALTARIA_COBRAR -> R.string.persona_te_faltaria_cobrar
        ResultadoConPersona.LE_DEBERIAS -> R.string.persona_le_deberias
        ResultadoConPersona.TE_FALTARIA_PAGAR -> R.string.persona_te_faltaria_pagar
        ResultadoConPersona.DE_MAS_LE_DEBERIAS -> R.string.persona_de_mas_le_deberias
        ResultadoConPersona.DE_MAS_TE_DEBERIA -> R.string.persona_de_mas_te_deberia
    }
    return stringResource(texto, queda.absoluto().enPantalla())
}
