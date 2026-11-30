package com.uso.combustivel.dominio

import java.text.Normalizer
import java.time.LocalDateTime
import java.util.Locale

/** Etanol e gasolina são "famílias": comum e aditivada não contam como mistura entre si. */
enum class Familia { ETANOL, GASOLINA }

enum class Combustivel(val familia: Familia) {
    ETANOL(Familia.ETANOL),
    GASOLINA_COMUM(Familia.GASOLINA),
    GASOLINA_ADITIVADA(Familia.GASOLINA);

    companion object {
        /** Aceita "ETANOL", "Gasolina comum", "gasolina_aditivada", "álcool"... Devolve null se não reconhecer. */
        fun deTexto(texto: String): Combustivel? = when (chave(texto)) {
            "ETANOL", "ALCOOL" -> ETANOL
            "GASOLINA", "GASOLINA_COMUM" -> GASOLINA_COMUM
            "GASOLINA_ADITIVADA" -> GASOLINA_ADITIVADA
            else -> null
        }
    }
}

enum class FormaPagamento {
    DINHEIRO, PIX, DEBITO, CREDITO, OUTRO;

    companion object {
        fun deTexto(texto: String): FormaPagamento? = when (chave(texto)) {
            "DINHEIRO" -> DINHEIRO
            "PIX" -> PIX
            "DEBITO" -> DEBITO
            "CREDITO" -> CREDITO
            "OUTRO" -> OUTRO
            else -> null
        }
    }
}

/** Tira acentos, põe em maiúsculas e troca qualquer separador por "_". */
private fun chave(texto: String): String =
    Normalizer.normalize(texto.trim(), Normalizer.Form.NFD)
        .replace(Regex("\\p{M}+"), "")
        .uppercase(Locale.ROOT)
        .replace(Regex("[^A-Z]+"), "_")
        .trim('_')

/**
 * Um abastecimento. Litros em mililitros e dinheiro em centavos (números inteiros, sem erro de arredondamento).
 *
 * [valorPagoCentavos] é o que saiu do bolso (já com desconto). É ele que define o preço
 * efetivo por litro. [valorBrutoCentavos] é o total na bomba, antes do desconto (opcional).
 *
 * [dataHora] é o horário local, como o usuário viu no relógio (sem fuso).
 */
data class Abastecimento(
    val id: Long = 0,
    val dataHora: LocalDateTime,
    val odometroKm: Int,
    val combustivel: Combustivel,
    val litrosMl: Int,
    val valorPagoCentavos: Long,
    val valorBrutoCentavos: Long? = null,
    val tanqueCheio: Boolean = true,
    val posto: String? = null,
    val formaPagamento: FormaPagamento? = null,
    val latitude: Double? = null,
    val longitude: Double? = null,
) {
    val litros: Double get() = litrosMl / 1000.0

    /** Preço por litro de verdade: valor pago ÷ litros. Com desconto, fica menor que o da bomba. */
    val precoLitroEfetivo: Double get() = valorPagoCentavos / 100.0 / litros

    /** Preço por litro na bomba (sem desconto), se o valor bruto foi informado. */
    val precoLitroBomba: Double? get() = valorBrutoCentavos?.let { it / 100.0 / litros }

    /** Desconto recebido, em centavos (0 se não houve ou não foi informado). */
    val descontoCentavos: Long
        get() = ((valorBrutoCentavos ?: valorPagoCentavos) - valorPagoCentavos).coerceAtLeast(0L)
}
