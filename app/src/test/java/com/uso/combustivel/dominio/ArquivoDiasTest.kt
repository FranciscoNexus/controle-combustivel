package com.uso.combustivel.dominio

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class ArquivoDiasTest {
    private fun dia(d: Int) = LocalDate.of(2026, 12, d)

    private fun resumo(d: Int, f: Familia = Familia.ETANOL, km: Double = 10.0, ar: Double = 500.0) =
        ResumoDia(dia(d), f, Acumulado(amostras = 100, segundos = 600.0, km = km, arG = ar, segundosParado = 100.0, arGParado = 50.0, velMaxKmh = 70.0))

    @Test
    fun guardaELeDeVolta() {
        val lista = listOf(
            DiaGuardado(resumo(9), true),
            DiaGuardado(resumo(11, Familia.GASOLINA, 79.3, 9876.5), false),
        )
        val lido = lerDiasGuardados(formatarDiasGuardados(lista))
        assertEquals(2, lido.size)
        assertEquals(dia(9), lido[0].resumo.dia)
        assertTrue(lido[0].completo)
        assertFalse(lido[1].completo)
        assertEquals(Familia.GASOLINA, lido[1].resumo.familia)
        assertEquals(79.3, lido[1].resumo.acum.km, 0.001)
        assertEquals(9876.5, lido[1].resumo.acum.arG, 0.01)
        assertEquals(70.0, lido[1].resumo.acum.velMaxKmh, 0.01)
        assertEquals(100, lido[1].resumo.acum.amostras)
    }

    @Test
    fun linhasRuinsSaoIgnoradas() {
        assertTrue(lerDiasGuardados(null).isEmpty())
        assertTrue(lerDiasGuardados("lixo\nD|2026-12-09|ETANOL|1|x|1|1|1|1|1|1\nD|2026-12-09|XYZ|1|1|1|1|1|1|1|1").isEmpty())
    }

    @Test
    fun diaTerminadoViraCompletoEHojeNao() {
        val r = mesclarDiasGuardados(emptyList(), listOf(resumo(9), resumo(11)), hoje = dia(11), primeiroDiaCompleto = dia(1))
        assertTrue(r.first { it.resumo.dia == dia(9) }.completo)
        assertFalse(r.first { it.resumo.dia == dia(11) }.completo)
    }

    @Test
    fun calculoNovoTrocaOQueHaviaDoDia() {
        val antes = listOf(DiaGuardado(resumo(11, Familia.ETANOL, 10.0), false), DiaGuardado(resumo(11, Familia.GASOLINA, 5.0), false))
        val r = mesclarDiasGuardados(antes, listOf(resumo(11, Familia.ETANOL, 20.0)), hoje = dia(11), primeiroDiaCompleto = dia(1))
        assertEquals(1, r.size)
        assertEquals(20.0, r[0].resumo.acum.km, 0.001)
    }

    @Test
    fun diaParcialNaoApagaOQueJaEstavaGuardado() {
        val antes = listOf(DiaGuardado(resumo(9, km = 17.1), true))
        // as leituras do começo do dia 9 já foram apagadas: o cálculo só enxerga um pedaço
        val r = mesclarDiasGuardados(antes, listOf(resumo(9, km = 3.0)), hoje = dia(40 - 10), primeiroDiaCompleto = dia(10))
        assertEquals(17.1, r.single().resumo.acum.km, 0.001)
        assertTrue(r.single().completo)
    }

    @Test
    fun diaParcialSemNadaGuardadoEntraComoIncompleto() {
        val r = mesclarDiasGuardados(emptyList(), listOf(resumo(9, km = 3.0)), hoje = dia(20), primeiroDiaCompleto = dia(10))
        assertEquals(3.0, r.single().resumo.acum.km, 0.001)
        assertFalse(r.single().completo)
    }

    @Test
    fun esqueceDiasMuitoAntigos() {
        val velho = DiaGuardado(ResumoDia(LocalDate.of(2025, 1, 1), Familia.ETANOL, Acumulado(km = 5.0)), true)
        val r = mesclarDiasGuardados(listOf(velho), emptyList(), hoje = dia(11), primeiroDiaCompleto = dia(1))
        assertTrue(r.isEmpty())
    }

    @Test
    fun ultimoCompleto() {
        assertNull(ultimoDiaCompleto(emptyList()))
        val l = listOf(DiaGuardado(resumo(9), true), DiaGuardado(resumo(11), false), DiaGuardado(resumo(10), true))
        assertEquals(dia(10), ultimoDiaCompleto(l))
    }
}
