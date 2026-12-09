package com.uso.combustivel.dominio

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class DtcTest {
    private fun linhas(vararg l: String) = Elm327.limpar(l.joinToString("\r"))

    @Test
    fun codigoDosDoisBytes() {
        assertEquals("P0133", Dtc.codigo(0x01, 0x33))
        assertEquals("P0420", Dtc.codigo(0x04, 0x20))
        assertEquals("U0140", Dtc.codigo(0xC1, 0x40))
        assertEquals("C0176", Dtc.codigo(0x41, 0x76))
        assertEquals("B3006", Dtc.codigo(0xB0, 0x06))
        assertEquals("P1A2B", Dtc.codigo(0x1A, 0x2B))
    }

    @Test
    fun canSemFalhas() {
        val r = Dtc.interpretar(linhas("43 00", ">"), 0x43, can = true)
        assertEquals(LeituraFalhas.Codigos(emptyList()), r)
        // com enchimento de zeros do quadro CAN
        val r2 = Dtc.interpretar(linhas("43 00 00 00 00 00 00"), 0x43, can = true)
        assertEquals(LeituraFalhas.Codigos(emptyList()), r2)
    }

    @Test
    fun canDuasFalhasEmUmQuadro() {
        val r = Dtc.interpretar(linhas("43 02 01 33 04 20 00"), 0x43, can = true)
        assertEquals(LeituraFalhas.Codigos(listOf("P0133", "P0420")), r)
    }

    @Test
    fun canRespostaLongaEmVariosQuadros() {
        val r = Dtc.interpretar(
            linhas("00A", "0: 43 03 01 33 02 17", "1: 03 00 00 00 00 00"),
            0x43,
            can = true,
        )
        assertEquals(LeituraFalhas.Codigos(listOf("P0133", "P0217", "P0300")), r)
    }

    @Test
    fun semCanNaoTemByteDeQuantidade() {
        val r = Dtc.interpretar(linhas("43 01 33 04 20 00 00"), 0x43, can = false)
        assertEquals(LeituraFalhas.Codigos(listOf("P0133", "P0420")), r)
    }

    @Test
    fun duasCentraisSemRepetir() {
        val r = Dtc.interpretar(linhas("43 01 01 33 00 00 00", "43 01 01 33 00 00 00"), 0x43, can = true)
        assertEquals(LeituraFalhas.Codigos(listOf("P0133")), r)
    }

    @Test
    fun modoSeteUsaOutroByteDeResposta() {
        val r = Dtc.interpretar(linhas("47 01 03 01 00 00 00"), 0x47, can = true)
        assertEquals(LeituraFalhas.Codigos(listOf("P0301")), r)
        // resposta do modo 03 não vale para o modo 07
        assertEquals(LeituraFalhas.SemResposta, Dtc.interpretar(linhas("43 00"), 0x47, can = true))
    }

    @Test
    fun semDadosERecusa() {
        assertEquals(LeituraFalhas.NaoSuportado, Dtc.interpretar(linhas("NO DATA", ">"), 0x4A, can = true))
        assertEquals(LeituraFalhas.NaoSuportado, Dtc.interpretar(linhas("7F 0A 11"), 0x4A, can = true))
        assertEquals(LeituraFalhas.SemResposta, Dtc.interpretar(emptyList(), 0x43, can = true))
        assertEquals(LeituraFalhas.SemResposta, Dtc.interpretar(linhas("CAN ERROR"), 0x43, can = true))
    }

    @Test
    fun apagar() {
        assertEquals(ResultadoApagar.APAGADO, Dtc.interpretarApagar(linhas("44", ">")))
        assertEquals(ResultadoApagar.RECUSADO, Dtc.interpretarApagar(linhas("7F 04 22")))
        assertEquals(ResultadoApagar.SEM_RESPOSTA, Dtc.interpretarApagar(linhas("NO DATA")))
        assertEquals(ResultadoApagar.SEM_RESPOSTA, Dtc.interpretarApagar(emptyList()))
    }

    @Test
    fun luzDeInjecao() {
        assertEquals(StatusMil(true, 2), Dtc.statusMil(byteArrayOf(0x82.toByte(), 0x07, 0xE5.toByte(), 0x00)))
        assertEquals(StatusMil(false, 0), Dtc.statusMil(byteArrayOf(0x00, 0x07)))
        assertNull(Dtc.statusMil(null))
    }

    @Test
    fun protocoloCan() {
        assertTrue(Dtc.protocoloEhCan("ISO 15765-4 CAN (11 bits, 500 kbps)"))
        assertFalse(Dtc.protocoloEhCan("ISO 9141-2"))
        assertFalse(Dtc.protocoloEhCan(null))
    }

    @Test
    fun descricoes() {
        assertTrue(Dtc.descrever("P0420").contains("Catalisador"))
        assertTrue(Dtc.conhecido("p0300"))
        val generica = Dtc.descrever("P1234")
        assertTrue(generica.contains("fabricante"))
        assertTrue(Dtc.descrever("P0999").contains("câmbio") || Dtc.descrever("P0999").contains("padrão"))
        assertTrue(Dtc.descrever("P0555").contains("velocidade") || Dtc.descrever("P0555").contains("marcha"))
        assertEquals("P0133 — ${Dtc.descrever("P0133")}", Dtc.linha("P0133"))
    }

    @Test
    fun limpezaSalvaELida() {
        val t = formatarLimpeza(1_000L, listOf("P0133", "P0420"))
        assertEquals(1_000L to listOf("P0133", "P0420"), lerLimpeza(t))
        assertEquals(5L to emptyList<String>(), lerLimpeza(formatarLimpeza(5L, emptyList())))
        assertNull(lerLimpeza(null))
        assertNull(lerLimpeza("lixo"))
    }

    @Test
    fun relatorio() {
        val r = ResultadoFalhas(
            lidoEmMs = 10L,
            mil = StatusMil(true, 1),
            armazenadas = listOf("P0420"),
            pendentes = emptyList(),
            permanentes = null,
        )
        val texto = montarRelatorioFalhas(r, "0.1.41", "ISO 15765-4 CAN", 7L to listOf("P0133")) { "H$it" }
        assertTrue(texto.contains("BORDO 0.1.41"))
        assertTrue(texto.contains("ACESA"))
        assertTrue(texto.contains("P0420 — Catalisador"))
        assertTrue(texto.contains("Pendentes (ainda não confirmadas):\n  nenhuma"))
        assertTrue(texto.contains("(o carro não informa)"))
        assertTrue(texto.contains("Última limpeza feita pelo app: H7"))
        assertTrue(texto.contains("P0133 — Sonda lambda 1"))
    }

    @Test
    fun resultadoTemFalhas() {
        val limpo = ResultadoFalhas(1L, StatusMil(false, 0), emptyList(), emptyList(), emptyList())
        assertFalse(limpo.temFalhas)
        assertTrue(limpo.copy(armazenadas = listOf("P0133")).temFalhas)
        assertTrue(limpo.copy(mil = StatusMil(true, 0)).temFalhas)
    }
}
