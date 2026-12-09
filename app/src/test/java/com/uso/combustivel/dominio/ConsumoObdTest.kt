package com.uso.combustivel.dominio

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneOffset

class ConsumoObdTest {
    private val zona = ZoneOffset.UTC

    private fun ms(d: LocalDateTime): Long = d.atZone(zona).toInstant().toEpochMilli()

    /** Leituras a cada 2 s, todas com a mesma velocidade e o mesmo MAF. */
    private fun constantes(inicio: Long, quantidade: Int, kmh: Double?, maf: Double?, passoMs: Long = 2_000L) =
        List(quantidade) { AmostraConsumo(inicio + it * passoMs, kmh, maf) }

    private fun abast(
        dataHora: LocalDateTime,
        km: Int,
        combustivel: Combustivel = Combustivel.ETANOL,
        litrosMl: Int = 40_000,
        cheio: Boolean = true,
    ) = Abastecimento(
        dataHora = dataHora,
        odometroKm = km,
        combustivel = combustivel,
        litrosMl = litrosMl,
        valorPagoCentavos = 20_000L,
        tanqueCheio = cheio,
    )

    @Test
    fun velocidadeEMafConstantesDaoKmELitrosCertos() {
        // 31 leituras, 30 passos de 2 s = 60 s a 36 km/h com 5 g/s de ar.
        val a = acumular(constantes(0L, 31, 36.0, 5.0))
        assertEquals(60.0, a.segundos, 0.001)
        assertEquals(0.6, a.km, 0.0001)
        assertEquals(300.0, a.arG, 0.001)
        // etanol: 300 g / 8,7 / 809 = 0,04262 L  =>  0,6 km / 0,04262 L = 14,08 km/L
        assertEquals(0.04262, a.litros(Familia.ETANOL), 0.0001)
        assertEquals(14.08, a.kmPorLitro(Familia.ETANOL)!!, 0.05)
        assertEquals(0.0, a.fracaoTempoParado, 0.0001)
    }

    @Test
    fun buracoGrandeEntreLeiturasNaoConta() {
        val a = acumular(listOf(AmostraConsumo(0L, 50.0, 5.0), AmostraConsumo(10_000L, 50.0, 5.0)))
        assertEquals(0.0, a.segundos, 0.0001)
        assertEquals(0.0, a.km, 0.0001)
        assertEquals(0.0, a.arG, 0.0001)
    }

    @Test
    fun velocidadeInvalidaNaoSomaKmMasOArContaNoCombustivel() {
        val a = acumular(constantes(0L, 11, 255.0, 4.0))
        assertEquals(0.0, a.km, 0.0001)
        assertEquals(80.0, a.arG, 0.001)
    }

    @Test
    fun semMafNaoContaOPasso() {
        val a = acumular(constantes(0L, 11, 40.0, null))
        assertEquals(0.0, a.segundos, 0.0001)
        assertEquals(0.0, a.arG, 0.0001)
    }

    @Test
    fun paradoContaTempoEArDaMarchaLenta() {
        val parado = constantes(0L, 11, 0.0, 2.5)            // 20 s parado, 50 g de ar
        val andando = constantes(20_000L, 11, 40.0, 7.5)    // 20 s andando, 150 g de ar
        val a = acumular(parado + andando)
        // o passo do último parado até o primeiro andando tem 2 s também: 20 + 2 + 20 s
        assertEquals(0.5, a.fracaoTempoParado, 0.06)
        assertTrue(a.fracaoArParado in 0.2..0.3)
    }

    @Test
    fun poucosKmNaoGeramKmPorLitro() {
        val a = acumular(constantes(0L, 6, 3.0, 2.0)) // 10 s a 3 km/h = 8 m
        assertNull(a.kmPorLitro(Familia.ETANOL))
    }

    @Test
    fun gasolinaGastaMenosLitrosQueEtanolComOMesmoAr() {
        val ar = 1000.0
        assertTrue(Combustao.litros(ar, Familia.GASOLINA) < Combustao.litros(ar, Familia.ETANOL))
    }

