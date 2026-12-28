package io.github.joako601.finanzas.recordatorios

import io.github.joako601.finanzas.ui.perfil.PreferenciasPrivacidad
import androidx.annotation.StringRes
import android.app.AlarmManager
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.graphics.drawable.Icon
import android.os.Build
import io.github.joako601.finanzas.R
import io.github.joako601.finanzas.core.domain.dinero.Dinero
import io.github.joako601.finanzas.core.domain.libro.ClaseRegistro
import io.github.joako601.finanzas.core.domain.recordatorios.Recordatorio
import io.github.joako601.finanzas.core.domain.recordatorios.TipoRecordatorio
import io.github.joako601.finanzas.lectura.ReceptorCompra
import io.github.joako601.finanzas.lectura.SalidaDeCompras
import io.github.joako601.finanzas.lectura.SugerenciaDeCompra
import io.github.joako601.finanzas.ui.formatoCorto
import io.github.joako601.finanzas.ui.hoy
import io.github.joako601.finanzas.widget.Accesos
import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.daysUntil
import kotlinx.datetime.plus

/**
 * Construye y publica las notificaciones de recordatorio.
 *
 * Privacidad: los montos y nombres de tarjeta solo se ven con el teléfono desbloqueado.
 * En la pantalla de bloqueo aparece una versión pública sin datos ("Tienes un
 * pago mañana"), porque un teléfono prestado o a la vista de otros está en
 * el alcance del modelo de amenazas.
 */
