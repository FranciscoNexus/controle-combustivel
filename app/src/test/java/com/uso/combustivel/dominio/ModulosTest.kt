package com.uso.combustivel.dominio

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ModulosTest {
    private fun linhas(vararg l: String) = Elm327.limpar(l.joinToString("\r"))

    @Test
    fun listaFixaSemFaixasArriscadas() {
        val e = Gmlan.ENDERECOS
        assertEquals(e.size, e.toSet().size)
        assertTrue(0x7E0 in e && 0x241 in e && 0x242 in e && 0x243 in e)
        assertFalse(0x7DF in e)
        // nada de varrer faixas: só 0x7E0..0x7E7 e 0x241..0x254
        assertTrue(e.all { it in 0x7E0..0x7E7 || it in 0x241..0x254 })
    }

    @Test
    fun enderecosDeRespostaEFiltro() {
        assertEquals(0x5E8, Gmlan.enderecoDaResposta(0x7E0))
        assertEquals(0x541, Gmlan.enderecoDaResposta(0x241))
        assertEquals(0x543, Gmlan.enderecoDaResposta(0x243))
        assertEquals(0x4E8, Gmlan.filtroDeRecebimento(0x7E0))
        assertEquals(0x441, Gmlan.filtroDeRecebimento(0x241))
    }

    @Test
    fun moduloPresente() {
        assertTrue(Gmlan.moduloPresente(linhas("641 01 7E")))
        assertTrue(Gmlan.moduloPresente(linhas("7E8 01 7E")))
        assertTrue(Gmlan.moduloPresente(linhas("641 03 7F 3E 12")))
        assertFalse(Gmlan.moduloPresente(linhas("NO DATA")))
        assertFalse(Gmlan.moduloPresente(linhas("7E8 06 41 00 BE 3E B8 13")))
        assertFalse(Gmlan.moduloPresente(emptyList()))
    }

    @Test
    fun carroceriaComUmaFalha() {
        // resposta real do Car Scanner (BCM 0x241): B3006 e o quadro de fim
        val r = Gmlan.interpretar(
            linhas("541 81 B0 06 02 19 00 00 00", "541 81 00 00 00 FF 00 00 00"),
            0x541,
        )
        val lista = (r as RespostaGm.Falhas).lista
        assertEquals(1, lista.size)
        assertEquals("B3006", lista[0].codigo)
        assertEquals("02 19", lista[0].estadoTexto)
    }

    @Test
    fun direcaoComCincoFalhas() {
        val r = Gmlan.interpretar(
            linhas(
                "542 81 C1 40 00 0D 00 00 00",
                "542 81 C1 21 00 0D 00 00 00",
                "542 81 C1 00 00 0D 00 00 00",
                "542 81 41 76 54 0D 00 00 00",
                "542 81 C4 15 71 0D 00 00 00",
                "542 81 00 00 00 FF 00 00 00",
            ),
            0x542,
        )
        val lista = (r as RespostaGm.Falhas).lista
        assertEquals(listOf("U0140", "U0121", "U0100", "C0176", "U0415"), lista.map { it.codigo })
        assertEquals("54 0D", lista[3].estadoTexto)
    }

    @Test
    fun semetFalhasEQuadrosSemEspacos() {
        assertEquals(RespostaGm.Falhas(emptyList()), Gmlan.interpretar(linhas("54381000000FFAAAAAA"), 0x543))
        assertEquals(RespostaGm.Falhas(emptyList()), Gmlan.interpretar(linhas("5E8 81 00 00 00 FF 00 00 00"), 0x5E8))
    }

    @Test
    fun ruidoENada() {
        assertEquals(RespostaGm.SemResposta, Gmlan.interpretar(linhas("NO DATA"), 0x541))
        assertEquals(RespostaGm.SemResposta, Gmlan.interpretar(emptyList(), 0x541))
        assertEquals(RespostaGm.SemResposta, Gmlan.interpretar(linhas("7E8 06 41 00 BE 3E B8 13"), 0x541))
        // quadro de outro módulo não vale
        assertEquals(RespostaGm.SemResposta, Gmlan.interpretar(linhas("542 81 C1 40 00 0D 00 00 00"), 0x541))
        assertEquals(RespostaGm.SemResposta, Gmlan.interpretar(linhas("CAN ERROR"), 0x541))
    }

    @Test
    fun repetidaUmaVezSo() {
        val r = Gmlan.interpretar(linhas("541 81 B0 06 02 19 00 00 00", "541 81 B0 06 02 19 00 00 00"), 0x541)
        assertEquals(1, (r as RespostaGm.Falhas).lista.size)
    }

    @Test
    fun relatorio() {
        val r = ResultadoModulos(
            lidoEmMs = 1L,
            modulos = listOf(
                ModuloLido(0x241, 0x541, Gmlan.interpretar(linhas("541 81 B0 06 02 19 00 00 00"), 0x541), "5418 1B0..."),
                ModuloLido(0x243, 0x543, RespostaGm.Falhas(emptyList()), ""),
                ModuloLido(0x244, 0x544, RespostaGm.SemResposta, ""),
            ),
        )
        val t = Gmlan.montarRelatorio(r, "0.1.44", "ISO 15765-4 CAN", { "H$it" })
        assertTrue(t.contains("BORDO 0.1.44"))
        assertTrue(t.contains("Carroceria (BCM) (pedido 0x241, resposta 0x541)"))
        assertTrue(t.contains("B3006 — Sensor do capô"))
        assertTrue(t.contains("estado cru: 02 19"))
        assertTrue(t.contains("ABS / freios"))
        assertTrue(t.contains("nenhuma falha"))
        assertTrue(t.contains("GMLAN A9 81"))
    }
}
