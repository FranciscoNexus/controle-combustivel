package com.uso.combustivel.dominio

import java.time.LocalDate
import java.time.YearMonth
import java.time.temporal.ChronoUnit

/** Quanto foi gasto em um mês (para o gráfico). */
data class GastoMensal(val ano: Int, val mes: Int, val totalCentavos: Long)

/** Números extras da tela Início, calculados a partir do histórico. Tudo é nulo quando faltam dados. */
data class Indicadores(
    /** Dias entre o primeiro e o último abastecimento. */
    val diasDePeriodo: Int,
    /** Gasto total ÷ dias do período, em reais. */
    val custoPorDia: Double?,
    val litrosPorAbastecimento: Double?,
    /** Média de dias entre um abastecimento e o seguinte. */
    val frequenciaDias: Double?,
    val menorMediaKmL: Double?,
    val maiorMediaKmL: Double?,
    val menorPrecoLitro: Double?,
    val maiorPrecoLitro: Double?,
    /** Km rodados por tanque (média dos trechos válidos). */
    val autonomiaKm: Double?,
    /** Os últimos 12 meses, terminando no mês de [hoje], com zero nos meses sem abastecimento. */
    val gastoPorMes: List<GastoMensal>,
    val gastoMesAtualCentavos: Long,
    /** Gasto do mês atual no ritmo de agora, até o último dia do mês. */
    val projecaoMesAtualCentavos: Long,
)

fun calcularIndicadores(lista: List<Abastecimento>, trechos: List<Trecho>, hoje: LocalDate): Indicadores {
    val mesAtual = YearMonth.from(hoje)
    val gastoPorMes = (11 downTo 0).map { atras ->
        val mes = mesAtual.minusMonths(atras.toLong())
        GastoMensal(
            ano = mes.year,
            mes = mes.monthValue,
            totalCentavos = lista
                .filter { YearMonth.from(it.dataHora) == mes }
                .sumOf { it.valorPagoCentavos },
        )
    }
    val gastoMesAtual = gastoPorMes.last().totalCentavos
    val projecao = Math.round(gastoMesAtual.toDouble() / hoje.dayOfMonth * mesAtual.lengthOfMonth())

    if (lista.isEmpty()) {
        return Indicadores(
            diasDePeriodo = 0,
            custoPorDia = null,
            litrosPorAbastecimento = null,
            frequenciaDias = null,
            menorMediaKmL = null,
            maiorMediaKmL = null,
            menorPrecoLitro = null,
            maiorPrecoLitro = null,
            autonomiaKm = null,
            gastoPorMes = gastoPorMes,
            gastoMesAtualCentavos = gastoMesAtual,
            projecaoMesAtualCentavos = projecao,
        )
    }

    val datas = lista.map { it.dataHora.toLocalDate() }
    val dias = ChronoUnit.DAYS.between(datas.min(), datas.max()).toInt()
    val totalPago = lista.sumOf { it.valorPagoCentavos }
    val totalMl = lista.sumOf { it.litrosMl.toLong() }
    val validos = trechos.filter { it.valido }
    val medias = validos.mapNotNull { it.mediaKmL }
    val precos = lista.filter { it.litrosMl > 0 }.map { it.precoLitroEfetivo }

    return Indicadores(
        diasDePeriodo = dias,
        custoPorDia = if (dias > 0) totalPago / 100.0 / dias else null,
        litrosPorAbastecimento = if (totalMl > 0) totalMl / 1000.0 / lista.size else null,
        frequenciaDias = if (lista.size > 1 && dias > 0) dias.toDouble() / (lista.size - 1) else null,
        menorMediaKmL = medias.minOrNull(),
        maiorMediaKmL = medias.maxOrNull(),
        menorPrecoLitro = precos.minOrNull(),
        maiorPrecoLitro = precos.maxOrNull(),
        autonomiaKm = if (validos.isNotEmpty()) validos.sumOf { it.kmRodados }.toDouble() / validos.size else null,
        gastoPorMes = gastoPorMes,
        gastoMesAtualCentavos = gastoMesAtual,
        projecaoMesAtualCentavos = projecao,
    )
}
