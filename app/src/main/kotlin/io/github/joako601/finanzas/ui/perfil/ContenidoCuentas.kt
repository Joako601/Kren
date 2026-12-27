package io.github.joako601.finanzas.ui.perfil

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import io.github.joako601.finanzas.R
import io.github.joako601.finanzas.core.domain.dinero.Dinero
import io.github.joako601.finanzas.core.domain.libro.Cuenta
import io.github.joako601.finanzas.core.domain.libro.CuentaId
import io.github.joako601.finanzas.core.domain.libro.TipoCuenta
import io.github.joako601.finanzas.core.domain.libro.UsoReciente
import io.github.joako601.finanzas.ui.alta.AltaDeCuentas
import io.github.joako601.finanzas.ui.componentes.BarraDePartesQueSeToca
import io.github.joako601.finanzas.ui.componentes.CifraConNota
import io.github.joako601.finanzas.ui.componentes.FilaConIcono
import io.github.joako601.finanzas.ui.componentes.FilaCuenta
import io.github.joako601.finanzas.ui.componentes.TarjetaKren
import io.github.joako601.finanzas.ui.componentes.TextoDiscreto
import io.github.joako601.finanzas.ui.componentes.TituloConAccion
import io.github.joako601.finanzas.ui.componentes.enFrase
import io.github.joako601.finanzas.ui.componentes.enPantalla
import io.github.joako601.finanzas.ui.componentes.rememberEstadoHoja
import io.github.joako601.finanzas.ui.cuentas.ArchivadaViewModel
import io.github.joako601.finanzas.ui.cuentas.CuentasViewModel
import io.github.joako601.finanzas.ui.cuentas.HojaArchivada
import io.github.joako601.finanzas.ui.cuentas.NuevaCuenta
import io.github.joako601.finanzas.ui.cuentas.SaldoCuenta
import io.github.joako601.finanzas.ui.disponible.LineaDeTiempoViewModel
import io.github.joako601.finanzas.ui.tarjetas.TarjetasViewModel

/** Una cuenta con lo que el usuario entiende: cuánto tiene o, en una tarjeta, cuánto debe (positivo). */
private class CuentaEnLista(val cuenta: Cuenta, val saldo: Dinero) {
    val esTarjeta = cuenta.tipo == TipoCuenta.PASIVO
    val monto = if (esTarjeta) -saldo else saldo
    val icono = when (cuenta.tipo) {
        TipoCuenta.PASIVO -> R.drawable.ic_cat_tarjeta
        TipoCuenta.PERSONA -> R.drawable.ic_cat_transferencia
        else -> R.drawable.ic_cat_cartera
    }
}

/**
 * Cuentas y tarjetas (D-044): con cuáles se paga de verdad y cuáles sobran. Tocar una abre su edición, que es donde
 * se archiva; tocar una archivada deja reactivarla o eliminarla (D-045).
 */
