package io.github.joako601.finanzas.ui.movimientos

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.airbnb.lottie.compose.LottieConstants
import io.github.joako601.finanzas.R
import io.github.joako601.finanzas.core.domain.libro.ClaseMovimiento
import io.github.joako601.finanzas.core.domain.libro.ClaseRegistro
import io.github.joako601.finanzas.core.domain.libro.MovimientoResumido
import io.github.joako601.finanzas.core.domain.libro.TipoCuenta
import io.github.joako601.finanzas.core.domain.libro.neto
import io.github.joako601.finanzas.core.ui.AnimacionLottie
import io.github.joako601.finanzas.ui.componentes.FilaTocada
import io.github.joako601.finanzas.ui.componentes.FilasVivas
import io.github.joako601.finanzas.ui.componentes.IconoEnCirculo
import io.github.joako601.finanzas.ui.componentes.LocalDineroEnCamino
import io.github.joako601.finanzas.ui.componentes.TarjetaKren
import io.github.joako601.finanzas.ui.componentes.TextoDiscreto
import io.github.joako601.finanzas.ui.componentes.TituloSeccion
import io.github.joako601.finanzas.ui.componentes.enPantalla
import io.github.joako601.finanzas.ui.componentes.esperaSuPildora
import io.github.joako601.finanzas.ui.componentes.iconoDe
import io.github.joako601.finanzas.ui.componentes.rectoEnPantalla
import io.github.joako601.finanzas.ui.formatoDiaCorto
import io.github.joako601.finanzas.ui.tema.TemaKren
import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.LocalDate
import kotlinx.datetime.minus

