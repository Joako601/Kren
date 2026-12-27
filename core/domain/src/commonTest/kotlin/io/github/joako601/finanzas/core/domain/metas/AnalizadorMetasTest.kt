package io.github.joako601.finanzas.core.domain.metas

import io.github.joako601.finanzas.core.domain.dinero.Dinero
import kotlinx.datetime.LocalDate
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull

class AnalizadorMetasTest {

    private val navidad = LocalDate(2026, 12, 24)
    private fun meta(objetivo: Long, apartado: Long, fecha: LocalDate? = null) =
        MetaAhorro(MetaAhorroId(1), "Meta", Dinero.pesos(objetivo), Dinero.pesos(apartado), fecha)
    /** Como los da la base: del más reciente al más antiguo. */
    private fun aportes(vararg montos: Pair<LocalDate, Long>) = montos.map { (fecha, monto) ->
        AporteMeta(fecha, if (monto < 0) -Dinero.pesos(-monto) else Dinero.pesos(monto))
    }.reversed()

    @Test
    fun calcula_progreso_y_cuota_quincenal_hacia_arriba() {
        val hoy = LocalDate(2026, 11, 1)
        val meta = MetaAhorro(
            id = MetaAhorroId(1),
            nombre = "Seguro del auto",
            objetivo = Dinero.pesos(6_000),
            apartado = Dinero.pesos(1_000),
            fechaLimite = LocalDate(2027, 1, 30), // 90 días -> 6 quincenas
        )

        val analisis = AnalizadorMetas.analizarUna(meta, hoy)

        assertEquals(EstadoMetaAhorro.EN_CURSO, analisis.estado)
        assertEquals(Dinero.pesos(5_000), analisis.faltante)
        assertEquals(90, analisis.diasRestantes)
        // 500,000 centavos / 6 = 83,333.33 -> redondeo hacia arriba = 83,334 centavos ($833.34)
        assertEquals(Dinero(83_334), analisis.cuotaQuincenal)
    }

    @Test
    fun fecha_vencida_no_divide_por_cero_y_se_marca_fecha_alcanzada() {
        val hoy = LocalDate(2026, 11, 22)
        val vencida = MetaAhorro(
            id = MetaAhorroId(1),
            nombre = "Predial",
            objetivo = Dinero.pesos(3_000),
            apartado = Dinero.pesos(1_200),
            fechaLimite = LocalDate(2026, 11, 20),
        )

        val analisis = AnalizadorMetas.analizarUna(vencida, hoy)

        assertEquals(EstadoMetaAhorro.FECHA_ALCANZADA, analisis.estado)
        assertEquals(-2, analisis.diasRestantes)
        assertEquals(Dinero.pesos(1_800), analisis.faltante)
        assertNull(analisis.cuotaQuincenal)
    }

    @Test
    fun meta_completada_con_sobre_aportacion_acota_barra_y_conserva_excedente() {
        val meta = MetaAhorro(
            id = MetaAhorroId(2),
            nombre = "Fondo",
            objetivo = Dinero.pesos(10_000),
            apartado = Dinero.pesos(11_500),
            fechaLimite = null,
        )

        val analisis = AnalizadorMetas.analizarUna(meta, LocalDate(2026, 11, 22))

        assertEquals(EstadoMetaAhorro.COMPLETADA, analisis.estado)
        assertEquals(Dinero.CERO, analisis.faltante)
        assertEquals(Dinero.pesos(1_500), analisis.excedente)
        assertEquals(1f, analisis.fraccionAvance)
        assertEquals(115, analisis.porcentajeEntero)
    }

    @Test
    fun suma_lo_apartado_y_las_cuotas_de_las_metas_activas() {
        val metas = listOf(
            MetaAhorro(MetaAhorroId(1), "Viaje", Dinero.pesos(12_000), Dinero.pesos(4_500), LocalDate(2027, 6, 15)),
            MetaAhorro(MetaAhorroId(2), "Fondo", Dinero.pesos(30_000), Dinero.pesos(8_000), reservarDeDisponible = false),
            MetaAhorro(MetaAhorroId(3), "Laptop", Dinero.pesos(3_000), Dinero.CERO, LocalDate(2027, 1, 23)),
            MetaAhorro(MetaAhorroId(4), "Archivada", Dinero.pesos(4_000), Dinero.pesos(1_000), LocalDate(2027, 6, 15), archivada = true),
        )
        val resumen = AnalizadorMetas.analizar(metas, navidad)

        assertEquals(Dinero.pesos(12_500), resumen.totalApartado)
        // $7,500 en 11 quincenas ($681.82) y $3,000 en 2.
        assertEquals(Dinero.pesos(2_181, 82), resumen.cuotaQuincenal)
        assertEquals(listOf("Archivada"), resumen.metasArchivadas.map { it.meta.nombre })
    }

