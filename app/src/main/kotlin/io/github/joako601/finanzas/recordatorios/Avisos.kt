package io.github.joako601.finanzas.recordatorios

import io.github.joako601.finanzas.ui.perfil.PreferenciasPrivacidad
import androidx.annotation.StringRes
import io.github.joako601.finanzas.core.domain.recordatorios.AjustesAviso
import android.app.AlarmManager
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import io.github.joako601.finanzas.MainActivity
import io.github.joako601.finanzas.R
import io.github.joako601.finanzas.core.domain.recordatorios.Recordatorio
import io.github.joako601.finanzas.core.domain.recordatorios.TipoRecordatorio
import io.github.joako601.finanzas.ui.formatoCorto
import io.github.joako601.finanzas.ui.hoy
import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.daysUntil
import kotlinx.datetime.plus

/**
 * Construye y publica las notificaciones de recordatorio.
 *
 * Privacidad: los montos y nombres de tarjeta solo se ven con el teléfono desbloqueado.
 * En la pantalla de bloqueo aparece una versión pública sin datos ("Tienes un
 * recordatorio de pago"), porque un teléfono prestado o a la vista de otros está en
 * el alcance del modelo de amenazas.
 */
class Avisos(private val context: Context) : SalidaDeAvisos {

    private val notificaciones = context.getSystemService(NotificationManager::class.java)

    /** Crea el canal; Android lo ignora si ya existe, así que se puede llamar siempre. */
    fun crearCanal() {
        notificaciones.createNotificationChannel(
            NotificationChannel(
                CANAL,
                context.getString(R.string.canal_recordatorios),
                NotificationManager.IMPORTANCE_DEFAULT,
            ).apply { description = context.getString(R.string.canal_recordatorios_descripcion) },
        )
    }

    override fun puedeMostrar(): Boolean = notificacionesActivas(context)

    override fun mostrar(recordatorio: Recordatorio) {
        crearCanal()
        val nombre = recordatorio.nombre
        val referencia = recordatorio.fechaReferencia
        // Se calcula contra la fecha real de entrega (no la programada) para no decir "Mañana" si llegó al día siguiente.
        val diasHastaReferencia = hoy().daysUntil(referencia)
        // Llegó después de su fecha (p. ej. pasó la medianoche): "Hoy pagas" sería falso y ya no sirve.
        if (diasHastaReferencia < 0 && recordatorio.tipo != TipoRecordatorio.CAPTURAR_ESTADO) return
        // Sin monto si así se eligió en Privacidad o si el aviso no lleva.
        val monto = recordatorio.monto?.formatear()?.takeIf { PreferenciasPrivacidad(context).montosEnAvisos }
        val (titulo, texto) = when (recordatorio.tipo) {
            TipoRecordatorio.ANTES_DEL_CORTE -> Pair(
                if (diasHastaReferencia <= 0) {
                    context.getString(R.string.aviso_corte_titulo_hoy, nombre)
                } else {
                    context.getString(R.string.aviso_corte_titulo, nombre)
                },
                context.getString(R.string.aviso_corte_texto, referencia.plus(1, DateTimeUnit.DAY).formatoCorto()),
            )
            TipoRecordatorio.CAPTURAR_ESTADO -> Pair(
                context.getString(R.string.aviso_capturar_titulo, nombre),
                context.getString(R.string.aviso_capturar_texto, referencia.formatoCorto()),
            )
            TipoRecordatorio.PAGO_PROXIMO -> Pair(
                if (monto != null) {
                    context.getString(R.string.aviso_pago_titulo, monto, nombre, referencia.formatoCorto())
                } else {
                    context.getString(R.string.aviso_pago_titulo_sin_monto, nombre, referencia.formatoCorto())
                },
                if (diasHastaReferencia <= 0) {
                    context.getString(R.string.aviso_pago_texto_hoy)
                } else {
                    context.resources.getQuantityString(
                        R.plurals.aviso_pago_texto,
                        diasHastaReferencia,
                        diasHastaReferencia,
                    )
                },
            )
            TipoRecordatorio.PAGO_RECURRENTE -> Pair(
                if (diasHastaReferencia <= 0) {
                    context.getString(R.string.aviso_recurrente_titulo_hoy, nombre)
                } else {
                    context.getString(R.string.aviso_recurrente_titulo, nombre)
                },
                if (monto != null) {
                    context.getString(R.string.aviso_recurrente_texto, monto)
                } else {
                    context.getString(R.string.aviso_recurrente_texto_sin_monto)
                },
            )
            TipoRecordatorio.RESPALDO -> Pair(
                context.getString(R.string.aviso_respaldo_titulo),
                context.getString(R.string.aviso_respaldo_texto),
            )
            TipoRecordatorio.REGISTRAR_DIA -> Pair(
                context.getString(R.string.aviso_dia_titulo),
                context.getString(R.string.aviso_dia_texto),
            )
        }
        val publico = if (recordatorio.tipo in AjustesAviso.APAGADOS_AL_INICIO) R.string.aviso_publico_kren else R.string.aviso_publico
        // El id sale de la clave: si por alguna razón se publica dos veces, se reemplaza.
        publicar(CANAL, recordatorio.clave.hashCode(), titulo, texto, publico, Notification.CATEGORY_REMINDER)
    }

