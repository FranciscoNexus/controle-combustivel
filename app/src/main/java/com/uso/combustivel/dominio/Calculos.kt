package com.uso.combustivel.dominio

import java.time.LocalDateTime
import kotlin.math.roundToInt
import kotlin.math.roundToLong

/** Ordem de verdade do histórico: pelo odômetro (e, em empate, pela data e hora). */
fun ordenar(lista: List<Abastecimento>): List<Abastecimento> =
    lista.sortedWith(compareBy<Abastecimento>({ it.odometroKm }, { it.dataHora }))

/**
 * Trecho entre dois tanques cheios.
 *
 * [inicio] é o tanque cheio anterior (só o ponto de partida: seus litros não entram na conta).
 * [abastecimentos] são os parciais do meio mais o abastecimento que enche o tanque (o último).
 */
class Trecho(val inicio: Abastecimento, val abastecimentos: List<Abastecimento>) {
    val fim: Abastecimento get() = abastecimentos.last()

    val kmRodados: Int = fim.odometroKm - inicio.odometroKm
    val litrosMl: Long = abastecimentos.sumOf { it.litrosMl.toLong() }
    val valorPagoCentavos: Long = abastecimentos.sumOf { it.valorPagoCentavos }
    val descontoCentavos: Long = abastecimentos.sumOf { it.descontoCentavos }

    val litros: Double get() = litrosMl / 1000.0

    val mediaKmL: Double? =
        if (kmRodados > 0 && litrosMl > 0) kmRodados / (litrosMl / 1000.0) else null
    val custoPorKm: Double? =
        if (kmRodados > 0) valorPagoCentavos / 100.0 / kmRodados else null
    val precoMedioLitro: Double? =
        if (litrosMl > 0) valorPagoCentavos / 100.0 / (litrosMl / 1000.0) else null

    /** Famílias de combustível presentes no trecho, contando o que sobrou do tanque anterior. */
    val familias: Set<Familia> = (abastecimentos + inicio).map { it.combustivel.familia }.toSet()

    /** Verdadeiro quando houve troca de etanol por gasolina (ou o contrário) no trecho. */
    val misto: Boolean get() = familias.size > 1

    /** A família do trecho, ou null se for misto. */
    val familia: Familia? get() = familias.singleOrNull()

    /** Vale para as médias? (precisa ter rodado e abastecido alguma coisa) */
    val valido: Boolean get() = kmRodados > 0 && litrosMl > 0
}

/**
 * Divide o histórico em trechos entre tanques cheios.
 * O primeiro tanque cheio é só o ponto de partida; o que veio antes dele não entra.
 */
fun calcularTrechos(lista: List<Abastecimento>): List<Trecho> {
    val ordenada = ordenar(lista)
    val primeiroCheio = ordenada.indexOfFirst { it.tanqueCheio }
    if (primeiroCheio < 0) return emptyList()

    val trechos = mutableListOf<Trecho>()
    var inicio = ordenada[primeiroCheio]
    val pendentes = mutableListOf<Abastecimento>()
    for (i in primeiroCheio + 1 until ordenada.size) {
        val atual = ordenada[i]
        pendentes.add(atual)
        if (atual.tanqueCheio) {
            trechos.add(Trecho(inicio, pendentes.toList()))
            inicio = atual
            pendentes.clear()
        }
    }
    return trechos
}

/** Desempenho de uma família de combustível (só trechos sem mistura). */
data class DesempenhoFamilia(
    val familia: Familia,
    val trechos: Int,
    val km: Int,
    val litros: Double,
    val mediaKmL: Double?,
    val custoPorKm: Double?,
    val precoMedioLitro: Double?,
)

data class Resumo(
    val quantidade: Int,
    val totalPagoCentavos: Long,
    val totalLitrosMl: Long,
    val descontoTotalCentavos: Long,
    /** Soma dos km dos trechos válidos (do primeiro ao último tanque cheio). */
    val kmNosTrechos: Int,
    val litrosNosTrechos: Double,
    val mediaKmL: Double?,
    val custoPorKm: Double?,
    /** Preço médio pago por litro, considerando todos os abastecimentos. */
    val precoMedioLitro: Double?,
    val trechosMistos: Int,
    val porFamilia: List<DesempenhoFamilia>,
    val trechos: List<Trecho>,
)