    @Test
    fun al_paso_que_llevas_dice_cuanto_apartas_y_cuando_llegarias() {
        val fondo = aportes(
            LocalDate(2026, 8, 5) to 3_000, LocalDate(2026, 9, 5) to 2_000, LocalDate(2026, 10, 5) to 2_000,
            LocalDate(2026, 11, 5) to -1_500, LocalDate(2026, 12, 5) to 2_500,
        )
        val historia = AnalizadorMetas.historiaDe(meta(30_000, 8_000), fondo, navidad)

        assertEquals(listOf(3_000L, 5_000L, 7_000L, 5_500L, 8_000L).map { Dinero.pesos(it) }, historia.movimientos.map { it.lleva })
        assertEquals(RitmoDeMeta(Dinero.pesos(1_702), LocalDate(2028, 1, 16)), historia.ritmo)
    }

    @Test
    fun sin_un_mes_y_dos_aportes_no_hay_ritmo() {
        fun ritmo(objetivo: Long, apartado: Long, vararg montos: Pair<LocalDate, Long>) =
            AnalizadorMetas.historiaDe(meta(objetivo, apartado), aportes(*montos), navidad).ritmo

        assertNull(ritmo(9_000, 0))
        assertNull(ritmo(9_000, 1_000, LocalDate(2026, 9, 1) to 1_000))
        assertNull(ritmo(9_000, 2_000, LocalDate(2026, 11, 25) to 1_000, LocalDate(2026, 12, 1) to 1_000))
        assertNotNull(ritmo(9_000, 2_000, LocalDate(2026, 11, 24) to 1_000, LocalDate(2026, 12, 1) to 1_000))
        // Si ya se juntó, o si se sacó todo, no hay a dónde llegar.
        assertNull(ritmo(2_000, 2_000, LocalDate(2026, 9, 1) to 1_000, LocalDate(2026, 12, 1) to 1_000))
        assertNull(ritmo(9_000, 0, LocalDate(2026, 9, 1) to 1_000, LocalDate(2026, 9, 9) to 1_000, LocalDate(2026, 12, 1) to -2_000))
    }

    @Test
    fun lo_apartado_sin_historial_es_el_punto_de_partida_y_no_cuenta_para_el_ritmo() {
        val historia = AnalizadorMetas.historiaDe(
            meta(10_000, 6_000), aportes(LocalDate(2026, 10, 25) to 500, LocalDate(2026, 11, 24) to 500), navidad,
        )
        assertEquals(listOf(5_500L, 6_000L).map { Dinero.pesos(it) }, historia.movimientos.map { it.lleva })
        // $1,000 en 60 días son $500 al mes, no $3,000.
        assertEquals(Dinero.pesos(500), historia.ritmo?.alMes)
        assertEquals(LocalDate(2027, 8, 21), historia.ritmo?.llegaria)
    }

    @Test
    fun los_movimientos_de_un_mismo_dia_son_un_solo_paso() {
        val dia = LocalDate(2026, 11, 1)
        val historia = AnalizadorMetas.historiaDe(
            meta(10_000, 800),
            aportes(dia to 500, dia to 200, LocalDate(2026, 11, 8) to 300, LocalDate(2026, 11, 8) to -300, LocalDate(2026, 12, 1) to 100),
            navidad,
        )
        assertEquals(listOf(500L, 700L, 1_000L, 700L, 800L).map { Dinero.pesos(it) }, historia.movimientos.map { it.lleva })
        assertEquals(
            listOf(PasoDeMeta(dia, Dinero.pesos(700), Dinero.pesos(700)), PasoDeMeta(LocalDate(2026, 12, 1), Dinero.pesos(100), Dinero.pesos(800))),
            historia.dias,
        )
    }

    @Test
    fun el_plan_dice_cuanto_por_quincena_y_si_cabe_en_el_mes() {
        fun plan(falta: Long, fecha: LocalDate, queda: Dinero? = Dinero.pesos(3_400)) = AnalizadorMetas.planear(Dinero.pesos(falta), fecha, navidad, queda)

        // 304 días son 20 quincenas.
        assertEquals(PlanDeMeta(Dinero.pesos(750), Dinero.pesos(1_500), Dinero.pesos(3_400)), plan(15_000, LocalDate(2027, 10, 24)))
        assertEquals(true, plan(15_000, LocalDate(2027, 10, 24))?.cabe)
        assertEquals(false, plan(15_000, LocalDate(2027, 3, 24))?.cabe)
        assertEquals(true, plan(15_000, LocalDate(2027, 3, 24), queda = null)?.cabe)
        assertNull(plan(15_000, LocalDate(2027, 1, 7)))
        assertNull(plan(0, LocalDate(2027, 10, 24)))
    }

