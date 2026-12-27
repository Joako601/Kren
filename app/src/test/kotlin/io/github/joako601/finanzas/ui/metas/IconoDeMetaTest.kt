package io.github.joako601.finanzas.ui.metas

import io.github.joako601.finanzas.R
import org.junit.Assert.assertEquals
import org.junit.Test

class IconoDeMetaTest {

    @Test
    fun el_icono_sale_de_como_empieza_una_palabra_del_nombre() {
        assertEquals(R.drawable.ic_meta_avion, iconoDeMeta("Viaje a Oaxaca"))
        assertEquals(R.drawable.ic_meta_escudo, iconoDeMeta("Fondo de emergencia"))
        assertEquals(R.drawable.ic_meta_compu, iconoDeMeta("Mi nueva COMPU"))
        assertEquals(R.drawable.ic_cat_educacion, iconoDeMeta("Inscripción"))
    }

    @Test
    fun sin_una_palabra_conocida_va_una_bandera() {
        assertEquals(R.drawable.ic_meta_bandera, iconoDeMeta(""))
        // "moto" dentro de otra palabra no cuenta.
        assertEquals(R.drawable.ic_meta_bandera, iconoDeMeta("Remoto"))
    }
}
