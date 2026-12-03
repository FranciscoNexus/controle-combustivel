package com.uso.combustivel.dominio

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDateTime

class CupomTest {

    private val chave1 = "41261129404716000217650040002337751006711602"

    /** Cupom 1 (30/11/2026, BCA Ipiranga), com a linha do item inteira. */
    private val cupom1 = """
        POSTO BCA F1
        AUTO POSTO BCA LUIZIANA LTDA
        CNPJ: 29.404.716/0002-17
        AV. PEDRO TAQUES, 2041 - MARINGÁ - PR
        DANFE NFC-e - Documento Auxiliar da Nota Fiscal de Consumidor Eletrônica
        CÓDIGO DESCRIÇÃO QTDE UN VL UNIT VL TOTAL
        1 ETANOL ADITIVADO IPIMAX 49,56 LT 4,59 227,48
        #BC:15#BB:3#TQ:6#EI:977432#EF:977482#ANP:810101001#
        QTD. TOTAL DE ITENS 1
        VALOR TOTAL R$ 227,48
        DESCONTO (Value): R$ 9,91
        VALOR A PAGAR R$ 217,57
        FORMA DE PAGAMENTO VALOR PAGO
        Dinheiro 217,57
        Troco 0,00
        Consulte pela Chave de Acesso em http://www.fazenda.pr.gov.br/nfce/consulta
        CHAVE DE ACESSO
        4126 1129 4047 1600 0217
        6500 4000 2337 7510 0671 1602
        Consumidor não identificado
        NFC-e nº 000233775 Série 004 30/11/2026 21:19:04
        Protocolo de autorização: 141260000012345
        Data de autorização 30/11/2026 21:19:11
    """.trimIndent()

    private fun confereCupom1(c: CupomLido) {
        assertEquals(chave1, c.chave)
        assertEquals("29404716000217", c.cnpj)
        assertEquals(LocalDateTime.of(2026, 11, 30, 21, 19, 4), c.dataHora)
        assertEquals(Combustivel.ETANOL, c.combustivel)
        assertEquals(49_560, c.litrosMl)
        assertEquals(4.59, c.precoUnitario!!, 0.0001)
        assertEquals(22_748L, c.totalCentavos)
        assertEquals(991L, c.descontoCentavos)
        assertEquals(21_757L, c.pagoCentavos)
        assertEquals(FormaPagamento.DINHEIRO, c.formaPagamento)
        assertTrue(c.avisos.isEmpty())
    }

    @Test
    fun leOCupom1ComAColunaNaMesmaLinha() {
        confereCupom1(interpretarCupom(cupom1))
    }

    @Test
    fun leOCupom1ComAsColunasEmLinhasSeparadas() {
        val separado = cupom1.replace(
            "1 ETANOL ADITIVADO IPIMAX 49,56 LT 4,59 227,48",
            "ETANOL ADITIVADO IPIMAX\n49,56\nLT\n4,59\n227,48",
        )
        confereCupom1(interpretarCupom(separado))
    }

    @Test
    fun acharAChaveMesmoSemTextoDoCupomUsandoOQrCode() {
        val qr = "http://www.fazenda.pr.gov.br/nfce/qrcode?p=$chave1|2|1|1|0123456789ABCDEF0123456789ABCDEF01234567"
        val c = interpretarCupom("ETANOL 10,00 LT 5,00 50,00", qr)
        assertEquals(chave1, c.chave)
        assertEquals("29404716000217", c.cnpj)
    }

    @Test
    fun chaveComDigitoErradoNaoValeENaoDaCnpj() {
        val errada = chave1.dropLast(1) + "3"
        assertFalse(Cupom.chaveValida(errada))
        assertTrue(Cupom.chaveValida(chave1))
        assertNull(Cupom.chaveDe("CHAVE $errada"))
    }

    @Test
    fun cnpjValido() {
        assertTrue(Cupom.cnpjValido("29404716000217"))
        assertFalse(Cupom.cnpjValido("29404716000218"))
        assertFalse(Cupom.cnpjValido("11111111111111"))
        assertFalse(Cupom.cnpjValido("123"))
    }

    @Test
    fun usaAMaisAntigaDasDatasDoMesDaChaveEIgnoraOutras() {
        val c = interpretarCupom("VALIDADE 01/01/2020 10:00\n$cupom1")
        assertEquals(LocalDateTime.of(2026, 11, 30, 21, 19, 4), c.dataHora)
    }

    @Test
    fun avisaQuandoADataNaoBateComAChave() {
        val c = interpretarCupom(cupom1.replace("30/11/2026", "15/05/2025"))
        assertTrue(AvisoCupom.DATA_DIFERENTE_DA_CHAVE in c.avisos)
    }

