package com.uso.combustivel.dominio

/** Um pedaço de texto reconhecido na foto, com o retângulo onde ele está (em pixels). */
data class LinhaOcr(val texto: String, val esquerda: Int, val topo: Int, val direita: Int, val base: Int) {
    val altura: Int get() = (base - topo).coerceAtLeast(1)
}

/**
 * O OCR devolve as colunas do cupom (descrição, quantidade, preço, total) em linhas separadas.
 * Aqui os pedaços que estão na mesma altura voltam a formar uma linha só, da esquerda para a direita.
 */
fun reconstruirLinhas(pedacos: List<LinhaOcr>): String {
    class Faixa(var topo: Int, var base: Int, val itens: MutableList<LinhaOcr>)

    val faixas = mutableListOf<Faixa>()
    for (p in pedacos.sortedBy { it.topo }) {
        val atual = faixas.lastOrNull()
        val coincide = atual != null && run {
            val sobreposicao = minOf(p.base, atual.base) - maxOf(p.topo, atual.topo)
            val menorAltura = minOf(p.altura, atual.base - atual.topo).coerceAtLeast(1)
            sobreposicao >= menorAltura * 0.5
        }
        if (atual != null && coincide) {
            atual.itens.add(p)
            atual.topo = minOf(atual.topo, p.topo)
            atual.base = maxOf(atual.base, p.base)
        } else {
            faixas.add(Faixa(p.topo, p.base, mutableListOf(p)))
        }
    }
    return faixas.joinToString("\n") { faixa ->
        faixa.itens.sortedBy { it.esquerda }.joinToString(" ") { it.texto.trim() }
    }
}
