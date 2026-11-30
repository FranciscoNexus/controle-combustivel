package com.uso.combustivel.dominio

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDateTime
import kotlin.math.roundToInt
import kotlin.math.roundToLong

class CalculosTest {

    private val base = LocalDateTime.of(2026, 1, 1, 12, 0)

    private fun ab(
        odo: Int,
        litros: Double,
        pago: Double,
        cheio: Boolean = true,
        comb: Combustivel = Combustivel.ETANOL,
        bruto: Double? = null,
        id: Long = 0,
    ) = Abastecimento(
        id = id,
        dataHora = base.plusMinutes(odo.toLong()),
        odometroKm = odo,
        combustivel = comb,
        litrosMl = (litros * 1000).roundToInt(),
        valorPagoCentavos = (pago * 100).roundToLong(),
        valorBrutoCentavos = bruto?.let { (it * 100).roundToLong() },
        tanqueCheio = cheio,
    )

    @Test
    fun trechoSomaOsParciaisEIgnoraOsLitrosDoPontoDePartida() {
        val trechos = calcularTrechos(
            listOf(
                ab(1000, 40.0, 200.0),
                ab(1200, 10.0, 50.0, cheio = false),
                ab(1400, 30.0, 150.0),
            ),
        )
        assertEquals(1, trechos.size)
        assertEquals(400, trechos[0].kmRodados)
        assertEquals(40.0, trechos[0].litros, 0.0001)
        assertEquals(10.0, trechos[0].mediaKmL!!, 0.0001)
        assertEquals(200.0 / 400, trechos[0].custoPorKm!!, 0.0001)
    }

    @Test
    fun registrosAntesDoPrimeiroTanqueCheioNaoEntramNosTrechos() {
        val trechos = calcularTrechos(
            listOf(
                ab(900, 10.0, 50.0, cheio = false),
                ab(1000, 40.0, 200.0),
                ab(1400, 40.0, 200.0),
            ),
        )
        assertEquals(1, trechos.size)
        assertEquals(1000, trechos[0].inicio.odometroKm)
    }

    @Test
    fun semTanqueCheioNaoHaTrechos() {
        assertTrue(calcularTrechos(listOf(ab(1000, 10.0, 50.0, cheio = false))).isEmpty())
        assertTrue(calcularTrechos(emptyList()).isEmpty())
    }

    @Test
    fun ordemVemDoOdometroEntaoListaDesorganizadaDaOMesmoResultado() {
        val ordenada = listOf(ab(1000, 40.0, 200.0), ab(1400, 40.0, 200.0), ab(1800, 40.0, 200.0))
        val embaralhada = listOf(ordenada[2], ordenada[0], ordenada[1])
        assertEquals(
            calcularTrechos(ordenada).map { it.mediaKmL },
            calcularTrechos(embaralhada).map { it.mediaKmL },
        )
    }

    @Test
    fun descontoUsaOValorPagoParaOPrecoPorLitro() {
        val a = ab(1000, 40.0, pago = 200.0, bruto = 220.0)
        assertEquals(5.00, a.precoLitroEfetivo, 0.0001)
        assertEquals(5.50, a.precoLitroBomba!!, 0.0001)
        assertEquals(2000L, a.descontoCentavos)
    }

    @Test
    fun semValorBrutoNaoHaDesconto() {
        val a = ab(1000, 40.0, pago = 200.0)
        assertEquals(0L, a.descontoCentavos)
        assertNull(a.precoLitroBomba)
    }

    @Test
    fun resumoSomaOsDescontosERespeitaOValorPago() {
        val r = resumir(
            listOf(
                ab(1000, 40.0, 200.0, bruto = 210.0),
                ab(1400, 40.0, 200.0, bruto = 220.0),
            ),
        )
        assertEquals(3000L, r.descontoTotalCentavos)
        assertEquals(40000L, r.totalPagoCentavos)
        assertEquals(5.00, r.precoMedioLitro!!, 0.0001)
        assertEquals(10.0, r.mediaKmL!!, 0.0001)
    }

    @Test
    fun trechoMistoQuandoTrocaEtanolPorGasolina() {
        val trechos = calcularTrechos(
            listOf(
                ab(1000, 40.0, 200.0, comb = Combustivel.ETANOL),
                ab(1400, 40.0, 250.0, comb = Combustivel.GASOLINA_COMUM),
                ab(1800, 40.0, 250.0, comb = Combustivel.GASOLINA_ADITIVADA),
            ),
        )
        assertTrue(trechos[0].misto)
        assertNull(trechos[0].familia)
        // comum + aditivada são a mesma família: não é mistura
        assertFalse(trechos[1].misto)
        assertEquals(Familia.GASOLINA, trechos[1].familia)
    }

    @Test
    fun precoDoisDosTresDaOTerceiro() {
        assertEquals(5.0, Preco.porLitro(20000, 40000)!!, 0.0001)
        assertEquals(18000L, Preco.valorCentavos(40000, 4.5))
        assertEquals(40000, Preco.litrosMl(18000, 4.5))
        assertNull(Preco.porLitro(20000, 0))
        assertNull(Preco.litrosMl(18000, 0.0))
    }

    @Test
    fun avisaQuandoOdometroEMenorQueOAnterior() {
        val existentes = listOf(ab(1000, 40.0, 200.0, id = 1), ab(1400, 40.0, 200.0, id = 2))
        val depois = base.plusMinutes(2000)
        assertEquals(AvisoOdometro.MENOR_QUE_ANTERIOR, avisoDeOdometro(existentes, 1300, depois))
        assertNull(avisoDeOdometro(existentes, 1800, depois))
    }

    @Test
    fun avisaQuandoOdometroPassaDoSeguinteEIgnoraOPropriRegistroNaEdicao() {
        val existentes = listOf(ab(1000, 40.0, 200.0, id = 1), ab(1400, 40.0, 200.0, id = 2))
        val entre = base.plusMinutes(1200)
        assertEquals(AvisoOdometro.MAIOR_QUE_SEGUINTE, avisoDeOdometro(existentes, 1500, entre))
        // editando o registro 2 para 1450: o registro 2 não conta como vizinho de si mesmo
        assertNull(avisoDeOdometro(existentes, 1450, base.plusMinutes(1400), ignorarId = 2))
    }

    @Test
    fun removeDuplicadosPorOdometroLitrosEValor() {
        val existentes = listOf(ab(1000, 40.0, 200.0))
        val novos = listOf(ab(1000, 40.0, 200.0), ab(1400, 40.0, 200.0), ab(1400, 40.0, 200.0))
        val (aceitos, ignorados) = removerDuplicados(existentes, novos)
        assertEquals(1, aceitos.size)
        assertEquals(2, ignorados)
    }
}
