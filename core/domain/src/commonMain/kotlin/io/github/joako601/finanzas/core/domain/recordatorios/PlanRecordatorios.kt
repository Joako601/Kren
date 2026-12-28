package io.github.joako601.finanzas.core.domain.recordatorios

import io.github.joako601.finanzas.core.domain.dinero.Dinero
import io.github.joako601.finanzas.core.domain.libro.ClaseRegistro
import io.github.joako601.finanzas.core.domain.libro.CuentaId
import io.github.joako601.finanzas.core.domain.metas.AnalisisTope
import io.github.joako601.finanzas.core.domain.recurrentes.Recurrente
import io.github.joako601.finanzas.core.domain.tarjetas.CalendarioBancario
import io.github.joako601.finanzas.core.domain.tarjetas.CalendarioTarjeta
import io.github.joako601.finanzas.core.domain.tarjetas.EstadoDeCuenta
import io.github.joako601.finanzas.core.domain.tarjetas.PagoATarjeta
import io.github.joako601.finanzas.core.domain.tarjetas.SituacionTarjeta
import io.github.joako601.finanzas.core.domain.tarjetas.Tarjeta
import io.github.joako601.finanzas.core.domain.tarjetas.corteCapturado
import io.github.joako601.finanzas.core.domain.tarjetas.deudaDe
import io.github.joako601.finanzas.core.domain.tarjetas.situacionTarjeta
import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.LocalTime
import kotlinx.datetime.atTime
import kotlinx.datetime.minus
import kotlinx.datetime.number
import kotlinx.datetime.plus

public enum class TipoRecordatorio {
    /** Un día antes del corte: lo que se compre después entra al siguiente estado de cuenta. */
    ANTES_DEL_CORTE,

    /** Dos días después del corte, si su estado de cuenta no se ha capturado. */
    CAPTURAR_ESTADO,

    /** Los días elegidos antes de la fecha límite, si falta pagar. */
    PAGO_PROXIMO,

    /** Un día antes de un pago fijo (CFE, internet, predial). */
    PAGO_RECURRENTE,

    /** El día en que se espera un ingreso fijo, para registrarlo si ya llegó. */
    INGRESO_ESPERADO,

    /** A la mañana siguiente de gastar el 80 % de un tope. Uno por categoría y mes. */
    TOPE_POR_AGOTARSE,

    /** El último respaldo tiene más de 30 días, o no hay ninguno. A lo más uno cada 30 días. */
    RESPALDO,

    /** En la noche, si ese día no se registró nada. */
    REGISTRAR_DIA,
}

/**
 * Un aviso que la app debe mostrar en [momento] (hora local del teléfono).
 *
 * [clave] lo identifica de forma estable: la misma tarjeta, el mismo ciclo y el mismo
 * tipo producen siempre la misma clave. Con ella se evita avisar dos veces y se mide
 * el retraso de entrega.
 *
 * [nombre] es la tarjeta, el pago o ingreso fijo o la categoría de la que se avisa; vacío en los demás.
 * [fechaReferencia] es el corte (antes del corte, capturar), la fecha límite (pago de
 * tarjeta), la fecha del pago o ingreso fijo, el último día del mes (tope) o el día del aviso.
 * [monto] es lo que falta para no generar intereses, el monto estimado del pago o ingreso fijo,
 * o lo que queda del tope: negativo si ya se pasó.
 * [origen] es el id de la tarjeta o del pago fijo, para abrirlo desde el aviso.
 * [porcentaje] es cuánto se lleva del tope.
 */
public data class Recordatorio(
    val clave: String,
    val tipo: TipoRecordatorio,
    val momento: LocalDateTime,
    val nombre: String,
    val fechaReferencia: LocalDate,
    val monto: Dinero? = null,
    val origen: Long? = null,
    val porcentaje: Int? = null,
)

