package com.uso.combustivel.dominio

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ModulosTest {
    private fun linhas(vararg l: String) = Elm327.limpar(l.joinToString("\r"))

    @Test
    fun candidatosComecamPelosPadraoESemOBroadcast() {
        val padrao = Uds.candidatos(false)
        assertEquals(0x7E0, padrao.first())
        assertEquals(0x7E7, padrao[7])
        assertFalse(0x7DF in padrao)
        assertEquals(256 - 1, padrao.size)
        assertEquals(padrao.size, padrao.toSet().size)
        val ampla = Uds.candidatos(true)
        assertEquals(padrao.size + 256 + 256, ampla.size)
        assertTrue(0x241 in ampla && 0x641 in ampla)
    }

    @Test
    fun enderecoDeQuemResponde() {
        assertEquals(0x7E8, Uds.enderecoDaResposta(linhas("7E8 03 59 02 FF")))
        assertEquals(0x7A9, Uds.enderecoDaResposta(linhas("7A9 03 7F 19 11")))
        assertEquals(0x7A9, Uds.enderecoDaResposta(linhas("7A9 10 0A 59 02 FF C1 40 20")))
        assertNull(Uds.enderecoDaResposta(linhas("NO DATA")))
        assertNull(Uds.enderecoDaResposta(linhas("7E8 06 41 00 BE 3E B8 13")))
        assertNull(Uds.enderecoDaResposta(linhas("CAN ERROR")))
    }

    @Test
    fun semFalhas() {
        assertEquals(RespostaUds.Falhas(emptyList()), Uds.interpretar(linhas("59 02 FF")))
        assertEquals(RespostaUds.Falhas(emptyList()), Uds.interpretar(linhas("59 02 FF 00 00 00 00")))
    }

    @Test
    fun lePrimeiraEMaisFalhas() {
        // B3006 histórica, no formato do Car Scanner: [0xB006] tipo 0x02
        val r = Uds.interpretar(linhas("59 02 FF B0 06 02 28"))
        val lista = (r as RespostaUds.Falhas).lista
        assertEquals(1, lista.size)
        assertEquals("B3006", lista[0].codigo)
        assertEquals(0x02, lista[0].tipoDeFalha)
        assertFalse(lista[0].ativa)
        assertTrue(lista[0].confirmada)
    }

    @Test
    fun respostaLongaEmVariosQuadros() {
        val r = Uds.interpretar(
            linhas("00F", "0: 59 02 FF C1 40 00 2F", "1: C1 21 00 2F C1 00 00", "2: 2F C4 15 71 2F 00 00"),
        )
        val lista = (r as RespostaUds.Falhas).lista
        assertEquals(listOf("U0140", "U0121", "U0100", "U0415"), lista.map { it.codigo })
        assertTrue(lista.all { it.ativa })
        assertEquals(0x71, lista[3].tipoDeFalha)
    }

    @Test
    fun recusaENada() {
        assertEquals(RespostaUds.Negativa(0x31), Uds.interpretar(linhas("7F 19 31")))
        assertEquals(RespostaUds.SemResposta, Uds.interpretar(linhas("NO DATA")))
        assertEquals(RespostaUds.SemResposta, Uds.interpretar(emptyList()))
        // se veio recusa de "pendente" e depois a lista, vale a lista
        assertTrue(Uds.interpretar(linhas("7F 19 78", "59 02 FF")) is RespostaUds.Falhas)
    }

    @Test
    fun conhecidosSalvosELidos() {
        val t = Uds.formatarConhecidos(listOf(0x7A1 to 0x7A9, 0x7E0 to 0x7E8))
        assertEquals("7A1:7A9,7E0:7E8", t)
        assertEquals(listOf(0x7A1 to 0x7A9, 0x7E0 to 0x7E8), Uds.lerConhecidos(t))
        assertTrue(Uds.lerConhecidos("lixo,12:34,ZZ:1").isEmpty())
        assertTrue(Uds.lerConhecidos(null).isEmpty())
    }

    @Test
    fun relatorio() {
        val r = ResultadoModulos(
            lidoEmMs = 1L,
            modulos = listOf(
                ModuloLido(0x7A1, 0x7A9, Uds.interpretar(linhas("59 02 FF B0 06 02 28")), "590 2FFB0060228"),
                ModuloLido(0x7B0, 0x7B8, RespostaUds.Negativa(0x31), "7F1931"),
            ),
            buscaAmpliada = false,
            varreu = true,
        )
        val t = Uds.montarRelatorio(r, "0.1.43", "ISO 15765-4 CAN", { "H$it" })
        assertTrue(t.contains("BORDO 0.1.43"))
        assertTrue(t.contains("Módulo 0x7A1 (pedido 0x7A1, resposta 0x7A9)"))
        assertTrue(t.contains("B3006 — Sensor do capô"))
        assertTrue(t.contains("histórica"))
        assertTrue(t.contains("recusou ler as falhas (código 0x31)"))
        assertTrue(t.contains("Busca padrão"))
    }
}
