package com.uso.combustivel.dominio

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PausaGravacaoTest {
    @Test
    fun motorLigadoNaoPausa() {
        var e = EstadoPausa(0L)
        for (t in 0L..300_000L step 2_000L) e = proximaPausa(e, 800.0, t)
        assertFalse(e.pausada)
        assertEquals(300_000L, e.ultimoMotorLigadoMs)
    }

    @Test
    fun pausaDepoisDeDoisMinutosComRpmZero() {
        var e = EstadoPausa(0L)
        e = proximaPausa(e, 0.0, 119_999L)
        assertFalse(e.pausada)
        e = proximaPausa(e, 0.0, 120_000L)
        assertTrue(e.pausada)
        // continua pausada enquanto o motor estiver desligado
        e = proximaPausa(e, 0.0, 500_000L)
        assertTrue(e.pausada)
    }

    @Test
    fun voltaAGravarQuandoOMotorLiga() {
        var e = EstadoPausa(0L, pausada = true)
        e = proximaPausa(e, 850.0, 1_000_000L)
        assertFalse(e.pausada)
        assertEquals(1_000_000L, e.ultimoMotorLigadoMs)
        // e a contagem de 2 minutos recomeça do zero
        e = proximaPausa(e, 0.0, 1_100_000L)
        assertFalse(e.pausada)
        e = proximaPausa(e, 0.0, 1_120_000L)
        assertTrue(e.pausada)
    }

    @Test
    fun rpmDesconhecidoNaoContaComoDesligado() {
        var e = EstadoPausa(0L)
        e = proximaPausa(e, null, 500_000L)
        assertFalse(e.pausada)
        assertEquals(0L, e.ultimoMotorLigadoMs)
        // e uma parada curta (sinal de trânsito com motor ligado) nunca pausa: rpm de marcha lenta é maior que 0
        e = proximaPausa(e, 780.0, 600_000L)
        e = proximaPausa(e, 780.0, 900_000L)
        assertFalse(e.pausada)
    }
}
