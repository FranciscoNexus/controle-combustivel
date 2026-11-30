package com.uso.combustivel.dominio

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.math.BigDecimal
import java.time.YearMonth

/**
 * Confere o motor de cálculo contra o que o Drivvo mostrou para os mesmos 70 abastecimentos
 * (29/07/2025 a 19/11/2026). O arquivo é o histórico transcrito dos prints do Drivvo.
 */
class HistoricoDrivvoTest {

    private val texto: String = javaClass.classLoader!!
        .getResourceAsStream("historico-drivvo.csv")!!
        .bufferedReader(Charsets.UTF_8)
        .readText()

    private val resultado = Csv.importar(texto)
    private val lista = resultado.abastecimentos
    private val resumo = resumir(lista)

    /** Média km/L que o Drivvo exibiu em cada registro (coluna 8), pelo odômetro. */
    private val mediaDrivvoPorOdometro: Map<Int, Double> = texto.lines()
        .filter { it.isNotBlank() }
        .drop(1)
        .map { Csv.dividirLinha(it) }
        .filter { it.size > 7 && it[7].isNotBlank() }
        .associate { it[1].toInt() to it[7].toDouble() }

    private fun centavos(valor: String): Long = BigDecimal(valor).movePointRight(2).toLong()

    @Test
    fun importaOs70RegistrosSemErros() {
        assertEquals(emptyList<ErroLinha>(), resultado.erros)
        assertEquals(70, lista.size)
        assertEquals(62, lista.count { it.tanqueCheio })
    }

    @Test
    fun totaisBatemComORelatorio() {
        assertEquals(1_426_345L, resumo.totalPagoCentavos) // R$ 14.263,45
        assertEquals(2_952_470L, resumo.totalLitrosMl) // relatório: 2.952,48 (arredondamento do Drivvo)
        assertEquals(26_025, resumo.kmNosTrechos) // 139.019 - 112.994
    }

    @Test
    fun mediaGeralPrecoMedioECustoPorKm() {
        assertEquals(8.96, resumo.mediaKmL!!, 0.005)
        assertEquals(4.83, resumo.precoMedioLitro!!, 0.005)
        // O relatório do Drivvo mostra 0,55 porque divide por tudo, inclusive o 1º abastecimento.
        // O Bordo usa só o que está nos trechos (sem o 1º): 0,54.
        assertEquals(0.54, resumo.custoPorKm!!, 0.005)
    }

    @Test
    fun cadaTrechoTemAMesmaMediaDoDrivvo() {
        assertEquals(61, resumo.trechos.size)
        for (t in resumo.trechos) {
            val esperado = mediaDrivvoPorOdometro.getValue(t.fim.odometroKm)
            assertEquals("trecho até ${t.fim.dataHora}", esperado, t.mediaKmL!!, 0.015)
            // O Drivvo repete a mesma média nos abastecimentos parciais do trecho.
            for (parcial in t.abastecimentos) {
                assertEquals(esperado, mediaDrivvoPorOdometro.getValue(parcial.odometroKm), 0.0001)
            }
        }
    }

    @Test
    fun gastoMensalBateComOsCartoesDoDrivvo() {
        val esperado = mapOf(
            "2025-07" to "207.98", "2025-08" to "1056.31", "2025-09" to "1168.18", "2025-10" to "1156.56",
            "2025-11" to "1020.05", "2025-12" to "674.77", "2026-01" to "977.19", "2026-02" to "576.99",
            "2026-03" to "1144.19", "2026-04" to "1540.41", "2026-05" to "601.98", "2026-06" to "525.20",
            "2026-07" to "1207.82", "2026-08" to "359.97", "2026-09" to "923.30", "2026-10" to "704.13",
            "2026-11" to "418.42",
        ).mapKeys { YearMonth.parse(it.key) }.mapValues { centavos(it.value) }

        val obtido = lista.groupBy { YearMonth.from(it.dataHora) }
            .mapValues { (_, doMes) -> doMes.sumOf { it.valorPagoCentavos } }

        assertEquals(esperado, obtido)
    }

    @Test
    fun trechosComTrocaDeCombustivelSaoMarcados() {
        assertEquals(10, resumo.trechosMistos)
        val datasMistas = resumo.trechos.filter { it.misto }.map { it.fim.dataHora.toLocalDate().toString() }
        assertEquals(
            listOf(
                "2025-08-10", "2025-10-07", "2025-11-03", "2026-01-04", "2026-01-16",
                "2026-03-28", "2026-04-19", "2026-04-29", "2026-07-19", "2026-07-26",
            ),
            datasMistas,
        )
    }

    @Test
    fun mediaPorCombustivelSoUsaTrechosSemMistura() {
        val etanol = resumo.porFamilia.single { it.familia == Familia.ETANOL }
        val gasolina = resumo.porFamilia.single { it.familia == Familia.GASOLINA }
        assertEquals(31, etanol.trechos)
        assertEquals(20, gasolina.trechos)
        assertEquals(7.57, etanol.mediaKmL!!, 0.01)
        assertEquals(10.61, gasolina.mediaKmL!!, 0.01)
        assertEquals(0.516, etanol.custoPorKm!!, 0.002)
        assertEquals(0.578, gasolina.custoPorKm!!, 0.002)
        assertTrue(resumo.trechos.none { it.misto && it.familia != null })
    }

    @Test
    fun exportarEImportarDeNovoNaoMudaNada() {
        val volta = Csv.importar(Csv.exportar(lista))
        assertEquals(emptyList<ErroLinha>(), volta.erros)
        assertEquals(ordenar(lista), volta.abastecimentos)
    }
}
