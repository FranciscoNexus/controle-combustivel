package com.uso.combustivel.dominio

import java.math.BigDecimal
import java.math.RoundingMode
import kotlin.math.roundToInt
import kotlin.math.roundToLong

/** Leitura e escrita de números digitados no padrão brasileiro (vírgula decimal). */
object Numeros {
    private const val MAX_DIGITOS_INTEIROS = 6

    /**
     * Deixa só dígitos e uma vírgula (o ponto vira vírgula), com no máximo [casas] casas decimais.
     * Com [casas] = 0 só aceita dígitos.
     */
    fun filtrarDecimal(texto: String, casas: Int): String {
        val saida = StringBuilder()
        var temSeparador = false
        var inteiros = 0
        var decimais = 0
        for (c in texto) {
            if (c in '0'..'9') {
                if (!temSeparador) {
                    if (inteiros < MAX_DIGITOS_INTEIROS) {
                        saida.append(c)
                        inteiros++
                    }
                } else if (decimais < casas) {
                    saida.append(c)
                    decimais++
                }
            } else if ((c == ',' || c == '.') && !temSeparador && casas > 0) {
                temSeparador = true
                saida.append(',')
            }
        }
        return saida.toString()
    }

    /** "4,899" vira 4.899. Devolve null se estiver vazio ou inválido. */
    fun lerDecimal(texto: String): Double? {
        val t = texto.trim().replace(',', '.')
        if (t.isEmpty() || t == ".") return null
        return t.toDoubleOrNull()
    }

    /** Litros digitados em mililitros. Null se vazio, inválido ou zero. */
    fun lerLitrosMl(texto: String): Int? =
        lerDecimal(texto)?.let { (it * 1000.0).roundToInt() }?.takeIf { it > 0 }

    /** Reais digitados em centavos. Null se vazio, inválido ou zero. */
    fun lerCentavos(texto: String): Long? =
        lerDecimal(texto)?.let { (it * 100.0).roundToLong() }?.takeIf { it > 0L }

    /** Preço por litro digitado. Null se vazio, inválido ou zero. */
    fun lerPreco(texto: String): Double? = lerDecimal(texto)?.takeIf { it > 0.0 }

    fun formatar(valor: Double, casas: Int): String =
        BigDecimal.valueOf(valor).setScale(casas, RoundingMode.HALF_UP).toPlainString().replace('.', ',')

    /** Preço por litro: até 3 casas, sem o zero final ("4,39" em vez de "4,390"). */
    fun formatarPreco(valor: Double): String {
        val tres = formatar(valor, 3)
        return if (tres.endsWith("0")) tres.dropLast(1) else tres
    }

    fun formatarCentavos(centavos: Long): String =
        BigDecimal.valueOf(centavos, 2).toPlainString().replace('.', ',')
}

/** Os três campos de preço do abastecimento. */
enum class CampoPreco { LITROS, PRECO, VALOR }

data class ValoresDigitados(val litros: String, val preco: String, val valor: String)

/** [calculado] é o campo que o app preencheu sozinho (null se ainda não há dois campos). */
data class CalculoDosTres(val valores: ValoresDigitados, val calculado: CampoPreco?)

/** Guarda os dois campos editados por último (o mais recente fica no fim). */
fun registrarEdicao(editados: List<CampoPreco>, campo: CampoPreco): List<CampoPreco> =
    (editados.filter { it != campo } + campo).takeLast(2)

/**
 * Regra "dois de três": os dois campos editados por último valem; o terceiro é calculado.
 * Se não der para calcular (algum campo vazio ou zero), o terceiro fica vazio.
 */
fun completarTres(valores: ValoresDigitados, editados: List<CampoPreco>): CalculoDosTres {
    if (editados.size < 2) return CalculoDosTres(valores, null)
    val calculado = CampoPreco.values().first { it !in editados }
    val litrosMl = Numeros.lerLitrosMl(valores.litros)
    val preco = Numeros.lerPreco(valores.preco)
    val centavos = Numeros.lerCentavos(valores.valor)

    val novos = when (calculado) {
        CampoPreco.VALOR -> valores.copy(
            valor = if (litrosMl != null && preco != null) {
                Numeros.formatarCentavos(Preco.valorCentavos(litrosMl, preco))
            } else {
                ""
            },
        )
        CampoPreco.PRECO -> valores.copy(
            preco = if (litrosMl != null && centavos != null) {
                Preco.porLitro(centavos, litrosMl)?.let { Numeros.formatarPreco(it) } ?: ""
            } else {
                ""
            },
        )
        CampoPreco.LITROS -> valores.copy(
            litros = if (centavos != null && preco != null) {
                Preco.litrosMl(centavos, preco)?.let { ml ->
                    // A bomba mostra litros com 2 casas: arredonda para o centésimo.
                    Numeros.formatar(((ml + 5) / 10) * 10 / 1000.0, 2)
                } ?: ""
            } else {
                ""
            },
        )
    }
    return CalculoDosTres(novos, calculado)
}