/**
 * Qué recordatorios tocan, calculado SIEMPRE con los datos del momento. Por eso el
 * contenido nunca queda viejo: si el usuario ya pagó, el aviso de pago desaparece del
 * plan aunque la alarma se haya programado antes.
 *
 * Horas configurables en Perfil → Recordatorios ([HorasAviso]); por omisión:
 * - avisos de pago y de corte a las 9:00, para actuar durante el día;
 * - aviso de captura a las 19:00, cuando es más probable revisar el correo o la app del banco.
 *
 * SUPUESTO S6: lo comprado el día del corte entra en ese estado de cuenta; lo comprado
 * desde el día siguiente, en el próximo. Se verifica con los estados capturados.
 */
/** Horas de los avisos: [dia] para pagos y cortes, [noche] para pedir capturar el estado de cuenta. */
public data class HorasAviso(
    val dia: LocalTime = LocalTime(9, 0),
    val noche: LocalTime = LocalTime(19, 0),
)

/** Lo que se elige en Perfil → Recordatorios. */
public data class AjustesAviso(
    val horas: HorasAviso = HorasAviso(),
    val apagados: Set<TipoRecordatorio> = APAGADOS_AL_INICIO,
    /** Días antes de la fecha límite en que se avisa del pago de una tarjeta. */
    val diasAntesDePagar: List<Int> = listOf(3, 1),
) {
    public companion object {
        /** Los que no son de un pago solo avisan si alguien los enciende. */
        public val APAGADOS_AL_INICIO: Set<TipoRecordatorio> = setOf(TipoRecordatorio.RESPALDO, TipoRecordatorio.REGISTRAR_DIA)
    }
}

public object PlanRecordatorios {

    /** Un respaldo con más días que estos ya es viejo; también es lo que se espera para volver a avisar. */
    public const val DIAS_RESPALDO_RECIENTE: Int = 30

    private const val PREFIJO_RESPALDO = "respaldo:"

    /** Días después del corte en que se pide capturar el estado de cuenta. */
    public const val DIAS_PARA_CAPTURAR: Int = 2

    /** Días hacia atrás que se recuperan avisos no entregados (teléfono apagado, alarma perdida). */
    public const val DIAS_DE_ATRASO: Int = 1

    /**
     * Todos los recordatorios cuyo día es [hoy] o posterior, más los de los [DIAS_DE_ATRASO]
     * anteriores (para recuperarlos si no se entregaron) y los que siguen siendo útiles
     * (por ejemplo, capturar un estado cuyo límite no ha pasado).
     * Ordenados por momento.
     */
    public fun calcular(
        tarjetas: List<Tarjeta>,
        estados: List<EstadoDeCuenta>,
        pagos: List<PagoATarjeta>,
        hoy: LocalDate,
        recurrentes: List<Recurrente> = emptyList(),
        /** Saldos del libro, para no avisar que se pague con saldo a favor. `null` = sin tope. */
        saldos: Map<CuentaId, Dinero>? = null,
        ajustes: AjustesAviso = AjustesAviso(),
        /** Días inhábiles y elección del usuario para la fecha límite predicha (S14). */
        calendario: CalendarioBancario = CalendarioBancario.NINGUNO,
        ultimoRespaldo: LocalDate? = null,
        /** Días con al menos un movimiento. Sin ninguno no hay nada que respaldar. */
        diasConRegistro: Set<LocalDate> = emptySet(),
        /** Las claves ya entregadas, para no repetir el aviso de respaldo antes de tiempo. */
        entregados: Set<String> = emptySet(),
        topes: List<AnalisisTope> = emptyList(),
    ): List<Recordatorio> = (
        tarjetas
            .filterNot { it.cuenta.archivada }
            .flatMap { tarjeta ->
                paraTarjeta(tarjeta, estados.filter { it.tarjeta == tarjeta.id }, pagos, hoy, saldos?.let { deudaDe(tarjeta, it) }, ajustes, calendario)
            } +
            recurrentes.mapNotNull { paraRecurrente(it, hoy.minus(DIAS_DE_ATRASO, DateTimeUnit.DAY), ajustes.horas) } +
            listOfNotNull(if (diasConRegistro.isEmpty()) null else paraRespaldo(hoy, ultimoRespaldo, entregados, ajustes.horas)) +
            topes.mapNotNull { paraTope(it, hoy, ajustes.horas) } +
            paraRegistrarElDia(hoy, diasConRegistro, ajustes.horas)
        ).filterNot { it.tipo in ajustes.apagados }.sortedBy { it.momento }

