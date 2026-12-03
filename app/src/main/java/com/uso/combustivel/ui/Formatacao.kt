package com.uso.combustivel.ui

import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import java.util.Locale

/** Formatação de números no padrão brasileiro (R$ 1.234,56). */
object Formatacao {
    private val ptBR: Locale = Locale.forLanguageTag("pt-BR")

    fun moeda(centavos: Long): String = String.format(ptBR, "R$ %,.2f", centavos / 100.0)

    fun moeda(valor: Double): String = String.format(ptBR, "R$ %,.2f", valor)

    fun decimal(valor: Double): String = String.format(ptBR, "%.2f", valor)

    fun umaCasa(valor: Double): String = String.format(ptBR, "%.1f", valor)

    fun arredondado(valor: Double): String = String.format(ptBR, "%,d", Math.round(valor))

    fun inteiro(valor: Int): String = String.format(ptBR, "%,d", valor)

    private val formatoDataHora: DateTimeFormatter = DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm", ptBR)

    fun dataHora(valor: LocalDateTime): String = formatoDataHora.format(valor)

    private val formatoData: DateTimeFormatter = DateTimeFormatter.ofPattern("dd/MM/yyyy", ptBR)

    fun data(valor: LocalDateTime): String = formatoData.format(valor)

    private val formatoDiaMes: DateTimeFormatter = DateTimeFormatter.ofPattern("dd/MM", ptBR)

    fun diaMes(valor: LocalDateTime): String = formatoDiaMes.format(valor)

    /** 29404716000217 vira "29.404.716/0002-17". */
    fun cnpj(digitos: String): String =
        if (digitos.length != 14) digitos
        else "${digitos.substring(0, 2)}.${digitos.substring(2, 5)}.${digitos.substring(5, 8)}/${digitos.substring(8, 12)}-${digitos.substring(12)}"

    /** 0,733 vira "73,3%". */
    fun percentual(fracao: Double): String = String.format(ptBR, "%.1f%%", fracao * 100.0)

    fun litros(ml: Long): String = String.format(ptBR, "%,.2f L", ml / 1000.0)
}
