package io.github.joako601.finanzas.ui.perfil

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import io.github.joako601.finanzas.R
import io.github.joako601.finanzas.core.domain.libro.Uso
import io.github.joako601.finanzas.core.domain.libro.UsoReciente
import io.github.joako601.finanzas.ui.componentes.AccionTexto
import io.github.joako601.finanzas.ui.componentes.FilaConIcono
import io.github.joako601.finanzas.ui.componentes.SeparadorDeFila
import io.github.joako601.finanzas.ui.componentes.TarjetaKren
import io.github.joako601.finanzas.ui.componentes.enFrase
import io.github.joako601.finanzas.ui.formatoCercano
import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.LocalDate
import kotlinx.datetime.minus

/** "En 90 días gastaste", o "Desde el 10 dic gastaste" si en Kren todavía no hay tantos. */
@Composable
internal fun tituloDeUso(uso: UsoReciente, ingresos: Boolean = false): String = if (uso.completo) {
    stringResource(if (ingresos) R.string.uso_90_dias_recibiste else R.string.uso_90_dias_gastaste)
} else {
    stringResource(if (ingresos) R.string.uso_desde_recibiste else R.string.uso_desde_gastaste, uso.desde.formatoCercano(uso.hoy))
}

/** "46 veces · última hoy"; `null` si no se ha usado hace poco. */
@Composable
internal fun textoDeUso(uso: Uso, hoy: LocalDate): String? {
    val ultima = uso.ultima?.takeIf { uso.veces > 0 } ?: return null
    val cuando = if (ultima == hoy.minus(1, DateTimeUnit.DAY)) stringResource(R.string.uso_ayer) else enFrase(ultima, hoy)
    return pluralStringResource(R.plurals.uso_veces, uso.veces, uso.veces, cuando)
}

/** Filas en una tarjeta, con su separador entre ellas. */
@Composable
internal fun <T> TarjetaDeFilas(filas: List<T>, fila: @Composable (T) -> Unit) {
    TarjetaKren(Modifier.fillMaxWidth()) {
        filas.forEachIndexed { indice, elemento ->
            if (indice > 0) SeparadorDeFila()
            fila(elemento)
        }
    }
}

/** "Ver archivadas (1)": cerradas hasta que se piden. Tocar una la reactiva o, si [abre], enseña qué se puede hacer con ella. */
@Composable
internal fun <T> Archivadas(lista: List<T>, icono: (T) -> Int, nombre: (T) -> String, detalle: @Composable (T) -> String, abre: Boolean = false, onTocar: (T) -> Unit) {
    if (lista.isEmpty()) return
    var abiertas by rememberSaveable { mutableStateOf(false) }
    Column {
        AccionTexto(
            if (abiertas) stringResource(R.string.archivadas_ocultar) else stringResource(R.string.archivadas_ver, lista.size),
            onClick = { abiertas = !abiertas },
            modifier = Modifier.padding(start = 4.dp),
        )
        if (abiertas) {
            TarjetaDeFilas(lista) {
                if (abre) {
                    FilaConIcono(icono(it), nombre(it), detalle(it)) { onTocar(it) }
                } else {
                    FilaConIcono(
                        icono(it), nombre(it), detalle(it),
                        derecha = { Text(stringResource(R.string.cuentas_reactivar), style = MaterialTheme.typography.titleSmall) },
                    ) { onTocar(it) }
                }
            }
        }
    }
}
