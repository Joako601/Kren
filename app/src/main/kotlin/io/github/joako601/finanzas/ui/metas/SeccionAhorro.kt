package io.github.joako601.finanzas.ui.metas

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import io.github.joako601.finanzas.R
import io.github.joako601.finanzas.ui.componentes.cuerpoConCifras
import io.github.joako601.finanzas.ui.componentes.CifraConNota
import io.github.joako601.finanzas.ui.componentes.TituloConAccion
import io.github.joako601.finanzas.ui.componentes.SeparadorDeFila
import io.github.joako601.finanzas.ui.componentes.FilaConIcono
import io.github.joako601.finanzas.core.domain.dinero.Dinero
import io.github.joako601.finanzas.core.domain.metas.AnalisisMetaAhorro
import io.github.joako601.finanzas.core.domain.metas.EstadoMetaAhorro
import io.github.joako601.finanzas.ui.componentes.AccionTexto
import io.github.joako601.finanzas.ui.componentes.TarjetaKren
import io.github.joako601.finanzas.ui.componentes.TextoDiscreto
import io.github.joako601.finanzas.ui.componentes.enPantalla
import io.github.joako601.finanzas.ui.componentes.tarjetaCompartida
import io.github.joako601.finanzas.ui.formatoCercano
import io.github.joako601.finanzas.ui.formatoMesCorto
import io.github.joako601.finanzas.ui.tema.TemaKren

/** Pestaña Ahorro: lo apartado, lo que pide cada quincena y cada meta (D-043). */
@Composable
internal fun SeccionAhorro(estado: EstadoAhorro, ahorro: AhorroViewModel) {
    val resumen = estado.resumen ?: return
    if (resumen.metasActivas.isEmpty() && resumen.metasArchivadas.isEmpty()) {
        ParaQueJuntar(estado.fondoDeEmergencia, ahorro::abrirNueva)
        return
    }
    TarjetaKren(Modifier.fillMaxWidth().tarjetaCompartida()) {
        Column(Modifier.padding(20.dp)) {
            val deMas = estado.apartadoDeMas.esPositivo
            CifraConNota(
                titulo = stringResource(R.string.ahorro_apartado),
                monto = resumen.totalApartado,
                nota = when {
                    resumen.metasActivas.isEmpty() -> stringResource(R.string.ahorro_sin_activas)
                    deMas -> stringResource(R.string.ahorro_de_mas, estado.apartadoDeMas.enPantalla())
                    else -> stringResource(R.string.ahorro_sin_apartar, estado.sinApartar.enPantalla())
                },
                colorNota = if (deMas) TemaKren.colores.aviso else MaterialTheme.colorScheme.onSurfaceVariant,
            )
            if (resumen.cuotaQuincenal.esPositivo) {
                TextoDiscreto(
                    stringResource(R.string.ahorro_por_quincena, resumen.cuotaQuincenal.enPantalla()),
                    Modifier.padding(top = 12.dp),
                    style = cuerpoConCifras,
                )
            }
        }
    }
    Column {
        TituloConAccion(stringResource(R.string.ahorro_tus_metas)) { ahorro.abrirNueva() }
        if (resumen.metasActivas.isNotEmpty()) ListaDeMetas(resumen.metasActivas, estado, ahorro)
    }
    if (resumen.metasArchivadas.isNotEmpty()) {
        var ver by rememberSaveable { mutableStateOf(false) }
        Column {
            AccionTexto(
                if (ver) stringResource(R.string.ahorro_ocultar_archivadas) else stringResource(R.string.ahorro_ver_archivadas, resumen.metasArchivadas.size),
                { ver = !ver },
                Modifier.padding(start = 4.dp),
            )
            if (ver) ListaDeMetas(resumen.metasArchivadas, estado, ahorro)
        }
    }
}

@Composable
private fun ListaDeMetas(metas: List<AnalisisMetaAhorro>, estado: EstadoAhorro, ahorro: AhorroViewModel) {
    TarjetaKren(Modifier.fillMaxWidth()) {
        metas.forEachIndexed { indice, analisis ->
            val meta = analisis.meta
            // Con llave: al completarse cambia de lugar en la lista.
            key(meta.id) {
                if (indice > 0) SeparadorDeFila()
                val junta = analisis.estado == EstadoMetaAhorro.COMPLETADA
                FilaConBarra(
                    icono = iconoDeMeta(meta.nombre),
                    nombre = meta.nombre,
                    detalle = cuandoSeJunta(analisis, estado),
                    monto = meta.apartado,
                    de = stringResource(R.string.ahorro_de, meta.objetivo.enPantalla()),
                    onAbrir = { meta.id?.let(ahorro::abrir) },
                ) {
                    BarraDeAvance(analisis.fraccionAvance, if (junta) TemaKren.colores.ingreso else MaterialTheme.colorScheme.onSurface, alto = 8.dp)
                }
            }
        }
    }
}

@Composable
private fun cuandoSeJunta(analisis: AnalisisMetaAhorro, estado: EstadoAhorro): String {
    val fecha = analisis.meta.fechaLimite
    val ritmo = estado.historiaDe(analisis.meta).ritmo
    return when {
        analisis.estado == EstadoMetaAhorro.COMPLETADA -> stringResource(R.string.ahorro_ya_la_juntaste)
        analisis.estado == EstadoMetaAhorro.FECHA_ALCANZADA && fecha != null -> stringResource(R.string.ahorro_la_fecha_era, fecha.formatoCercano(estado.hoy))
        fecha != null -> stringResource(R.string.ahorro_hasta_el, fecha.formatoCercano(estado.hoy))
        ritmo != null -> stringResource(R.string.ahorro_llegarias, ritmo.llegaria.formatoMesCorto(), ritmo.llegaria.year)
        else -> stringResource(R.string.ahorro_sin_fecha)
    }
}

/** Sin metas: tres maneras de empezar. El fondo ya trae cuánto, según lo que se gasta. */
@Composable
private fun ParaQueJuntar(fondo: Dinero?, onElegir: (nombre: String, objetivo: Dinero?, conFecha: Boolean) -> Unit) {
    val nombreFondo = stringResource(R.string.ahorro_idea_fondo)
    val nombreViaje = stringResource(R.string.ahorro_idea_viaje_nombre)
    TarjetaParaEmpezar(stringResource(R.string.ahorro_para_que), stringResource(R.string.ahorro_que_es), Modifier.tarjetaCompartida()) {
        FilaConIcono(
            iconoDeMeta(nombreFondo),
            nombreFondo,
            if (fondo == null) stringResource(R.string.ahorro_idea_fondo_sin_datos) else stringResource(R.string.ahorro_idea_fondo_nota, fondo.enPantalla()),
        ) { onElegir(nombreFondo, fondo, false) }
        SeparadorDeFila()
        FilaConIcono(iconoDeMeta(nombreViaje), stringResource(R.string.ahorro_idea_viaje), stringResource(R.string.ahorro_idea_viaje_nota)) {
            onElegir(nombreViaje, null, true)
        }
        SeparadorDeFila()
        FilaConIcono(iconoDeMeta(""), stringResource(R.string.ahorro_idea_otra), stringResource(R.string.ahorro_idea_otra_nota)) { onElegir("", null, true) }
    }
}