    @Test
    fun casi_completa_nunca_redondea_porcentaje_a_100_si_aun_falta_dinero() {
        val meta = MetaAhorro(
            id = MetaAhorroId(1),
            nombre = "Laptop",
            objetivo = Dinero.pesos(10_000),
            apartado = Dinero.pesos(9_995),
        )
        val analisis = AnalizadorMetas.analizarUna(meta, LocalDate(2026, 11, 22))
        assertEquals(EstadoMetaAhorro.EN_CURSO, analisis.estado)
        assertEquals(Dinero.pesos(5), analisis.faltante)
        assertEquals(99, analisis.porcentajeEntero)
    }

    @Test
    fun desglose_disponible_con_metas_reservadas_cubre_todos_los_escenarios() {
        val metas = listOf(
            MetaAhorro(MetaAhorroId(1), "Emergencia", Dinero.pesos(10_000), Dinero.pesos(1_000), reservarDeDisponible = true),
            MetaAhorro(MetaAhorroId(2), "Seguro", Dinero.pesos(3_000), Dinero.pesos(500), reservarDeDisponible = true),
            MetaAhorro(MetaAhorroId(3), "Sin reserva", Dinero.pesos(5_000), Dinero.pesos(2_000), reservarDeDisponible = false),
            MetaAhorro(MetaAhorroId(4), "Archivada", Dinero.pesos(5_000), Dinero.pesos(1_000), reservarDeDisponible = true, archivada = true),
            MetaAhorro(MetaAhorroId(5), "En cero", Dinero.pesos(5_000), Dinero.CERO, reservarDeDisponible = true),
        )

        // Caso 1: disponible ($5,000) alcanza de sobra para $1,500 reservados -> libre $3,500
        val sobrado = AnalizadorMetas.calcularDesgloseDisponible(Dinero.pesos(5_000), metas)
        assertEquals(true, sobrado.hayApartados)
        assertEquals(listOf("Emergencia", "Seguro"), sobrado.metasReservadas.map { it.nombre })
        assertEquals(Dinero.pesos(1_500), sobrado.apartadoEnMetas)
        assertEquals(Dinero.pesos(3_500), sobrado.disponibleLibre)
        assertEquals(Dinero.CERO, sobrado.excesoApartados)

        // Caso 2: disponible exacto ($1,500) igual a apartados ($1,500) -> libre $0, exceso $0
        val exacto = AnalizadorMetas.calcularDesgloseDisponible(Dinero.pesos(1_500), metas)
        assertEquals(Dinero.CERO, exacto.disponibleLibre)
        assertEquals(Dinero.CERO, exacto.excesoApartados)

        // Caso 3: disponible ($1,000) menor que apartados ($1,500) -> libre $0, exceso $500
        val parcial = AnalizadorMetas.calcularDesgloseDisponible(Dinero.pesos(1_000), metas)
        assertEquals(Dinero.CERO, parcial.disponibleLibre)
        assertEquals(Dinero.pesos(500), parcial.excesoApartados)

        // Caso 4: disponible cero ($0) -> libre $0, exceso $1,500
        val enCero = AnalizadorMetas.calcularDesgloseDisponible(Dinero.CERO, metas)
        assertEquals(Dinero.CERO, enCero.disponibleLibre)
        assertEquals(Dinero.pesos(1_500), enCero.excesoApartados)

        // Caso 5: disponible negativo (-$400) -> libre $0, exceso acotado a los $1,500 (no suma deuda bancaria)
        val negativo = AnalizadorMetas.calcularDesgloseDisponible(-Dinero.pesos(400), metas)
        assertEquals(Dinero.CERO, negativo.disponibleLibre)
        assertEquals(Dinero.pesos(1_500), negativo.excesoApartados)

        // Caso 6: sin metas reservadas -> hayApartados = false, libre = disponible
        val sinMetas = AnalizadorMetas.calcularDesgloseDisponible(Dinero.pesos(2_000), emptyList())
        assertEquals(false, sinMetas.hayApartados)
        assertEquals(emptyList(), sinMetas.metasReservadas)
        assertEquals(Dinero.pesos(2_000), sinMetas.disponibleLibre)
        assertEquals(Dinero.CERO, sinMetas.excesoApartados)
    }
}
