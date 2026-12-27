package io.github.joako601.finanzas.ui.metas

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import io.github.joako601.finanzas.R
import io.github.joako601.finanzas.ui.componentes.cuerpoConCifras
import io.github.joako601.finanzas.core.domain.dinero.Dinero
import io.github.joako601.finanzas.ui.componentes.AtajoDeMonto
import io.github.joako601.finanzas.ui.componentes.AtajosDeMonto
import io.github.joako601.finanzas.ui.componentes.CifraEditable
import io.github.joako601.finanzas.ui.componentes.ErrorAlGuardar
import io.github.joako601.finanzas.ui.componentes.FilaCuenta
import io.github.joako601.finanzas.ui.componentes.HojaFormulario
import io.github.joako601.finanzas.ui.componentes.TextoDiscreto
import io.github.joako601.finanzas.ui.componentes.TituloSeccion
import io.github.joako601.finanzas.ui.componentes.enPantalla
import io.github.joako601.finanzas.ui.componentes.textoEditable
import io.github.joako601.finanzas.ui.tema.TemaKren

/** Apartar para una meta o sacar de ella. Pasarse de lo que hay sin apartar se avisa, no se impide. */
@Composable
internal fun HojaApartar(movimiento: MovimientoDeMeta, sinApartar: Dinero, ahorro: AhorroViewModel) {
    val analisis = movimiento.analisis
    val meta = analisis.meta
    val saca = movimiento.saca
    val monto = movimiento.monto
    val libre = !movimiento.guardando
    var escribiendo by rememberSaveable { mutableStateOf(false) }
    HojaFormulario(
        titulo = stringResource(if (saca) R.string.ahorro_sacar_de else R.string.ahorro_apartar_para, meta.nombre),
        textoAccion = when {
            saca && movimiento.loGaste -> stringResource(R.string.ahorro_sacar_y_registrar)
            !monto.esPositivo -> stringResource(if (saca) R.string.ahorro_sacar else R.string.ahorro_apartar)
            else -> stringResource(if (saca) R.string.ahorro_sacar_monto else R.string.ahorro_apartar_monto, monto.enPantalla())
        },
        onAccion = ahorro::guardarMovimiento,
        onCerrar = ahorro::cerrarMovimiento,
        trabajando = movimiento.guardando,
        habilitada = monto.esPositivo && !movimiento.quedaria.esNegativo,
        detalle = {
            TextoDiscreto(
                stringResource(R.string.ahorro_llevas_de, meta.apartado.enPantalla(), meta.objetivo.enPantalla()),
                style = cuerpoConCifras,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        },
    ) {
        Column {
            CifraEditable(
                texto = movimiento.montoTexto,
                monto = monto,
                escribiendo = escribiendo,
                habilitada = libre,
                onEscribir = { escribiendo = it },
                onCambio = { texto -> ahorro.editarMovimiento { copy(montoTexto = texto) } },
                error = null,
                centrada = false,
            )
            TextoDiscreto(
                efectoDe(movimiento),
                Modifier.semantics { liveRegion = LiveRegionMode.Polite },
                style = cuerpoConCifras,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        val antes = analisis.fraccionAvance
        val despues = (movimiento.quedaria.centavos.toFloat() / meta.objetivo.centavos).coerceIn(0f, 1f)
        BarraDeAvance(minOf(antes, despues), MaterialTheme.colorScheme.onSurface, alto = 12.dp, Modifier.padding(vertical = 4.dp), hasta = maxOf(antes, despues))
        val atajos = if (saca) {
            listOf(AtajoDeMonto(R.string.ahorro_todo, meta.apartado))
        } else {
            // Si queda una sola quincena, es lo mismo que lo que falta.
            listOfNotNull(
                analisis.cuotaQuincenal?.takeIf { it != analisis.faltante }?.let { AtajoDeMonto(R.string.ahorro_una_quincena, it) },
                analisis.faltante.takeIf { it.esPositivo }?.let { AtajoDeMonto(R.string.ahorro_lo_que_falta, it) },
            )
        }
        if (atajos.isNotEmpty()) {
            AtajosDeMonto(atajos, monto, libre) {
                escribiendo = false
                ahorro.editarMovimiento { copy(montoTexto = it.textoEditable()) }
            }
        }
        if (saca) {
            QuePaso(movimiento.loGaste, libre) { ahorro.editarMovimiento { copy(loGaste = it) } }
        } else if (monto.esPositivo && meta.reservarDeDisponible) {
            val deMas = monto > sinApartar
            TextoDiscreto(
                if (deMas) stringResource(R.string.ahorro_es_mas, sinApartar.enPantalla()) else stringResource(R.string.ahorro_te_quedarian, (sinApartar - monto).enPantalla()),
                Modifier.semantics { liveRegion = LiveRegionMode.Polite },
                style = cuerpoConCifras,
                color = if (deMas) TemaKren.colores.aviso else MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        ErrorAlGuardar(movimiento.errorAlGuardar)
    }
}

@Composable
private fun QuePaso(loGaste: Boolean, habilitadas: Boolean, onElegir: (Boolean) -> Unit) {
    Column {
        TituloSeccion(stringResource(R.string.ahorro_que_paso), Modifier.padding(top = 8.dp, bottom = 8.dp))
        Column(Modifier.selectableGroup()) {
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            FilaCuenta(stringResource(R.string.ahorro_sigue), saldo = "", stringResource(R.string.ahorro_sigue_nota), !loGaste, habilitadas, margen = 0.dp) { onElegir(false) }
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            FilaCuenta(stringResource(R.string.ahorro_lo_gaste), saldo = "", stringResource(R.string.ahorro_lo_gaste_nota), loGaste, habilitadas, margen = 0.dp) { onElegir(true) }
        }
    }
}

@Composable
private fun efectoDe(movimiento: MovimientoDeMeta): String {
    val objetivo = movimiento.analisis.meta.objetivo
    val quedaria = movimiento.quedaria
    return when {
        !movimiento.monto.esPositivo -> stringResource(R.string.ahorro_toca_la_cifra)
        quedaria.esNegativo -> stringResource(R.string.ahorro_solo_tienes, movimiento.analisis.meta.apartado.enPantalla())
        movimiento.seArchiva -> stringResource(R.string.ahorro_no_quedaria_y_archiva)
        movimiento.saca && quedaria.esCero -> stringResource(R.string.ahorro_no_quedaria)
        movimiento.saca -> stringResource(R.string.ahorro_quedarian, quedaria.enPantalla())
        quedaria == objetivo -> stringResource(R.string.ahorro_con_esto)
        quedaria > objetivo -> stringResource(R.string.ahorro_con_esto_sobran, (quedaria - objetivo).enPantalla())
        else -> stringResource(R.string.ahorro_llevarias, quedaria.enPantalla(), (objetivo - quedaria).enPantalla())
    }
}
