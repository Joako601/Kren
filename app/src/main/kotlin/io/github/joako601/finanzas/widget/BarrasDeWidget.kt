package io.github.joako601.finanzas.widget

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import androidx.core.graphics.createBitmap

/*
 * Las barras del logo a escala (D-046). RemoteViews no sabe dibujar, así que llegan como imagen; en
 * blanco, para que el widget las tiña y cambien solas con el modo oscuro.
 */

private const val RAYA_DP = 4f
private const val PASO_DP = 9f

/** Las barras no llegan de lado a lado: así se nota hacia dónde está cargada cada una. */
private const val ANCHO_MAXIMO = 0.86f

/** Una barra sola de [ancho] × [alto] px: lo que tienes, lisa y a la izquierda; lo apartado, rayada y a la derecha. */
internal fun dibujarBarra(ancho: Int, alto: Int, largo: Float, apartado: Boolean, densidad: Float): Bitmap =
    createBitmap(ancho, alto).also { Canvas(it).barra(ancho.toFloat(), 0f, alto.toFloat(), largo, apartado, densidad) }

/** El logo completo con sus barras a escala y el punto en [verde]. */
internal fun dibujarLogo(largoTienes: Float, largoApartado: Float, verde: Int, densidad: Float): Bitmap {
    val ancho = 124 * densidad
    val alto = 118 * densidad
    val grosor = 30 * densidad
    return createBitmap(ancho.toInt(), alto.toInt()).also { imagen ->
        Canvas(imagen).apply {
            barra(ancho, 0f, grosor, largoTienes, apartado = false, densidad)
            drawCircle(ancho / 2, alto / 2, grosor / 2, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = verde })
            barra(ancho, alto - grosor, grosor, largoApartado, apartado = true, densidad)
        }
    }
}

private fun Canvas.barra(ancho: Float, arriba: Float, grosor: Float, largo: Float, apartado: Boolean, densidad: Float) {
    val tinta = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.WHITE }
    val medida = (ancho * ANCHO_MAXIMO * largo).coerceAtLeast(grosor)
    val inicio = if (apartado) ancho - medida else 0f
    val forma = RectF(inicio, arriba, inicio + medida, arriba + grosor)
    if (!apartado) {
        drawRoundRect(forma, grosor / 2, grosor / 2, tinta)
        return
    }
    save()
    clipPath(Path().apply { addRoundRect(forma, grosor / 2, grosor / 2, Path.Direction.CW) })
    var x = inicio
    while (x < forma.right) {
        drawRect(x, arriba, x + RAYA_DP * densidad, forma.bottom, tinta)
        x += PASO_DP * densidad
    }
    restore()
}
