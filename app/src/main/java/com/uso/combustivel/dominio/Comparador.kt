package com.uso.combustivel.dominio

/** Regra prática: etanol compensa quando custa até 70% do preço da gasolina. */
const val REGRA_DOS_70 = 0.70

/** Últimos preços efetivos (já com desconto) pagos por litro. */
data class UltimosPrecos(val etanol: Double?, val gasolina: Double?)

/** Pega o último preço pago de cada família. Na gasolina, prefere a comum à aditivada. */
fun ultimosPrecos(lista: List<Abastecimento>): UltimosPrecos {
    val ordenada = ordenar(lista).filter { it.litrosMl > 0 }
    val etanol = ordenada.lastOrNull { it.combustivel == Combustivel.ETANOL }?.precoLitroEfetivo
    val gasolina = ordenada.lastOrNull { it.combustivel == Combustivel.GASOLINA_COMUM }?.precoLitroEfetivo
        ?: ordenada.lastOrNull { it.combustivel.familia == Familia.GASOLINA }?.precoLitroEfetivo
    return UltimosPrecos(etanol, gasolina)
}

enum class Veredito { ETANOL, GASOLINA, EMPATE }

data class Comparacao(
    /** Preço do etanol ÷ preço da gasolina. */
    val relacaoAtual: Double,
    /** Até que relação o etanol compensa: média do etanol ÷ média da gasolina no seu carro (ou 0,70 sem dados). */
    val pontoDeEquilibrio: Double,
    /** Verdadeiro quando o ponto de equilíbrio vem das médias reais do carro, não da regra dos 70%. */
    val baseadoNoCarro: Boolean,
    /** Custo por km em reais; só existe quando as duas médias são conhecidas. */
    val custoKmEtanol: Double?,
    val custoKmGasolina: Double?,
    val veredito: Veredito,
    /** Pela regra dos 70%, o etanol compensa? */
    val etanolPelaRegraDos70: Boolean,
)

/**
 * Compara etanol e gasolina. Com as médias reais (km/L) dos dois combustíveis, usa o custo por km;
 * sem uma delas, cai na regra dos 70%. Devolve null se algum preço for inválido.
 */
fun compararCombustiveis(
    precoEtanol: Double,
    precoGasolina: Double,
    mediaEtanolKmL: Double?,
    mediaGasolinaKmL: Double?,
): Comparacao? {
    if (precoEtanol <= 0.0 || precoGasolina <= 0.0) return null
    val relacao = precoEtanol / precoGasolina
    val temMedias = mediaEtanolKmL != null && mediaGasolinaKmL != null && mediaEtanolKmL > 0.0 && mediaGasolinaKmL > 0.0
    val equilibrio = if (temMedias) mediaEtanolKmL!! / mediaGasolinaKmL!! else REGRA_DOS_70
    val custoE = if (temMedias) precoEtanol / mediaEtanolKmL!! else null
    val custoG = if (temMedias) precoGasolina / mediaGasolinaKmL!! else null
    val diferenca = relacao - equilibrio
    val veredito = when {
        Math.abs(diferenca) < 0.0005 -> Veredito.EMPATE
        diferenca < 0 -> Veredito.ETANOL
        else -> Veredito.GASOLINA
    }
    return Comparacao(
        relacaoAtual = relacao,
        pontoDeEquilibrio = equilibrio,
        baseadoNoCarro = temMedias,
        custoKmEtanol = custoE,
        custoKmGasolina = custoG,
        veredito = veredito,
        etanolPelaRegraDos70 = relacao <= REGRA_DOS_70,
    )
}
