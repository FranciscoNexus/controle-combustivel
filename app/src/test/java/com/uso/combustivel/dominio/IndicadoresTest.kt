package com.uso.combustivel.dominio

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.LocalDate
import java.time.LocalDateTime

class IndicadoresTest {

    private fun ab(dia: Int, odo: Int, litros: Int, centavos: Long, mes: Int = 11) = Abastecimento(
        dataHora = LocalDateTime.of(2026, mes, dia, 10, 0),
        odometroKm = odo,
        combustivel = Combustivel.ETANOL,
        litrosMl = litros * 1000,
        valorPagoCentavos = centavos,
        tanqueCheio = true,
    )

    private val dois = listOf(ab(10, 1000, 40, 20000), ab(20, 1400, 40, 22000))

    @Test
    fun calculaOsIndicadoresDeDoisAbastecimentos() {
        val i = calcularIndicadores(dois, calcularTrechos(dois), LocalDate.of(2026, 11, 30))
        assertEquals(10, i.diasDePeriodo)
        assertEquals(42.0, i.custoPorDia!!, 0.001)
        assertEquals(40.0, i.litrosPorAbastecimento!!, 0.001)
        assertEquals(10.0, i.frequenciaDias!!, 0.001)
        assertEquals(10.0, i.menorMediaKmL!!, 0.001)
        assertEquals(10.0, i.maiorMediaKmL!!, 0.001)
        assertEquals(400.0, i.autonomiaKm!!, 0.001)
        assertEquals(5.0, i.menorPrecoLitro!!, 0.001)
        assertEquals(5.5, i.maiorPrecoLitro!!, 0.001)
        assertEquals(42000L, i.gastoMesAtualCentavos)
        assertEquals(42000L, i.projecaoMesAtualCentavos)
        assertEquals(12, i.gastoPorMes.size)
        assertEquals(2025, i.gastoPorMes.first().ano)
        assertEquals(12, i.gastoPorMes.first().mes)
        assertEquals(0L, i.gastoPorMes.first().totalCentavos)
        assertEquals(2026, i.gastoPorMes.last().ano)
        assertEquals(11, i.gastoPorMes.last().mes)
    }

    @Test
    fun projetaOMesNoRitmoAtual() {
        val um = listOf(ab(10, 1000, 40, 20000))
        val i = calcularIndicadores(um, calcularTrechos(um), LocalDate.of(2026, 11, 15))
        assertEquals(20000L, i.gastoMesAtualCentavos)
        assertEquals(40000L, i.projecaoMesAtualCentavos)
        assertNull(i.custoPorDia)
        assertNull(i.frequenciaDias)
        assertNull(i.autonomiaKm)
    }

    @Test
    fun listaVaziaNaoQuebra() {
        val i = calcularIndicadores(emptyList(), emptyList(), LocalDate.of(2026, 11, 30))
        assertNull(i.custoPorDia)
        assertNull(i.menorPrecoLitro)
        assertEquals(12, i.gastoPorMes.size)
        assertEquals(0L, i.projecaoMesAtualCentavos)
    }
}
