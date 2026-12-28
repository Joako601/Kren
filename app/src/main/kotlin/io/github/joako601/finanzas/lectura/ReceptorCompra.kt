package io.github.joako601.finanzas.lectura

import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import io.github.joako601.finanzas.core.domain.libro.CuentaId
import io.github.joako601.finanzas.recordatorios.enSegundoPlano

/** "Sí, guardar" y "No" en el aviso de una compra. No exportado: solo nuestra PendingIntent lo invoca. */
class ReceptorCompra : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        val id = intent.getLongExtra(ID, 0)
        when (intent.action) {
            GUARDAR -> enSegundoPlano(context, "guardar la compra del aviso") {
                it.avisosDeCompra.guardar(id, CuentaId(intent.getLongExtra(CUENTA, 0)), CuentaId(intent.getLongExtra(CATEGORIA, 0)))
            }
            DESCARTAR -> enSegundoPlano(context, "descartar la compra del aviso") { it.avisosDeCompra.descartar(id) }
        }
    }

    companion object {
        private const val GUARDAR = "io.github.joako601.finanzas.GUARDAR_COMPRA"
        private const val DESCARTAR = "io.github.joako601.finanzas.DESCARTAR_COMPRA"
        private const val ID = "id"
        private const val CUENTA = "cuenta"
        private const val CATEGORIA = "categoria"

        fun guardar(contexto: Context, id: Long, cuenta: CuentaId, categoria: CuentaId): PendingIntent =
            pendiente(contexto, GUARDAR, id) { putExtra(CUENTA, cuenta.valor).putExtra(CATEGORIA, categoria.valor) }

        fun descartar(contexto: Context, id: Long): PendingIntent = pendiente(contexto, DESCARTAR, id) { this }

        private fun pendiente(contexto: Context, accion: String, id: Long, datos: Intent.() -> Intent) = PendingIntent.getBroadcast(
            contexto,
            id.hashCode(),
            Intent(contexto, ReceptorCompra::class.java).setAction(accion).putExtra(ID, id).datos(),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
    }
}