fun resumir(lista: List<Abastecimento>): Resumo {
    val trechos = calcularTrechos(lista)
    val validos = trechos.filter { it.valido }

    val totalPago = lista.sumOf { it.valorPagoCentavos }
    val totalLitrosMl = lista.sumOf { it.litrosMl.toLong() }
    val kmTrechos = validos.sumOf { it.kmRodados }
    val litrosTrechosMl = validos.sumOf { it.litrosMl }
    val pagoTrechos = validos.sumOf { it.valorPagoCentavos }

    val porFamilia = Familia.values().mapNotNull { familia ->
        val doGrupo = validos.filter { it.familia == familia }
        if (doGrupo.isEmpty()) return@mapNotNull null
        val km = doGrupo.sumOf { it.kmRodados }
        val ml = doGrupo.sumOf { it.litrosMl }
        val pago = doGrupo.sumOf { it.valorPagoCentavos }
        DesempenhoFamilia(
            familia = familia,
            trechos = doGrupo.size,
            km = km,
            litros = ml / 1000.0,
            mediaKmL = km / (ml / 1000.0),
            custoPorKm = pago / 100.0 / km,
            precoMedioLitro = pago / 100.0 / (ml / 1000.0),
        )
    }

    return Resumo(
        quantidade = lista.size,
        totalPagoCentavos = totalPago,
        totalLitrosMl = totalLitrosMl,
        descontoTotalCentavos = lista.sumOf { it.descontoCentavos },
        kmNosTrechos = kmTrechos,
        litrosNosTrechos = litrosTrechosMl / 1000.0,
        mediaKmL = if (kmTrechos > 0 && litrosTrechosMl > 0) kmTrechos / (litrosTrechosMl / 1000.0) else null,
        custoPorKm = if (kmTrechos > 0) pagoTrechos / 100.0 / kmTrechos else null,
        precoMedioLitro = if (totalLitrosMl > 0) totalPago / 100.0 / (totalLitrosMl / 1000.0) else null,
        trechosMistos = validos.count { it.misto },
        porFamilia = porFamilia,
        trechos = trechos,
    )
}

/**
 * Contas de preço: de litros, preço por litro e valor, dois quaisquer dão o terceiro.
 * Use sempre o valor PAGO (com desconto) para o preço por litro efetivo.
 */
object Preco {
    /** R$/L efetivo, ou null se não houver litros. */
    fun porLitro(valorPagoCentavos: Long, litrosMl: Int): Double? =
        if (litrosMl > 0) valorPagoCentavos / 100.0 / (litrosMl / 1000.0) else null

    /** Valor total em centavos a partir de litros e preço por litro. */
    fun valorCentavos(litrosMl: Int, precoPorLitro: Double): Long =
        (litrosMl / 1000.0 * precoPorLitro * 100.0).roundToLong()

    /** Litros (em ml) a partir do valor e do preço por litro, ou null se o preço for zero. */
    fun litrosMl(valorCentavos: Long, precoPorLitro: Double): Int? =
        if (precoPorLitro > 0.0) (valorCentavos / 100.0 / precoPorLitro * 1000.0).roundToInt() else null
}

enum class AvisoOdometro { MENOR_QUE_ANTERIOR, MAIOR_QUE_SEGUINTE }

/**
 * Confere se o odômetro faz sentido em relação aos vizinhos no tempo.
 * [ignorarId] serve para a edição: o próprio registro não conta como vizinho.
 */
fun avisoDeOdometro(
    existentes: List<Abastecimento>,
    odometroKm: Int,
    dataHora: LocalDateTime,
    ignorarId: Long? = null,
): AvisoOdometro? {
    val outros = existentes.filter { it.id != ignorarId }
    val porData = compareBy<Abastecimento> { it.dataHora }
    val anterior = outros.filter { it.dataHora <= dataHora }.maxWithOrNull(porData)
    if (anterior != null && anterior.odometroKm > odometroKm) return AvisoOdometro.MENOR_QUE_ANTERIOR
    val seguinte = outros.filter { it.dataHora > dataHora }.minWithOrNull(porData)
    if (seguinte != null && seguinte.odometroKm < odometroKm) return AvisoOdometro.MAIOR_QUE_SEGUINTE
    return null
}

/**
 * Separa o que é novo do que já existe (mesmo odômetro, litros e valor pago).
 * Devolve os novos e quantos foram ignorados.
 */
fun removerDuplicados(
    existentes: List<Abastecimento>,
    novos: List<Abastecimento>,
): Pair<List<Abastecimento>, Int> {
    fun chave(a: Abastecimento) = Triple(a.odometroKm, a.litrosMl, a.valorPagoCentavos)
    val vistos = existentes.map(::chave).toMutableSet()
    val aceitos = mutableListOf<Abastecimento>()
    var ignorados = 0
    for (a in novos) {
        if (vistos.add(chave(a))) aceitos.add(a) else ignorados++
    }
    return Pair(aceitos, ignorados)
}
