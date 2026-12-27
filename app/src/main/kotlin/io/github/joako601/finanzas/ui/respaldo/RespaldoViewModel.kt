package io.github.joako601.finanzas.ui.respaldo

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import io.github.joako601.finanzas.KrenApp
import io.github.joako601.finanzas.core.data.respaldo.ErrorRespaldo
import io.github.joako601.finanzas.core.data.respaldo.Respaldo
import io.github.joako601.finanzas.core.data.respaldo.ResumenRespaldo
import io.github.joako601.finanzas.core.data.respaldo.resumenDeRespaldo
import io.github.joako601.finanzas.core.domain.exportacion.ExportacionCsv
import io.github.joako601.finanzas.core.domain.libro.Movimiento
import io.github.joako601.finanzas.ui.hoy
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.datetime.LocalDate

/** Leer y escribir el archivo que el usuario eligió con el selector de Android (URI de contenido). */
interface Archivos {
    suspend fun leer(uri: String): ByteArray
    suspend fun escribir(uri: String, datos: ByteArray)

    /** Borra un archivo que el selector creó pero que quedó vacío o a medias. */
    suspend fun borrar(uri: String)
}

/** Un respaldo que se guardó: cuándo, con cuántos movimientos y cuánto pesa el archivo. */
data class RespaldoHecho(val fecha: LocalDate, val movimientos: Int, val bytes: Int)

/** Lo que Kren recuerda de los respaldos. Los archivos los guarda el usuario. */
interface HistorialRespaldos {
    fun ultimo(): LocalDate?

    /** Del más reciente al más viejo. */
    fun hechos(): List<RespaldoHecho>

    /**
     * El id más alto que ya está en un archivo: lo que tenga uno mayor es nuevo. `null` si no se
     * sabe (el último respaldo se hizo con una versión que no lo anotaba).
     */
    fun marca(): Long?

    fun anotar(hecho: RespaldoHecho, marca: Long)
    fun moverMarca(marca: Long)
}

/** La marca de [HistorialRespaldos] para estos movimientos. Los ids solo crecen, aunque se borre alguno. */
fun marcaDe(movimientos: List<Movimiento>): Long = movimientos.maxOfOrNull { it.id?.valor ?: 0 } ?: 0

/** Qué movimientos lleva el CSV. */
enum class PeriodoCsv {
    MES, ANIO, TODO;

    fun incluye(fecha: LocalDate, hoy: LocalDate): Boolean = when (this) {
        MES -> fecha.year == hoy.year && fecha.month == hoy.month
        ANIO -> fecha.year == hoy.year
        TODO -> true
    }
}

/** Lo que el ViewModel necesita de core:data y del dominio, como funciones para poder probarlo sin Android. */
class OperacionesRespaldo(
    val crear: suspend (contrasena: CharArray) -> ByteArray,
    val restaurar: suspend (sobre: ByteArray, contrasena: CharArray) -> Unit,
    val comprobar: suspend (sobre: ByteArray, contrasena: CharArray) -> ResumenRespaldo,
    val pareceRespaldo: (ByteArray) -> Boolean,
    val csv: suspend (incluye: (LocalDate) -> Boolean) -> String,
    val movimientos: Flow<List<Movimiento>>,
    val resumen: Flow<ResumenRespaldo>,
)

enum class Tarea { CREANDO, EXPORTANDO, LEYENDO, COMPROBANDO, RESTAURANDO }

/** Resultado de la última acción, que la hoja muestra hasta la siguiente. */
enum class Aviso {
    RESPALDO_GUARDADO,
    DATOS_RESTAURADOS,
    CSV_GUARDADO,
    NO_SE_PUDO_ESCRIBIR,
    NO_SE_PUDO_LEER,
    NO_ES_RESPALDO,

    /** Android cerró la app mientras se elegía la carpeta y se perdió la contraseña. */
    RESPALDO_INTERRUMPIDO,
}

