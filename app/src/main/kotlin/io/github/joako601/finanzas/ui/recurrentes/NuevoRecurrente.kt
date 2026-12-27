package io.github.joako601.finanzas.ui.recurrentes

import androidx.annotation.StringRes
import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import io.github.joako601.finanzas.R
import io.github.joako601.finanzas.core.domain.dinero.Dinero
import io.github.joako601.finanzas.core.domain.libro.ClaseRegistro
import io.github.joako601.finanzas.core.domain.libro.CuentaId
import io.github.joako601.finanzas.core.domain.recurrentes.ErrorRecurrente
import io.github.joako601.finanzas.core.domain.recurrentes.Periodicidad
import io.github.joako601.finanzas.core.domain.recurrentes.Recurrente
import io.github.joako601.finanzas.core.domain.recurrentes.RecurrenteId
import io.github.joako601.finanzas.core.domain.recurrentes.proximaAlGuardar
import io.github.joako601.finanzas.ui.Formulario
import kotlinx.datetime.LocalDate

/** Las periodicidades que se ofrecen al dar de alta, en el orden en que se muestran. */
enum class Frecuencia(val periodicidad: Periodicidad, @StringRes val etiqueta: Int) {
    SEMANAL(Periodicidad.SEMANAL, R.string.frecuencia_semanal),
    CATORCENAL(Periodicidad.CATORCENAL, R.string.frecuencia_catorcenal),
    QUINCENAL(Periodicidad.QUINCENAL, R.string.frecuencia_quincenal),
    MENSUAL(Periodicidad.MENSUAL, R.string.frecuencia_mensual),
    BIMESTRAL(Periodicidad.BIMESTRAL, R.string.frecuencia_bimestral),
    ANUAL(Periodicidad.ANUAL, R.string.frecuencia_anual),
    ;

    companion object {
        /** La frecuencia de una periodicidad guardada; null si no es una de las que se ofrecen. */
        fun de(periodicidad: Periodicidad): Frecuencia? = entries.firstOrNull { it.periodicidad == periodicidad }
    }
}

/** Con la que empieza cada clase: lo que entra suele ser la quincena. */
internal fun frecuenciaComun(clase: ClaseRegistro): Frecuencia =
    if (clase == ClaseRegistro.INGRESO) Frecuencia.QUINCENAL else Frecuencia.MENSUAL

/** Un pago o ingreso fijo que se agrega en un toque: trae puestos el nombre, la frecuencia y, por el nombre, la categoría. */
enum class SugerenciaFijo(@StringRes val nombre: Int, val clase: ClaseRegistro, val frecuencia: Frecuencia) {
    QUINCENA(R.string.sugerencia_quincena, ClaseRegistro.INGRESO, Frecuencia.QUINCENAL),
    RENTA(R.string.sugerencia_renta, ClaseRegistro.GASTO, Frecuencia.MENSUAL),
    CFE(R.string.sugerencia_cfe, ClaseRegistro.GASTO, Frecuencia.BIMESTRAL),
    INTERNET(R.string.sugerencia_internet, ClaseRegistro.GASTO, Frecuencia.MENSUAL),
    AGUA(R.string.sugerencia_agua, ClaseRegistro.GASTO, Frecuencia.BIMESTRAL),
    CELULAR(R.string.sugerencia_celular, ClaseRegistro.GASTO, Frecuencia.MENSUAL),
    COLEGIATURA(R.string.sugerencia_colegiatura, ClaseRegistro.GASTO, Frecuencia.MENSUAL),
    PREDIAL(R.string.sugerencia_predial, ClaseRegistro.GASTO, Frecuencia.ANUAL),
    TENENCIA(R.string.sugerencia_tenencia, ClaseRegistro.GASTO, Frecuencia.ANUAL),
    AGUINALDO(R.string.sugerencia_aguinaldo, ClaseRegistro.INGRESO, Frecuencia.ANUAL),
    ;

    companion object {
        /** Los cuatro que caben en la hoja del tutorial. */
        val DE_BIENVENIDA = listOf(QUINCENA, RENTA, CFE, INTERNET)
    }
}

