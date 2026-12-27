package io.github.joako601.finanzas.ui.componentes

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.unit.dp
import androidx.compose.ui.util.lerp
import io.github.joako601.finanzas.core.ui.rememberAnimacionesDesactivadas
import io.github.joako601.finanzas.ui.tema.TemaKren
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** Una curva del logo en sus coordenadas (`ic_launcher_frente.xml`, 108 × 108): x y y de sus cuatro puntos. */
private val ARRIBA_LOGO = floatArrayOf(34f, 38f, 43f, 38f, 53f, 38f, 62f, 38f)
private val ARRIBA_DUDA = floatArrayOf(39f, 41f, 39f, 22f, 69f, 20f, 69f, 39f)
private val ABAJO_LOGO = floatArrayOf(46f, 70f, 55f, 70f, 65f, 70f, 74f, 70f)
private val ABAJO_DUDA = floatArrayOf(54f, 66f, 54f, 58f, 61f, 57f, 65.5f, 51f)

/**
 * El logo se ladea, como quien no entiende, y sus dos barras se vuelven un signo de interrogación con el
 * punto verde abajo. Solo para una búsqueda sin resultados (D-041): se mueve una vez, al aparecer.
 */
@Composable
internal fun LogoEnDuda(modifier: Modifier = Modifier) {
    val quieto = rememberAnimacionesDesactivadas()
    val duda = remember { Animatable(if (quieto) 1f else 0f) }
    val giro = remember { Animatable(if (quieto) 8f else 0f) }
    LaunchedEffect(Unit) {
        if (quieto) return@LaunchedEffect
        delay(350)
        launch { giro.animateTo(-10f, spring(0.7f, 260f)) }
        delay(500)
        launch { giro.animateTo(8f, spring(0.6f, 160f)) }
        duda.animateTo(1f, spring(0.85f, 160f))
    }
    val barras = MaterialTheme.colorScheme.onSurface
    val punto = TemaKren.colores.ingreso
    Spacer(
        modifier.width(96.dp).height(112.dp).drawWithCache {
            // La ventana del dibujo empieza en (20, 16) y mide 68 de ancho.
            val u = size.width / 68f
            fun lugar(x: Float, y: Float) = Offset((x - 20f) * u, (y - 16f) * u)
            val trazo = Stroke(8.5f * u, cap = StrokeCap.Round)
            val camino = Path()
            onDrawBehind {
                fun barra(logo: FloatArray, enDuda: FloatArray) {
                    fun p(i: Int) = lugar(lerp(logo[i], enDuda[i], duda.value), lerp(logo[i + 1], enDuda[i + 1], duda.value))
                    camino.rewind()
                    camino.moveTo(p(0).x, p(0).y)
                    camino.cubicTo(p(2).x, p(2).y, p(4).x, p(4).y, p(6).x, p(6).y)
                    drawPath(camino, barras, style = trazo)
                }
                rotate(giro.value, lugar(54f, 82f)) {
                    barra(ARRIBA_LOGO, ARRIBA_DUDA)
                    barra(ABAJO_LOGO, ABAJO_DUDA)
                    drawCircle(punto, 5.5f * u, lugar(54f, lerp(54f, 82f, duda.value)))
                }
            }
        },
    )
}