    /** Aviso de prueba por el canal real, para ver si llega y cómo suena. No se anota como entregado. */
    fun probar() {
        crearCanal()
        publicar(
            CANAL,
            ID_PRUEBA,
            context.getString(R.string.aviso_prueba_titulo),
            context.getString(R.string.aviso_prueba_texto),
            R.string.aviso_publico_kren,
            Notification.CATEGORY_REMINDER,
        )
    }

    /** [publico] es lo único que se lee con el teléfono bloqueado. */
    private fun publicar(canal: String, id: Int, titulo: String, texto: String, @StringRes publico: Int, categoria: String) {
        val abrirApp = PendingIntent.getActivity(
            context,
            0,
            Intent(context, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP),
            PendingIntent.FLAG_IMMUTABLE,
        )
        val publica = Notification.Builder(context, canal)
            .setSmallIcon(R.drawable.ic_cat_tarjeta)
            .setContentTitle(context.getString(publico))
            .build()

        val notificacion = Notification.Builder(context, canal)
            .setSmallIcon(R.drawable.ic_cat_tarjeta)
            .setContentTitle(titulo)
            .setContentText(texto)
            .setStyle(Notification.BigTextStyle().bigText(texto))
            .setContentIntent(abrirApp)
            .setAutoCancel(true)
            .setCategory(categoria)
            .setVisibility(Notification.VISIBILITY_PRIVATE)
            .setPublicVersion(publica)
            .build()

        notificaciones.notify(id, notificacion)
    }

    override fun programarAlarma(momentoMillis: Long?) {
        val alarmas = context.getSystemService(AlarmManager::class.java)
        val disparo = PendingIntent.getBroadcast(
            context,
            0,
            Intent(context, ReceptorAlarma::class.java),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        if (momentoMillis == null) {
            alarmas.cancel(disparo)
        } else {
            alarmas.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, momentoMillis, disparo)
        }
    }

    /**
     * Alerta de tipo de cambio de Mercado, en su propio canal para que se pueda silenciar aparte.
     * Mismo criterio de privacidad: en la pantalla de bloqueo no aparecen moneda ni tasa.
     */
    fun mostrarAlertaCambio(id: String, titulo: String, texto: String) {
        notificaciones.createNotificationChannel(
            NotificationChannel(
                CANAL_MERCADO,
                context.getString(R.string.canal_alertas_cambio),
                NotificationManager.IMPORTANCE_DEFAULT,
            ).apply { description = context.getString(R.string.canal_alertas_cambio_descripcion) },
        )
        publicar(CANAL_MERCADO, "alerta_cambio:$id".hashCode(), titulo, texto, R.string.aviso_publico_mercado, Notification.CATEGORY_STATUS)
    }

    companion object {
        private const val ID_PRUEBA = 1
        const val CANAL = "recordatorios_pagos"
        const val CANAL_MERCADO = "alertas_tipo_cambio"
    }
}
