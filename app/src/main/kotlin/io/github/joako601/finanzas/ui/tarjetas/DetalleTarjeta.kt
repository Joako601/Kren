package io.github.joako601.finanzas.ui.tarjetas

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import io.github.joako601.finanzas.R
import io.github.joako601.finanzas.core.domain.dinero.Dinero
import io.github.joako601.finanzas.core.domain.tarjetas.AjusteInhabil
import io.github.joako601.finanzas.core.domain.tarjetas.EstadoDeCuenta
import io.github.joako601.finanzas.core.domain.tarjetas.ProgresoPagoCiclo
import io.github.joako601.finanzas.core.domain.tarjetas.ResultadoCorte
import io.github.joako601.finanzas.core.domain.tarjetas.SituacionTarjeta
import io.github.joako601.finanzas.core.domain.tarjetas.deudaAMeses
import io.github.joako601.finanzas.core.ui.BotonPrincipal
import io.github.joako601.finanzas.core.ui.BotonSecundario
import io.github.joako601.finanzas.ui.componentes.PantallaCompleta
import io.github.joako601.finanzas.ui.componentes.TarjetaKren
import io.github.joako601.finanzas.ui.componentes.TextoDiscreto
import io.github.joako601.finanzas.ui.componentes.TextoMontoAnimado
import io.github.joako601.finanzas.ui.componentes.enPantalla
import io.github.joako601.finanzas.ui.formatoCercano
import io.github.joako601.finanzas.ui.hoy
import io.github.joako601.finanzas.ui.tema.TemaKren
import kotlinx.datetime.LocalDate

class AccionesDetalleTarjeta(
    val editar: () -> Unit,
    val capturarEstado: () -> Unit,
    val pagar: () -> Unit,
    val devolucion: () -> Unit,
    val cerrar: () -> Unit,
    val corregirEstado: (EstadoDeCuenta) -> Unit,
    val elegirAjuste: (AjusteInhabil) -> Unit,
)

/**
 * Todo sobre una tarjeta: cuánto pagar y cuándo, su ciclo, lo que se debe por partes y cómo le fue a
 * cada corte (D-039). Lo que se abre desde aquí queda encima; al cerrarlo se vuelve a esta pantalla.
 */
@Composable
internal fun PantallaDetalleTarjeta(resumen: ResumenTarjeta, acciones: AccionesDetalleTarjeta, hoy: LocalDate = hoy()) {
    PantallaCompleta(
        titulo = stringResource(R.string.chip_agregar_tarjeta),
        onRegresar = acciones.cerrar,
        acciones = { TextButton(acciones.editar, Modifier.padding(end = 8.dp)) { Text(stringResource(R.string.editar)) } },
    ) {
        PlasticoTarjeta(resumen, alto = null, onVerDetalle = null, entera = true)
        SiguientePago(resumen, hoy, acciones)
        resumen.fechaInhabil?.let { BloqueFechaInhabil(it, acciones.elegirAjuste) }
        CicloDeTarjeta(resumen, hoy)
        LoQueDebes(resumen, hoy)
        CortePorCorte(resumen.analisis, hoy, acciones.capturarEstado, acciones.corregirEstado)
        TarjetaKren(Modifier.fillMaxWidth()) {
            Column(Modifier.padding(horizontal = 20.dp, vertical = 4.dp)) {
                RenglonConFlecha(stringResource(R.string.registrar_devolucion), giro = 0f, onClick = acciones.devolucion)
                resumen.contraCetes?.let {
                    Desplegable(stringResource(R.string.cetes_titulo)) { DeudaContraCetes(it) }
                }
            }
        }
    }
}

/** Cuánto pagar y antes de cuándo, o qué falta para saberlo. */
@Composable
private fun SiguientePago(resumen: ResumenTarjeta, hoy: LocalDate, acciones: AccionesDetalleTarjeta) {
    val analisis = resumen.analisis
    val progreso = analisis.progresoCiclo
    val situacion = analisis.situacion
    TarjetaKren(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(20.dp), Arrangement.spacedBy(16.dp)) {
            when {
                // Un corte vencido sin pagar va antes que capturar el nuevo.
                progreso != null -> PorPagar(progreso, hoy)
                situacion is SituacionTarjeta.CapturaPendiente -> PorCapturar(situacion.cortePredicho, hoy)
                situacion is SituacionTarjeta.Pagado -> YaPagado(situacion, resumen, hoy)
                else -> Cifra(
                    titulo = stringResource(R.string.pago_llevas_para, analisis.ciclo.proximoLimite.formatoCercano(hoy, conDia = true)),
                    monto = analisis.desglose.comprasNuevoCiclo - analisis.deudaAMeses(resumen.compras, al = analisis.ciclo.proximoCorte),
                    detalle = stringResource(R.string.pago_corta_el, analisis.ciclo.proximoCorte.formatoCercano(hoy)),
                )
            }
            val porCapturar = progreso == null && situacion is SituacionTarjeta.CapturaPendiente
            // Con la letra grande un texto se parte: los dos botones miden lo mismo.
            Row(Modifier.height(IntrinsicSize.Min), Arrangement.spacedBy(12.dp)) {
                val mitad = Modifier.weight(1f).fillMaxHeight()
                if (porCapturar) {
                    BotonSecundario(stringResource(R.string.pagar), acciones.pagar, mitad)
                    BotonPrincipal(stringResource(R.string.pago_capturar_corte), acciones.capturarEstado, mitad)
                } else {
                    BotonSecundario(stringResource(R.string.estado_de_cuenta), acciones.capturarEstado, mitad)
                    // Sin nada que pagar ahora, pagar es una opción más.
                    if (progreso != null) {
                        BotonPrincipal(stringResource(R.string.pagar), acciones.pagar, mitad)
                    } else {
                        BotonSecundario(stringResource(R.string.pagar), acciones.pagar, mitad)
                    }
                }
            }
        }
    }
}