@Composable
internal fun ContenidoCuentas(
    onVerMovimientos: (CuentaId) -> Unit,
    viewModel: CuentasViewModel = viewModel(factory = CuentasViewModel.Fabrica),
    tarjetasViewModel: TarjetasViewModel = viewModel(factory = TarjetasViewModel.Fabrica),
    lineaViewModel: LineaDeTiempoViewModel = viewModel(factory = LineaDeTiempoViewModel.Fabrica),
    archivada: ArchivadaViewModel = viewModel(factory = ArchivadaViewModel.Fabrica),
) {
    val estado by viewModel.estado.collectAsStateWithLifecycle()
    val uso = viewModel.uso.collectAsStateWithLifecycle().value ?: return
    val tarjetas by tarjetasViewModel.estado.collectAsStateWithLifecycle()
    val linea by lineaViewModel.estado.collectAsStateWithLifecycle()
    val alRegistrar by viewModel.cuentaAlRegistrar.collectAsStateWithLifecycle()
    var eligiendo by rememberSaveable { mutableStateOf(false) }

    val activas = (estado.cuentasDeDinero + estado.tarjetas.map { SaldoCuenta(it, estado.saldos[it.id] ?: Dinero.CERO) })
        .map { CuentaEnLista(it.cuenta, it.saldo) }
        .sortedWith(compareByDescending<CuentaEnLista> { uso.de(it.cuenta.id).monto }.thenByDescending { uso.de(it.cuenta.id).veces }.thenByDescending { uso.de(it.cuenta.id).ultima })

    Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
        if (uso.gastado.esPositivo) ConQuePagas(uso, activas.map { it.cuenta } + (estado.archivadas + estado.personas).map { it.cuenta })
        Column {
            TituloConAccion(stringResource(R.string.cuentas_tus_cuentas)) { viewModel.abrirNuevaCuenta(NuevaCuenta(permitirCredito = true)) }
            TarjetaDeFilas(activas) { fila ->
                FilaConIcono(fila.icono, fila.cuenta.nombre, detalleDe(fila.cuenta, uso), derecha = {
                    Column(horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        TextoDiscreto(fila.monto.enPantalla(), style = MaterialTheme.typography.titleMedium)
                        if (fila.esTarjeta && fila.monto.esPositivo) {
                            Text(stringResource(R.string.cuentas_debes), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }) {
                    if (fila.esTarjeta) {
                        tarjetas.tarjetas.firstOrNull { it.tarjeta.id == fila.cuenta.id }?.let { tarjetasViewModel.abrirEdicionTarjeta(it.tarjeta) }
                    } else {
                        viewModel.abrirEditarCuenta(SaldoCuenta(fila.cuenta, fila.saldo))
                    }
                }
            }
        }
        // Sin una elegida, Registrar abre con la primera.
        val primera = activas.firstOrNull { it.cuenta.id == alRegistrar }?.cuenta ?: estado.cuentasDeDinero.firstOrNull()?.cuenta
        if (activas.size > 1 && primera != null) FilaAlRegistrar(primera.nombre) { eligiendo = true }
        // También las personas: aquí es donde se reactivan o se eliminan.
        Archivadas(
            estado.archivadas,
            icono = { CuentaEnLista(it.cuenta, it.saldo).icono },
            nombre = { it.cuenta.nombre },
            detalle = { detalleDe(it.cuenta, uso) },
            abre = true,
            onTocar = { archivada.abrir(it.cuenta) },
        )
        if (eligiendo) {
            HojaAlRegistrar(activas, elegida = primera?.id, onCerrar = { eligiendo = false }) {
                viewModel.elegirCuentaAlRegistrar(it)
                eligiendo = false
            }
        }
    }

    HojaArchivada(archivada)
    AltaDeCuentas(
        cuentas = viewModel,
        linea = linea.linea,
        tarjetas = tarjetasViewModel,
        onVerMovimientos = onVerMovimientos,
        onCreada = {},
    )
}

@Composable
private fun detalleDe(cuenta: Cuenta, uso: UsoReciente): String {
    val suyo = uso.de(cuenta.id)
    return textoDeUso(suyo, uso.hoy)
        ?: suyo.ultima?.let { stringResource(R.string.uso_sin_usar_desde, enFrase(it, uso.hoy)) }
        ?: stringResource(R.string.uso_sin_movimientos)
}

/** Lo gastado, repartido entre las cuentas de las que salió; tocar un tramo enseña solo el suyo. */
@Composable
private fun ConQuePagas(uso: UsoReciente, cuentas: List<Cuenta>) {
    val partes = cuentas.map { it to uso.de(it.id) }.filter { it.second.monto.esPositivo }.sortedByDescending { it.second.monto }
    var elegida by rememberSaveable { mutableStateOf<Long?>(null) }
    val indice = partes.indexOfFirst { it.first.id.valor == elegida }.takeIf { it >= 0 }
    val vista = indice?.let(partes::get)
    val nota = when {
        vista != null -> pluralStringResource(R.plurals.uso_gastos, vista.second.gastos, vista.second.gastos).let { gastos ->
            uso.alMes(vista.second)?.let { stringResource(R.string.uso_al_mes, gastos, it.enPantalla()) } ?: stringResource(R.string.uso_punto, gastos)
        }
        partes.isEmpty() -> ""
        else -> stringResource(R.string.cuentas_la_mayor_parte, partes.first().first.nombre, uso.porcentajeDeLoGastado(partes.first().second))
    }
    TarjetaKren(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(20.dp), Arrangement.spacedBy(8.dp)) {
            CifraConNota(
                titulo = vista?.let { stringResource(R.string.cuentas_con, it.first.nombre) } ?: tituloDeUso(uso),
                monto = vista?.second?.monto ?: uso.gastado,
                nota = nota,
            )
            if (partes.size > 1) {
                BarraDePartesQueSeToca(partes.map { it.second.monto }, partes.map { it.first.nombre }, indice) {
                    elegida = partes[it].first.id.valor.takeIf { id -> id != elegida }
                }
                Text(
                    stringResource(if (vista == null) R.string.cuentas_toca_un_tramo else R.string.cuentas_toca_otra_vez),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

@Composable
private fun FilaAlRegistrar(nombre: String, onTocar: () -> Unit) {
    TarjetaKren(Modifier.fillMaxWidth()) {
        Row(
            Modifier.fillMaxWidth().clickable(role = Role.Button, onClick = onTocar).heightIn(min = 72.dp).padding(start = 20.dp, top = 12.dp, end = 16.dp, bottom = 12.dp),
            Arrangement.spacedBy(16.dp),
            Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f), Arrangement.spacedBy(2.dp)) {
                Text(stringResource(R.string.cuentas_empieza_con), style = MaterialTheme.typography.titleMedium)
                Text(nombre, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Icon(painterResource(R.drawable.ic_flecha_derecha), null, Modifier.size(20.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun HojaAlRegistrar(cuentas: List<CuentaEnLista>, elegida: CuentaId?, onCerrar: () -> Unit, onElegir: (CuentaId) -> Unit) {
    ModalBottomSheet(onDismissRequest = onCerrar, sheetState = rememberEstadoHoja(trabajando = false), containerColor = MaterialTheme.colorScheme.surfaceContainerLowest) {
        Column(Modifier.verticalScroll(rememberScrollState()).navigationBarsPadding().padding(start = 20.dp, end = 20.dp, bottom = 20.dp)) {
            Text(stringResource(R.string.cuentas_empieza_con), Modifier.semantics { heading() }, style = MaterialTheme.typography.titleLarge)
            Text(
                stringResource(R.string.cuentas_al_registrar),
                Modifier.padding(top = 4.dp, bottom = 12.dp),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            cuentas.forEach { fila ->
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                FilaCuenta(
                    nombre = fila.cuenta.nombre,
                    saldo = fila.monto.enPantalla(),
                    nota = if (fila.esTarjeta && fila.monto.esPositivo) stringResource(R.string.cuentas_lo_que_debes) else null,
                    elegida = fila.cuenta.id == elegida,
                    habilitada = true,
                    margen = 0.dp,
                ) { onElegir(fila.cuenta.id) }
            }
        }
    }
}