class Avisos(private val context: Context) : SalidaDeAvisos, SalidaDeCompras {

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
        if (diasHastaReferencia < 0 && recordatorio.tipo !in SIRVEN_DESPUES) return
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
                tituloDePago(nombre, diasHastaReferencia),
                if (monto != null) context.getString(R.string.aviso_pago_texto, monto) else context.getString(R.string.aviso_pago_texto_sin_monto),
            )
            TipoRecordatorio.PAGO_RECURRENTE -> Pair(
                tituloDePago(nombre, diasHastaReferencia),
                if (monto != null) {
                    context.getString(R.string.aviso_recurrente_texto, monto)
                } else {
                    context.getString(R.string.aviso_recurrente_texto_sin_monto)
                },
            )
            TipoRecordatorio.INGRESO_ESPERADO -> Pair(
                context.getString(R.string.aviso_ingreso_titulo, nombre),
                if (monto != null) context.getString(R.string.aviso_ingreso_texto, monto) else context.getString(R.string.aviso_ingreso_texto_sin_monto),
            )
            TipoRecordatorio.TOPE_POR_AGOTARSE -> Pair(
                context.getString(R.string.aviso_tope_titulo, nombre, recordatorio.porcentaje),
                textoDeTope(recordatorio.monto, diasHastaReferencia + 1),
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
        val publico = when (recordatorio.tipo) {
            TipoRecordatorio.PAGO_PROXIMO, TipoRecordatorio.PAGO_RECURRENTE -> when (diasHastaReferencia) {
                0 -> R.string.aviso_publico_hoy
                1 -> R.string.aviso_publico_manana
                else -> R.string.aviso_publico
            }
            TipoRecordatorio.ANTES_DEL_CORTE, TipoRecordatorio.CAPTURAR_ESTADO -> R.string.aviso_publico
            else -> R.string.aviso_publico_kren
        }
        // El id sale de la clave: si por alguna razón se publica dos veces, se reemplaza.
        val id = recordatorio.clave.hashCode()
        publicar(CANAL, id, titulo, texto, publico, Notification.CATEGORY_REMINDER, acciones(recordatorio, id))
    }

    private fun tituloDePago(nombre: String, dias: Int): String = when (dias) {
        0 -> context.getString(R.string.aviso_se_paga_hoy, nombre)
        1 -> context.getString(R.string.aviso_se_paga_manana, nombre)
        else -> context.resources.getQuantityString(R.plurals.aviso_se_paga_dias, dias, dias, nombre)
    }

    /** [monto] es lo que queda del tope, negativo si se pasó; [dias] los que faltan del mes con hoy. */
    private fun textoDeTope(monto: Dinero?, dias: Int): String = when {
        monto == null || !PreferenciasPrivacidad(context).montosEnAvisos -> context.getString(R.string.aviso_tope_sin_monto)
        monto.esNegativo -> context.getString(R.string.aviso_tope_pasado, monto.absoluto().formatear())
        else -> context.resources.getQuantityString(R.plurals.aviso_tope_queda, dias, dias, monto.formatear())
    }

    /**
     * Ninguna registra nada por sí sola: abren Kren con la hoja lista, porque falta confirmar de qué
     * cuenta sale el dinero.
     */
    private fun acciones(recordatorio: Recordatorio, aviso: Int): List<Notification.Action> {
        fun abrir(@StringRes texto: Int, accion: String) = accion(texto, Accesos.alAbrir(context, accion, recordatorio.origen, aviso))
        return when (recordatorio.tipo) {
            TipoRecordatorio.PAGO_PROXIMO -> listOf(abrir(R.string.aviso_ya_pague, Accesos.PAGAR_TARJETA), abrir(R.string.aviso_ver, Accesos.VER_TARJETA))
            TipoRecordatorio.PAGO_RECURRENTE -> listOf(abrir(R.string.aviso_ya_pague, Accesos.REGISTRAR_FIJO))
            TipoRecordatorio.INGRESO_ESPERADO -> listOf(abrir(R.string.aviso_ya_llego, Accesos.REGISTRAR_FIJO))
            else -> emptyList()
        }
    }

    private fun accion(@StringRes texto: Int, alTocar: PendingIntent, sinDesbloquear: Boolean = true): Notification.Action =
        Notification.Action.Builder(Icon.createWithResource(context, R.drawable.ic_aviso_kren), context.getString(texto), alTocar)
            .apply { if (!sinDesbloquear && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) setAuthenticationRequired(true) }
            .build()

    override fun preguntarCompra(sugerencia: SugerenciaDeCompra) {
        val (pendiente, cuenta, categoria, fijo) = sugerencia
        val aviso = pendiente.aviso
        val esGasto = aviso.clase == ClaseRegistro.GASTO
        val monto = aviso.monto.formatear().takeIf { PreferenciasPrivacidad(context).montosEnAvisos }
        val titulo = when {
            !esGasto -> context.getString(R.string.compra_titulo_ingreso)
            aviso.detalle != null -> context.getString(R.string.compra_titulo, aviso.detalle)
            else -> context.getString(R.string.compra_titulo_sin_comercio)
        }
        val texto = listOfNotNull(
            when {
                monto != null && cuenta != null -> context.getString(if (esGasto) R.string.compra_con else R.string.compra_en, monto, cuenta.nombre)
                monto != null -> context.getString(R.string.compra_monto, monto)
                cuenta != null -> context.getString(R.string.compra_cuenta, cuenta.nombre)
                else -> null
            },
            when {
                fijo != null -> context.getString(if (esGasto) R.string.avisos_bancos_es_pago else R.string.avisos_bancos_es_cobro, fijo.nombre)
                categoria != null -> context.getString(R.string.compra_categoria, categoria.nombre)
                else -> context.getString(R.string.compra_falta)
            },
        ).joinToString(" ")
        val guardar = if (sugerencia.sePuedeGuardar && cuenta != null && categoria != null) {
            // Guardar mueve dinero en el libro: con el teléfono bloqueado, primero la huella.
            accion(R.string.compra_guardar, ReceptorCompra.guardar(context, pendiente.id, cuenta.id, categoria.id), sinDesbloquear = false)
        } else {
            accion(R.string.compra_revisar, revisar(pendiente.id))
        }
        publicarCompra(pendiente.id, titulo, texto, listOf(guardar, accion(R.string.compra_no, ReceptorCompra.descartar(context, pendiente.id), sinDesbloquear = false)))
    }

    override fun compraSinGuardar(id: Long) = publicarCompra(
        id, context.getString(R.string.compra_error_titulo), context.getString(R.string.compra_error_texto), listOf(accion(R.string.compra_revisar, revisar(id))),
    )

    override fun quitarCompra(id: Long) = notificaciones.cancel(idDeCompra(id))

    private fun idDeCompra(id: Long) = "compra:$id".hashCode()

    private fun revisar(id: Long) = Accesos.alAbrir(context, Accesos.REVISAR_COMPRA, id, idDeCompra(id))

    /** En su propio canal, para poder callarlo sin perder los recordatorios. */
    private fun publicarCompra(id: Long, titulo: String, texto: String, acciones: List<Notification.Action>) {
        notificaciones.createNotificationChannel(
            NotificationChannel(CANAL_COMPRAS, context.getString(R.string.canal_compras), NotificationManager.IMPORTANCE_DEFAULT)
                .apply { description = context.getString(R.string.canal_compras_descripcion) },
        )
        publicar(CANAL_COMPRAS, idDeCompra(id), titulo, texto, R.string.compra_publico, Notification.CATEGORY_STATUS, acciones, alTocar = revisar(id))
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
    private fun publicar(
        canal: String,
        id: Int,
        titulo: String,
        texto: String,
        @StringRes publico: Int,
        categoria: String,
        acciones: List<Notification.Action> = emptyList(),
        alTocar: PendingIntent = Accesos.alAbrir(context),
    ) {
        val publica = Notification.Builder(context, canal)
            .setSmallIcon(R.drawable.ic_aviso_kren)
            .setColor(context.getColor(R.color.widget_tinta))
            .setContentTitle(context.getString(publico))
            .build()

        val notificacion = Notification.Builder(context, canal)
            .setSmallIcon(R.drawable.ic_aviso_kren)
            .setColor(context.getColor(R.color.widget_tinta))
            .setContentTitle(titulo)
            .setContentText(texto)
            .setStyle(Notification.BigTextStyle().bigText(texto))
            .setContentIntent(alTocar)
            .apply { acciones.forEach(::addAction) }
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
        const val CANAL_COMPRAS = "compras_por_confirmar"

        /** Los que todavía sirven al día siguiente de su fecha. */
        private val SIRVEN_DESPUES = setOf(TipoRecordatorio.CAPTURAR_ESTADO, TipoRecordatorio.INGRESO_ESPERADO)
    }
}