    /** El día en que el respaldo ya es viejo o, si ya lo es, hoy; nunca antes de 30 días del aviso anterior. */
    private fun paraRespaldo(hoy: LocalDate, ultimo: LocalDate?, entregados: Set<String>, horas: HorasAviso): Recordatorio {
        val avisoAnterior = entregados.filter { it.startsWith(PREFIJO_RESPALDO) }.maxOrNull()
            ?.let { LocalDate.parse(it.removePrefix(PREFIJO_RESPALDO)) }
        val dia = listOfNotNull(
            hoy,
            ultimo?.plus(DIAS_RESPALDO_RECIENTE + 1, DateTimeUnit.DAY),
            avisoAnterior?.plus(DIAS_RESPALDO_RECIENTE, DateTimeUnit.DAY),
        ).max()
        return Recordatorio("$PREFIJO_RESPALDO$dia", TipoRecordatorio.RESPALDO, dia.atTime(horas.dia), nombre = "", fechaReferencia = dia)
    }

    /** Hoy y mañana: el de mañana deja puesta la alarma aunque hoy ya haya registros. */
    private fun paraRegistrarElDia(hoy: LocalDate, conRegistro: Set<LocalDate>, horas: HorasAviso): List<Recordatorio> =
        listOf(hoy, hoy.plus(1, DateTimeUnit.DAY)).filterNot { it in conRegistro }.map { dia ->
            Recordatorio("dia:$dia", TipoRecordatorio.REGISTRAR_DIA, dia.atTime(horas.noche), nombre = "", fechaReferencia = dia)
        }

    /**
     * A la mañana siguiente del último gasto, y no al guardarlo: ahí la captura ya lo avisa. Si ese día
     * ya es de otro mes no se avisa, porque el tope empezó de nuevo.
     */
    private fun paraTope(tope: AnalisisTope, hoy: LocalDate, horas: HorasAviso): Recordatorio? {
        val ultimoGasto = tope.movimientosMesActual.maxOfOrNull { it.movimiento.fecha } ?: return null
        val finDeMes = CalendarioTarjeta.fechaConDia(hoy.year, hoy.month.number, 31)
        val dia = maxOf(ultimoGasto.plus(1, DateTimeUnit.DAY), hoy)
        if (!tope.porAgotarse || dia > finDeMes) return null
        return Recordatorio(
            clave = "tope:${tope.categoria.id.valor}:${finDeMes.year}-${finDeMes.month.number}",
            tipo = TipoRecordatorio.TOPE_POR_AGOTARSE,
            momento = dia.atTime(horas.dia),
            nombre = tope.categoria.nombre,
            fechaReferencia = finDeMes,
            monto = tope.restante - tope.excedente,
            porcentaje = tope.porcentajeEntero,
        )
    }

    /**
     * Un día antes de cada pago fijo pendiente y el mismo día de cada ingreso, a las 9:00. Si ese día es
     * anterior a [desde], no se avisa.
     */
    private fun paraRecurrente(recurrente: Recurrente, desde: LocalDate, horas: HorasAviso): Recordatorio? {
        val id = recurrente.id?.valor ?: return null
        val esPago = recurrente.clase == ClaseRegistro.GASTO
        val dia = if (esPago) recurrente.proxima.minus(1, DateTimeUnit.DAY) else recurrente.proxima
        if (dia < desde) return null
        return Recordatorio(
            clave = "recurrente:$id:${recurrente.proxima}",
            tipo = if (esPago) TipoRecordatorio.PAGO_RECURRENTE else TipoRecordatorio.INGRESO_ESPERADO,
            momento = dia.atTime(horas.dia),
            nombre = recurrente.nombre,
            fechaReferencia = recurrente.proxima,
            monto = recurrente.montoEstimado,
            origen = id,
        )
    }

