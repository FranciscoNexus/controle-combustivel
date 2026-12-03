package com.uso.combustivel.dominio

import org.junit.Assert.assertEquals
import org.junit.Test

class OcrLayoutTest {

    @Test
    fun juntaAsColunasQueEstaoNaMesmaAlturaDaEsquerdaParaADireita() {
        val linhas = listOf(
            LinhaOcr("227,48", 700, 102, 780, 122),
            LinhaOcr("ETANOL ADITIVADO", 10, 100, 300, 120),
            LinhaOcr("4,59", 600, 101, 650, 121),
            LinhaOcr("49,56", 400, 99, 470, 119),
            LinhaOcr("VALOR TOTAL R$ 227,48", 10, 160, 500, 182),
            LinhaOcr("QTD. TOTAL DE ITENS 1", 10, 130, 400, 150),
        )
        assertEquals(
            "ETANOL ADITIVADO 49,56 4,59 227,48\nQTD. TOTAL DE ITENS 1\nVALOR TOTAL R$ 227,48",
            reconstruirLinhas(linhas),
        )
    }

    @Test
    fun semPedacosDevolveTextoVazio() {
        assertEquals("", reconstruirLinhas(emptyList()))
    }
}
