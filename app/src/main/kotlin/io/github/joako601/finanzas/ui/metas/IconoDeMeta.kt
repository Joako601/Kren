package io.github.joako601.finanzas.ui.metas

import androidx.annotation.DrawableRes
import io.github.joako601.finanzas.R

/** Palabras con que empieza algo en el nombre de una meta y su ícono. Gana la primera que coincide. */
private val iconosPorPalabra: List<Pair<Regex, Int>> = listOf(
    "viaj|playa|vacacion|vuelo|hotel|crucero" to R.drawable.ic_meta_avion,
    "emergencia|fondo|imprevisto|colch[oó]n" to R.drawable.ic_meta_escudo,
    "navidad|regalo|cumple|reyes" to R.drawable.ic_cat_regalos,
    "compu|laptop|celular|tel[eé]fono|tele|pantalla|tablet|consola" to R.drawable.ic_meta_compu,
    "casa|renta|depa|departamento|mueble|enganche|hipoteca|predial" to R.drawable.ic_cat_casa,
    "coche|carro|auto|moto|llanta|bici" to R.drawable.ic_cat_transporte,
    "escuela|curso|colegiatura|universidad|inscripci[oó]n|maestr[ií]a" to R.drawable.ic_cat_educacion,
    "salud|dentista|doctor|lentes|cirug[ií]a|brackets" to R.drawable.ic_cat_salud,
    "perr|gat[oa]|mascota|veterinari" to R.drawable.ic_cat_mascotas,
).map { (palabras, icono) -> Regex("(?<!\\p{L})($palabras)", RegexOption.IGNORE_CASE) to icono }

/** El ícono de una meta sale de su nombre: no se elige ni se guarda. Sin una palabra conocida, una bandera. */
@DrawableRes
internal fun iconoDeMeta(nombre: String): Int =
    iconosPorPalabra.firstOrNull { (palabras, _) -> palabras.containsMatchIn(nombre) }?.second ?: R.drawable.ic_meta_bandera
