package io.github.joako601.finanzas.core.domain.cuentas

import io.github.joako601.finanzas.core.domain.dinero.sumar
import io.github.joako601.finanzas.core.domain.libro.Asiento
import io.github.joako601.finanzas.core.domain.libro.Cuenta
import io.github.joako601.finanzas.core.domain.libro.CuentaId
import io.github.joako601.finanzas.core.domain.libro.Movimiento
import io.github.joako601.finanzas.core.domain.libro.Registro
import io.github.joako601.finanzas.core.domain.libro.RepositorioLibro
import io.github.joako601.finanzas.core.domain.libro.TipoCuenta
import io.github.joako601.finanzas.core.domain.recurrentes.RepositorioRecurrentes
import io.github.joako601.finanzas.core.domain.tarjetas.RepositorioTarjetas
import kotlinx.coroutines.flow.first

/** Lo que cambia al eliminar una cuenta, para decirlo antes de confirmar. */
public data class AlEliminarCuenta(
    /** Gastos, ingresos y saldos iniciales: desaparecen con ella. */
    val seBorran: Int,
    /** Transferencias, préstamos y pagos con otra cuenta: se quedan en la otra, que no cambia de saldo. */
    val seQuedan: Int,
    /** Pagos y cobros fijos que la usaban: pedirán la cuenta al registrar. */
    val fijos: Int,
)

/**
 * Eliminar definitivamente una cuenta, una tarjeta o una persona (D-045). Toca el libro, las tarjetas y los
 * pagos fijos en una sola transacción: viven en la misma base.
 */
public class ServicioCuentas(
    private val libro: RepositorioLibro,
    private val tarjetas: RepositorioTarjetas,
    private val recurrentes: RepositorioRecurrentes,
) {

    public suspend fun alEliminar(id: CuentaId): AlEliminarCuenta {
        val tipos = tipos()
        val (seQuedan, seBorran) = libro.movimientosDe(id).partition { it.deOtras(id, tipos).isNotEmpty() }
        return AlEliminarCuenta(seBorran.size, seQuedan.size, recurrentes.observarRecurrentes().first().count { it.cuenta == id })
    }

    /** Falla sin cambiar nada si [cuenta] no está archivada en la base, aunque la pantalla diga que sí. */
    public suspend fun eliminarArchivada(cuenta: Cuenta) {
        require(cuenta.tipo.llevaSaldo) { "Una categoría no se elimina: sus movimientos la perderían" }
        val tipos = tipos()
        libro.enTransaccion {
            val capital = libro.cuentaDeSaldosIniciales()
            libro.movimientosDe(cuenta.id).forEach { movimiento ->
                val deOtras = movimiento.deOtras(cuenta.id, tipos)
                if (deOtras.isEmpty()) {
                    libro.eliminar(checkNotNull(movimiento.id))
                } else {
                    libro.actualizar(movimiento.sinCuenta(deOtras, capital, tipos))
                }
            }
            recurrentes.soltarCuenta(cuenta.id)
            tarjetas.eliminarTarjeta(cuenta.id)
            libro.eliminarArchivada(cuenta.id)
        }
    }

    private suspend fun tipos(): Map<CuentaId, TipoCuenta> = libro.observarCuentas().first().associate { it.id to it.tipo }
}

/** Los asientos que mueven el saldo de otra cuenta, aunque también esté archivada: se puede reactivar. */
private fun Movimiento.deOtras(id: CuentaId, tipos: Map<CuentaId, TipoCuenta>): List<Asiento> =
    asientos.filter { it.cuenta != id && tipos[it.cuenta]?.llevaSaldo == true }

/**
 * El mismo movimiento con la cuenta eliminada cambiada por capital: las [deOtras] conservan su saldo. Un pago a
 * tarjeta sigue siéndolo (ver `resumir`) y conserva su nota; lo demás pasa a ser un ajuste de saldo.
 */
private fun Movimiento.sinCuenta(deOtras: List<Asiento>, capital: Cuenta, tipos: Map<CuentaId, TipoCuenta>): Movimiento {
    val esPago = deOtras.all { tipos[it.cuenta] == TipoCuenta.PASIVO && it.monto.esPositivo }
    val total = deOtras.map { it.monto }.sumar()
    return copy(
        descripcion = if (esPago) descripcion else Registro.DESCRIPCION_AJUSTE,
        // Con dos cuentas más que se compensan entre sí no hace falta contrapartida: un asiento en cero no se permite.
        asientos = if (total.esCero) deOtras else deOtras + Asiento(capital.id, -total),
        meses = null,
    )
}
