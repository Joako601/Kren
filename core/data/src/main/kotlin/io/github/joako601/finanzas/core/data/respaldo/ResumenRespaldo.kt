package io.github.joako601.finanzas.core.data.respaldo

import io.github.joako601.finanzas.core.domain.libro.RepositorioLibro
import io.github.joako601.finanzas.core.domain.metas.RepositorioMetas
import io.github.joako601.finanzas.core.domain.recurrentes.RepositorioRecurrentes
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.datetime.LocalDate

/** Lo que trae un archivo de respaldo, o lo que llevaría uno creado ahora. */
public data class ResumenRespaldo(
    val movimientos: Int,
    /** De dinero y sin archivar, como se cuentan en el resto de la app; el archivo las lleva todas. */
    val cuentas: Int,
    val pagosFijos: Int,
    val metas: Int,
    /** Fecha del movimiento más reciente; `null` si no hay ninguno. */
    val hasta: LocalDate?,
)

/** La misma cuenta para los datos de la app y para los de un archivo, así se pueden comparar. */
public fun resumenDeRespaldo(
    libro: RepositorioLibro,
    recurrentes: RepositorioRecurrentes,
    metas: RepositorioMetas,
): Flow<ResumenRespaldo> = combine(
    libro.observarMovimientos(),
    libro.observarCuentas(),
    recurrentes.observarRecurrentes(),
    metas.observarMetas(),
) { movimientos, cuentas, fijos, ahorros ->
    ResumenRespaldo(
        movimientos = movimientos.size,
        cuentas = cuentas.count { it.tipo.esDeDinero && !it.archivada },
        pagosFijos = fijos.size,
        metas = ahorros.size,
        hasta = movimientos.maxOfOrNull { it.fecha },
    )
}
