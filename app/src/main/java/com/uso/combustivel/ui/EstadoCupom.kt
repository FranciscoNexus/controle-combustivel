package com.uso.combustivel.ui

import com.uso.combustivel.dominio.CupomLido

/** Em que pé está a leitura do cupom, para a tela Abastecer mostrar. */
sealed interface EstadoCupom {
    data object Nenhum : EstadoCupom

    data object Lendo : EstadoCupom

    /**
     * [nomePosto] vem do CNPJ (se o posto já é conhecido); [dataManual] diz se a data e hora do cupom foram aplicadas
     * (senão o app manteve a data automática, porque o cupom é de agora); [textoLido] é o texto reconhecido, com o CPF escondido.
     */
    data class Lido(
        val cupom: CupomLido,
        val nomePosto: String?,
        val dataManual: Boolean,
        val textoLido: String,
    ) : EstadoCupom

    data class Falhou(val mensagem: String) : EstadoCupom
}
