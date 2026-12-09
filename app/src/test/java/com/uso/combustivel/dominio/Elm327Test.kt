package com.uso.combustivel.dominio

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class Elm327Test {

    @Test
    fun limparTiraEspacosPromptESearching() {
        val linhas = Elm327.limpar("SEARCHING...\r41 0C 1A F8 \r\r>")
        assertEquals(listOf("410C1AF8"), linhas)
    }

    @Test
    fun rpmDecodificaCorretamente() {
        // 0x1AF8 = 6904 -> 6904 / 4 = 1726 rpm
        val dados = Elm327.bytesDoPid(Elm327.limpar("41 0C 1A F8\r>"), Elm327.PID_RPM)!!
        assertEquals(1726.0, Elm327.decodificar(Elm327.PID_RPM, dados)!!, 0.001)
    }

    @Test
    fun velocidadeTemperaturaECarga() {
        assertEquals(60.0, Elm327.decodificar(Elm327.PID_VELOCIDADE, byteArrayOf(60))!!, 0.001)
        assertEquals(50.0, Elm327.decodificar(Elm327.PID_TEMP_AGUA, byteArrayOf(90))!!, 0.001)
        // 0xFF = 255 -> 100%
        assertEquals(100.0, Elm327.decodificar(Elm327.PID_CARGA, byteArrayOf(0xFF.toByte()))!!, 0.001)
        assertEquals(0.0, Elm327.decodificar(Elm327.PID_ACELERADOR, byteArrayOf(0))!!, 0.001)
    }

    @Test
    fun tensaoDoModuloEConsumoUsamDoisBytes() {
        // 0x3A98 = 15000 -> 15,000 V
        assertEquals(15.0, Elm327.decodificar(Elm327.PID_TENSAO_MODULO, byteArrayOf(0x3A, 0x98.toByte()))!!, 0.001)
        // 0x0064 = 100 -> 5,0 L/h
        assertEquals(5.0, Elm327.decodificar(Elm327.PID_CONSUMO, byteArrayOf(0x00, 0x64))!!, 0.001)
        // 0x0190 = 400 -> 4,00 g/s
        assertEquals(4.0, Elm327.decodificar(Elm327.PID_MAF, byteArrayOf(0x01, 0x90.toByte()))!!, 0.001)
    }

    @Test
    fun pedalDoAceleradorUsaOPid49EVaiAZeroComOPeForaDoPedal() {
        assertEquals(0, Elm327.PID_PEDAL - 0x49)
        assertEquals(0.0, Elm327.decodificar(Elm327.PID_PEDAL, byteArrayOf(0))!!, 0.001)
        // 0x80 = 128 -> 50,2%
        assertEquals(50.196, Elm327.decodificar(Elm327.PID_PEDAL, byteArrayOf(0x80.toByte()))!!, 0.001)
        val dados = Elm327.bytesDoPid(Elm327.limpar("41 49 33\r>"), Elm327.PID_PEDAL)!!
        assertEquals(20.0, Elm327.decodificar(Elm327.PID_PEDAL, dados)!!, 0.001)
        assertTrue(Elm327.PIDS_PAINEL.contains(Elm327.PID_PEDAL))
        // O pedal fica no campo próprio; a borboleta (PID 11) continua separada.
        var l = Elm327.aplicar(LeituraObd2(), Elm327.PID_PEDAL, 12.0)
        l = Elm327.aplicar(l, Elm327.PID_ACELERADOR, 31.0)
        assertEquals(12.0, l.pedalPct!!, 0.0)
        assertEquals(31.0, l.aceleradorPct!!, 0.0)
        assertTrue(LeituraObd2(pedalPct = 5.0).temDadoDoCarro())
    }

    @Test
    fun faltaDeBytesDevolveNulo() {
        assertNull(Elm327.decodificar(Elm327.PID_RPM, byteArrayOf(0x1A)))
        assertNull(Elm327.decodificar(Elm327.PID_RPM, byteArrayOf()))
        assertNull(Elm327.decodificar(0x99, byteArrayOf(1, 2)))
    }

    @Test
    fun bytesDoPidIgnoraOutrasLinhasEPidsDiferentes() {
        val linhas = Elm327.limpar("BUS INIT: OK\r41 0D 3C\r>")
        assertNull(Elm327.bytesDoPid(linhas, Elm327.PID_RPM))
        assertEquals(60, Elm327.bytesDoPid(linhas, Elm327.PID_VELOCIDADE)!![0].toInt())
    }

    @Test
    fun pidsSuportadosDoExemploClassico() {
        val dados = byteArrayOf(0xBE.toByte(), 0x3F, 0xA8.toByte(), 0x13)
        val esperado = listOf(1, 3, 4, 5, 6, 7, 11, 12, 13, 14, 15, 16, 17, 19, 21, 28, 31, 32)
        assertEquals(esperado, Elm327.pidsSuportados(0x00, dados))
    }

    @Test
    fun pidsSuportadosDaSegundaFaixaComecamEm33() {
        val dados = byteArrayOf(0x80.toByte(), 0, 0, 0x01)
        assertEquals(listOf(0x21, 0x40), Elm327.pidsSuportados(0x20, dados))
    }

    @Test
    fun classificaRespostasDeErro() {
        assertEquals(TipoResposta.SEM_DADOS, Elm327.classificar(Elm327.limpar("NO DATA\r>")))
        assertEquals(TipoResposta.SEM_CONEXAO_COM_CARRO, Elm327.classificar(Elm327.limpar("UNABLE TO CONNECT\r>")))
        assertEquals(TipoResposta.ERRO, Elm327.classificar(Elm327.limpar("CAN ERROR\r>")))
        assertEquals(TipoResposta.ERRO, Elm327.classificar(Elm327.limpar("?\r>")))
        assertEquals(TipoResposta.SEM_DADOS, Elm327.classificar(emptyList()))
        assertEquals(TipoResposta.DADOS, Elm327.classificar(Elm327.limpar("41 0C 1A F8\r>")))
    }

    @Test
    fun tensaoDoAdaptador() {
        assertEquals(12.4, Elm327.tensao(Elm327.limpar("12.4V\r>"))!!, 0.001)
        assertEquals(13.8, Elm327.tensao(Elm327.limpar("13.8 V\r>"))!!, 0.001)
        assertNull(Elm327.tensao(Elm327.limpar("41 0D 3C\r>")))
        assertNull(Elm327.tensao(Elm327.limpar("OK\r>")))
    }

    @Test
    fun protocoloPeloAtdpn() {
        assertEquals("ISO 15765-4 CAN (11 bits, 500 kbps)", Elm327.nomeProtocolo(Elm327.limpar("A6\r>")))
        assertEquals("ISO 15765-4 CAN (29 bits, 500 kbps)", Elm327.nomeProtocolo(Elm327.limpar("7\r>")))
        assertNull(Elm327.nomeProtocolo(Elm327.limpar("OK\r>")))
        assertNull(Elm327.nomeProtocolo(Elm327.limpar("A0\r>")))
    }

    @Test
    fun reconheceNomesDeAdaptador() {
        assertTrue(Elm327.ehAdaptadorObd("Vgate iCar Pro"))
        assertTrue(Elm327.ehAdaptadorObd("iCar Pro 2S"))
        assertTrue(Elm327.ehAdaptadorObd("VLINKER MC-Android"))
        assertTrue(Elm327.ehAdaptadorObd("OBDII"))
        assertFalse(Elm327.ehAdaptadorObd("Mi Band 8"))
        assertFalse(Elm327.ehAdaptadorObd(null))
    }

    @Test
    fun aplicarColocaCadaValorNoCampoCerto() {
        var l = LeituraObd2()
        assertFalse(l.temDadoDoCarro())
        l = Elm327.aplicar(l, Elm327.PID_RPM, 900.0)
        l = Elm327.aplicar(l, Elm327.PID_TEMP_AGUA, 88.0)
        assertTrue(l.temDadoDoCarro())
        assertEquals(900.0, l.rpm!!, 0.0)
        assertEquals(88.0, l.tempAguaC!!, 0.0)
        assertNull(l.velocidadeKmh)
        // A tensão do adaptador sozinha não conta como dado do carro.
        assertFalse(LeituraObd2(tensaoBateriaV = 12.5).temDadoDoCarro())
    }

    @Test
    fun buscaDuraNoMaximoDoisMinutos() {
        assertEquals(120_000L, TEMPO_BUSCA_MS)
        assertFalse(buscaExpirada(1_000, 1_000 + 119_999))
        assertTrue(buscaExpirada(1_000, 1_000 + 120_000))
        assertEquals(120_000L, buscaRestanteMs(5_000, 5_000))
        assertEquals(30_000L, buscaRestanteMs(0, 90_000))
        assertEquals(0L, buscaRestanteMs(0, 500_000))
    }

    @Test
    fun relatorioTemAsSecoesPrincipais() {
        val texto = montarRelatorio(
            DadosRelatorio(
                dataHora = "09/12/2026 11:30",
                versaoApp = "0.1.36",
                aparelho = "POCO F6, Android 15",
                estado = "Conectado",
                adaptador = "Vgate iCar Pro (…AB:CD)",
                servicos = listOf("FFF0 [notif FFF1, escrita FFF2]"),
                elm = "ELM327 v2.3",
                protocolo = "ISO 15765-4 CAN (11 bits, 500 kbps)",
                tensaoBateriaV = 12.6,
                pidsSuportados = listOf(4, 5, 12),
                respostasPids = listOf("010C -> 410C1AF8"),
                ultimaLeitura = LeituraObd2(rpm = 900.0),
                amostrasGravadas = 12,
                dispositivosVistos = listOf("Vgate iCar Pro | rssi -60"),
                resumosSessoes = listOf("  Sessão 1 | teste"),
                eventos = listOf("11:30:01 conectado"),
            ),
        )
        assertTrue(texto.contains("RELATÓRIO DE CONEXÃO OBD2"))
        assertTrue(texto.contains("PIDs suportados (3): 04 05 0C"))
        assertTrue(texto.contains("12.6 V"))
        assertTrue(texto.contains("010C -> 410C1AF8"))
        assertTrue(texto.contains("FFF0"))
        assertTrue(texto.contains("Resumo das últimas sessões gravadas:"))
        assertTrue(texto.contains("Sessão 1 | teste"))
    }

    @Test
    fun reconexaoDura10MinutosEABuscaNormalDura2() {
        assertEquals(600_000L, TEMPO_RECONEXAO_MS)
        assertFalse(buscaExpirada(0L, 599_999L, TEMPO_RECONEXAO_MS))
        assertTrue(buscaExpirada(0L, 600_000L, TEMPO_RECONEXAO_MS))
        assertTrue(buscaExpirada(0L, 120_000L))
        assertEquals(540_000L, buscaRestanteMs(0L, 60_000L, TEMPO_RECONEXAO_MS))
    }

    @Test
    fun resumoDaSessaoMostraVelocidadePedalEMaf() {
        val r = ResumoDeSessao(
            id = 3, inicioMs = 1_000L, fimMs = 1_000L + 22 * 60_000L, amostras = 751, amostrasMovendo = 600,
            velMediaKmh = 41.26, velMediaMovendoKmh = 51.7, velMaxKmh = 70.0, rpmMax = 3120.4,
            pedalMinPct = 19.2, pedalMaxPct = 64.3, cargaMaxPct = 78.0, mafMedioGs = 6.24, mafMaxGs = 28.1,
        )
        val texto = formatarResumo(r) { "H$it" }
        assertTrue(texto.contains("Sessão 3"))
        assertTrue(texto.contains("(22 min)"))
        assertTrue(texto.contains("751 amostras"))
        assertTrue(texto.contains("máx 70 km/h"))
        assertTrue(texto.contains("em movimento 79%"))
        assertTrue(texto.contains("pedal 19–64%"))
        assertTrue(texto.contains("MAF médio 6.2 máx 28.1 g/s"))
    }

    @Test
    fun velocidadeEQRpmImpossiveisViramSemDado() {
        // 255 km/h (0xFF) é o valor de erro do carro; o Prisma trava em ~188.
        assertNull(Elm327.decodificar(Elm327.PID_VELOCIDADE, byteArrayOf(0xFF.toByte())))
        assertNull(Elm327.decodificar(Elm327.PID_VELOCIDADE, byteArrayOf(201.toByte())))
        assertEquals(72.0, Elm327.decodificar(Elm327.PID_VELOCIDADE, byteArrayOf(72))!!, 0.001)
        assertEquals(200.0, Elm327.decodificar(Elm327.PID_VELOCIDADE, byteArrayOf(200.toByte()))!!, 0.001)
        // 0xFFFF / 4 = 16383,75 rpm: impossível. 0x7D00 / 4 = 8000 rpm: ainda vale.
        assertNull(Elm327.decodificar(Elm327.PID_RPM, byteArrayOf(0xFF.toByte(), 0xFF.toByte())))
        assertEquals(8000.0, Elm327.decodificar(Elm327.PID_RPM, byteArrayOf(0x7D, 0x00))!!, 0.001)
    }

    @Test
    fun resumoSemDadosNaoQuebra() {
        val r = ResumoDeSessao(
            id = 1, inicioMs = 0L, fimMs = null, amostras = 0, amostrasMovendo = 0,
            velMediaKmh = null, velMediaMovendoKmh = null, velMaxKmh = null, rpmMax = null,
            pedalMinPct = null, pedalMaxPct = null, cargaMaxPct = null, mafMedioGs = null, mafMaxGs = null,
        )
        val texto = formatarResumo(r) { "x" }
        assertTrue(texto.contains("em andamento"))
        assertTrue(texto.contains("em movimento 0%"))
    }

    @Test
    fun procurandoTemPrazoPadraoDe2MinutosENaoReconecta() {
        val e = EstadoObd2.Procurando(inicioMs = 5L)
        assertEquals(TEMPO_BUSCA_MS, e.limiteMs)
        assertFalse(e.reconectando)
        assertFalse(e.semBluetooth)
    }
}
