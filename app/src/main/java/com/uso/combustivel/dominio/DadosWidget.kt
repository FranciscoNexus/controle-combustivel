package com.uso.combustivel.dominio

import java.time.LocalDate
import java.time.LocalDateTime

/** Tudo o que o widget pode mostrar; cada widget escolhe quais itens exibir. */
data class DadosWidget(
    val quantidade: Int,
    val mediaGeralKmL: Double?,
    /** Média do último trecho fechado (último tanque cheio com trecho válido), não necessariamente o último abastecimento. */
    val mediaUltimoTrechoKmL: Double?,
    val dataUltimoTrecho: LocalDateTime?,
    val ultimoAbastecimento: Abastecimento?,
    val gastoMesCentavos: Long,
    val projecaoMesCentavos: Long,
    val custoPorKm: Double?,
    val autonomiaKm: Double?,
)

fun calcularDadosWidget(lista: List<Abastecimento>, hoje: LocalDate): DadosWidget {
    val resumo = resumir(lista)
    val indicadores = calcularIndicadores(lista, resumo.trechos, hoje)
    val ultimoTrecho = resumo.trechos.lastOrNull { it.valido && it.mediaKmL != null }
    return DadosWidget(
        quantidade = resumo.quantidade,
        mediaGeralKmL = resumo.mediaKmL,
        mediaUltimoTrechoKmL = ultimoTrecho?.mediaKmL,
        dataUltimoTrecho = ultimoTrecho?.fim?.dataHora,
        ultimoAbastecimento = ordenar(lista).lastOrNull(),
        gastoMesCentavos = indicadores.gastoMesAtualCentavos,
        projecaoMesCentavos = indicadores.projecaoMesAtualCentavos,
        custoPorKm = resumo.custoPorKm,
        autonomiaKm = indicadores.autonomiaKm,
    )
}
