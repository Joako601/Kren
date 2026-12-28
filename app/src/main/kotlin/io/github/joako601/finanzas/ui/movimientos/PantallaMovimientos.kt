package io.github.joako601.finanzas.ui.movimientos

import io.github.joako601.finanzas.ui.recurrentes.SugerenciaFijo
import io.github.joako601.finanzas.ui.recurrentes.PantallaFijos
import io.github.joako601.finanzas.ui.recurrentes.AccionesFijos
import androidx.compose.material3.SnackbarHostState
import io.github.joako601.finanzas.ui.cuentas.NuevaCuenta
import io.github.joako601.finanzas.ui.componentes.lugarDeLoCreado
import io.github.joako601.finanzas.ui.perfil.PreferenciasApp
import io.github.joako601.finanzas.ui.perfil.SeccionInicio
import io.github.joako601.finanzas.ui.componentes.AccionTexto
import io.github.joako601.finanzas.ui.cuentas.CuentasViewModel
import io.github.joako601.finanzas.ui.cuentas.SaldoCuenta
import io.github.joako601.finanzas.ui.componentes.disponibleCompartido
import io.github.joako601.finanzas.ui.componentes.tarjetaCompartida
import kotlinx.datetime.plus
import androidx.compose.animation.AnimatedVisibility
import io.github.joako601.finanzas.ui.disponible.Horizonte
import androidx.compose.ui.unit.IntOffset
import androidx.compose.animation.core.VisibilityThreshold
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.onGloballyPositioned
import io.github.joako601.finanzas.ui.componentes.LocalDineroEnCamino
import androidx.annotation.StringRes
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.AssistChip
import androidx.compose.material3.AssistChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import io.github.joako601.finanzas.core.ui.BarraKren
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import io.github.joako601.finanzas.R
import io.github.joako601.finanzas.core.domain.disponible.LineaDeTiempo
import io.github.joako601.finanzas.core.domain.libro.ClaseMovimiento
import io.github.joako601.finanzas.core.domain.libro.MovimientoId
import io.github.joako601.finanzas.core.domain.libro.MovimientoResumido
import io.github.joako601.finanzas.core.domain.metas.DesgloseDisponibleMetas
import io.github.joako601.finanzas.core.voz.dictadoDisponible
import io.github.joako601.finanzas.core.ui.BotonSecundario
import io.github.joako601.finanzas.core.ui.CargandoKren
import io.github.joako601.finanzas.ui.componentes.BotonModoDiscreto
import io.github.joako601.finanzas.ui.componentes.TarjetaKren
import io.github.joako601.finanzas.ui.componentes.TextoMontoAnimado
import io.github.joako601.finanzas.ui.diasDesde
import io.github.joako601.finanzas.ui.disponible.LineaDeTiempoViewModel
import io.github.joako601.finanzas.ui.disponible.ResumenDisponible
import io.github.joako601.finanzas.ui.hoy
import io.github.joako601.finanzas.ui.metas.GastoDesdeRetiro
import io.github.joako601.finanzas.ui.recurrentes.EstadoRecurrentes
import io.github.joako601.finanzas.ui.recurrentes.RecurrentesViewModel
import io.github.joako601.finanzas.ui.recurrentes.ResumenRecurrente
import io.github.joako601.finanzas.ui.recurrentes.SeccionRecurrentes
import io.github.joako601.finanzas.ui.tarjetas.EstadoTarjetas
import io.github.joako601.finanzas.ui.tarjetas.ResumenTarjeta
import io.github.joako601.finanzas.ui.tarjetas.SeccionTarjetas
import io.github.joako601.finanzas.ui.tarjetas.EstadoDeCuentaViewModel
import io.github.joako601.finanzas.ui.tarjetas.PagoTarjetaViewModel
import io.github.joako601.finanzas.ui.tarjetas.TarjetasViewModel
import kotlinx.datetime.DateTimeUnit
import io.github.joako601.finanzas.ui.personas.AccionesPersona
import io.github.joako601.finanzas.ui.personas.AccionesPersonas
import io.github.joako601.finanzas.ui.personas.HojaPersona
import io.github.joako601.finanzas.ui.personas.PantallaPersona
import io.github.joako601.finanzas.ui.personas.PersonasViewModel
import io.github.joako601.finanzas.ui.personas.SeccionPersonas

