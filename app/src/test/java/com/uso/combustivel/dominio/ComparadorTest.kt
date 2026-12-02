package com.uso.combustivel.dominio

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDateTime

class ComparadorTest {

    @Test
    fun usaAsMediasDoCarroQuandoExistem() {
        // etanol 4,40 / gasolina 6,00 = 73%; o carro faz 7 km/L no etanol e 10 na gasolina (equilíbrio 70%)
        val c = compararCombustiveis(4.40, 6.00, 7.0, 10.0)!!
        assertTrue(c.baseadoNoCarro)
        assertEquals(0.7, c.pontoDeEquilibrio, 0.0001)
        assertEquals(4.40 / 6.00, c.relacaoAtual, 0.0001)
        assertEquals(4.40 / 7.0, c.custoKmEtanol!!, 0.0001)
        assertEquals(0.6, c.custoKmGasolina!!, 0.0001)
        assertEquals(Veredito.GASOLINA, c.veredito)
        assertFalse(c.etanolPelaRegraDos70)
    }

    @Test
    fun etanolCompensaQuandoOEquilibrioDoCarroEhMaior() {
        // Equilíbrio do carro 75%; relação atual 73% -> etanol compensa, mesmo estando acima dos 70%
        val c = compararCombustiveis(4.38, 6.00, 7.5, 10.0)!!
        assertEquals(Veredito.ETANOL, c.veredito)
        assertFalse(c.etanolPelaRegraDos70)
    }

    @Test
    fun semMediasUsaARegraDosSetentaPorCento() {
        val c = compararCombustiveis(4.00, 6.00, null, 10.0)!!
        assertFalse(c.baseadoNoCarro)
        assertEquals(REGRA_DOS_70, c.pontoDeEquilibrio, 0.0001)
        assertNull(c.custoKmEtanol)
        assertNull(c.custoKmGasolina)
        assertEquals(Veredito.ETANOL, c.veredito)
        assertTrue(c.etanolPelaRegraDos70)
    }

    @Test
    fun empateQuandoARelacaoEhIgualAoEquilibrio() {
        val c = compararCombustiveis(4.20, 6.00, 7.0, 10.0)!!
        assertEquals(Veredito.EMPATE, c.veredito)
    }

    @Test
    fun precoInvalidoNaoCompara() {
        assertNull(compararCombustiveis(0.0, 6.0, 7.0, 10.0))
        assertNull(compararCombustiveis(4.0, -1.0, 7.0, 10.0))
    }

    private fun ab(odo: Int, comb: Combustivel, centavos: Long) = Abastecimento(
        dataHora = LocalDateTime.of(2026, 1, 1, 12, 0).plusDays(odo.toLong()),
        odometroKm = odo,
        combustivel = comb,
        litrosMl = 40_000,
        valorPagoCentavos = centavos,
        tanqueCheio = true,
    )

    @Test
    fun ultimosPrecosPegaOMaisRecenteDeCadaFamiliaEPrefereGasolinaComum() {
        val lista = listOf(
            ab(1, Combustivel.ETANOL, 16000),            // 4,00
            ab(2, Combustivel.GASOLINA_COMUM, 24000),    // 6,00
            ab(3, Combustivel.ETANOL, 17600),            // 4,40
            ab(4, Combustivel.GASOLINA_ADITIVADA, 26000) // 6,50 (não é a comum)
        )
        val p = ultimosPrecos(lista)
        assertEquals(4.40, p.etanol!!, 0.0001)
        assertEquals(6.00, p.gasolina!!, 0.0001)
    }

    @Test
    fun ultimosPrecosCaiNaAditivadaSeNaoHouverComum() {
        val p = ultimosPrecos(listOf(ab(1, Combustivel.GASOLINA_ADITIVADA, 26000)))
        assertNull(p.etanol)
        assertEquals(6.50, p.gasolina!!, 0.0001)
    }

    @Test
    fun ultimosPrecosListaVazia() {
        val p = ultimosPrecos(emptyList())
        assertNull(p.etanol)
        assertNull(p.gasolina)
    }
}
