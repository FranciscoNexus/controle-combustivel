package com.uso.combustivel.dominio

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class FormularioTest {

    @Test
    fun filtrarDecimalMantemSoUmaVirgulaELimitaCasas() {
        assertEquals("12,34", Numeros.filtrarDecimal("12.345,6", 2))
        assertEquals("4,899", Numeros.filtrarDecimal("4,8999", 3))
        assertEquals("1234", Numeros.filtrarDecimal("12,34", 0))
        assertEquals("", Numeros.filtrarDecimal("abc", 2))
    }

    @Test
    fun lerNumerosDigitados() {
        assertEquals(20410, Numeros.lerLitrosMl("20,41"))
        assertEquals(10000L, Numeros.lerCentavos("100"))
        assertEquals(4.899, Numeros.lerPreco("4,899")!!, 0.0000001)
        assertNull(Numeros.lerLitrosMl(""))
        assertNull(Numeros.lerCentavos("0"))
    }

    @Test
    fun formatarNumeros() {
        assertEquals("4,899", Numeros.formatar(4.899, 3))
        assertEquals("100,05", Numeros.formatarCentavos(10005))
        assertEquals("4,39", Numeros.formatarPreco(4.39))
        assertEquals("4,899", Numeros.formatarPreco(4.899))
        assertEquals("4,00", Numeros.formatarPreco(4.0))
    }

    @Test
    fun registrarEdicaoGuardaOsDoisUltimos() {
        var e = emptyList<CampoPreco>()
        e = registrarEdicao(e, CampoPreco.PRECO)
        e = registrarEdicao(e, CampoPreco.LITROS)
        assertEquals(listOf(CampoPreco.PRECO, CampoPreco.LITROS), e)
        e = registrarEdicao(e, CampoPreco.VALOR)
        assertEquals(listOf(CampoPreco.LITROS, CampoPreco.VALOR), e)
        e = registrarEdicao(e, CampoPreco.LITROS)
        assertEquals(listOf(CampoPreco.VALOR, CampoPreco.LITROS), e)
    }

    @Test
    fun calculaOValorAPartirDeLitrosEPreco() {
        val r = completarTres(
            ValoresDigitados(litros = "20", preco = "5", valor = ""),
            listOf(CampoPreco.PRECO, CampoPreco.LITROS),
        )
        assertEquals(CampoPreco.VALOR, r.calculado)
        assertEquals("100,00", r.valores.valor)
    }

    @Test
    fun calculaOsLitrosAPartirDoValorEDoPreco() {
        val r = completarTres(
            ValoresDigitados(litros = "", preco = "4", valor = "100"),
            listOf(CampoPreco.PRECO, CampoPreco.VALOR),
        )
        assertEquals(CampoPreco.LITROS, r.calculado)
        assertEquals("25,00", r.valores.litros)
    }

    @Test
    fun calculaOPrecoAPartirDeLitrosEValor() {
        val r = completarTres(
            ValoresDigitados(litros = "25", preco = "", valor = "100,00"),
            listOf(CampoPreco.LITROS, CampoPreco.VALOR),
        )
        assertEquals(CampoPreco.PRECO, r.calculado)
        assertEquals("4,00", r.valores.preco)
    }

    @Test
    fun comApenasUmCampoNaoCalculaNada() {
        val v = ValoresDigitados(litros = "", preco = "4,89", valor = "")
        val r = completarTres(v, listOf(CampoPreco.PRECO))
        assertNull(r.calculado)
        assertEquals(v, r.valores)
    }

    @Test
    fun terceiroCampoFicaVazioSeNaoDerParaCalcular() {
        val r = completarTres(
            ValoresDigitados(litros = "", preco = "4,89", valor = "30"),
            listOf(CampoPreco.PRECO, CampoPreco.LITROS),
        )
        assertEquals(CampoPreco.VALOR, r.calculado)
        assertEquals("", r.valores.valor)
    }
}
