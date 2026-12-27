package io.github.joako601.finanzas.ui.perfil

import io.github.joako601.finanzas.ArchivosPreferencias
import android.content.Context
import androidx.core.content.edit
import io.github.joako601.finanzas.core.domain.recordatorios.AjustesAviso
import io.github.joako601.finanzas.core.domain.recordatorios.HorasAviso
import io.github.joako601.finanzas.core.domain.recordatorios.TipoRecordatorio
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.datetime.LocalTime

/** Tema de la app: el del sistema o uno fijo (Perfil → Apariencia). */
enum class ModoTema { SISTEMA, CLARO, OSCURO }

/** Lo que se puede esconder de Inicio (Perfil → Apariencia). No cambia ningún cálculo ni aviso. */
enum class SeccionInicio { TARJETAS, PAGOS_FIJOS, PERSONAS }

/** Horas que se ofrecen en Perfil → Recordatorios: pocas opciones claras en lugar de un reloj. */
val HORAS_DIA = listOf(7, 8, 9, 10, 12)
val HORAS_NOCHE = listOf(18, 19, 20, 21, 22)

/** Desde cuántos días antes se avisa del pago de una tarjeta: 5 es "5, 3 y 1". */
val DIAS_ANTES_DE_PAGAR = listOf(5, 3, 1)

/**
 * Apariencia, secciones de Inicio y ajustes de los avisos, en las preferencias privadas de la app. Solo ajustes:
 * ningún monto ni nombre. Los de avisos van en el archivo de avisos para que "Borrar datos"
 * los reinicie con lo demás; el tema se conserva.
 */
class PreferenciasApp(context: Context) {
    private val apariencia = context.getSharedPreferences(ArchivosPreferencias.APARIENCIA, Context.MODE_PRIVATE)
    private val inicio = context.getSharedPreferences(ArchivosPreferencias.INICIO, Context.MODE_PRIVATE)
    private val avisos = context.getSharedPreferences(ArchivosPreferencias.AVISOS, Context.MODE_PRIVATE)

    var tema: ModoTema
        get() = apariencia.getString("tema", null)?.let { runCatching { ModoTema.valueOf(it) }.getOrNull() } ?: ModoTema.SISTEMA
        set(valor) {
            apariencia.edit { putString("tema", valor.name) }
            temaActual.value = valor
        }

    fun seccionesOcultas(): Set<SeccionInicio> = SeccionInicio.entries.filterNot { inicio.getBoolean(it.name, true) }.toSet()

    fun mostrar(seccion: SeccionInicio, visible: Boolean) = inicio.edit { putBoolean(seccion.name, visible) }

    var horaDia: Int
        get() = avisos.getInt("hora_dia", 9).takeIf { it in HORAS_DIA } ?: 9
        set(valor) = avisos.edit { putInt("hora_dia", valor) }

    var horaNoche: Int
        get() = avisos.getInt("hora_noche", 19).takeIf { it in HORAS_NOCHE } ?: 19
        set(valor) = avisos.edit { putInt("hora_noche", valor) }

    var diasAntesDePagar: Int
        get() = avisos.getInt("dias_antes_de_pagar", 3).takeIf { it in DIAS_ANTES_DE_PAGAR } ?: 3
        set(valor) = avisos.edit { putInt("dias_antes_de_pagar", valor) }

    fun avisa(tipo: TipoRecordatorio): Boolean =
        avisos.getBoolean("avisa_${tipo.name}", tipo !in AjustesAviso.APAGADOS_AL_INICIO)

    fun avisar(tipo: TipoRecordatorio, activo: Boolean) = avisos.edit { putBoolean("avisa_${tipo.name}", activo) }

    fun ajustesAviso(): AjustesAviso = AjustesAviso(
        horas = HorasAviso(dia = LocalTime(horaDia, 0), noche = LocalTime(horaNoche, 0)),
        apagados = TipoRecordatorio.entries.filterNot(::avisa).toSet(),
        diasAntesDePagar = DIAS_ANTES_DE_PAGAR.filter { it <= diasAntesDePagar },
    )

    companion object {
        // shortcut: estado de proceso para que MainActivity cambie el tema al instante; se carga en onCreate.
        private val temaActual = MutableStateFlow(ModoTema.SISTEMA)
        val tema: StateFlow<ModoTema> = temaActual.asStateFlow()

        fun cargarTema(context: Context) {
            temaActual.value = PreferenciasApp(context).tema
        }
    }
}