    @Test
    fun gasolinaAditivadaEGasolinaComum() {
        val adit = interpretarCupom("GASOLINA ADITIVADA 40,000 LT 6,299 251,96\nVALOR TOTAL R\$ 251,96\nVALOR A PAGAR R\$ 251,96\nPIX 251,96")
        assertEquals(Combustivel.GASOLINA_ADITIVADA, adit.combustivel)
        assertEquals(40_000, adit.litrosMl)
        assertEquals(25_196L, adit.pagoCentavos)
        assertNull(adit.descontoCentavos)
        assertEquals(FormaPagamento.PIX, adit.formaPagamento)

        val comum = interpretarCupom("GASOLINA COMUM 30,12 L 6,19 186,44\nVALOR TOTAL R\$ 186,44\nVALOR A PAGAR R\$ 186,44\nCARTAO DE CREDITO 186,44")
        assertEquals(Combustivel.GASOLINA_COMUM, comum.combustivel)
        assertEquals(30_120, comum.litrosMl)
        assertEquals(18_644L, comum.pagoCentavos)
        assertEquals(FormaPagamento.CREDITO, comum.formaPagamento)
    }

    @Test
    fun valoresComMilharENumerosComPontoDecimal() {
        val c = interpretarCupom("ETANOL 49.56 4.59 227.48\nVALOR TOTAL R\$ 1.227,48\nVALOR A PAGAR R\$ 1.227,48")
        assertEquals(49_560, c.litrosMl)
        assertEquals(22_748L, c.totalCentavos.takeIf { AvisoCupom.OUTROS_ITENS in c.avisos })
    }

    @Test
    fun dieselNaoEhSuportado() {
        val c = interpretarCupom("DIESEL S10 50,00 LT 6,00 300,00\nVALOR TOTAL R\$ 300,00\nVALOR A PAGAR R\$ 300,00")
        assertNull(c.combustivel)
        assertTrue(AvisoCupom.COMBUSTIVEL_NAO_SUPORTADO in c.avisos)
    }

    @Test
    fun notaComOutrosItensUsaSoOValorDoCombustivel() {
        val c = interpretarCupom(
            """
            1 ETANOL 40,00 LT 4,50 180,00
            2 AGUA MINERAL 1 UN 3,50 3,50
            VALOR TOTAL R$ 183,50
            VALOR A PAGAR R$ 183,50
            Dinheiro 183,50
            """.trimIndent(),
        )
        assertEquals(40_000, c.litrosMl)
        assertEquals(18_000L, c.pagoCentavos)
        assertTrue(AvisoCupom.OUTROS_ITENS in c.avisos)
    }

    @Test
    fun descontoSemLinhaDeDescontoSaiDaDiferencaEntreTotalEPago() {
        val c = interpretarCupom("ETANOL 40,00 LT 4,50 180,00\nVALOR TOTAL R\$ 180,00\nVALOR A PAGAR R\$ 171,00")
        assertEquals(900L, c.descontoCentavos)
        assertEquals(17_100L, c.pagoCentavos)
        assertEquals(18_000L, c.totalCentavos)
    }

    @Test
    fun linhaDeDescontoSemValorNaoPegaOValorDaLinhaSeguinte() {
        val c = interpretarCupom("ETANOL 40,00 LT 4,50 180,00\nVALOR TOTAL R\$ 180,00\nDESCONTO R\$\nVALOR A PAGAR R\$ 180,00")
        assertNull(c.descontoCentavos)
        assertEquals(18_000L, c.pagoCentavos)
    }

    @Test
    fun semContaQueFecheAvisaEUsaOsLitrosComUnidade() {
        val c = interpretarCupom("ETANOL 40,00 LT 4,50 999,99\nVALOR TOTAL R\$ 180,00\nVALOR A PAGAR R\$ 180,00")
        assertTrue(AvisoCupom.CONTA_NAO_BATE in c.avisos)
        assertEquals(40_000, c.litrosMl)
    }

    @Test
    fun textoSemNadaDeCupomNaoQuebra() {
        val c = interpretarCupom("")
        assertFalse(c.encontrouAlgo)
        assertNull(c.chave)
        assertNull(c.litrosMl)
    }

    @Test
    fun escondeOCpfNoTextoMostrado() {
        val texto = "CPF: 123.456.789-09\nCONSUMIDOR CPF 12345678909 FIM"
        val oculto = Cupom.ocultarCpf(texto)
        assertFalse(oculto.contains("123.456.789-09"))
        assertFalse(oculto.contains("12345678909"))
        assertTrue(oculto.contains("***.***.***-**"))
    }

    @Test
    fun melhorLeituraTemMaiorPontuacao() {
        val boa = interpretarCupom(cupom1)
        val ruim = interpretarCupom("LIXO")
        assertTrue(boa.pontuacao > ruim.pontuacao)
    }
}
