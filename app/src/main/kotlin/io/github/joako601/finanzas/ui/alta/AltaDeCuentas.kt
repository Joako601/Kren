package io.github.joako601.finanzas.ui.alta

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.joako601.finanzas.R
import io.github.joako601.finanzas.core.domain.dinero.Dinero
import io.github.joako601.finanzas.core.domain.disponible.LineaDeTiempo
import io.github.joako601.finanzas.core.domain.libro.CuentaId
import io.github.joako601.finanzas.core.domain.tarjetas.ErrorTarjeta
import io.github.joako601.finanzas.ui.componentes.LocalDineroEnCamino
import io.github.joako601.finanzas.ui.cuentas.ConfirmarArchivar
import io.github.joako601.finanzas.ui.cuentas.CuentasViewModel
import io.github.joako601.finanzas.ui.cuentas.DialogoNuevaCuenta
import io.github.joako601.finanzas.ui.cuentas.NuevaCuenta
import io.github.joako601.finanzas.ui.cuentas.cambiarSufijo
import io.github.joako601.finanzas.ui.cuentas.conPlastico
import io.github.joako601.finanzas.ui.tarjetas.EdicionTarjeta
import io.github.joako601.finanzas.ui.tarjetas.NuevaTarjeta
import io.github.joako601.finanzas.ui.tarjetas.TarjetasViewModel

/** Lo recién creado, tal como estaba en pantalla, mientras su plástico baja a Inicio. */
private class RecienCreado(val datos: DatosPlastico, val acciones: AccionesPlastico)

/**
 * Crear, editar o archivar una cuenta o una tarjeta, conectado a sus ViewModels. Débito y crédito
 * comparten la misma pantalla ([PantallaPlastico]); una persona y el efectivo no tienen plástico y
 * siguen en su diálogo.
 *
 * @param tarjetas `null` donde solo sirve una cuenta de débito: no se ofrece crédito.
 * @param conInicio Inicio está justo debajo: lo creado baja a su lugar.
 */
