package com.uso.combustivel.dominio

import kotlin.math.asin
import kotlin.math.cos
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt

/** Distância máxima para considerar que é o mesmo posto. */
const val RAIO_POSTO_METROS = 100.0

private const val RAIO_TERRA_METROS = 6_371_000.0

/** Distância em metros entre dois pontos (fórmula de haversine). */
fun distanciaMetros(lat1: Double, lon1: Double, lat2: Double, lon2: Double): Double {
    val p1 = Math.toRadians(lat1)
    val p2 = Math.toRadians(lat2)
    val dLat = Math.toRadians(lat2 - lat1)
    val dLon = Math.toRadians(lon2 - lon1)
    val a = sin(dLat / 2).pow(2) + cos(p1) * cos(p2) * sin(dLon / 2).pow(2)
    return 2 * RAIO_TERRA_METROS * asin(sqrt(a))
}

/**
 * Reconhece o posto pela localização: procura, no histórico, abastecimentos com posto nomeado
 * e coordenadas dentro de [raioMetros]. Devolve o nome do mais próximo, ou null se o local for novo.
 */
fun postoPorLocalizacao(
    latitude: Double,
    longitude: Double,
    historico: List<Abastecimento>,
    raioMetros: Double = RAIO_POSTO_METROS,
): String? {
    var melhorNome: String? = null
    var melhorDistancia = Double.MAX_VALUE
    for (a in historico) {
        val lat = a.latitude ?: continue
        val lon = a.longitude ?: continue
        val nome = a.posto?.trim()?.takeIf { it.isNotEmpty() } ?: continue
        val d = distanciaMetros(latitude, longitude, lat, lon)
        if (d <= raioMetros && d < melhorDistancia) {
            melhorDistancia = d
            melhorNome = nome
        }
    }
    return melhorNome
}