    @Test
    fun linhaDoCombustivelUsaOUltimoAbastecimento() {
        val linha = LinhaDoCombustivel(
            listOf(
                abast(LocalDateTime.of(2026, 12, 1, 10, 0), 100, Combustivel.ETANOL),
                abast(LocalDateTime.of(2026, 12, 5, 10, 0), 400, Combustivel.GASOLINA_COMUM),
            ),
            zona,
        )
        assertEquals(Familia.ETANOL, linha.familiaEm(ms(LocalDateTime.of(2026, 12, 3, 8, 0))))
        assertEquals(Familia.GASOLINA, linha.familiaEm(ms(LocalDateTime.of(2026, 12, 5, 10, 0))))
        // antes do primeiro abastecimento usa o do primeiro
        assertEquals(Familia.ETANOL, linha.familiaEm(ms(LocalDateTime.of(2026, 11, 1, 8, 0))))
        // sem abastecimentos: etanol
        assertEquals(Familia.ETANOL, LinhaDoCombustivel(emptyList(), zona).familiaEm(0L))
    }

    @Test
    fun resumoPorDiaSeparaPelaMeiaNoiteEPeloCombustivel() {
        val linha = LinhaDoCombustivel(
            listOf(
                abast(LocalDateTime.of(2026, 12, 1, 10, 0), 100, Combustivel.ETANOL),
                abast(LocalDateTime.of(2026, 12, 2, 12, 0), 400, Combustivel.GASOLINA_COMUM),
            ),
            zona,
        )
        val dia1 = constantes(ms(LocalDateTime.of(2026, 12, 1, 23, 59, 0)), 21, 30.0, 4.0) // 23:59:00 a 23:59:40
        val dia2 = constantes(ms(LocalDateTime.of(2026, 12, 2, 13, 0, 0)), 11, 30.0, 4.0)
        val r = resumirPorDia(dia1 + dia2, linha, zona)
        assertEquals(2, r.size)
        assertEquals(LocalDate.of(2026, 12, 1), r[0].dia)
        assertEquals(Familia.ETANOL, r[0].familia)
        assertEquals(LocalDate.of(2026, 12, 2), r[1].dia)
        assertEquals(Familia.GASOLINA, r[1].familia)
        assertEquals(21, r[0].acum.amostras) // a última de cada dia ainda conta como leitura (o passo até a próxima é buraco)
        assertEquals(10, r[1].acum.amostras)
    }

    private fun trecho(real: Double = 7.5, km: Int = 300): Trecho {
        // litros reais = km / média real
        val litrosMl = (km / real * 1000).toInt()
        val ini = abast(LocalDateTime.of(2026, 12, 1, 8, 0), 1000, litrosMl = 40_000)
        val fim = abast(LocalDateTime.of(2026, 12, 9, 8, 0), 1000 + km, litrosMl = litrosMl)
        return Trecho(ini, listOf(fim))
    }

    @Test
    fun compararTrechoCalculaCoberturaEFator() {
        val t = trecho(real = 7.5, km = 300)
        // 90 km gravados (30%) e 10 L de combustível estimado => 9 km/L estimado
        val ar = 10.0 * 8.7 * 809.0 // gramas de ar que dão 10 L de etanol
        val resumo = ResumoDia(LocalDate.of(2026, 12, 5), Familia.ETANOL, Acumulado(amostras = 100, segundos = 4000.0, km = 90.0, arG = ar))
        val c = compararTrecho(t, listOf(resumo), 123L)
        assertEquals(0.30, c.cobertura, 0.0001)
        assertEquals(9.0, c.estimadoKmL!!, 0.001)
        assertEquals(1.2, c.fator!!, 0.001) // 9,0 / 7,5
        val cal = calibracaoDe(c)
        assertNotNull(cal)
        assertEquals(Familia.ETANOL, cal!!.familia)
        // aplicando o fator, o km/L estimado volta a ser o real
        assertEquals(7.5, resumo.acum.kmPorLitro(Familia.ETANOL, c.fator!!)!!, 0.001)
    }

    @Test
    fun poucaGravacaoOuMisturaNaoCalibram() {
        val t = trecho(real = 7.5, km = 300)
        val ar = 1.0 * 8.7 * 809.0
        val poucos = compararTrecho(t, listOf(ResumoDia(LocalDate.of(2026, 12, 5), Familia.ETANOL, Acumulado(km = 9.0, arG = ar, segundos = 100.0))), 1L)
        assertNull(calibracaoDe(poucos)) // 3% dos km

        val km25 = compararTrecho(
            trecho(real = 7.5, km = 100),
            listOf(ResumoDia(LocalDate.of(2026, 12, 5), Familia.ETANOL, Acumulado(km = 25.0, arG = 2.8 * 8.7 * 809.0, segundos = 100.0))),
            2L,
        )
        assertNull(calibracaoDe(km25)) // 25% mas só 25 km (< 30)

        // trecho misto: etanol → gasolina
        val ini = abast(LocalDateTime.of(2026, 12, 1, 8, 0), 1000, Combustivel.ETANOL)
        val fim = abast(LocalDateTime.of(2026, 12, 9, 8, 0), 1300, Combustivel.GASOLINA_COMUM, litrosMl = 30_000)
        val misto = compararTrecho(Trecho(ini, listOf(fim)), listOf(ResumoDia(LocalDate.of(2026, 12, 5), Familia.ETANOL, Acumulado(km = 120.0, arG = 8.0 * 8.7 * 809.0, segundos = 9000.0))), 3L)
        assertNull(misto.familia)
        assertNull(calibracaoDe(misto))
    }