@Composable
internal fun AltaDeCuentas(
    cuentas: CuentasViewModel,
    linea: LineaDeTiempo?,
    tarjetas: TarjetasViewModel? = null,
    onVerMovimientos: ((CuentaId) -> Unit)? = null,
    conInicio: Boolean = false,
    onCreada: (CuentaId) -> Unit,
) {
    val abierta = cuentas.nuevaCuenta.collectAsStateWithLifecycle().value
    if (abierta != null && !abierta.conPlastico) DialogoSinPlastico(cuentas, abierta, onVerMovimientos)
    val cuenta = abierta?.takeIf { it.conPlastico }
    val nueva = tarjetas?.nuevaTarjeta?.collectAsStateWithLifecycle()?.value
    val edicion = tarjetas?.edicionTarjeta?.collectAsStateWithLifecycle()?.value
    val guardadas = tarjetas?.estado?.collectAsStateWithLifecycle()?.value?.tarjetas.orEmpty()

    val camino = LocalDineroEnCamino.current
    DisposableEffect(camino) { onDispose { camino.creada = null } }
    var recien by remember { mutableStateOf<RecienCreado?>(null) }
    fun bajar(id: CuentaId, datos: DatosPlastico, acciones: AccionesPlastico) {
        if (!conInicio) return
        camino.lugarCreada = null
        camino.creada = id
        recien = RecienCreado(datos.copy(guardando = true), acciones)
    }

    val datos = nueva?.datos()
        ?: edicion?.datos(debe = guardadas.firstOrNull { it.tarjeta.id == edicion.actual.id }?.deuda ?: Dinero.CERO)
        ?: cuenta?.datos()
    // Lo escrito en la otra cara, por si se regresa a ella antes de crear.
    var otraTarjeta by remember(datos == null) { mutableStateOf(NuevaTarjeta()) }
    var otraCuenta by remember(datos == null) { mutableStateOf(NuevaCuenta(permitirCredito = true)) }
    val debito = stringResource(R.string.sufijo_debito)
    val credito = stringResource(R.string.sufijo_credito)

    lateinit var acciones: AccionesPlastico
    when {
        tarjetas != null && nueva != null -> acciones = AccionesPlastico(
            editar = { cambio -> tarjetas.editarNuevaTarjeta { con(datos().cambio()) } },
            cambiarTipo = {
                otraTarjeta = nueva
                // Se abre una antes de cerrar la otra: la pantalla nunca se queda sin ninguna.
                cuentas.abrirNuevaCuenta(
                    otraCuenta.copy(nombre = cambiarSufijo(nueva.nombre, de = credito, a = debito), terminacion = nueva.terminacion),
                )
                tarjetas.cerrarNuevaTarjeta()
            },
            guardar = { tarjetas.guardarNuevaTarjeta { id -> bajar(id, nueva.datos(), acciones) } },
            cerrar = tarjetas::cerrarNuevaTarjeta,
        )
        tarjetas != null && edicion != null -> acciones = AccionesPlastico(
            editar = { cambio -> tarjetas.editarTarjetaExistente { con(datos(Dinero.CERO).cambio()) } },
            cambiarTipo = null,
            guardar = tarjetas::guardarEdicionTarjeta,
            cerrar = tarjetas::cerrarEdicionTarjeta,
            verMovimientos = onVerMovimientos?.let { ver ->
                {
                    tarjetas.cerrarEdicionTarjeta()
                    tarjetas.cerrarDetalle()
                    ver(edicion.actual.id)
                }
            },
            archivar = tarjetas::pedirArchivarTarjeta,
        )
        cuenta != null -> acciones = AccionesPlastico(
            editar = cuentas::editarPlastico,
            cambiarTipo = tarjetas?.takeIf { cuenta.permitirCredito }?.let { vm ->
                {
                    otraCuenta = cuenta
                    vm.abrirNuevaTarjeta(
                        otraTarjeta.copy(nombre = cambiarSufijo(cuenta.nombre, de = debito, a = credito), terminacion = cuenta.terminacion),
                    )
                    cuentas.cerrarNuevaCuenta()
                }
            },
            guardar = {
                cuentas.guardarNuevaCuenta { id ->
                    // Desde un pago o un registro, Inicio no está debajo.
                    if (cuenta.permitirCredito) bajar(id, cuenta.datos(), acciones)
                    onCreada(id)
                }
            },
            cerrar = cuentas::cerrarNuevaCuenta,
            verMovimientos = cuenta.editando?.let { editada ->
                onVerMovimientos?.let { ver ->
                    {
                        cuentas.cerrarNuevaCuenta()
                        ver(editada.cuenta.id)
                    }
                }
            },
            // La última cuenta de efectivo o débito no se archiva (D-022).
            archivar = (cuentas::pedirArchivarCuenta).takeIf { cuenta.editando?.let { cuentas.puedeArchivar(it.cuenta) } == true },
        )
        else -> acciones = recien?.acciones ?: return
    }

    PantallaPlastico(
        datos = datos ?: recien?.datos ?: return,
        linea = linea,
        acciones = acciones,
        saliendo = datos == null,
        onSalio = {
            recien = null
            camino.creada = null
        },
    )

    if (cuenta?.editando != null && cuenta.confirmandoArchivar) {
        ConfirmarArchivar(
            nombre = cuenta.editando.cuenta.nombre,
            ayuda = stringResource(R.string.archivar_cuenta_ayuda),
            trabajando = cuenta.guardando,
            error = cuenta.errorAlGuardar,
            onArchivar = cuentas::archivarCuenta,
            onCancelar = cuentas::cancelarArchivarCuenta,
        )
    }
    if (tarjetas != null && edicion?.confirmandoArchivar == true) {
        ConfirmarArchivar(
            nombre = edicion.actual.cuenta.nombre,
            ayuda = stringResource(R.string.archivar_tarjeta_ayuda),
            trabajando = edicion.guardando,
            error = edicion.errorAlGuardar,
            onArchivar = tarjetas::archivarTarjeta,
            onCancelar = tarjetas::cancelarArchivarTarjeta,
        )
    }
}