/** Acciones de la sección de pagos y cobros fijos que la lista principal necesita disparar. */
class AccionesRecurrentes(
    val agregar: () -> Unit,
    val tocar: (ResumenRecurrente) -> Unit,
    val verTodos: () -> Unit = {},
)

/** Acciones de la sección de tarjetas que la lista principal necesita disparar. */
class AccionesTarjetas(
    val agregar: () -> Unit,
    val pagar: (ResumenTarjeta) -> Unit,
    val capturar: (ResumenTarjeta) -> Unit,
    val verDetalle: (ResumenTarjeta) -> Unit = {},
)

/**
 * Pantalla principal con estado: obtiene los ViewModels y conecta sus flujos con la
 * interfaz. Todo lo visual está en [ContenidoMovimientos], que no conoce a los
 * ViewModels y por eso se puede previsualizar y probar con datos fijos.
 */
@Composable
fun PantallaMovimientos(
    viewModel: MovimientosViewModel = viewModel(factory = MovimientosViewModel.Fabrica),
    transferenciaViewModel: TransferenciaViewModel = viewModel(factory = TransferenciaViewModel.Fabrica),
    busquedaViewModel: BusquedaViewModel = viewModel(factory = BusquedaViewModel.Fabrica),
    cuentasViewModel: CuentasViewModel = viewModel(factory = CuentasViewModel.Fabrica),
    tarjetasViewModel: TarjetasViewModel = viewModel(factory = TarjetasViewModel.Fabrica),
    pagoViewModel: PagoTarjetaViewModel = viewModel(factory = PagoTarjetaViewModel.Fabrica),
    estadoDeCuentaViewModel: EstadoDeCuentaViewModel = viewModel(factory = EstadoDeCuentaViewModel.Fabrica),
    recurrentesViewModel: RecurrentesViewModel = viewModel(factory = RecurrentesViewModel.Fabrica),
    personasViewModel: PersonasViewModel = viewModel(factory = PersonasViewModel.Fabrica),
    lineaDeTiempoViewModel: LineaDeTiempoViewModel = viewModel(factory = LineaDeTiempoViewModel.Fabrica),
    margenInferiorExtra: Dp = 0.dp,
    onAlternarMontos: () -> Unit = {},
    gastoPedido: GastoDesdeRetiro? = null,
    onGastoAtendido: () -> Unit = {},
    movimientoPedido: MovimientoId? = null,
    onMovimientoAtendido: () -> Unit = {},
    /** Los de "Deshacer", para verlos también en [PantallaFijos], [PantallaHistorial] y [PantallaPersona]. */
    avisos: SnackbarHostState? = null,
) {
    val estado by viewModel.estado.collectAsStateWithLifecycle()
    var verLineaDeTiempo by rememberSaveable { mutableStateOf(false) }
    AtenderPedidos(viewModel, tarjetasViewModel, pagoViewModel, recurrentesViewModel, onVerProximos = { verLineaDeTiempo = true })
    // Llegada desde "Sacar y registrar el gasto" en Metas: abre la captura ya con monto y nota.
    LaunchedEffect(gastoPedido, estado.cargando) {
        if (gastoPedido != null && !estado.cargando) {
            viewModel.abrirCaptura(gastoPedido.monto, gastoPedido.nota)
            onGastoAtendido()
        }
    }
    // Llegada desde el detalle de un tope en Metas: abre ese movimiento para editarlo.
    LaunchedEffect(movimientoPedido, estado.cargando) {
        if (movimientoPedido != null && !estado.cargando) {
            estado.dias.asSequence().flatMap { it.movimientos }
                .firstOrNull { it.movimiento.id == movimientoPedido }
                ?.let(viewModel::abrirEdicion)
            onMovimientoAtendido()
        }
    }
    val filtro by busquedaViewModel.filtro.collectAsStateWithLifecycle()
    val historial by busquedaViewModel.historial.collectAsStateWithLifecycle()
    val avisosPendientes by viewModel.avisosPendientes.collectAsStateWithLifecycle()
    val estadoTarjetas by tarjetasViewModel.estado.collectAsStateWithLifecycle()
    val estadoRecurrentes by recurrentesViewModel.estado.collectAsStateWithLifecycle()
    val estadoLinea by lineaDeTiempoViewModel.estado.collectAsStateWithLifecycle()
    var verFijos by rememberSaveable { mutableStateOf(false) }
    var porEliminar by remember { mutableStateOf<MovimientoResumido?>(null) }

    val contexto = LocalContext.current
    val conVoz = remember { dictadoDisponible(contexto) }
    // Se lee al entrar a Inicio: solo se cambia en Perfil, que es otra pestaña.
    val ocultas = remember { PreferenciasApp(contexto).seccionesOcultas() }
    // Gastos, ingresos y transferencias se editan; lo demás solo se puede eliminar.
    val tocarMovimiento: (MovimientoResumido) -> Unit = {
        // Un pago a tarjeta se corrige en su propio diálogo, si la tarjeta sigue activa y la cuenta con que se pagó existe.
        val tarjetaPagada = estadoTarjetas.tarjetas.firstOrNull { t -> t.tarjeta.cuenta.id == it.contraparte?.id }?.tarjeta
        when {
            it.clase == ClaseMovimiento.GASTO || it.clase == ClaseMovimiento.INGRESO -> viewModel.abrirEdicion(it)
            it.esTransferenciaEditable -> transferenciaViewModel.abrirEdicion(it)
            it.clase == ClaseMovimiento.PAGO_TARJETA && tarjetaPagada != null && it.cuenta != null -> pagoViewModel.abrirEdicion(it, tarjetaPagada)
            else -> porEliminar = it
        }
    }
    ContenidoMovimientos(
        ocultas = ocultas,
        estado = estado,
        estadoTarjetas = estadoTarjetas,
        onRegistrar = { viewModel.abrirCaptura() },
        onRegistrarPorVoz = { viewModel.abrirCaptura(porVoz = true) }.takeIf { conVoz },
        onAgregarCuenta = { cuentasViewModel.abrirNuevaCuenta(NuevaCuenta(permitirCredito = true)) },
        onEditarCuenta = cuentasViewModel::abrirEditarCuenta,
        onTransferir = { transferenciaViewModel.abrir() },
        accionesPersonas = AccionesPersonas(
            agregar = { personasViewModel.abrirNueva(estado.cuentasDeDinero.firstOrNull()?.cuenta) },
            abrir = personasViewModel::abrir,
        ),
        avisosBancos = AvisosBancos(
            avisosPendientes,
            viewModel::revisarAviso,
            viewModel::descartarAviso,
            fijos = estadoRecurrentes.recurrentes.map { it.recurrente },
        ),
        lineaDeTiempo = estadoLinea.linea,
        desgloseMetas = estadoLinea.desgloseMetas,
        onVerLineaDeTiempo = { verLineaDeTiempo = true },
        accionesTarjetas = AccionesTarjetas(
            agregar = { tarjetasViewModel.abrirNuevaTarjeta() },
            pagar = pagoViewModel::abrir,
            capturar = estadoDeCuentaViewModel::abrir,
            verDetalle = tarjetasViewModel::abrirDetalle,
        ),
        estadoRecurrentes = estadoRecurrentes,
        accionesRecurrentes = AccionesRecurrentes(
            agregar = recurrentesViewModel::abrirNuevo,
            tocar = recurrentesViewModel::abrirRegistro,
            verTodos = { verFijos = true },
        ),
        onTocarMovimiento = tocarMovimiento,
        margenInferiorExtra = margenInferiorExtra,
        onVerTodos = busquedaViewModel::abrir,
        onAlternarMontos = onAlternarMontos,
    )

    // Va antes de las hojas y diálogos: así cada uno se abre encima y la vista previa sigue debajo.
    var pasoBienvenida by rememberSaveable { mutableIntStateOf(0) }
    val recursos = LocalResources.current
    val agregarFijo: (SugerenciaFijo?) -> Unit = { sugerencia ->
        if (sugerencia == null) {
            recurrentesViewModel.abrirNuevo()
        } else {
            recurrentesViewModel.abrirNuevo(sugerencia.clase, recursos.getString(sugerencia.nombre), sugerencia.frecuencia)
        }
    }
    BienvenidaInicio(
        paso = pasoBienvenida,
        onCambiarPaso = { pasoBienvenida = it },
        estado = estado,
        estadoTarjetas = estadoTarjetas,
        estadoRecurrentes = estadoRecurrentes,
        linea = estadoLinea.linea,
        onEditarCuenta = cuentasViewModel::abrirEditarCuenta,
        onAgregarCuenta = { cuentasViewModel.abrirNuevaCuenta(NuevaCuenta(permitirCredito = true)) },
        onAgregarFijo = agregarFijo,
        onAgregarTarjeta = tarjetasViewModel::abrirNuevaTarjeta,
    )

    val camino = LocalDineroEnCamino.current
    filtro?.let {
        PantallaHistorial(
            filtro = it,
            estado = historial,
            acciones = AccionesHistorial(
                cambiar = busquedaViewModel::cambiar,
                tocar = { movimiento ->
                    // Inicio queda debajo: el dinero no puede salir de esta fila.
                    camino.filaTocada = null
                    tocarMovimiento(movimiento)
                },
                cerrar = busquedaViewModel::cerrar,
            ),
            avisos = avisos,
        )
    }

    if (verFijos && !estadoRecurrentes.cargando) {
        PantallaFijos(
            estado = estadoRecurrentes,
            acciones = AccionesFijos(
                agregar = agregarFijo,
                tocar = {
                    // Inicio queda debajo: la píldora no puede nacer de esta fila.
                    camino.filaTocada = null
                    recurrentesViewModel.abrirRegistro(it)
                },
                cerrar = { verFijos = false },
            ),
            avisos = avisos,
        )
    }

    val hoy by remember { diasDesde(::hoy) }.collectAsState(hoy())
    val personaAbierta by personasViewModel.abierta.collectAsStateWithLifecycle()
    estado.personas.firstOrNull { it.cuenta.id == personaAbierta }?.let { persona ->
        PantallaPersona(
            persona = persona,
            hoy = hoy,
            acciones = AccionesPersona(
                editar = { personasViewModel.abrirEdicion(persona) },
                mover = { leDoy ->
                    // Quien debe casi siempre paga todo: el monto ya viene escrito.
                    val loQueDebe = persona.saldo.absoluto().takeIf { if (leDoy) persona.saldo.esNegativo else persona.saldo.esPositivo }
                    transferenciaViewModel.abrir(persona.cuenta, leDoy, loQueDebe)
                },
                tocar = tocarMovimiento,
                cerrar = personasViewModel::cerrar,
            ),
            avisos = avisos,
        )
    }
    val formularioPersona by personasViewModel.formulario.collectAsStateWithLifecycle()
    formularioPersona?.let { HojaPersona(it, estado.cuentasDeDinero, hoy, personasViewModel) }

    DialogosDeInicio(
        viewModel = viewModel,
        transferenciaViewModel = transferenciaViewModel,
        busquedaViewModel = busquedaViewModel,
        cuentasViewModel = cuentasViewModel,
        tarjetasViewModel = tarjetasViewModel,
        pagoViewModel = pagoViewModel,
        estadoDeCuentaViewModel = estadoDeCuentaViewModel,
        recurrentesViewModel = recurrentesViewModel,
        estado = estado,
        hoy = hoy,
        estadoTarjetas = estadoTarjetas,
        linea = estadoLinea.takeIf { verLineaDeTiempo },
        onCerrarLinea = { verLineaDeTiempo = false },
        disponible = estadoLinea.linea,
        conBienvenida = pasoBienvenida in 1..HOJAS_BIENVENIDA,
        porEliminar = porEliminar,
        onPorEliminar = { porEliminar = it },
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ContenidoMovimientos(
    estado: EstadoMovimientos,
    estadoTarjetas: EstadoTarjetas,
    onRegistrar: () -> Unit,
    onAgregarCuenta: () -> Unit,
    onTransferir: () -> Unit,
    lineaDeTiempo: LineaDeTiempo?,
    onVerLineaDeTiempo: () -> Unit,
    accionesTarjetas: AccionesTarjetas,
    estadoRecurrentes: EstadoRecurrentes,
    accionesRecurrentes: AccionesRecurrentes,
    onTocarMovimiento: (MovimientoResumido) -> Unit,
    margenInferiorExtra: Dp = 0.dp,
    onEditarCuenta: (SaldoCuenta) -> Unit = {},
    desgloseMetas: DesgloseDisponibleMetas? = null,
    /** "+ → Por voz"; `null` si el teléfono no puede dictar sin red: el "+" abre la hoja directo. */
    onRegistrarPorVoz: (() -> Unit)? = null,
    /** Abre el historial, donde también se busca. */
    onVerTodos: () -> Unit = {},
    onAlternarMontos: () -> Unit = {},
    avisosBancos: AvisosBancos = AvisosBancos(),
    accionesPersonas: AccionesPersonas = AccionesPersonas(),
    ocultas: Set<SeccionInicio> = emptySet(),
) {
    Scaffold(
        topBar = {
            BarraKren(
                stringResource(R.string.app_name),
                acciones = {
                    BotonModoDiscreto(onAlternarMontos)
                    IconButton(onClick = onVerTodos) {
                        Icon(painterResource(R.drawable.ic_buscar), contentDescription = stringResource(R.string.buscar_movimientos))
                    }
                },
            )
        },
        floatingActionButton = {
            Box(Modifier.padding(bottom = margenInferiorExtra)) {
                BotonRegistrar(onEscribir = onRegistrar, onPorVoz = onRegistrarPorVoz)
            }
        },
    ) { margenes ->
        if (estado.cargando) {
            Box(Modifier.fillMaxSize().padding(margenes), contentAlignment = Alignment.Center) {
                CargandoKren()
            }
            return@Scaffold
        }

        // Cambia sola a medianoche aunque la app siga abierta: "Hoy" no se queda en ayer.
        val fechaDeHoy by remember { diasDesde(::hoy) }.collectAsState(hoy())
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                // Centrada y a 480 dp en pantallas anchas, como las demás pestañas.
                .wrapContentWidth(Alignment.CenterHorizontally)
                .widthIn(max = 480.dp)
                .fillMaxWidth()
                .consumeWindowInsets(margenes),
            // Espacio extra abajo para que los botones flotantes (uno o dos) y la barra inferior no tapen "Ver todos".
            contentPadding = PaddingValues(
                top = margenes.calculateTopPadding(),
                bottom = margenes.calculateBottomPadding() + (if (onRegistrarPorVoz == null) 88.dp else 144.dp) + margenInferiorExtra,
            ),
        ) {
            item(key = "saldos", contentType = "saldos") {
                TarjetaSaldos(
                    estado = estado,
                    linea = lineaDeTiempo,
                    desgloseMetas = desgloseMetas,
                    onAgregarCuenta = onAgregarCuenta,
                    onEditarCuenta = onEditarCuenta,
                    onTransferir = onTransferir,
                    onPrestamo = accionesPersonas.agregar,
                    onVerLineaDeTiempo = onVerLineaDeTiempo,
                    onAlternarMontos = onAlternarMontos,
                )
            }

            if (avisosBancos.pendientes.isNotEmpty()) {
                item(key = "avisos-bancos", contentType = "avisos-bancos") {
                    TarjetaAvisosBancos(avisosBancos, Modifier.padding(bottom = 16.dp))
                }
            }

            // Sin tarjetas ni pagos fijos: una fila de chips en vez de dos secciones vacías.
            // Mientras cargan no se dibuja ninguna de las dos, para que no salten.
            if (estadoTarjetas.cargando || estadoRecurrentes.cargando) {
                // Nada todavía.
            } else if (SeccionInicio.TARJETAS in ocultas && SeccionInicio.PAGOS_FIJOS in ocultas) {
                // Las dos se escondieron: tampoco se invita a agregarlas.
            } else if (estadoTarjetas.tarjetas.isEmpty() && estadoRecurrentes.recurrentes.isEmpty()) {
                item(key = "agregar-rapido", contentType = "agregar-rapido") {
                    FilaAgregarRapido(onTarjeta = accionesTarjetas.agregar, onPagoFijo = accionesRecurrentes.agregar)
                }
            } else {
                if (SeccionInicio.TARJETAS !in ocultas) item(key = "tarjetas", contentType = "tarjetas") {
                    SeccionTarjetas(
                        estado = estadoTarjetas,
                        onAgregar = accionesTarjetas.agregar,
                        onPagar = accionesTarjetas.pagar,
                        onCapturar = accionesTarjetas.capturar,
                        onVerDetalle = accionesTarjetas.verDetalle,
                    )
                }

                if (SeccionInicio.PAGOS_FIJOS !in ocultas) item(key = "recurrentes", contentType = "recurrentes") {
                    SeccionRecurrentes(
                        estado = estadoRecurrentes,
                        onAgregar = accionesRecurrentes.agregar,
                        onTocar = accionesRecurrentes.tocar,
                        onVerTodos = accionesRecurrentes.verTodos,
                    )
                }
            }

            if (estado.personas.isNotEmpty() && SeccionInicio.PERSONAS !in ocultas) {
                item(key = "personas", contentType = "personas") {
                    SeccionPersonas(estado.personas, fechaDeHoy, accionesPersonas)
                }
            }

            if (estado.dias.isEmpty()) {
                item(key = "vacio", contentType = "vacio") { SinMovimientos() }
            }

            // Solo lo reciente: lo demás está en el historial, por mes.
            items(estado.dias.take(DIAS_EN_INICIO), key = { "dia-${it.fecha}" }, contentType = { "dia" }) { dia ->
                TarjetaDeDia(
                    dia,
                    fechaDeHoy,
                    onTocar = onTocarMovimiento,
                    modifier = Modifier
                        .animateItem(
                            fadeInSpec = tween(200),
                            placementSpec = spring(dampingRatio = 1f, stiffness = 210f, visibilityThreshold = IntOffset.VisibilityThreshold),
                            fadeOutSpec = tween(140),
                        )
                        .padding(horizontal = 20.dp),
                    esperaPildora = true,
                )
            }
            if (estado.dias.isNotEmpty()) {
                item(key = "ver-todos", contentType = "ver-todos") {
                    BotonSecundario(stringResource(R.string.ver_todos_los_movimientos), onVerTodos, Modifier.animateItem().padding(start = 20.dp, top = 16.dp, end = 20.dp))
                }
            }
        }
    }
}

/** Días con movimientos que se ven en Inicio. */
private const val DIAS_EN_INICIO = 3

/**
 * Saldos: el disponible real con su cuenta y el acceso a los próximos 30 días; debajo,
 * separado, el saldo de cada cuenta y la acción de agregar otra.
 */
@Composable
private fun TarjetaSaldos(
    estado: EstadoMovimientos,
    linea: LineaDeTiempo?,
    desgloseMetas: DesgloseDisponibleMetas?,
    onAgregarCuenta: () -> Unit,
    onEditarCuenta: (SaldoCuenta) -> Unit,
    onTransferir: () -> Unit,
    onPrestamo: () -> Unit,
    onVerLineaDeTiempo: () -> Unit,
    onAlternarMontos: () -> Unit,
) {
    val camino = LocalDineroEnCamino.current
    SideEffect { if (linea != null) camino.disponible = linea.disponible }
    var abierto by rememberSaveable { mutableStateOf(false) }
    var diaPrevisto by remember { mutableIntStateOf(0) }
    TarjetaKren(Modifier.fillMaxWidth().padding(start = 20.dp, end = 20.dp, top = 12.dp, bottom = 16.dp).tarjetaCompartida().graphicsLayer { translationY = camino.golpeTarjeta.value }) {
        // Abajo 8: el botón de texto ya trae su aire y a la vista quedan 20, como arriba.
        Column(Modifier.padding(start = 20.dp, end = 20.dp, top = 20.dp, bottom = 8.dp)) {
            if (estado.cuentasDeDinero.isEmpty()) {
                // Sin efectivo ni débito el disponible sería una alarma falsa.
                Text(
                    stringResource(R.string.sin_cuentas_para_disponible),
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            } else if (linea == null) {
                // Solo esta tarjeta espera a la línea de tiempo; la lista de movimientos ya se ve.
                // No se muestra otra cifra mientras tanto, para que la principal no cambie de significado.
                CargandoKren(Modifier.padding(vertical = 8.dp), tamano = 32.dp)
            } else {
                ResumenDisponible(
                    linea,
                    desgloseMetas,
                    onDobleToque = onAlternarMontos,
                    previsto = if (diaPrevisto == 0) null else linea.hoy.plus(diaPrevisto, DateTimeUnit.DAY) to linea.saldoPorDia[diaPrevisto],
                    cifra = Modifier.disponibleCompartido().graphicsLayer { translationY = camino.golpeCifra.value }.onGloballyPositioned { camino.cifra = it },
                )
            }
            val conHorizonte = linea != null && estado.cuentasDeDinero.isNotEmpty()
            AccionTexto(
                stringResource(if (abierto && conHorizonte) R.string.cerrar_30_dias else R.string.ver_proximos_30_dias),
                // Sin cuentas no hay saldo que proyectar: se va directo a la lista de pagos.
                onClick = { if (conHorizonte) abierto = !abierto else onVerLineaDeTiempo() },
                habilitado = linea != null,
            )
            if (linea != null && conHorizonte) {
                Horizonte(linea, abierto, diaPrevisto, onDia = { diaPrevisto = it }, Modifier.padding(vertical = 4.dp))
                AnimatedVisibility(abierto) {
                    AccionTexto(stringResource(R.string.ver_pagos_y_cobros), onVerLineaDeTiempo)
                }
            }
            if (estado.cuentasDeDinero.isNotEmpty()) {
                val etiquetaEditarCuenta = stringResource(R.string.editar_cuenta)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(20.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    estado.cuentasDeDinero.forEach { saldoCuenta ->
                        val (cuenta, saldo) = saldoCuenta
                        key(cuenta.id) {
                            Column(
                                modifier = Modifier
                                    .lugarDeLoCreado(cuenta.id)
                                    .defaultMinSize(minWidth = 48.dp, minHeight = 48.dp)
                                    .clickable(
                                        role = Role.Button,
                                        onClickLabel = etiquetaEditarCuenta,
                                        onClick = { onEditarCuenta(saldoCuenta) },
                                    )
                                    .padding(vertical = 4.dp),
                                verticalArrangement = Arrangement.Center,
                            ) {
                                Text(cuenta.nombre, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                TextoMontoAnimado(monto = saldo, style = MaterialTheme.typography.titleMedium)
                            }
                        }
                    }
                }
            }
            FlowRow(horizontalArrangement = Arrangement.spacedBy(20.dp)) {
                AccionTexto(stringResource(R.string.agregar_cuenta), onAgregarCuenta)
                // Con una sola cuenta no hay a dónde transferir.
                if (estado.cuentasDeDinero.size >= 2) {
                    AccionTexto(stringResource(R.string.transferir), onTransferir)
                }
                // Con alguien ya dado de alta, su sección tiene su propio "Agregar".
                if (estado.personas.isEmpty()) {
                    AccionTexto(stringResource(R.string.personas_titulo), onPrestamo)
                }
            }
        }
    }
}

/** Invitación ligera para empezar: agregar una tarjeta o un pago fijo sin ocupar media pantalla. */
@Composable
private fun FilaAgregarRapido(onTarjeta: () -> Unit, onPagoFijo: () -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 4.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        ChipAgregar(R.string.chip_agregar_tarjeta, R.string.agregar_tarjeta, onTarjeta)
        ChipAgregar(R.string.chip_agregar_pago_fijo, R.string.chip_agregar_pago_fijo_hablado, onPagoFijo)
    }
}

@Composable
private fun ChipAgregar(@StringRes texto: Int, @StringRes hablado: Int, onClick: () -> Unit) {
    val descripcion = stringResource(hablado)
    AssistChip(
        onClick = onClick,
        label = { Text(stringResource(texto)) },
        leadingIcon = { Icon(painterResource(R.drawable.ic_agregar), contentDescription = null, modifier = Modifier.size(AssistChipDefaults.IconSize)) },
        modifier = Modifier.semantics { contentDescription = descripcion },
    )
}