enum class ErrorContrasena { CORTA, NO_COINCIDE }

data class EstadoRespaldo(
    val ultimo: LocalDate? = null,
    val hechos: List<RespaldoHecho> = emptyList(),
    val marca: Long? = null,
    val tarea: Tarea? = null,
    val aviso: Aviso? = null,
)

/** Lo que llevaría un respaldo creado ahora, comparado con el último, y el tamaño de cada CSV. */
data class DatosRespaldo(
    val resumen: ResumenRespaldo,
    /** Movimientos que no están en ningún archivo; `null` si no se sabe. */
    val nuevos: Int?,
    val porPeriodo: Map<PeriodoCsv, Int>,
)

data class NuevoRespaldo(
    val contrasena: String = "",
    val confirmacion: String = "",
    val error: ErrorContrasena? = null,
)

/**
 * El archivo ya leído, esperando la contraseña y la confirmación de reemplazar todo. Con
 * [soloComprobar] nada se reemplaza: se abre, se revisa y se dice qué trae.
 */
class PorRestaurar(
    val sobre: ByteArray,
    val soloComprobar: Boolean,
    val contrasena: String = "",
    val error: ErrorRespaldo.Motivo? = null,
    val trabajando: Boolean = false,
) {
    fun copy(contrasena: String = this.contrasena, error: ErrorRespaldo.Motivo? = this.error, trabajando: Boolean = this.trabajando) =
        PorRestaurar(sobre, soloComprobar, contrasena, error, trabajando)
}

/**
 * Respaldo cifrado, restauración y exportación a CSV (D-018). Las URI vienen del selector
 * de archivos de Android: la app no pide permiso de almacenamiento ni de internet.
 */
