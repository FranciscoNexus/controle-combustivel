package com.uso.combustivel.dominio

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.LocalDateTime

class CsvTest {

    @Test
    fun importaFormatoDoDrivvoIgnorandoColunasDesconhecidas() {
        val r = Csv.importar(
            """
            data,odometro_km,combustivel,litros,valor_total,tanque_cheio,posto,media_drivvo_km_l
            2025-07-29,112994,ETANOL,49.17,207.98,1,Posto Sophia,
            2025-08-03,113254,GASOLINA_ADITIVADA,30.46,128.85,0,Posto BCA Ipiranga (Pedro Taques),8.54
            """.trimIndent(),
        )
        assertEquals(emptyList<ErroLinha>(), r.erros)
        assertEquals(2, r.abastecimentos.size)
        val a = r.abastecimentos[0]
        assertEquals(LocalDateTime.of(2025, 7, 29, 12, 0), a.dataHora)
        assertEquals(49170, a.litrosMl)
        assertEquals(20798L, a.valorPagoCentavos)
        assertNull(a.valorBrutoCentavos)
        assertEquals("Posto Sophia", a.posto)
        assertEquals(false, r.abastecimentos[1].tanqueCheio)
        assertEquals(Combustivel.GASOLINA_ADITIVADA, r.abastecimentos[1].combustivel)
    }

    @Test
    fun aceitaVirgulaDecimalAspasBomEMaisColunasDoBordo() {
        val r = Csv.importar(
            "﻿data_hora,odometro_km,combustivel,litros,valor_pago,valor_bruto,tanque_cheio,posto,pagamento,latitude,longitude\n" +
                "2026-11-30 10:15:00,139500,Gasolina comum,\"40,5\",\"200,00\",\"220,00\",sim,\"Posto \"\"Do Zé\"\", Centro\",Pix,-15.601,-56.097\n",
        )
        assertEquals(emptyList<ErroLinha>(), r.erros)
        val a = r.abastecimentos.single()
        assertEquals(LocalDateTime.of(2026, 11, 30, 10, 15), a.dataHora)
        assertEquals(40500, a.litrosMl)
        assertEquals(20000L, a.valorPagoCentavos)
        assertEquals(22000L, a.valorBrutoCentavos)
        assertEquals(2000L, a.descontoCentavos)
        assertEquals("Posto \"Do Zé\", Centro", a.posto)
        assertEquals(FormaPagamento.PIX, a.formaPagamento)
        assertEquals(-15.601, a.latitude!!, 0.0001)
    }

    @Test
    fun exportarEImportarPreservaTudoIncluindoOpcionais() {
        val original = Abastecimento(
            dataHora = LocalDateTime.of(2026, 11, 30, 10, 15, 30),
            odometroKm = 139500,
            combustivel = Combustivel.ETANOL,
            litrosMl = 40500,
            valorPagoCentavos = 15075,
            valorBrutoCentavos = 16000,
            tanqueCheio = false,
            posto = "Posto, com \"aspas\"",
            formaPagamento = FormaPagamento.CREDITO,
            latitude = -15.6014,
            longitude = -56.0979,
        )
        val volta = Csv.importar(Csv.exportar(listOf(original)))
        assertEquals(emptyList<ErroLinha>(), volta.erros)
        assertEquals(listOf(original), volta.abastecimentos)
    }

    @Test
    fun linhaRuimViraErroENaoDerrubaAsOutras() {
        val r = Csv.importar(
            """
            data,odometro_km,combustivel,litros,valor_pago
            2026-01-01,1000,ETANOL,40,200
            2026-01-02,abc,ETANOL,40,200
            2026-01-03,1400,DIESEL,40,200
            2026-01-04,1800,ETANOL,0,200
            2026-01-05,2200,ETANOL,40,200
            """.trimIndent(),
        )
        assertEquals(2, r.abastecimentos.size)
        assertEquals(
            listOf(
                ErroLinha(3, MotivoErro.ODOMETRO_INVALIDO),
                ErroLinha(4, MotivoErro.COMBUSTIVEL_INVALIDO),
                ErroLinha(5, MotivoErro.LITROS_INVALIDOS),
            ),
            r.erros,
        )
    }

    @Test
    fun semAsColunasObrigatoriasOCabecalhoEInvalido() {
        val r = Csv.importar("foo,bar\n1,2\n")
        assertEquals(emptyList<Abastecimento>(), r.abastecimentos)
        assertEquals(listOf(ErroLinha(1, MotivoErro.CABECALHO_INVALIDO)), r.erros)
        assertEquals(listOf(ErroLinha(1, MotivoErro.CABECALHO_INVALIDO)), Csv.importar("").erros)
    }

    @Test
    fun combustivelAceitaVariacoesDeEscrita() {
        assertEquals(Combustivel.ETANOL, Combustivel.deTexto("Álcool"))
        assertEquals(Combustivel.GASOLINA_COMUM, Combustivel.deTexto(" gasolina "))
        assertEquals(Combustivel.GASOLINA_ADITIVADA, Combustivel.deTexto("Gasolina Aditivada"))
        assertNull(Combustivel.deTexto("diesel"))
    }
}
