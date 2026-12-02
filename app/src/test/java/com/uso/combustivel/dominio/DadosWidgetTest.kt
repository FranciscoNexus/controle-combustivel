package com.uso.combustivel.dominio

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.LocalDate
import java.time.LocalDateTime

class DadosWidgetTest {

    private fun ab(dia: Int, odo: Int, litros: Int, centavos: Long, comb: Combustivel, cheio: Boolean = true) = Abastecimento(
        dataHora = LocalDateTime.of(2026, 11, dia, 10, 0),
        odometroKm = odo,
        combustivel = comb,
        litrosMl = litros * 1000,
        valorPagoCentavos = centavos,
        tanqueCheio = cheio,
    )

    @Test
    fun ultimoAbastecimentoParcialMostraAMediaDoUltimoTrechoFechado() {
        val lista = listOf(
            ab(10, 1000, 40, 20000, Combustivel.ETANOL),
            ab(20, 1400, 40, 22000, Combustivel.ETANOL),
            ab(25, 1500, 10, 6000, Combustivel.GASOLINA_COMUM, cheio = false),
        )
        val d = calcularDadosWidget(lista, LocalDate.of(2026, 11, 30))
        assertEquals(3, d.quantidade)
        assertEquals(10.0, d.mediaGeralKmL!!, 0.001)
        assertEquals(10.0, d.mediaUltimoTrechoKmL!!, 0.001)
        assertEquals(LocalDateTime.of(2026, 11, 20, 10, 0), d.dataUltimoTrecho)
        assertEquals(Combustivel.GASOLINA_COMUM, d.ultimoAbastecimento!!.combustivel)
        assertEquals(48000L, d.gastoMesCentavos)
        assertEquals(400.0, d.autonomiaKm!!, 0.001)
    }

    @Test
    fun usaAMediaDoTrechoMaisRecente() {
        val lista = listOf(
            ab(1, 1000, 40, 20000, Combustivel.ETANOL),
            ab(10, 1400, 40, 22000, Combustivel.ETANOL),   // 10 km/L
            ab(20, 1800, 20, 12000, Combustivel.ETANOL),   // 20 km/L
        )
        val d = calcularDadosWidget(lista, LocalDate.of(2026, 11, 30))
        assertEquals(20.0, d.mediaUltimoTrechoKmL!!, 0.001)
        assertEquals(LocalDateTime.of(2026, 11, 20, 10, 0), d.dataUltimoTrecho)
    }

    @Test
    fun listaVazia() {
        val d = calcularDadosWidget(emptyList(), LocalDate.of(2026, 11, 30))
        assertEquals(0, d.quantidade)
        assertNull(d.mediaGeralKmL)
        assertNull(d.mediaUltimoTrechoKmL)
        assertNull(d.ultimoAbastecimento)
        assertEquals(0L, d.gastoMesCentavos)
    }
}
