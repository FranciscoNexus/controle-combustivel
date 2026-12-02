package com.uso.combustivel.dominio

import java.time.LocalDateTime

/** Um ponto do gráfico de km/L: a média de um trecho entre dois tanques cheios. */
data class PontoMedia(
    /** Quando o trecho terminou (data do tanque cheio que o fechou). */
    val dataHora: LocalDateTime,
    val mediaKmL: Double,
    /** Combustível do trecho; null quando houve troca de etanol por gasolina (ou o contrário). */
    val familia: Familia?,
    val kmRodados: Int,
)

/** Pontos do gráfico, do trecho mais antigo ao mais recente. Trechos inválidos ficam de fora. */
fun pontosDeMedia(trechos: List<Trecho>): List<PontoMedia> =
    trechos.mapNotNull { t ->
        val media = t.mediaKmL ?: return@mapNotNull null
        if (!t.valido) return@mapNotNull null
        PontoMedia(t.fim.dataHora, media, t.familia, t.kmRodados)
    }
