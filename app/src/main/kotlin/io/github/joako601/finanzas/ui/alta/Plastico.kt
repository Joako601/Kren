package io.github.joako601.finanzas.ui.alta

import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.github.joako601.finanzas.R
import io.github.joako601.finanzas.core.domain.dinero.Dinero
import io.github.joako601.finanzas.core.domain.tarjetas.AnalizadorTarjeta
import io.github.joako601.finanzas.core.ui.toqueTactil
import io.github.joako601.finanzas.ui.componentes.TextoDiscreto
import io.github.joako601.finanzas.ui.componentes.enPantalla
import io.github.joako601.finanzas.ui.hoy
import io.github.joako601.finanzas.ui.tarjetas.BordePlasticoTarjeta
import io.github.joako601.finanzas.ui.tarjetas.ErrorSobrePlastico
import io.github.joako601.finanzas.ui.tarjetas.TextoSecundarioPlastico
import io.github.joako601.finanzas.ui.tarjetas.TextoSobreTarjeta
import kotlin.math.hypot

/** De qué está hecho el plástico. No cambia con el tema: el débito es papel y el crédito, tinta (D-038). */
internal class Material(val texto: Color, val secundario: Color, val hueco: Color, val error: Color)

internal val FondoPapel = Color.White
internal val Papel = Material(Color(0xFF111111), Color(0xFF636366), hueco = Color(0xFFF0F0F3), error = Color(0xFFD92D20))
internal val TintaDeTarjeta =
    Material(TextoSobreTarjeta, TextoSecundarioPlastico, hueco = Color.White.copy(alpha = 0.13f), error = ErrorSobrePlastico)

private val FormaPlastico = RoundedCornerShape(20.dp)
private val FormaZona = RoundedCornerShape(12.dp)

/** Qué hace el plástico cuando se toca o se escribe en él. */
internal class AccionesCara(
    val ir: (Paso) -> Unit,
    val editar: (DatosPlastico.() -> DatosPlastico) -> Unit,
    val seguir: () -> Unit,
)

/**
 * El plástico es el formulario: cada dato es una zona que se toca para escribirlo. Al pasar a
 * crédito la tinta entra desde la opción tocada y cubre el papel; al volver a débito, se recoge.
 */
@Composable
internal fun PlasticoVivo(datos: DatosPlastico, paso: Paso?, acciones: AccionesCara, modifier: Modifier = Modifier) {
    val tinta = remember { Animatable(if (datos.credito) 1f else 0f) }
    LaunchedEffect(datos.credito) {
        tinta.animateTo(if (datos.credito) 1f else 0f, spring(dampingRatio = 0.95f, stiffness = 230f, visibilityThreshold = 0.001f))
    }
    val seVePapel by remember { derivedStateOf { tinta.value < 1f } }
    val seVeTinta by remember { derivedStateOf { tinta.value > 0f } }
    // Mientras una cubre a la otra, la que se va conserva lo que decía y ya no se toca.
    var enPapel by remember { mutableStateOf(datos) }
    var enTinta by remember { mutableStateOf(datos) }
    if (datos.credito) enTinta = datos else enPapel = datos
    Box(modifier.fillMaxWidth().heightIn(min = 212.dp).height(IntrinsicSize.Min)) {
        if (seVePapel) {
            CaraDebito(enPapel, paso.takeUnless { datos.credito }, acciones.takeUnless { datos.credito }, Modifier.fillMaxHeight())
        }
        if (seVeTinta) {
            CaraCredito(enTinta, paso.takeIf { datos.credito }, acciones.takeIf { datos.credito }, Modifier.fillMaxHeight().mancha { tinta.value })
        }
    }
}

/** Descubre el contenido en un círculo que crece desde la opción "Crédito" del selector. */
private fun Modifier.mancha(avance: () -> Float) = drawWithCache {
    val centro = Offset(size.width * 0.75f, 0f)
    val hastaLaEsquina = hypot(centro.x, size.height)
    val circulo = Path()
    onDrawWithContent {
        if (avance() >= 1f) {
            drawContent()
        } else {
            circulo.rewind()
            circulo.addOval(Rect(centro, hastaLaEsquina * avance().coerceAtLeast(0f)))
            clipPath(circulo) { this@onDrawWithContent.drawContent() }
        }
    }
}

