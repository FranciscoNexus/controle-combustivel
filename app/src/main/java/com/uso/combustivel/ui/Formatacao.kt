package com.uso.combustivel.ui

import java.util.Locale

/** Formatação de números no padrão brasileiro (R$ 1.234,56). */
object Formatacao {
    private val ptBR: Locale = Locale.forLanguageTag("pt-BR")

    fun moeda(centavos: Long): String = String.format(ptBR, "R$ %,.2f", centavos / 100.0)

    fun moeda(valor: Double): String = String.format(ptBR, "R$ %,.2f", valor)

    fun decimal(valor: Double): String = String.format(ptBR, "%.2f", valor)

    fun litros(ml: Long): String = String.format(ptBR, "%,.2f L", ml / 1000.0)
}