/** Una sugerencia ya usada desaparece: evita agregar dos veces la renta. */
@Composable
internal fun List<SugerenciaFijo>.sinUsar(fijos: List<Recurrente>): List<SugerenciaFijo> = filter { sugerencia ->
    val nombre = stringResource(sugerencia.nombre)
    fijos.none { it.nombre.equals(nombre, ignoreCase = true) }
}

/** Las partes del renglón, en el orden en que se piden. */
enum class PasoFijo { NOMBRE, CATEGORIA, MONTO, CUANDO, CUENTA }

/** Alta o edición de un pago o ingreso fijo. */
data class NuevoRecurrente(
    val clase: ClaseRegistro = ClaseRegistro.GASTO,
    val nombre: String = "",
    val monto: String = "",
    val categoriaId: CuentaId? = null,
    /** A la que se vuelve si el nombre deja de sugerir otra: ninguna en un alta, la guardada al editar. */
    val categoriaBase: CuentaId? = null,
    /** Se tocó una categoría: el nombre ya no la cambia. */
    val categoriaAMano: Boolean = false,
    /** Cuenta con la que se paga o donde se cobra; `null` = se elige al registrar. */
    val cuentaId: CuentaId? = null,
    val frecuencia: Frecuencia = Frecuencia.MENSUAL,
    /** Con qué fecha empieza la serie; `null` = falta elegir el día. */
    val inicio: LocalDate? = null,
    val editando: RecurrenteId? = null,
    val proximaOriginal: LocalDate? = null,
    val periodicidadOriginal: Periodicidad? = null,
    val periodicidadPersonalizada: Periodicidad? = null,
    val fechaModificada: Boolean = false,
    val errores: Set<ErrorRecurrente> = emptySet(),
    val errorAlGuardar: Boolean = false,
    override val guardando: Boolean = false,
) : Formulario<NuevoRecurrente> {
    override fun marcar(guardando: Boolean, error: Boolean) = copy(guardando = guardando, errorAlGuardar = error)

    val periodicidad: Periodicidad get() = periodicidadPersonalizada ?: frecuencia.periodicidad

    val montoEstimado: Dinero? get() = Dinero.parsear(monto)?.takeIf { it.esPositivo }

    /** Al editar sin tocar fecha ni frecuencia: la pendiente se queda aunque esté vencida. */
    val conservaFechas: Boolean get() = !fechaModificada && periodicidad == periodicidadOriginal

    /** La primera parte que falta para guardar; `null` = ya se puede. */
    fun faltante(): PasoFijo? = when {
        nombre.isBlank() -> PasoFijo.NOMBRE
        categoriaId == null -> PasoFijo.CATEGORIA
        montoEstimado == null -> PasoFijo.MONTO
        inicio == null -> PasoFijo.CUANDO
        else -> null
    }

    /** La fecha que quedará pendiente al guardar, con la misma regla que [io.github.joako601.finanzas.core.domain.recurrentes.ServicioRecurrentes]. */
    fun proxima(hoy: LocalDate): LocalDate? =
        inicio?.let { periodicidad.proximaAlGuardar(it, hoy, proximaOriginal, conservaFechas) }

    /** Lo escrito como si ya estuviera guardado, para enseñar qué le hace al disponible; `null` si falta el monto o el día. */
    fun comoRecurrente(hoy: LocalDate): Recurrente? {
        val estimado = montoEstimado ?: return null
        val pendiente = proxima(hoy) ?: return null
        return Recurrente(editando, nombre.ifBlank { "?" }, clase, estimado, categoriaId ?: CuentaId(0), periodicidad, inicio ?: return null, pendiente, cuentaId)
    }

    /**
     * El día elegido se queda si las dos frecuencias van por día del mes; si no, se vuelve a pedir. Un
     * pago vencido sigue pendiente aunque cambie cada cuánto se repite.
     */
    fun conFrecuencia(nueva: Frecuencia, hoy: LocalDate): NuevoRecurrente = copy(
        frecuencia = nueva,
        periodicidadPersonalizada = null,
        inicio = when {
            nueva == Frecuencia.QUINCENAL -> hoy
            nueva.periodicidad !is Periodicidad.CadaMeses || periodicidad !is Periodicidad.CadaMeses -> null
            else -> proximaOriginal?.takeIf { it < hoy && !fechaModificada } ?: inicio
        },
    )
}
