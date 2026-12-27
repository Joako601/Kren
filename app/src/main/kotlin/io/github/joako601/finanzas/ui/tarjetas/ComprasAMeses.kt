package io.github.joako601.finanzas.ui.tarjetas

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import io.github.joako601.finanzas.R
import io.github.joako601.finanzas.core.domain.dinero.sumar
import io.github.joako601.finanzas.core.domain.tarjetas.CompraAMeses
import io.github.joako601.finanzas.ui.componentes.TextoDiscreto
import io.github.joako601.finanzas.ui.componentes.TituloSeccion
import io.github.joako601.finanzas.ui.componentes.enPantalla
import io.github.joako601.finanzas.ui.formatoMesCorto
import kotlinx.datetime.LocalDate

/** Una compra a meses (D-022): su cuota y una raya por mensualidad, llenas las que ya se cobraron. */
@Composable
internal fun CompraConPasos(compra: CompraAMeses, ultimoCorte: LocalDate) {
    val van = compra.facturadasAl(ultimoCorte)
    Column(Modifier.semantics(mergeDescendants = true) {}, Arrangement.spacedBy(8.dp)) {
        Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(12.dp)) {
            TextoDiscreto(
                compra.movimiento.descripcion.ifBlank { compra.total.enPantalla() },
                style = MaterialTheme.typography.titleMedium,
                modifier = Modifier.weight(1f),
            )
            TextoDiscreto(stringResource(R.string.msi_cuota, compra.cuota.enPantalla()), style = MaterialTheme.typography.titleMedium)
        }
        Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(4.dp)) {
            repeat(compra.meses) { i ->
                val color = if (i < van) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceVariant
                Box(Modifier.weight(1f).height(6.dp).background(color, CircleShape))
            }
        }
        Text(
            stringResource(R.string.msi_van, van, compra.meses, "${compra.terminaEl.formatoMesCorto()} ${compra.terminaEl.year}"),
            style = MaterialTheme.typography.bodyMedium.copy(fontFeatureSettings = "tnum"),
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

/** Lo que se paga al mes a meses sin intereses entre todas las tarjetas; tocarlo abre la lista. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun RenglonMeses(tarjetas: List<ResumenTarjeta>) {
    val conCompras = tarjetas.filter { it.compras.isNotEmpty() }
    if (conCompras.isEmpty()) return
    var abierta by rememberSaveable { mutableStateOf(false) }
    val alMes = stringResource(R.string.msi_cuota, conCompras.flatMap { it.compras }.map { it.cuota }.sumar().enPantalla())
    Row(
        Modifier.fillMaxWidth().clickable { abierta = true }.heightIn(min = 48.dp).padding(horizontal = 20.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            stringResource(R.string.msi_plazo),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.weight(1f),
        )
        TextoDiscreto(alMes, style = MaterialTheme.typography.titleSmall.copy(fontFeatureSettings = "tnum"))
    }
    if (!abierta) return
    ModalBottomSheet(
        onDismissRequest = { abierta = false },
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = MaterialTheme.colorScheme.surfaceContainerLowest,
    ) {
        Column(
            Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(start = 20.dp, end = 20.dp, bottom = 32.dp),
            verticalArrangement = Arrangement.spacedBy(20.dp),
        ) {
            Column {
                Text(
                    stringResource(R.string.msi_plazo),
                    style = MaterialTheme.typography.headlineSmall,
                    modifier = Modifier.semantics { heading() },
                )
                TextoDiscreto(
                    alMes,
                    style = MaterialTheme.typography.bodyMedium.copy(fontFeatureSettings = "tnum"),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            conCompras.forEach { resumen ->
                Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
                    TituloSeccion(resumen.tarjeta.cuenta.nombre)
                    resumen.compras.forEach { CompraConPasos(it, resumen.analisis.ultimoCorte) }
                    FilaDatoDetalle(stringResource(R.string.msi_por_facturar), resumen.aMeses.enPantalla())
                }
            }
        }
    }
}