    private fun paraTarjeta(
        tarjeta: Tarjeta,
        estados: List<EstadoDeCuenta>,
        pagos: List<PagoATarjeta>,
        hoy: LocalDate,
        deuda: Dinero?,
        ajustes: AjustesAviso,
        calendario: CalendarioBancario,
    ): List<Recordatorio> = buildList {
        val id = tarjeta.id.valor
        val desde = hoy.minus(DIAS_DE_ATRASO, DateTimeUnit.DAY)

        // 1. Antes del próximo corte. Si el corte es hoy, su aviso fue ayer: se conserva para
        //    recuperarlo (lo de hoy aún entra en ese estado de cuenta, S6).
        val proximoCorte = CalendarioTarjeta.siguienteCorteDesde(tarjeta, hoy.plus(1, DateTimeUnit.DAY))
        for (corte in listOf(CalendarioTarjeta.siguienteCorteDesde(tarjeta, hoy), proximoCorte).distinct()) {
            add(
                Recordatorio(
                    clave = "corte:$id:$corte",
                    tipo = TipoRecordatorio.ANTES_DEL_CORTE,
                    momento = corte.minus(1, DateTimeUnit.DAY).atTime(ajustes.horas.dia),
                    nombre = tarjeta.cuenta.nombre,
                    fechaReferencia = corte,
                ),
            )
        }

        // 2. Capturar el estado de cuenta del último corte y del próximo, si faltan.
        val ultimoCorte = CalendarioTarjeta.ultimoCorteHasta(tarjeta, hoy)
        for (corte in listOf(ultimoCorte, proximoCorte).distinct()) {
            val capturado = corteCapturado(estados, corte)
            val diaAviso = corte.plus(DIAS_PARA_CAPTURAR, DateTimeUnit.DAY)
            val limitePredicho = calendario.limite(tarjeta, corte)
            // Pedir la captura solo mientras sirve: antes de que pase su fecha límite.
            if (!capturado && limitePredicho >= hoy && diaAviso <= limitePredicho) {
                add(
                    Recordatorio(
                        clave = "capturar:$id:$corte",
                        tipo = TipoRecordatorio.CAPTURAR_ESTADO,
                        momento = diaAviso.atTime(ajustes.horas.noche),
                        nombre = tarjeta.cuenta.nombre,
                        fechaReferencia = corte,
                    ),
                )
            }
        }

        // 3. Pago pendiente del estado de cuenta vigente.
        val situacion = situacionTarjeta(tarjeta, estados, pagos, hoy, deuda, calendario)
        if (situacion is SituacionTarjeta.PagoPendiente) {
            val limite = situacion.estado.fechaLimite
            for (dias in ajustes.diasAntesDePagar) {
                val dia = limite.minus(dias, DateTimeUnit.DAY)
                // Si el estado se capturó tarde y el día del aviso ya pasó, no se manda.
                if (dia >= desde) {
                    add(
                        Recordatorio(
                            clave = "pago:$id:$limite:$dias",
                            tipo = TipoRecordatorio.PAGO_PROXIMO,
                            momento = dia.atTime(ajustes.horas.dia),
                            nombre = tarjeta.cuenta.nombre,
                            fechaReferencia = limite,
                            monto = situacion.restante,
                            origen = id,
                        ),
                    )
                }
            }
        }
    }

    /**
     * Separa el plan en lo que hay que mostrar ahora y la próxima hora a programar.
     *
     * - Se muestran los que ya vencieron y no se han entregado, siempre que su día sea
     *   hoy o los [diasDeAtraso] anteriores (si el teléfono estuvo apagado una semana,
     *   no se dispara una ráfaga de avisos viejos).
     * - El siguiente es el primero con momento posterior a [ahora].
     */
    public fun seleccionar(
        plan: List<Recordatorio>,
        ahora: LocalDateTime,
        entregados: Set<String>,
        diasDeAtraso: Int = DIAS_DE_ATRASO,
    ): Seleccion {
        val primerDiaValido = ahora.date.minus(diasDeAtraso, DateTimeUnit.DAY)
        val vencidos = plan.filter {
            it.momento <= ahora && it.clave !in entregados && it.momento.date >= primerDiaValido
        }
        val siguiente = plan.filter { it.momento > ahora && it.clave !in entregados }.minByOrNull { it.momento }
        return Seleccion(vencidos, siguiente)
    }

    public data class Seleccion(val mostrarAhora: List<Recordatorio>, val siguiente: Recordatorio?)
}