/** Una persona o el efectivo. */
@Composable
private fun DialogoSinPlastico(cuentas: CuentasViewModel, abierta: NuevaCuenta, onVerMovimientos: ((CuentaId) -> Unit)?) {
    DialogoNuevaCuenta(
        nuevaCuenta = abierta,
        onCambiarNombre = cuentas::cambiarNombreCuenta,
        onCambiarSaldo = cuentas::cambiarSaldoCuenta,
        onCambiarLeDebo = cuentas::cambiarLeDebo,
        onGuardar = { cuentas.guardarNuevaCuenta() },
        onCerrar = cuentas::cerrarNuevaCuenta,
        onPedirArchivar = cuentas::pedirArchivarCuenta,
        onCancelarArchivar = cuentas::cancelarArchivarCuenta,
        onArchivar = cuentas::archivarCuenta,
        puedeArchivar = abierta.editando?.let { cuentas.puedeArchivar(it.cuenta) } ?: true,
        onVerMovimientos = abierta.editando?.let { editada ->
            onVerMovimientos?.let { ver ->
                {
                    cuentas.cerrarNuevaCuenta()
                    ver(editada.cuenta.id)
                }
            }
        },
    )
}

internal fun NuevaTarjeta.datos() = DatosPlastico(
    credito = true,
    nombre = nombre,
    terminacion = terminacion,
    linea = linea,
    deuda = deuda,
    corte = diaCorte.toIntOrNull(),
    limite = diaLimite.toIntOrNull(),
    acabado = acabado,
    errores = errores.map { it.dato }.toSet(),
    errorAlGuardar = errorAlGuardar,
    guardando = guardando,
)

internal fun NuevaTarjeta.con(datos: DatosPlastico) = copy(
    nombre = datos.nombre,
    terminacion = datos.terminacion,
    linea = datos.linea,
    deuda = datos.deuda,
    diaCorte = datos.corte?.toString().orEmpty(),
    diaLimite = datos.limite?.toString().orEmpty(),
    acabado = datos.acabado,
)

internal fun EdicionTarjeta.datos(debe: Dinero) = DatosPlastico(
    credito = true,
    nombre = nombre,
    terminacion = terminacion,
    linea = linea,
    corte = diaCorte.toIntOrNull(),
    limite = diaLimite.toIntOrNull(),
    acabado = acabado,
    guardado = debe,
    errores = errores.map { it.dato }.toSet(),
    errorAlGuardar = errorAlGuardar,
    guardando = guardando,
)

internal fun EdicionTarjeta.con(datos: DatosPlastico) = copy(
    nombre = datos.nombre,
    terminacion = datos.terminacion,
    linea = datos.linea,
    diaCorte = datos.corte?.toString().orEmpty(),
    diaLimite = datos.limite?.toString().orEmpty(),
    acabado = datos.acabado,
)

internal fun NuevaCuenta.datos() = DatosPlastico(
    credito = false,
    nombre = nombre,
    terminacion = terminacion,
    saldo = saldoTexto,
    clabe = clabe,
    guardado = editando?.saldo,
    errores = setOfNotNull(
        Dato.NOMBRE.takeIf { errorNombre },
        Dato.SALDO.takeIf { errorSaldo },
        Dato.CLABE.takeIf { errorClabe },
        Dato.TERMINACION.takeIf { errorTerminacion },
    ),
    errorAlGuardar = errorAlGuardar,
    guardando = guardando,
)

/** Cada campo tiene su función en el ViewModel; solo se avisa del que cambió. */
private fun CuentasViewModel.editarPlastico(cambio: DatosPlastico.() -> DatosPlastico) {
    val antes = nuevaCuenta.value?.datos() ?: return
    val ahora = antes.cambio()
    if (ahora.nombre != antes.nombre) cambiarNombreCuenta(ahora.nombre)
    if (ahora.saldo != antes.saldo) cambiarSaldoCuenta(ahora.saldo)
    if (ahora.clabe != antes.clabe) cambiarClabe(ahora.clabe)
    if (ahora.terminacion != antes.terminacion) cambiarTerminacion(ahora.terminacion)
}

private val ErrorTarjeta.dato: Dato
    get() = when (this) {
        ErrorTarjeta.NOMBRE_VACIO -> Dato.NOMBRE
        ErrorTarjeta.LINEA_INVALIDA -> Dato.LINEA
        ErrorTarjeta.DEUDA_INVALIDA -> Dato.DEUDA
        ErrorTarjeta.DIA_DE_CORTE_INVALIDO, ErrorTarjeta.DIA_LIMITE_INVALIDO -> Dato.FECHAS
        ErrorTarjeta.TERMINACION_INVALIDA -> Dato.TERMINACION
    }