@Composable
private fun CaraDebito(datos: DatosPlastico, paso: Paso?, acciones: AccionesCara?, modifier: Modifier) {
    val alTocar = acciones?.ir?.takeUnless { datos.guardando }
    Column(
        modifier
            .fillMaxWidth()
            .clip(FormaPlastico)
            .background(FondoPapel)
            .border(1.dp, MaterialTheme.colorScheme.outlineVariant, FormaPlastico)
            .padding(horizontal = 8.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.SpaceBetween,
    ) {
        RenglonNombre(datos, paso, Papel, R.string.debito, alTocar)
        val etiqueta = stringResource(R.string.alta_saldo_hoy)
        val cifra = MaterialTheme.typography.headlineLarge
        val saldo = Zona(Papel, Paso.MONTOS, paso, Dato.SALDO in datos.errores, vacia = datos.saldo.isEmpty())
        if (acciones != null && paso == Paso.MONTOS) {
            val foco = remember { FocusRequester() }
            LaunchedEffect(Unit) { foco.requestFocus() }
            CajaZona(saldo, alTocar = null) {
                CampoMonto(
                    etiqueta = etiqueta,
                    valor = datos.saldo,
                    onCambio = { texto -> acciones.editar { copy(saldo = texto) } },
                    estilo = cifra,
                    texto = Papel.texto,
                    secundario = Papel.secundario,
                    accion = ImeAction.Done,
                    onListo = acciones.seguir,
                    habilitado = !datos.guardando,
                    modifier = Modifier.fillMaxWidth().focusRequester(foco),
                )
            }
        } else {
            CajaZona(saldo, alTocar) {
                Text(etiqueta, style = MaterialTheme.typography.bodySmall, color = Papel.secundario)
                TextoDiscreto((datos.montoSaldo ?: Dinero.CERO).enPantalla(), style = cifra, color = saldo.color, maxLines = 1)
            }
        }
        CajaZona(
            Zona(
                Papel, Paso.DETALLES, paso,
                error = Dato.CLABE in datos.errores || Dato.TERMINACION in datos.errores,
                vacia = datos.clabe.isEmpty() && datos.terminacion.isEmpty(),
            ),
            alTocar,
            Modifier.fillMaxWidth(),
        ) {
            Row(horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
                val estilo = MaterialTheme.typography.bodySmall.copy(fontFeatureSettings = "tnum")
                val clabe = when {
                    datos.clabe.isNotEmpty() -> stringResource(R.string.alta_clabe_en_plastico, datos.clabe.chunked(4).joinToString(" "))
                    datos.terminacion.isEmpty() -> stringResource(R.string.alta_zona_clabe)
                    else -> ""
                }
                Text(clabe, style = estilo, color = Papel.secundario, modifier = Modifier.weight(1f))
                if (datos.terminacion.isNotEmpty()) {
                    Text(stringResource(R.string.alta_terminacion, datos.terminacion), style = estilo, color = Papel.texto)
                }
            }
        }
    }
}

@Composable
private fun CaraCredito(datos: DatosPlastico, paso: Paso?, acciones: AccionesCara?, modifier: Modifier) {
    val material = TintaDeTarjeta
    val alTocar = acciones?.ir?.takeUnless { datos.guardando }
    Column(
        modifier
            .fillMaxWidth()
            .clip(FormaPlastico)
            .background(datos.acabado.degradado)
            .border(1.dp, BordePlasticoTarjeta, FormaPlastico)
            .padding(horizontal = 8.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.SpaceBetween,
    ) {
        RenglonNombre(datos, paso, material, R.string.credito, alTocar)
        val estilo = MaterialTheme.typography.bodyMedium.copy(fontFeatureSettings = "tnum")
        Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(8.dp, Alignment.Start), Alignment.CenterVertically) {
            val fechas = Zona(material, Paso.FECHAS, paso, Dato.FECHAS in datos.errores, vacia = datos.corte == null || datos.limite == null)
            Box(Modifier.weight(1f)) {
                CajaZona(fechas, alTocar) {
                    Text(
                        if (fechas.vacia) stringResource(R.string.alta_zona_fechas) else stringResource(R.string.alta_fechas, datos.corte!!, datos.limite!!),
                        style = estilo,
                        color = fechas.color,
                    )
                }
            }
            val digitos = Zona(material, Paso.DETALLES, paso, Dato.TERMINACION in datos.errores, vacia = datos.terminacion.isEmpty())
            CajaZona(digitos, alTocar) {
                Text(
                    if (digitos.vacia) stringResource(R.string.alta_zona_digitos) else stringResource(R.string.alta_terminacion, datos.terminacion),
                    style = estilo,
                    color = digitos.color,
                )
            }
        }
        ZonaLinea(datos, paso, alTocar)
    }
}

/** Uso de la línea y crédito disponible, con las mismas cuentas que tendrá en Inicio. */
@Composable
private fun ZonaLinea(datos: DatosPlastico, paso: Paso?, alTocar: ((Paso) -> Unit)?) {
    val linea = datos.montoLinea
    val zona = Zona(TintaDeTarjeta, Paso.MONTOS, paso, Dato.LINEA in datos.errores || Dato.DEUDA in datos.errores, vacia = linea == null)
    CajaZona(zona, alTocar, Modifier.fillMaxWidth()) {
        if (linea == null) {
            Text(stringResource(R.string.linea_de_credito), style = MaterialTheme.typography.bodyMedium, color = zona.color)
            return@CajaZona
        }
        val desglose = remember(linea, datos.debe) {
            AnalizadorTarjeta.analizar(datos.comoTarjeta(corte = 1, limite = 1), datos.debe, emptyList(), emptyList(), hoy()).desglose
        }
        Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
            Box(Modifier.weight(1f).height(4.dp).background(TextoSobreTarjeta.copy(alpha = 0.16f), CircleShape)) {
                Box(Modifier.fillMaxWidth(desglose.proporcionBarraUtilizacion).fillMaxHeight().background(TextoSobreTarjeta, CircleShape))
            }
            Text(
                stringResource(R.string.tarjeta_porcentaje_usado, desglose.porcentajeUtilizacion),
                style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                color = TextoSecundarioPlastico,
            )
        }
        TextoDiscreto(
            stringResource(R.string.disponible_de, desglose.creditoDisponible.enPantalla(), linea.enPantalla()),
            style = MaterialTheme.typography.bodyMedium.copy(fontFeatureSettings = "tnum"),
            color = zona.color,
            modifier = Modifier.padding(top = 4.dp),
        )
    }
}

