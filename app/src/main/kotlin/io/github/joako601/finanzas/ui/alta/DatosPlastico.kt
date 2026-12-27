package io.github.joako601.finanzas.ui.alta

import io.github.joako601.finanzas.core.domain.dinero.Dinero
import io.github.joako601.finanzas.core.domain.disponible.LineaDeTiempo
import io.github.joako601.finanzas.core.domain.disponible.TipoEvento
import io.github.joako601.finanzas.core.domain.libro.Cuenta
import io.github.joako601.finanzas.core.domain.libro.CuentaId
import io.github.joako601.finanzas.core.domain.libro.TipoCuenta
import io.github.joako601.finanzas.core.domain.libro.clabeValida
import io.github.joako601.finanzas.core.domain.libro.terminacionValida
import io.github.joako601.finanzas.core.domain.tarjetas.Tarjeta
import io.github.joako601.finanzas.ui.tarjetas.AcabadoTarjeta

/** Lo que se ve debajo del plástico, en el orden de "Siguiente". [MENU] solo sale al editar. */
internal enum class Paso { MENU, BANCO, MONTOS, FECHAS, DETALLES }

/** Un dato que puede faltar o estar mal, y en qué paso se corrige. */
internal enum class Dato(val paso: Paso) {
    NOMBRE(Paso.BANCO),
    SALDO(Paso.MONTOS),
    LINEA(Paso.MONTOS),
    DEUDA(Paso.MONTOS),
    FECHAS(Paso.FECHAS),
    TERMINACION(Paso.DETALLES),
    CLABE(Paso.DETALLES),
}

/**
 * Lo escrito en el plástico, sea una tarjeta de crédito o una cuenta de débito, nueva o guardada.
 * Los montos van como los teclea el usuario.
 */
internal data class DatosPlastico(
    val credito: Boolean,
    val nombre: String,
    val terminacion: String,
    val saldo: String = "",
    val clabe: String = "",
    val linea: String = "",
    val deuda: String = "",
    val corte: Int? = null,
    val limite: Int? = null,
    val acabado: AcabadoTarjeta = AcabadoTarjeta.ONIX,
    /** Al editar: el saldo guardado de la cuenta o lo que se debe en la tarjeta. `null` = se está creando. */
    val guardado: Dinero? = null,
    val errores: Set<Dato> = emptySet(),
    val errorAlGuardar: Boolean = false,
    val guardando: Boolean = false,
) {
    val editando: Boolean get() = guardado != null

    /** Una cuenta guardada puede estar en negativo; al crear, el campo no deja escribir el signo. */
    val montoSaldo: Dinero?
        get() = if (saldo.startsWith("-")) Dinero.parsear(saldo.drop(1))?.let { -it } else Dinero.parsear(saldo)

    val montoLinea: Dinero? get() = Dinero.parsear(linea)?.takeIf { it.esPositivo }

    /** Lo que se debe hoy: en una tarjeta guardada sale de sus movimientos, no se escribe. */
    val debe: Dinero get() = guardado ?: Dinero.parsear(deuda) ?: Dinero.CERO

    /** Para calcular con las reglas de siempre lo que todavía no está guardado. */
    fun comoTarjeta(corte: Int, limite: Int): Tarjeta = Tarjeta(
        cuenta = Cuenta(CuentaId(0), nombre.ifBlank { "?" }, TipoCuenta.PASIVO),
        lineaDeCredito = montoLinea ?: Dinero.CERO,
        diaDeCorte = corte,
        diaLimite = limite,
    )
}

/** El primer dato que impide guardar, en el orden de los pasos; `null` = ya se puede. */
internal fun DatosPlastico.faltante(): Dato? = when {
    nombre.isBlank() -> Dato.NOMBRE
    !credito && montoSaldo == null -> Dato.SALDO
    credito && montoLinea == null -> Dato.LINEA
    credito && deuda.isNotBlank() && Dinero.parsear(deuda) == null -> Dato.DEUDA
    credito && (corte == null || limite == null) -> Dato.FECHAS
    terminacion.isNotEmpty() && !terminacionValida(terminacion) -> Dato.TERMINACION
    clabe.isNotEmpty() && !clabeValida(clabe) -> Dato.CLABE
    else -> null
}

/** De cuánto a cuánto pasa el Disponible real. [exacto] es falso si todavía depende del día de pago. */
internal data class CambioDisponible(val antes: Dinero, val despues: Dinero, val exacto: Boolean = true)

/** `null` al editar una tarjeta: ahí no se cambia lo que se debe. */
internal fun DatosPlastico.cambioEn(linea: LineaDeTiempo): CambioDisponible? {
    val antes = linea.disponible
    return when {
        !credito -> {
            val anterior = guardado ?: Dinero.CERO
            CambioDisponible(antes, antes + (montoSaldo ?: anterior) - anterior)
        }
        editando -> null
        corte != null && limite != null -> CambioDisponible(antes, linea.disponibleCon(comoTarjeta(corte, limite), debe))
        // Sin fechas se resta toda la deuda: es lo más que puede bajar. Baja menos solo si antes entra dinero.
        else -> CambioDisponible(antes, antes - debe, exacto = linea.eventos.none { it.tipo == TipoEvento.INGRESO_ESPERADO })
    }
}

/** Lo más común en México es pagar unos 20 días después del corte; el usuario puede cambiarlo. */
internal fun pagoPropuesto(corte: Int): Int = if (corte + 20 > 30) corte - 10 else corte + 20

/** Lo que compras justo después del corte se paga hasta el límite del ciclo siguiente: un mes más lo que hay de corte a pago. */
internal fun diasParaPagar(corte: Int, limite: Int): Int = 30 + (if (limite > corte) limite - corte else limite - corte + 30)

/**
 * Bancos que más se usan en México, con su clave en la CLABE según la lista de Banxico
 * (banxico.org.mx/cep-scl/listaInstituciones.do, 2026-12-23). Solo nombre, sin logos ni colores (D-014).
 */
internal val BANCOS = linkedMapOf(
    "012" to "BBVA",
    "638" to "Nu",
    "014" to "Santander",
    "072" to "Banorte",
    "002" to "Banamex",
    "722" to "Mercado Pago",
    "021" to "HSBC",
    "127" to "Banco Azteca",
)

/** El banco con el que empieza el nombre: "Nu crédito" es Nu; "Nuestra casa" no. */
internal fun bancoDe(nombre: String): String? = BANCOS.values.firstOrNull { nombre == it || nombre.startsWith("$it ") }