@Composable
private fun PorPagar(progreso: ProgresoPagoCiclo, hoy: LocalDate) {
    val limite = progreso.estado.fechaLimite.formatoCercano(hoy, conDia = true)
    val dias = progreso.diasParaLimiteOVencido
    if (progreso.estaVencido) {
        Cifra(
            titulo = stringResource(R.string.pago_vencio, limite),
            monto = progreso.restanteSinIntereses,
            colorTitulo = TemaKren.colores.gasto,
            plazo = pluralStringResource(R.plurals.pago_hace_dias, dias, dias),
            colorPlazo = TemaKren.colores.gasto,
            detalle = stringResource(R.string.pago_vencido_aviso),
        )
        return
    }
    val llevas = progreso.pagadoEnCiclo.takeIf { it.esPositivo }?.let { stringResource(R.string.corte_llevas, it.enPantalla()) }
    val minimo = progreso.restanteMinimo.takeIf { it.esPositivo }
        ?.let { stringResource(if (llevas == null) R.string.pago_minimo_de else R.string.pago_faltan_minimo, it.enPantalla()) }
    Cifra(
        titulo = stringResource(R.string.pago_a_mas_tardar, limite),
        monto = progreso.restanteSinIntereses,
        plazo = diasQueFaltan(dias),
        colorPlazo = TemaKren.colores.aviso,
        detalle = listOfNotNull(llevas, minimo).joinToString("") { "· $it " }.trim().ifEmpty { null },
    )
}

@Composable
private fun YaPagado(situacion: SituacionTarjeta.Pagado, resumen: ResumenTarjeta, hoy: LocalDate) {
    val fecha = when (val resultado = resumen.analisis.cortes.firstOrNull { it.estado == situacion.estado }?.resultado) {
        is ResultadoCorte.ATiempo -> resultado.fecha
        is ResultadoCorte.Tarde -> resultado.fecha
        else -> null
    }
    val siguiente = stringResource(R.string.pago_tu_siguiente, resumen.analisis.ciclo.proximoLimite.formatoCercano(hoy))
    Cifra(
        titulo = stringResource(if (fecha != null) R.string.pago_pagaste_este_corte else R.string.pago_nada_pendiente),
        monto = situacion.pagado,
        colorTitulo = TemaKren.colores.ingreso,
        detalle = listOfNotNull(fecha?.let { stringResource(R.string.pago_el_dia, it.formatoCercano(hoy)) }, siguiente).joinToString(" "),
    )
}

@Composable
private fun PorCapturar(corte: LocalDate, hoy: LocalDate) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(
            stringResource(R.string.pago_ya_corto, corte.formatoCercano(hoy)),
            style = MaterialTheme.typography.bodyMedium.copy(fontFeatureSettings = "tnum"),
            color = TemaKren.colores.aviso,
        )
        Text(stringResource(R.string.pago_cuanto_piden), style = MaterialTheme.typography.headlineSmall, modifier = Modifier.semantics { heading() })
        Text(
            stringResource(R.string.pago_copialo),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun Cifra(
    titulo: String,
    monto: Dinero,
    colorTitulo: Color = MaterialTheme.colorScheme.onSurfaceVariant,
    plazo: String? = null,
    colorPlazo: Color = Color.Unspecified,
    detalle: String? = null,
) {
    val estilo = MaterialTheme.typography.bodyMedium.copy(fontFeatureSettings = "tnum")
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(titulo, style = estilo, color = colorTitulo, modifier = Modifier.semantics { heading() })
        TextoMontoAnimado(monto, MaterialTheme.typography.displayLarge)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            if (plazo != null) Text(plazo, style = estilo, color = colorPlazo)
            if (detalle != null) TextoDiscreto(detalle, style = estilo, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}
