package com.uso.combustivel.ui

import com.uso.combustivel.dominio.CampoPreco
import com.uso.combustivel.dominio.Combustivel
import com.uso.combustivel.dominio.CupomLido
import com.uso.combustivel.dominio.FormaPagamento
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDateTime

class EstadoAbastecerCupomTest {

    private val emissao = LocalDateTime.of(2026, 11, 30, 21, 19, 4)

    private val cupom1 = CupomLido(
        chave = null,
        cnpj = "29404716000217",
        dataHora = emissao,
        combustivel = Combustivel.ETANOL,
        litrosMl = 49_560,
        precoUnitario = 4.59,
        totalCentavos = 22_748L,
        descontoCentavos = 991L,
        pagoCentavos = 21_757L,
        formaPagamento = FormaPagamento.DINHEIRO,
        avisos = emptyList(),
    )

    @Test
    fun preencheOFormularioComOCupomDeOutroDia() {
        val e = EstadoAbastecer(odometro = "139355", tanqueCheio = true)
            .comCupom(cupom1, LocalDateTime.of(2026, 12, 1, 10, 0), "Posto BCA Ipiranga (Pedro Taques)")
        assertEquals(Combustivel.ETANOL, e.combustivel)
        assertEquals("49,56", e.litros)
        assertEquals("217,57", e.valor)
        assertEquals("227,48", e.bruto)
        assertEquals("4,39", e.preco)
        assertFalse(e.precoAutomatico)
        assertEquals(listOf(CampoPreco.LITROS, CampoPreco.VALOR), e.editados)
        assertTrue(e.dataHoraManual)
        assertEquals(emissao, e.dataHora)
        assertEquals("Posto BCA Ipiranga (Pedro Taques)", e.posto)
        assertEquals("29404716000217", e.cnpjPosto)
        assertEquals(FormaPagamento.DINHEIRO, e.pagamento)
        // o odômetro e o tipo de tanque continuam com o usuário
        assertEquals("139355", e.odometro)
        assertTrue(e.tanqueCheio)
        assertEquals(139_355, e.odometroKm)
        assertEquals(49_560, e.litrosMl)
        assertEquals(21_757L, e.valorCentavos)
        assertTrue(e.valido)
    }

    @Test
    fun cupomDeAgoraMantemADataAutomaticaELocalizacao() {
        val agora = emissao.plusMinutes(10)
        val antes = EstadoAbastecer(latitude = -23.4, longitude = -51.9, posto = "Posto do GPS", postoReconhecido = true)
        val e = antes.comCupom(cupom1, agora, null)
        assertFalse(e.dataHoraManual)
        assertEquals(-23.4, e.latitude!!, 0.0001)
        assertEquals("Posto do GPS", e.posto)
    }

    @Test
    fun cupomAntigoTiraALocalizacaoPorqueOUsuarioJaSaiuDoPosto() {
        val antes = EstadoAbastecer(latitude = -23.4, longitude = -51.9, posto = "Posto do GPS", postoReconhecido = true)
        val e = antes.comCupom(cupom1, emissao.plusHours(3), null)
        assertTrue(e.dataHoraManual)
        assertNull(e.latitude)
        assertEquals("", e.posto)
        // CNPJ sem nome: o formulário guarda o CNPJ para ligar ao nome que o usuário digitar
        assertEquals("29404716000217", e.cnpjPosto)
    }

    @Test
    fun soComLitrosCalculaOValorComOPrecoJaSugerido() {
        val parcial = cupom1.copy(pagoCentavos = null, totalCentavos = null, descontoCentavos = null)
        val e = EstadoAbastecer(preco = "4,5", editados = listOf(CampoPreco.PRECO)).comCupom(parcial, emissao.plusDays(1), null)
        assertEquals("49,56", e.litros)
        assertEquals("223,02", e.valor)
    }

    @Test
    fun semDescontoNoCupomLimpaOValorSemDesconto() {
        val semDesconto = cupom1.copy(descontoCentavos = null, totalCentavos = 21_757L)
        val e = EstadoAbastecer(bruto = "300,00").comCupom(semDesconto, emissao.plusDays(1), null)
        assertEquals("", e.bruto)
    }
}
