package io.github.joako601.finanzas.recordatorios

import kotlinx.datetime.LocalDate
import android.app.NotificationManager
import android.content.Context
import io.github.joako601.finanzas.core.domain.libro.RepositorioLibro
import io.github.joako601.finanzas.core.domain.metas.AnalizadorTopes
import io.github.joako601.finanzas.core.domain.metas.TopeCategoria
import io.github.joako601.finanzas.core.domain.recordatorios.AjustesAviso
import io.github.joako601.finanzas.core.domain.recordatorios.PlanRecordatorios
import io.github.joako601.finanzas.core.domain.recordatorios.Recordatorio
import io.github.joako601.finanzas.core.domain.tarjetas.CalendarioBancario
import io.github.joako601.finanzas.core.domain.recordatorios.RepositorioRecordatorios
import io.github.joako601.finanzas.core.domain.recurrentes.RepositorioRecurrentes
import io.github.joako601.finanzas.core.domain.tarjetas.RepositorioTarjetas
import io.github.joako601.finanzas.core.domain.tarjetas.pagosATarjetas
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.toJavaLocalDateTime
import kotlinx.datetime.toKotlinLocalDateTime
import java.time.ZoneId
import java.time.ZonedDateTime

/** Lo que el [Programador] le pide a Android: mostrar un aviso y despertar para el siguiente. */
interface SalidaDeAvisos {
    fun puedeMostrar(): Boolean

    fun mostrar(recordatorio: Recordatorio)

    /** Una sola alarma para toda la app, siempre la del siguiente aviso; `null` la quita. */
    fun programarAlarma(momentoMillis: Long?)
}

/**
 * Corazón de los recordatorios. Cada ejecución:
 * 1. recalcula el plan con los datos actuales (si ya pagaste, el aviso de pago no existe);
 * 2. programa UNA alarma para el siguiente aviso;
 * 3. muestra los avisos vencidos que no se han entregado y registra la entrega con su
 *    hora programada y su hora real (para medir el retraso).
 *
 * Se ejecuta al abrir la app, cuando cambian los datos, cuando suena la alarma, al
 * reiniciar el teléfono, al cambiar la hora o la zona horaria y al actualizar la app.
 * Es idempotente: ejecutarla de más no duplica avisos (la clave lo impide).
 *
 * Por qué AlarmManager y no WorkManager (D-015): WorkManager trae su propia base de datos
 * y agrega permisos al manifiesto (estado de red, servicio en primer plano) que la guardia
 * rechaza; para "despertar a tal hora y mostrar un aviso" basta la alarma del sistema.
 *
 * Alarma INEXACTA (setAndAllowWhileIdle): el sistema puede retrasarla unos minutos para
 * ahorrar batería, incluso en reposo profundo. Las alarmas exactas exigen un permiso
 * especial que Android 14+ niega por defecto; solo se pedirá si la medición lo justifica.
 */
class Programador(
    private val libro: RepositorioLibro,
    private val tarjetas: RepositorioTarjetas,
    private val recurrentes: RepositorioRecurrentes,
    private val recordatorios: RepositorioRecordatorios,
    private val avisos: SalidaDeAvisos,
    /** Se leen en cada ejecución: el usuario los cambia en Perfil. */
    private val ajustes: () -> AjustesAviso,
    private val ultimoRespaldo: () -> LocalDate? = { null },
    /** Días inhábiles con la elección del usuario (S14); sin datos de Mercado, NINGUNO. */
    private val calendario: () -> CalendarioBancario = { CalendarioBancario.NINGUNO },
    private val topes: Flow<List<TopeCategoria>> = flowOf(emptyList()),
    /** Con la zona del momento: puede cambiar con la app abierta. */
    private val reloj: () -> ZonedDateTime = ZonedDateTime::now,
) {
    private val candado = Mutex()

    suspend fun ejecutar() = candado.withLock {
        val ahora = reloj()
        val fechaYHora = ahora.toLocalDateTime().toKotlinLocalDateTime()
        val entregados = recordatorios.clavesEntregadas()
        val seleccion = PlanRecordatorios.seleccionar(plan(fechaYHora.date, entregados), fechaYHora, entregados)

        // Antes de mostrar: si guardar una entrega falla, el siguiente aviso ya tiene su alarma.
        avisos.programarAlarma(seleccion.siguiente?.momento?.enMillis(ahora.zone))

        // Sin permiso de notificaciones no se marca nada como entregado: cuando el
        // usuario lo conceda, los avisos del día todavía se mostrarán.
        if (avisos.puedeMostrar()) {
            for (recordatorio in seleccion.mostrarAhora) {
                avisos.mostrar(recordatorio)
                recordatorios.registrarEntrega(
                    clave = recordatorio.clave,
                    tipo = recordatorio.tipo,
                    programadoMillis = recordatorio.momento.enMillis(ahora.zone),
                    entregadoMillis = reloj().toInstant().toEpochMilli(),
                )
            }
        }
    }

    /** Los siguientes avisos, del mismo plan que se envía: Perfil no puede anunciar algo que no llegará. */
    suspend fun proximos(cuantos: Int): List<Recordatorio> {
        val ahora = reloj().toLocalDateTime().toKotlinLocalDateTime()
        val entregados = recordatorios.clavesEntregadas()
        return plan(ahora.date, entregados).filter { it.momento > ahora && it.clave !in entregados }.take(cuantos)
    }

    private suspend fun plan(hoy: LocalDate, entregados: Set<String>): List<Recordatorio> {
        val cuentas = libro.observarCuentas().first().associateBy { it.id }
        val movimientos = libro.observarMovimientos().first()
        return PlanRecordatorios.calcular(
            tarjetas = tarjetas.observarTarjetas().first(),
            estados = tarjetas.observarEstadosDeCuenta().first(),
            pagos = pagosATarjetas(movimientos, cuentas),
            hoy = hoy,
            recurrentes = recurrentes.observarRecurrentes().first(),
            saldos = libro.observarSaldos().first(),
            ajustes = ajustes(),
            calendario = calendario(),
            ultimoRespaldo = ultimoRespaldo(),
            diasConRegistro = movimientos.mapTo(mutableSetOf()) { it.fecha },
            entregados = entregados,
            topes = AnalizadorTopes.analizar(topes.first(), cuentas.values.toList(), movimientos, hoy).topes,
        )
    }
}

private fun LocalDateTime.enMillis(zona: ZoneId): Long = toJavaLocalDateTime().atZone(zona).toInstant().toEpochMilli()

/**
 * Verdadero solo si las notificaciones de la app están habilitadas Y el canal de recordatorios
 * no fue silenciado por el usuario (`IMPORTANCE_NONE`).
 */
fun notificacionesActivas(context: Context): Boolean {
    val notificaciones = context.getSystemService(NotificationManager::class.java)
    if (!notificaciones.areNotificationsEnabled()) return false
    val canal = notificaciones.getNotificationChannel(Avisos.CANAL)
    return canal == null || canal.importance != NotificationManager.IMPORTANCE_NONE
}

/** Verdadero cuando la app tiene permiso de notificaciones pero el canal de recordatorios fue desactivado. */
fun canalAvisosSilenciado(context: Context): Boolean {
    val notificaciones = context.getSystemService(NotificationManager::class.java)
    if (!notificaciones.areNotificationsEnabled()) return false
    val canal = notificaciones.getNotificationChannel(Avisos.CANAL)
    return canal != null && canal.importance == NotificationManager.IMPORTANCE_NONE
}