class RespaldoViewModel(
    private val operaciones: OperacionesRespaldo,
    private val archivos: Archivos,
    private val historial: HistorialRespaldos,
    private val despachadorCalculo: CoroutineDispatcher = Dispatchers.Default,
    private val fechaDeHoy: () -> LocalDate,
) : ViewModel() {

    private val _estado = MutableStateFlow(EstadoRespaldo().conHistorial())
    val estado: StateFlow<EstadoRespaldo> = _estado.asStateFlow()

    private fun EstadoRespaldo.conHistorial() =
        copy(ultimo = historial.ultimo(), hechos = historial.hechos(), marca = historial.marca())

    val datos: StateFlow<DatosRespaldo?> = combine(
        operaciones.movimientos,
        operaciones.resumen,
        _estado.map { it.marca }.distinctUntilChanged(),
    ) { movimientos, resumen, marca ->
        val hoy = fechaDeHoy()
        DatosRespaldo(
            resumen = resumen,
            nuevos = marca?.let { movimientos.count { m -> (m.id?.valor ?: 0) > it } },
            porPeriodo = PeriodoCsv.entries.associateWith { p -> movimientos.count { p.incluye(it.fecha, hoy) } },
        )
    }.flowOn(despachadorCalculo).stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    private val _nuevo = MutableStateFlow<NuevoRespaldo?>(null)
    val nuevo: StateFlow<NuevoRespaldo?> = _nuevo.asStateFlow()

    private val _porRestaurar = MutableStateFlow<PorRestaurar?>(null)
    val porRestaurar: StateFlow<PorRestaurar?> = _porRestaurar.asStateFlow()

    /** Lo que trae el archivo que se acaba de comprobar, hasta que se cierra el diálogo. */
    private val _comprobado = MutableStateFlow<ResumenRespaldo?>(null)
    val comprobado: StateFlow<ResumenRespaldo?> = _comprobado.asStateFlow()

    fun cerrarComprobado() {
        _comprobado.value = null
    }

    /** Quita el aviso del resultado anterior (p. ej. "Movimientos exportados") al cambiar de pantalla. */
    fun limpiarAviso() {
        if (_estado.value.tarea == null) avisar(null)
    }

    fun abrirNuevoRespaldo() {
        _nuevo.value = NuevoRespaldo()
    }

    fun editarNuevo(cambio: NuevoRespaldo.() -> NuevoRespaldo) {
        _nuevo.update { it?.cambio()?.copy(error = null) }
    }

    fun cerrarNuevo() {
        _nuevo.value = null
    }

    /** Antes de abrir el selector de archivos: si es falso, el diálogo ya muestra el error. */
    fun validarNuevo(): Boolean {
        val actual = _nuevo.value ?: return false
        val error = when {
            actual.contrasena.trim().length < MINIMO_CONTRASENA -> ErrorContrasena.CORTA
            actual.contrasena != actual.confirmacion -> ErrorContrasena.NO_COINCIDE
            else -> null
        }
        _nuevo.value = actual.copy(error = error)
        return error == null
    }

    /**
     * [uri] es null si el usuario canceló el selector: el diálogo sigue abierto.
     *
     * El selector ya creó el archivo (vacío) al devolver [uri]. Si no se puede llenar, se
     * borra: un "respaldo" de 0 bytes descubierto meses después sería peor que ninguno.
     */
    fun guardarRespaldo(uri: String?) {
        if (uri == null) return
        val actual = _nuevo.value
        if (actual == null) {
            // Android cerró la app mientras el selector estaba abierto: la contraseña ya no existe.
            viewModelScope.launch {
                borrarSinFallar(uri)
                avisar(Aviso.RESPALDO_INTERRUMPIDO)
            }
            return
        }
        _nuevo.value = null
        trabajar(Tarea.CREANDO, archivo = uri) {
            // Antes de crear: lo que se registre mientras tanto cuenta como nuevo, nunca como guardado sin estarlo.
            val movimientos = operaciones.movimientos.first()
            val clave = actual.contrasena.toCharArray()
            val sobre = try {
                operaciones.crear(clave)
            } finally {
                clave.fill('\u0000')
            }
            archivos.escribir(uri, sobre)
            historial.anotar(RespaldoHecho(fechaDeHoy(), movimientos.size, sobre.size), marcaDe(movimientos))
            _estado.update { it.conHistorial().copy(aviso = Aviso.RESPALDO_GUARDADO) }
        }
    }

    fun exportarCsv(uri: String?, periodo: PeriodoCsv) {
        if (uri == null) return
        trabajar(Tarea.EXPORTANDO, archivo = uri) {
            val bytes = withContext(despachadorCalculo) {
                val hoy = fechaDeHoy()
                operaciones.csv { periodo.incluye(it, hoy) }.encodeToByteArray()
            }
            archivos.escribir(uri, bytes)
            avisar(Aviso.CSV_GUARDADO)
        }
    }

    fun elegirParaRestaurar(uri: String?) = elegir(uri, soloComprobar = false)

    fun elegirParaComprobar(uri: String?) = elegir(uri, soloComprobar = true)

    /** Lee el archivo elegido y, si parece un respaldo, pide la contraseña. */
    private fun elegir(uri: String?, soloComprobar: Boolean) {
        if (uri == null) return
        if (_estado.value.tarea != null) return
        _estado.update { it.copy(tarea = Tarea.LEYENDO, aviso = null) }
        viewModelScope.launch {
            try {
                val sobre = try {
                    archivos.leer(uri)
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    avisar(Aviso.NO_SE_PUDO_LEER)
                    return@launch
                }
                if (operaciones.pareceRespaldo(sobre)) {
                    avisar(null)
                    _porRestaurar.value = PorRestaurar(sobre, soloComprobar)
                } else {
                    avisar(Aviso.NO_ES_RESPALDO)
                }
            } finally {
                _estado.update { it.copy(tarea = null) }
            }
        }
    }

    fun editarRestaurar(contrasena: String) {
        _porRestaurar.update { it?.copy(contrasena = contrasena, error = null) }
    }

    fun cerrarRestaurar() {
        if (_porRestaurar.value?.trabajando != true) _porRestaurar.value = null
    }

    fun confirmarRestaurar() {
        val actual = _porRestaurar.value ?: return
        if (actual.trabajando || _estado.value.tarea != null) return
        _porRestaurar.value = actual.copy(trabajando = true)
        _estado.update { it.copy(tarea = if (actual.soloComprobar) Tarea.COMPROBANDO else Tarea.RESTAURANDO, aviso = null) }
        viewModelScope.launch {
            val clave = actual.contrasena.toCharArray()
            try {
                if (actual.soloComprobar) {
                    _comprobado.value = operaciones.comprobar(actual.sobre, clave)
                    _porRestaurar.value = null
                } else {
                    operaciones.restaurar(actual.sobre, clave)
                    _porRestaurar.value = null
                    _estado.update { it.conHistorial().copy(aviso = Aviso.DATOS_RESTAURADOS) }
                }
            } catch (e: ErrorRespaldo) {
                _porRestaurar.value = actual.copy(error = e.motivo, trabajando = false)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                // Un error inesperado de la base: la transacción se deshizo y no cambió nada.
                _porRestaurar.value = actual.copy(error = ErrorRespaldo.Motivo.BASE_INVALIDA, trabajando = false)
            } finally {
                clave.fill('\u0000')
                _estado.update { it.copy(tarea = null) }
            }
        }
    }

    private fun avisar(aviso: Aviso?) = _estado.update { it.copy(aviso = aviso) }

    private suspend fun borrarSinFallar(uri: String) {
        try {
            archivos.borrar(uri)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            // Si ni borrar se puede, el aviso de error ya le dice al usuario que no sirvió.
        }
    }

    /** Corre [bloque]; si falla (base, cifrado o escritura), borra [archivo] y avisa. */
    private fun trabajar(tarea: Tarea, archivo: String, bloque: suspend () -> Unit) {
        if (_estado.value.tarea != null) return
        _estado.update { it.copy(tarea = tarea, aviso = null) }
        viewModelScope.launch {
            try {
                bloque()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                borrarSinFallar(archivo)
                avisar(Aviso.NO_SE_PUDO_ESCRIBIR)
            } finally {
                _estado.update { it.copy(tarea = null) }
            }
        }
    }

    companion object {
        const val MINIMO_CONTRASENA = 8

        val Fabrica: ViewModelProvider.Factory = viewModelFactory {
            initializer {
                val app = this[ViewModelProvider.AndroidViewModelFactory.APPLICATION_KEY] as KrenApp
                val contenedor = app.contenedor
                RespaldoViewModel(
                    operaciones = OperacionesRespaldo(
                        crear = contenedor.respaldo::crear,
                        restaurar = contenedor::restaurarRespaldo,
                        comprobar = contenedor.respaldo::comprobar,
                        pareceRespaldo = Respaldo::pareceRespaldo,
                        csv = { incluye ->
                            withContext(Dispatchers.Default) {
                                val libro = contenedor.repositorioLibro
                                libro.enTransaccion {
                                    val movimientos = libro.observarMovimientos().first().filter { incluye(it.fecha) }
                                    val cuentas = libro.observarCuentas().first().associateBy { it.id }
                                    ExportacionCsv.generar(movimientos, cuentas)
                                }
                            }
                        },
                        movimientos = contenedor.repositorioLibro.observarMovimientos(),
                        resumen = resumenDeRespaldo(
                            contenedor.repositorioLibro, contenedor.repositorioRecurrentes, contenedor.repositorioMetas,
                        ),
                    ),
                    archivos = ArchivosDelSistema(app.contentResolver),
                    historial = PreferenciasRespaldo(app),
                    fechaDeHoy = ::hoy,
                )
            }
        }
    }
}