/** Un día del historial: su fecha, lo que cambió ese día y sus movimientos. */
@Composable
internal fun TarjetaDeDia(
    dia: DiaDeMovimientos,
    hoy: LocalDate,
    onTocar: (MovimientoResumido) -> Unit,
    modifier: Modifier = Modifier,
    animar: Boolean = true,
    /** En Inicio, la fila de algo recién registrado aparece cuando llega su píldora. */
    esperaPildora: Boolean = false,
) {
    // Un día rara vez tiene más de unas decenas de movimientos: agruparlos en un solo elemento de la
    // lista no afecta el rendimiento.
    Column(modifier) {
        Row(
            Modifier.fillMaxWidth().padding(start = 4.dp, top = 20.dp, end = 4.dp, bottom = 8.dp).semantics(mergeDescendants = true) {},
            Arrangement.spacedBy(12.dp),
        ) {
            TituloSeccion(
                when (dia.fecha) {
                    hoy -> stringResource(R.string.hoy)
                    hoy.minus(1, DateTimeUnit.DAY) -> stringResource(R.string.ayer)
                    else -> dia.fecha.formatoDiaCorto(hoy).replaceFirstChar(Char::uppercase)
                },
                Modifier.weight(1f),
            )
            // Con un solo movimiento el total repetiría su monto; se muestra desde dos.
            val neto = dia.movimientos.neto()
            if (dia.movimientos.size > 1 && !neto.esCero) {
                TextoDiscreto(
                    (if (neto.esNegativo) "−" else "+") + neto.absoluto().enPantalla(),
                    style = MaterialTheme.typography.titleSmall.copy(fontFeatureSettings = "tnum"),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        TarjetaKren(Modifier.fillMaxWidth()) {
            FilasVivas(dia.movimientos, clave = { it.movimiento.id ?: it }, animar = animar) { indice, movimiento ->
                // Un día recién creado aparece entero: su única fila no espera a la píldora.
                Column(Modifier.esperaSuPildora(movimiento.movimiento.id.takeIf { esperaPildora && dia.movimientos.size > 1 })) {
                    if (indice > 0) HorizontalDivider(Modifier.padding(start = 72.dp, end = 16.dp), color = MaterialTheme.colorScheme.outlineVariant)
                    FilaMovimiento(movimiento, onClick = { onTocar(movimiento) })
                }
            }
        }
    }
}

@Composable
internal fun SinMovimientos() {
    Column(
        modifier = Modifier.fillMaxWidth().padding(32.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        AnimacionLottie(
            resId = R.raw.anim_finanzas_vacio,
            modifier = Modifier.size(112.dp),
            iteraciones = LottieConstants.IterateForever,
        )
        Text(
            text = stringResource(R.string.sin_movimientos),
            textAlign = TextAlign.Center,
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
internal fun FilaMovimiento(movimiento: MovimientoResumido, onClick: (() -> Unit)?) {
    val esDeuda = movimiento.cuenta?.tipo == TipoCuenta.PASIVO
    val neutro = MaterialTheme.colorScheme.onSurfaceVariant
    val (signo, color) = when (movimiento.clase) {
        ClaseMovimiento.GASTO -> "−" to TemaKren.colores.gasto
        ClaseMovimiento.INGRESO -> "+" to TemaKren.colores.ingreso
        // Una deuda inicial no es dinero que entra: sin signo. Un ajuste negativo en activo lleva "−" neutro.
        ClaseMovimiento.SALDO_INICIAL -> when {
            // Con una persona, "por cobrar" o "por pagar" ya dice el sentido; solo un ajuste lleva signo.
            movimiento.persona != null && !movimiento.esAjuste -> "" to neutro
            movimiento.esAjusteALaBaja -> "−" to neutro
            movimiento.persona != null -> "+" to neutro
            esDeuda -> "" to neutro
            else -> "+" to TemaKren.colores.ingreso
        }
        // Pagar la tarjeta mueve dinero entre cuentas propias: no es gasto ni ingreso.
        ClaseMovimiento.PAGO_TARJETA, ClaseMovimiento.TRANSFERENCIA, ClaseMovimiento.OTRO -> "" to neutro
    }
    val desde = movimiento.cuenta?.nombre
    val hacia = movimiento.contraparte?.nombre
    val entreCuentas = movimiento.clase == ClaseMovimiento.TRANSFERENCIA && movimiento.persona == null && desde != null && hacia != null
    val origenDestino = when {
        entreCuentas -> stringResource(R.string.de_a, desde, hacia)
        // La persona ya va en el nombre: aquí queda de qué cuenta salió o a cuál llegó.
        movimiento.contraparte != null && movimiento.cuenta == movimiento.persona -> hacia
        else -> desde
    }
    val nota = movimiento.movimiento.descripcion.ifBlank { null }?.takeIf { movimiento.clase != ClaseMovimiento.SALDO_INICIAL }
    // TalkBack leería la flecha como "flecha derecha"; se le da la frase completa.
    val detalleHablado = if (entreCuentas) {
        listOfNotNull(stringResource(R.string.de_a_hablado, desde, hacia), nota).joinToString(", ")
    } else {
        null
    }
    val detalle = listOfNotNull(origenDestino, nota).joinToString(" · ")

    val camino = LocalDineroEnCamino.current
    var lugarMonto by remember { mutableStateOf<LayoutCoordinates?>(null) }
    val alTocar = onClick?.let { tocar ->
        {
            // Si de aquí se elimina, el dinero regresa al saldo desde este monto (una deuda no: de ahí no salió).
            val clase = when (movimiento.clase) {
                ClaseMovimiento.GASTO -> ClaseRegistro.GASTO
                ClaseMovimiento.INGRESO -> ClaseRegistro.INGRESO
                else -> null
            }
            val lugar = lugarMonto?.rectoEnPantalla()
            camino.filaTocada = if (clase != null && lugar != null && !esDeuda) FilaTocada(lugar, movimiento.monto, clase, movimiento.movimiento.id) else null
            tocar()
        }
    }

    ListItem(
        // Sin acción (p. ej. en Análisis) se une como un solo elemento para TalkBack.
        modifier = if (alTocar != null) Modifier.clickable(onClick = alTocar) else Modifier.semantics(mergeDescendants = true) {},
        colors = ListItemDefaults.colors(containerColor = Color.Transparent),
        leadingContent = { IconoEnCirculo(iconoDe(movimiento)) },
        headlineContent = { Text(etiqueta(movimiento), style = MaterialTheme.typography.titleMedium) },
        supportingContent = if (detalle.isNotEmpty()) {
            {
                Text(
                    detalle,
                    modifier = if (detalleHablado != null) Modifier.semantics { contentDescription = detalleHablado } else Modifier,
                )
            }
        } else {
            null
        },
        trailingContent = {
            TextoDiscreto(
                signo + movimiento.monto.enPantalla(),
                color = color,
                style = MaterialTheme.typography.titleMedium,
                modifier = Modifier.onGloballyPositioned { lugarMonto = it },
            )
        },
    )
}

@Composable
internal fun etiqueta(movimiento: MovimientoResumido): String = when (movimiento.clase) {
    ClaseMovimiento.GASTO, ClaseMovimiento.INGRESO ->
        movimiento.categoria?.nombre ?: stringResource(R.string.movimiento)
    ClaseMovimiento.SALDO_INICIAL -> stringResource(
        when {
            movimiento.esAjuste -> R.string.ajuste_de_saldo
            movimiento.persona != null -> if (movimiento.esAjusteALaBaja) R.string.saldo_por_pagar else R.string.saldo_por_cobrar
            movimiento.cuenta?.tipo == TipoCuenta.PASIVO -> R.string.deuda_inicial
            else -> R.string.saldo_inicial
        },
    )
    ClaseMovimiento.PAGO_TARJETA ->
        movimiento.contraparte?.let { stringResource(R.string.pago_a_tarjeta, it.nombre) } ?: stringResource(R.string.movimiento)
    ClaseMovimiento.TRANSFERENCIA -> movimiento.persona?.let { persona ->
        stringResource(if (persona == movimiento.contraparte) R.string.entregado_a else R.string.recibido_de, persona.nombre)
    } ?: stringResource(R.string.transferencia)
    ClaseMovimiento.OTRO -> stringResource(R.string.movimiento)
}