    @Test
    fun fatorImpossivelNaoCalibra() {
        val t = trecho(real = 7.5, km = 300)
        // estimado 20 km/L contra real 7,5 => fator 2,67 (fora de 0,5..2,0)
        val resumo = ResumoDia(LocalDate.of(2026, 12, 5), Familia.ETANOL, Acumulado(km = 100.0, arG = 5.0 * 8.7 * 809.0, segundos = 9000.0))
        val c = compararTrecho(t, listOf(resumo), 1L)
        assertNull(calibracaoDe(c))
    }

    @Test
    fun fatorDaFamiliaPesaPelosKm() {
        val lista = listOf(
            CalibracaoTanque(1L, Familia.ETANOL, 100.0, 1.2),
            CalibracaoTanque(2L, Familia.ETANOL, 50.0, 1.5),
            CalibracaoTanque(3L, Familia.GASOLINA, 80.0, 0.9),
        )
        val e = fatorDaFamilia(Familia.ETANOL, lista)!!
        assertEquals(2, e.tanques)
        assertEquals((1.2 * 100 + 1.5 * 50) / 150.0, e.valor, 0.0001)
        assertEquals(0.9, fatorDaFamilia(Familia.GASOLINA, lista)!!.valor, 0.0001)
        assertNull(fatorDaFamilia(Familia.GASOLINA, emptyList()))
    }

    @Test
    fun calibracoesSobrevivemAoTextoEIgnoramLinhasRuins() {
        val lista = listOf(
            CalibracaoTanque(1_765_000_000_000L, Familia.ETANOL, 41.5, 1.21),
            CalibracaoTanque(1_766_000_000_000L, Familia.GASOLINA, 60.0, 0.93),
        )
        val texto = formatarCalibracoes(lista) + "\nlixo\nT|x|ETANOL|1|1.0\nT|5|ETANOL|10|9.9"
        val volta = lerCalibracoes(texto)
        assertEquals(2, volta.size)
        assertEquals(1.21, volta[0].fator, 0.0001)
        assertEquals(Familia.GASOLINA, volta[1].familia)
        assertEquals(60.0, volta[1].kmGravados, 0.001)
        assertTrue(lerCalibracoes(null).isEmpty())
    }

    @Test
    fun relatorioDeConsumoTemAsSecoesEOsNumeros() {
        val t = trecho(real = 7.5, km = 300)
        val resumo = ResumoDia(LocalDate.of(2026, 12, 5), Familia.ETANOL, Acumulado(amostras = 100, segundos = 4000.0, km = 90.0, arG = 10.0 * 8.7 * 809.0, segundosParado = 800.0, arGParado = 1000.0, velMaxKmh = 72.0))
        val c = compararTrecho(t, listOf(resumo), 9L)
        val texto = montarRelatorioConsumo(
            RelatorioConsumo(
                temAbastecimento = true,
                atual = TanqueAtual(LocalDateTime.of(2026, 12, 9, 16, 44), Combustivel.ETANOL, listOf(resumo)),
                tanques = listOf(c),
                dias = listOf(resumo),
                fatores = mapOf(Familia.ETANOL to FatorAjuste(1.2, 1)),
            ),
            "0.1.40",
            "09/12/2026 20:00",
        )
        assertTrue(texto.contains("RELATÓRIO DE CONSUMO OBD2 — BORDO 0.1.40"))
        assertTrue(texto.contains("TANQUE ATUAL"))
        assertTrue(texto.contains("POR TANQUE CHEIO"))
        assertTrue(texto.contains("POR DIA"))
        assertTrue(texto.contains("Etanol ×1,200"))
        assertTrue(texto.contains("Gasolina sem ajuste"))
        assertTrue(texto.contains("(calibra)"))
        assertTrue(texto.contains("05/12"))
        assertFalse(texto.contains("NaN"))
    }
}
