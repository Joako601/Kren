package io.github.joako601.finanzas.widget

import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import androidx.core.content.pm.ShortcutInfoCompat
import androidx.core.content.pm.ShortcutManagerCompat
import androidx.core.graphics.drawable.IconCompat
import io.github.joako601.finanzas.MainActivity
import io.github.joako601.finanzas.R
import kotlinx.coroutines.flow.MutableStateFlow
import io.github.joako601.finanzas.core.voz.R as RVoz

/** Lo que se pidió desde fuera de la app; [id] es la tarjeta, el pago fijo o la compra que hay que abrir. */
internal data class Pedido(val accion: String, val id: Long? = null)

/**
 * Entradas directas desde los widgets, los atajos del ícono y los avisos (D-034, D-046). El intento
 * lleva la acción y, a lo más, un id: si otra app lo manda, lo único que logra es abrir una hoja que
 * el usuario todavía tiene que guardar. Nunca lleva montos ni nombres.
 */
internal object Accesos {
    const val REGISTRAR = "io.github.joako601.finanzas.REGISTRAR"
    const val DICTAR = "io.github.joako601.finanzas.DICTAR"
    const val FOTO = "io.github.joako601.finanzas.FOTO"
    const val PROXIMOS = "io.github.joako601.finanzas.PROXIMOS"
    const val PAGAR_TARJETA = "io.github.joako601.finanzas.PAGAR_TARJETA"
    const val VER_TARJETA = "io.github.joako601.finanzas.VER_TARJETA"
    const val REGISTRAR_FIJO = "io.github.joako601.finanzas.REGISTRAR_FIJO"
    const val REVISAR_COMPRA = "io.github.joako601.finanzas.REVISAR_COMPRA"

    private val ACCIONES = setOf(REGISTRAR, DICTAR, FOTO, PROXIMOS, PAGAR_TARJETA, VER_TARJETA, REGISTRAR_FIJO, REVISAR_COMPRA)
    private const val ID = "id"
    private const val AVISO = "aviso"

    /** Lo pedido desde fuera; espera aquí hasta que la app se desbloquea y muestra Inicio. */
    val pedido = MutableStateFlow<Pedido?>(null)

    fun recibir(contexto: Context, intento: Intent) {
        // Volver desde Recientes repite el intento original: ese ya se atendió.
        if (intento.flags and Intent.FLAG_ACTIVITY_LAUNCHED_FROM_HISTORY != 0) return
        val accion = intento.action?.takeIf { it in ACCIONES } ?: return
        pedido.value = Pedido(accion, intento.getLongExtra(ID, 0).takeIf { it != 0L })
        // Tocar un botón de un aviso no lo quita, a diferencia de tocar el aviso.
        intento.getIntExtra(AVISO, 0).takeIf { it != 0 }?.let { contexto.getSystemService(NotificationManager::class.java).cancel(it) }
    }

    /** Abre Kren en [accion]. [aviso] es la notificación que se quita al llegar. */
    fun alAbrir(contexto: Context, accion: String = Intent.ACTION_MAIN, id: Long? = null, aviso: Int = 0): PendingIntent = PendingIntent.getActivity(
        contexto,
        // Los extras no distinguen un PendingIntent de otro: sin esto, dos tarjetas abrirían la misma.
        31 * id.hashCode() + aviso,
        intento(contexto, accion).putExtra(ID, id ?: 0L).putExtra(AVISO, aviso),
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
    )

    private fun intento(contexto: Context, accion: String): Intent = Intent(contexto, MainActivity::class.java)
        .setAction(accion)
        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)

    /** Por código y no en XML: ahí el paquete va fijo y aquí cambia entre debug y release. */
    fun publicarAtajos(contexto: Context) {
        fun atajo(accion: String, texto: Int, icono: Int) = ShortcutInfoCompat.Builder(contexto, accion)
            .setShortLabel(contexto.getString(texto))
            .setIcon(IconCompat.createWithResource(contexto, icono))
            .setIntent(intento(contexto, accion))
            .build()
        ShortcutManagerCompat.setDynamicShortcuts(
            contexto,
            listOf(
                atajo(REGISTRAR, R.string.acceso_registrar, R.drawable.ic_agregar),
                atajo(DICTAR, R.string.acceso_dictar, RVoz.drawable.ic_microfono),
                atajo(FOTO, R.string.acceso_foto, R.drawable.ic_camara),
                atajo(PROXIMOS, R.string.proximos_30_dias, R.drawable.ic_calendario),
            ),
        )
    }
}
