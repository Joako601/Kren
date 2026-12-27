package io.github.joako601.finanzas.ui.recurrentes

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material3.HorizontalDivider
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
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import io.github.joako601.finanzas.R
import io.github.joako601.finanzas.core.domain.dinero.Dinero
import io.github.joako601.finanzas.core.domain.libro.ClaseRegistro
import io.github.joako601.finanzas.core.domain.libro.Cuenta
import io.github.joako601.finanzas.core.domain.libro.ErrorRegistro
import io.github.joako601.finanzas.ui.componentes.AccionTexto
import io.github.joako601.finanzas.ui.componentes.CifraEditable
import io.github.joako601.finanzas.ui.componentes.DialogoConfirmarEliminar
import io.github.joako601.finanzas.ui.componentes.ERRORES_MONTO
import io.github.joako601.finanzas.ui.componentes.ErrorAlGuardar
import io.github.joako601.finanzas.ui.componentes.FilaCuenta
import io.github.joako601.finanzas.ui.componentes.HojaFormulario
import io.github.joako601.finanzas.ui.componentes.textoError
import io.github.joako601.finanzas.ui.formatoCercano
import io.github.joako601.finanzas.ui.componentes.OtraAccion
import io.github.joako601.finanzas.ui.componentes.RenglonFecha
import io.github.joako601.finanzas.ui.componentes.notaDeCuenta

internal class AccionesRegistroFijo(
    val editar: (RegistroRecurrente.() -> RegistroRecurrente) -> Unit,
    val registrar: () -> Unit,
    val omitir: () -> Unit,
    val eliminar: () -> Unit,
    val cerrar: () -> Unit,
    val editarSerie: () -> Unit,
    val pedirEliminar: () -> Unit,
    val cancelarEliminar: () -> Unit,
    val agregarCuenta: () -> Unit,
)

/** Registra el pago o cobro que toca con el monto, la cuenta y la fecha reales (D-040). */
@Composable
internal fun RegistroFijo(registro: RegistroRecurrente, estado: EstadoRecurrentes, acciones: AccionesRegistroFijo) {
    val fijo = registro.resumen.recurrente
    if (registro.confirmandoEliminar) {
        DialogoConfirmarEliminar(
            titulo = stringResource(R.string.eliminar),
            texto = stringResource(R.string.eliminar_recurrente_pregunta, fijo.nombre),
            onConfirmar = acciones.eliminar,
            onCancelar = acciones.cancelarEliminar,
            trabajando = registro.guardando,
        )
        return
    }
    val esPago = fijo.clase == ClaseRegistro.GASTO
    val monto = remember(registro.monto) { Dinero.parsear(registro.monto) }
    // De una tarjeta no se sabe aquí cuánta línea queda: si no alcanza, lo dice al registrar.
    val sinFondos = estado.cuentasDeDinero.firstOrNull { it.id == registro.cuentaId }?.takeIf { esPago && !alcanza(it, monto, estado) }
    var escribiendo by rememberSaveable { mutableStateOf(false) }
    val gris = MaterialTheme.colorScheme.onSurfaceVariant
    HojaFormulario(
        titulo = fijo.nombre,
        textoAccion = when {
            sinFondos != null -> stringResource(R.string.pago_no_alcanza_en, sinFondos.nombre)
            esPago -> stringResource(R.string.pago_registrar)
            else -> stringResource(R.string.fijo_registrar_cobro)
        },
        onAccion = acciones.registrar,
        onCerrar = acciones.cerrar,
        trabajando = registro.guardando,
        habilitada = sinFondos == null,
        detalle = {
            val pendiente = registro.resumen.diasParaProxima < 0
            val fecha = fijo.proxima.formatoCercano(estado.hoy, conDia = true)
            Text(
                if (pendiente) stringResource(R.string.pendiente_desde, fecha) else stringResource(R.string.fijo_toca_el, stringResource(etiquetaDe(fijo.periodicidad)), fecha),
                style = MaterialTheme.typography.bodyMedium.copy(fontFeatureSettings = "tnum"),
                color = if (pendiente) MaterialTheme.colorScheme.error else gris,
            )
        },
        otras = {
            Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(4.dp), Alignment.CenterVertically) {
                OtraAccion(R.string.accion_editar_serie, !registro.guardando, acciones.editarSerie)
                OtraAccion(R.string.omitir, !registro.guardando, acciones.omitir)
                OtraAccion(R.string.eliminar, !registro.guardando, acciones.pedirEliminar, MaterialTheme.colorScheme.error)
            }
        },
    ) {
        Column {
            CifraEditable(
                texto = registro.monto,
                monto = monto ?: Dinero.CERO,
                escribiendo = escribiendo,
                habilitada = !registro.guardando,
                onEscribir = { escribiendo = it },
                onCambio = { texto -> acciones.editar { copy(monto = texto) } },
                error = registro.errores.firstOrNull { it in ERRORES_MONTO }?.let { textoError(it, registro.disponible) },
                centrada = false,
            )
            Text(stringResource(R.string.fijo_toca_la_cifra), style = MaterialTheme.typography.bodySmall, color = gris)
        }
        Column {
            Separador()
            Column(Modifier.selectableGroup()) {
                estado.cuentasPara(fijo.clase).forEach { cuenta ->
                    FilaCuenta(
                        nombre = cuenta.nombre,
                        saldo = "",
                        nota = notaDe(cuenta, monto, esPago, estado),
                        elegida = registro.cuentaId == cuenta.id,
                        habilitada = !registro.guardando,
                        margen = 0.dp,
                    ) { acciones.editar { copy(cuentaId = cuenta.id) } }
                    Separador()
                }
            }
            AccionTexto(stringResource(R.string.chip_agregar_cuenta), acciones.agregarCuenta, Modifier.padding(vertical = 4.dp), habilitado = !registro.guardando)
            if (ErrorRegistro.SIN_CUENTA in registro.errores) Text(textoError(ErrorRegistro.SIN_CUENTA), color = MaterialTheme.colorScheme.error)
            Separador()
            RenglonFecha(registro.fecha, estado.hoy, !registro.guardando) { f -> acciones.editar { copy(fecha = f) } }
        }
        // Errores que no son de un campo visible (por ejemplo, la categoría se archivó).
        registro.errores
            .filterNot { it in ERRORES_MONTO || it == ErrorRegistro.SIN_CUENTA }
            .forEach { Text(textoError(it), color = MaterialTheme.colorScheme.error) }
        ErrorAlGuardar(registro.errorAlGuardar)
    }
}

private fun alcanza(cuenta: Cuenta, monto: Dinero?, estado: EstadoRecurrentes): Boolean =
    monto == null || (estado.saldos[cuenta.id] ?: Dinero.CERO) >= monto

@Composable
private fun notaDe(cuenta: Cuenta, monto: Dinero?, esPago: Boolean, estado: EstadoRecurrentes): String {
    if (cuenta in estado.tarjetas) return stringResource(R.string.fijo_se_suma_a_la_tarjeta)
    return notaDeCuenta(estado.saldos[cuenta.id] ?: Dinero.CERO, monto, sale = esPago)
}

@Composable
private fun Separador() = HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
