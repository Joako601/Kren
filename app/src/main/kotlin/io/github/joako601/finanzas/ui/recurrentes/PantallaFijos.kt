package io.github.joako601.finanzas.ui.recurrentes

import androidx.compose.material3.SnackbarHostState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import io.github.joako601.finanzas.R
import io.github.joako601.finanzas.core.domain.dinero.Dinero
import io.github.joako601.finanzas.core.domain.recurrentes.PanoramaFijos
import io.github.joako601.finanzas.core.domain.recurrentes.Recurrente
import io.github.joako601.finanzas.core.domain.recurrentes.alMes
import io.github.joako601.finanzas.core.domain.dinero.sumar
import io.github.joako601.finanzas.core.ui.BotonPrincipal
import io.github.joako601.finanzas.ui.componentes.BarraDePartes
import io.github.joako601.finanzas.ui.componentes.FilasVivas
import io.github.joako601.finanzas.ui.componentes.PantallaCompleta
import io.github.joako601.finanzas.ui.componentes.RellenoDeParte
import io.github.joako601.finanzas.ui.componentes.RenglonDeParte
import io.github.joako601.finanzas.ui.componentes.TarjetaKren
import io.github.joako601.finanzas.ui.componentes.TextoDiscreto
import io.github.joako601.finanzas.ui.componentes.TextoMontoAnimado
import io.github.joako601.finanzas.ui.componentes.TituloSeccion
import io.github.joako601.finanzas.ui.componentes.enPantalla

internal class AccionesFijos(
    /** `null` = sin sugerencia: empieza en blanco. */
    val agregar: (SugerenciaFijo?) -> Unit,
    val tocar: (ResumenRecurrente) -> Unit,
    val cerrar: () -> Unit,
)

/** Todo lo fijo: cuánto deja al mes, qué día cae cada cosa y lo que sigue (D-040). */
@Composable
internal fun PantallaFijos(estado: EstadoRecurrentes, acciones: AccionesFijos, avisos: SnackbarHostState? = null) {
    val hay = estado.recurrentes.isNotEmpty()
    PantallaCompleta(
        titulo = stringResource(R.string.recurrentes_titulo),
        onRegresar = acciones.cerrar,
        avisos = avisos,
        acciones = {
            if (hay) TextButton({ acciones.agregar(null) }, Modifier.padding(end = 8.dp)) { Text(stringResource(R.string.agregar_recurrente)) }
        },
    ) {
        if (!hay) {
            SinFijos(acciones)
            return@PantallaCompleta
        }
        LoQueQuedaAlMes(estado.panorama)
        CalendarioDeFijos(estado.panorama, estado.hoy)
        TituloSeccion(stringResource(R.string.fijos_lo_que_sigue), Modifier.padding(start = 4.dp, top = 8.dp))
        TarjetaKren(Modifier.fillMaxWidth()) {
            FilasVivas(estado.recurrentes, clave = { it.recurrente.id ?: it }) { indice, resumen ->
                Column {
                    if (indice > 0) HorizontalDivider(Modifier.padding(start = 72.dp, end = 16.dp), color = MaterialTheme.colorScheme.outlineVariant)
                    FilaRecurrente(resumen, estado.hoy, tachada = false, conAlMes = true, onClick = { acciones.tocar(resumen) })
                }
            }
        }
    }
}

@Composable
private fun SinFijos(acciones: AccionesFijos) {
    TarjetaKren(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(20.dp), Arrangement.spacedBy(16.dp)) {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    stringResource(R.string.fijos_que_se_repite),
                    style = MaterialTheme.typography.headlineSmall,
                    modifier = Modifier.semantics { heading() },
                )
                Text(
                    stringResource(R.string.sin_recurrentes),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Sugerencias(SugerenciaFijo.DE_BIENVENIDA, habilitadas = true, onElegir = acciones.agregar)
            BotonPrincipal(stringResource(R.string.fijos_agregar_otro), { acciones.agregar(null) })
        }
    }
}

/** Un mes normal: lo que entra menos lo que sale, con lo bimestral y lo anual repartido. */
@Composable
private fun LoQueQuedaAlMes(panorama: PanoramaFijos) {
    val entra = panorama.entraAlMes
    val sale = panorama.saleAlMes
    val queda = panorama.quedaAlMes
    val gris = MaterialTheme.colorScheme.onSurfaceVariant
    val seguido = RellenoDeParte(MaterialTheme.colorScheme.primary)
    val espaciado = RellenoDeParte(gris)
    val libre = RellenoDeParte(MaterialTheme.colorScheme.surfaceVariant)
    TarjetaKren(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(start = 20.dp, top = 20.dp, end = 20.dp, bottom = 12.dp)) {
            Column(Modifier.padding(bottom = 12.dp), Arrangement.spacedBy(4.dp)) {
                Text(
                    stringResource(
                        when {
                            entra.esCero -> R.string.fijos_salen_al_mes
                            queda.esNegativo -> R.string.fijos_faltan_al_mes
                            else -> R.string.fijos_quedan_al_mes
                        },
                    ),
                    style = MaterialTheme.typography.bodyMedium,
                    color = gris,
                    modifier = Modifier.semantics { heading() },
                )
                TextoMontoAnimado(
                    if (entra.esCero) sale else queda.absoluto(),
                    MaterialTheme.typography.displayLarge,
                    color = if (!entra.esCero && queda.esNegativo) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface,
                )
                TextoDiscreto(
                    if (entra.esCero) stringResource(R.string.fijos_sin_cobros) else stringResource(R.string.fijos_entran_y_salen, entra.enPantalla(), sale.enPantalla()),
                    style = MaterialTheme.typography.bodyMedium.copy(fontFeatureSettings = "tnum"),
                    color = gris,
                )
            }
            val deCadaMes = panorama.deCadaMes.map { it.alMes }.sumar()
            val deVezEnCuando = panorama.deVezEnCuando.map { it.alMes }.sumar()
            BarraDePartes(
                listOf(seguido to deCadaMes, espaciado to deVezEnCuando, libre to maxOf(queda, Dinero.CERO)).filter { it.second.esPositivo },
            )
            if (deCadaMes.esPositivo) {
                RenglonDeParte(seguido, stringResource(R.string.fijos_de_cada_mes), nombres(panorama.deCadaMes), deCadaMes)
            }
            if (deVezEnCuando.esPositivo) {
                RenglonDeParte(
                    espaciado,
                    stringResource(R.string.fijos_de_vez_en_cuando),
                    stringResource(R.string.fijos_por_mes, nombres(panorama.deVezEnCuando)),
                    deVezEnCuando,
                )
            }
        }
    }
}

/** "Renta", "Renta y CFE" o "Renta, CFE y 2 más". */
@Composable
internal fun nombres(fijos: List<Recurrente>): String = when (fijos.size) {
    0 -> ""
    1 -> fijos[0].nombre
    2 -> stringResource(R.string.fijos_dos, fijos[0].nombre, fijos[1].nombre)
    else -> pluralStringResource(R.plurals.fijos_y_mas, fijos.size - 2, fijos[0].nombre, fijos[1].nombre, fijos.size - 2)
}
