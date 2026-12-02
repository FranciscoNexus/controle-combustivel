package com.uso.combustivel.dominio

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.LocalDateTime

class DesempenhoTest {

    private fun ab(odo: Int, litros: Int, comb: Combustivel, cheio: Boolean = true) = Abastecimento(
        dataHora = LocalDateTime.of(2026, 3, 1, 10, 0).plusDays(odo.toLong() / 100),
        odometroKm = odo,
        combustivel = comb,
        litrosMl = litros * 1000,
        valorPagoCentavos = litros * 500L,
        tanqueCheio = cheio,
    )

    @Test
    fun umPontoPorTrechoComAFamiliaCerta() {
        val lista = listOf(
            ab(1000, 40, Combustivel.ETANOL),
            ab(1400, 40, Combustivel.ETANOL),            // 10 km/L, etanol
            ab(1700, 30, Combustivel.GASOLINA_COMUM),    // troca: trecho misto (300 km / 30 L = 10)
            ab(2100, 20, Combustivel.GASOLINA_COMUM),    // 400 / 20 = 20 km/L, gasolina
        )
        val pontos = pontosDeMedia(calcularTrechos(lista))
        assertEquals(3, pontos.size)
        assertEquals(10.0, pontos[0].mediaKmL, 0.001)
        assertEquals(Familia.ETANOL, pontos[0].familia)
        assertNull(pontos[1].familia)
        assertEquals(Familia.GASOLINA, pontos[2].familia)
        assertEquals(20.0, pontos[2].mediaKmL, 0.001)
        assertEquals(400, pontos[2].kmRodados)
    }

    @Test
    fun semTrechosNaoHaPontos() {
        assertEquals(0, pontosDeMedia(calcularTrechos(listOf(ab(1000, 40, Combustivel.ETANOL)))).size)
    }
}
