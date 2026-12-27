package io.github.joako601.finanzas.ui.cuentas

import androidx.compose.foundation.layout.Row
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.joako601.finanzas.R
import io.github.joako601.finanzas.core.domain.cuentas.AlEliminarCuenta
import io.github.joako601.finanzas.ui.componentes.DialogoConfirmarEliminar
import io.github.joako601.finanzas.ui.componentes.ErrorAlGuardar
import io.github.joako601.finanzas.ui.componentes.HojaFormulario
import io.github.joako601.finanzas.ui.componentes.OtraAccion

/** Qué hacer con una archivada: reactivarla o eliminarla, que se confirma aparte (D-045). */
@Composable
internal fun HojaArchivada(viewModel: ArchivadaViewModel) {
    val abierta = viewModel.abierta.collectAsStateWithLifecycle().value ?: return
    val alEliminar = abierta.alEliminar
    if (alEliminar != null) {
        DialogoConfirmarEliminar(
            titulo = stringResource(R.string.eliminar_cuenta_pregunta, abierta.cuenta.nombre),
            texto = textoAlEliminar(alEliminar),
            onConfirmar = viewModel::eliminar,
            onCancelar = viewModel::cancelarEliminar,
            trabajando = abierta.guardando,
            errorAlGuardar = abierta.errorAlGuardar,
        )
        return
    }
    HojaFormulario(
        titulo = abierta.cuenta.nombre,
        textoAccion = stringResource(R.string.cuentas_reactivar),
        onAccion = viewModel::reactivar,
        onCerrar = viewModel::cerrar,
        trabajando = abierta.guardando,
        detalle = {
            Text(stringResource(R.string.archivada_ayuda), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        },
        otras = {
            Row { OtraAccion(R.string.eliminar_definitivamente, !abierta.guardando, viewModel::pedirEliminar, MaterialTheme.colorScheme.error) }
        },
    ) { ErrorAlGuardar(abierta.errorAlGuardar) }
}

@Composable
private fun textoAlEliminar(cambio: AlEliminarCuenta): String = listOfNotNull(
    cambio.seBorran.takeIf { it > 0 }?.let { pluralStringResource(R.plurals.eliminar_cuenta_se_borran, it, it) }
        ?: stringResource(R.string.eliminar_cuenta_nada_mas),
    cambio.seQuedan.takeIf { it > 0 }?.let { pluralStringResource(R.plurals.eliminar_cuenta_se_quedan, it, it) },
    cambio.fijos.takeIf { it > 0 }?.let { pluralStringResource(R.plurals.eliminar_cuenta_fijos, it, it) },
    stringResource(R.string.eliminar_cuenta_sin_regreso),
).joinToString("\n\n")
