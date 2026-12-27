package io.github.joako601.finanzas.ui.respaldo

import io.github.joako601.finanzas.ArchivosPreferencias
import android.content.ContentResolver
import android.content.Context
import android.provider.DocumentsContract
import androidx.core.content.edit
import androidx.core.net.toUri
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.datetime.LocalDate
import java.io.FileNotFoundException
import java.io.IOException

/** Lee y escribe por medio del selector de archivos (Storage Access Framework). */
class ArchivosDelSistema(private val resolver: ContentResolver) : Archivos {

    override suspend fun leer(uri: String): ByteArray = withContext(Dispatchers.IO) {
        val entrada = resolver.openInputStream(uri.toUri()) ?: throw IOException("Sin acceso a $uri")
        entrada.use {
            // Un respaldo pesa kilobytes; un archivo enorme (un video elegido por error) no se carga entero.
            val datos = it.readNBytesCompat(MAXIMO_BYTES + 1)
            if (datos.size > MAXIMO_BYTES) throw IOException("Archivo demasiado grande")
            datos
        }
    }

    override suspend fun escribir(uri: String, datos: ByteArray): Unit = withContext(Dispatchers.IO) {
        val destino = uri.toUri()
        // "wt" vacía el archivo antes de escribir; algunos proveedores solo aceptan "w".
        val salida = try {
            resolver.openOutputStream(destino, "wt")
        } catch (e: FileNotFoundException) {
            resolver.openOutputStream(destino, "w")
        } catch (e: IllegalArgumentException) {
            resolver.openOutputStream(destino, "w")
        } ?: throw IOException("Sin acceso a $uri")
        salida.use { it.write(datos) }
    }

    override suspend fun borrar(uri: String): Unit = withContext(Dispatchers.IO) {
        DocumentsContract.deleteDocument(resolver, uri.toUri())
    }

    private companion object {
        const val MAXIMO_BYTES = 50 * 1024 * 1024
    }
}

/** InputStream.readNBytes llega hasta Android 13; el mínimo de la app es Android 8. */
private fun java.io.InputStream.readNBytesCompat(limite: Int): ByteArray {
    val salida = java.io.ByteArrayOutputStream()
    val bufer = ByteArray(64 * 1024)
    while (salida.size() < limite) {
        val leidos = read(bufer, 0, minOf(bufer.size, limite - salida.size()))
        if (leidos < 0) break
        salida.write(bufer, 0, leidos)
    }
    return salida.toByteArray()
}

/**
 * Los últimos respaldos, en las preferencias privadas de la app: fechas, conteos y tamaños,
 * ningún monto ni nombre.
 */
class PreferenciasRespaldo(context: Context) : HistorialRespaldos {
    private val preferencias = context.getSharedPreferences(ArchivosPreferencias.RESPALDO, Context.MODE_PRIVATE)

    override fun ultimo(): LocalDate? =
        preferencias.getLong(ULTIMO_DIA, Long.MIN_VALUE).takeIf { it != Long.MIN_VALUE }?.let { LocalDate.fromEpochDays(it.toInt()) }

    override fun hechos(): List<RespaldoHecho> = leerHechos(preferencias.getString(HECHOS, null).orEmpty())

    override fun marca(): Long? = preferencias.getLong(MARCA, -1).takeIf { it >= 0 }

    override fun anotar(hecho: RespaldoHecho, marca: Long) = preferencias.edit {
        putLong(ULTIMO_DIA, hecho.fecha.toEpochDays())
        putString(HECHOS, escribirHechos(listOf(hecho) + hechos()))
        putLong(MARCA, marca)
    }

    override fun moverMarca(marca: Long) = preferencias.edit { putLong(MARCA, marca) }

    private companion object {
        const val ULTIMO_DIA = "ultimo_dia"
        const val HECHOS = "hechos"
        const val MARCA = "ultimo_id"
    }
}

private const val MAXIMO_HECHOS = 5

/** Uno por renglón: "día,movimientos,bytes". Solo los más recientes. */
internal fun escribirHechos(hechos: List<RespaldoHecho>): String =
    hechos.take(MAXIMO_HECHOS).joinToString("\n") { "${it.fecha.toEpochDays()},${it.movimientos},${it.bytes}" }

/** Un renglón que no se entienda se omite: es historia para mostrar, no debe impedir abrir Perfil. */
internal fun leerHechos(texto: String): List<RespaldoHecho> = texto.lines().mapNotNull { renglon ->
    val partes = renglon.split(",").mapNotNull(String::toIntOrNull)
    if (partes.size == 3) RespaldoHecho(LocalDate.fromEpochDays(partes[0]), partes[1], partes[2]) else null
}
