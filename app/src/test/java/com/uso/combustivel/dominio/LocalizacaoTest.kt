package com.uso.combustivel.dominio

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDateTime

class LocalizacaoTest {

    private val lat = -23.5505
    private val lon = -46.6333

    private fun ab(posto: String?, latitude: Double?, longitude: Double?) = Abastecimento(
        dataHora = LocalDateTime.of(2026, 1, 1, 12, 0),
        odometroKm = 1000,
        combustivel = Combustivel.ETANOL,
        litrosMl = 30000,
        valorPagoCentavos = 15000,
        posto = posto,
        latitude = latitude,
        longitude = longitude,
    )

    @Test
    fun distanciaDeMeioMilesimoDeGrauEmLatitudeSaiPertoDe55Metros() {
        val d = distanciaMetros(lat, lon, lat + 0.0005, lon)
        assertTrue("distância $d", d in 54.0..57.0)
    }

    @Test
    fun reconheceOPostoDentroDe100Metros() {
        val historico = listOf(ab("BCA", lat + 0.0005, lon))
        assertEquals("BCA", postoPorLocalizacao(lat, lon, historico))
    }

    @Test
    fun localNovoQuandoOPostoEstaLonge() {
        val historico = listOf(ab("BCA", lat + 0.002, lon))
        assertNull(postoPorLocalizacao(lat, lon, historico))
    }

    @Test
    fun ignoraRegistrosSemNomeOuSemCoordenadas() {
        val historico = listOf(ab(null, lat, lon), ab("  ", lat, lon), ab("KMV", null, null))
        assertNull(postoPorLocalizacao(lat, lon, historico))
    }

    @Test
    fun devolveOMaisProximoQuandoHaDoisPostos() {
        val historico = listOf(ab("Longe", lat + 0.0008, lon), ab("Perto", lat + 0.0002, lon))
        assertEquals("Perto", postoPorLocalizacao(lat, lon, historico))
    }
}