@Composable
private fun RenglonNombre(datos: DatosPlastico, paso: Paso?, material: Material, tipo: Int, alTocar: ((Paso) -> Unit)?) {
    Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(8.dp), Alignment.CenterVertically) {
        val zona = Zona(material, Paso.BANCO, paso, Dato.NOMBRE in datos.errores, vacia = datos.nombre.isBlank())
        Box(Modifier.weight(1f)) {
            CajaZona(zona, alTocar) {
                Text(
                    datos.nombre.ifBlank { stringResource(R.string.alta_zona_banco) },
                    style = MaterialTheme.typography.titleLarge,
                    color = zona.color,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        Text(
            stringResource(tipo),
            style = MaterialTheme.typography.labelMedium,
            color = material.secundario,
            modifier = Modifier.padding(end = 12.dp),
        )
    }
}

/**
 * Una parte del plástico y cómo se ve: activa lleva aro, vacía se rellena para que se note que falta.
 * El rojo solo va en la activa: a las demás el usuario todavía no llega.
 */
private class Zona(val material: Material, val destino: Paso, paso: Paso?, val error: Boolean, val vacia: Boolean) {
    val activa = destino == paso
    val color get() = if (vacia) material.secundario else material.texto
    val aro get() = if (!activa) Color.Transparent else if (error) material.error else material.texto
}

/** [alTocar] nulo: ahí mismo se está escribiendo, o la base trabaja. */
@Composable
private fun CajaZona(zona: Zona, alTocar: ((Paso) -> Unit)?, modifier: Modifier = Modifier, contenido: @Composable ColumnScope.() -> Unit) {
    val interaccion = remember { MutableInteractionSource() }
    Column(
        modifier
            .then(if (alTocar == null) Modifier else Modifier.toqueTactil(interaccion))
            .clip(FormaZona)
            .background(if (zona.vacia) zona.material.hueco else Color.Transparent)
            .border(2.dp, zona.aro, FormaZona)
            .then(
                if (alTocar == null) {
                    Modifier
                } else {
                    Modifier
                        .clickable(interaccion, indication = null, role = Role.Button, onClickLabel = stringResource(R.string.alta_cambiar)) {
                            alTocar(zona.destino)
                        }
                        .semantics { selected = zona.activa }
                },
            )
            .heightIn(min = 48.dp)
            .padding(horizontal = 12.dp, vertical = 4.dp),
        verticalArrangement = Arrangement.Center,
        content = contenido,
    )
}
