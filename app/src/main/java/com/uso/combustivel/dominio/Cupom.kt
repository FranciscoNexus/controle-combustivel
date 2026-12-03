package com.uso.combustivel.dominio

import java.text.Normalizer
import java.time.DateTimeException
import java.time.LocalDateTime
import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlin.math.roundToLong

/** Coisas que o leitor estranhou no cupom e que vale o usuário conferir. */
enum class AvisoCupom {
    /** O CNPJ impresso não é o da chave de acesso. */
    CNPJ_DIFERENTE,

    /** Nenhuma data do texto bate com o mês e o ano da chave de acesso. */
    DATA_DIFERENTE_DA_CHAVE,

    /** Não achei litros × preço = total: litros e valor podem estar errados. */
    CONTA_NAO_BATE,

    /** Total − desconto não dá o valor a pagar. */
    DESCONTO_NAO_BATE,

    /** O total do cupom é maior que o do combustível: a nota tem outros itens. */
    OUTROS_ITENS,

    /** Diesel, GNV e afins: o app só controla etanol e gasolina. */
    COMBUSTIVEL_NAO_SUPORTADO,
}

/** O que foi possível ler de um cupom fiscal (NFC-e) de posto. Tudo que não foi achado fica nulo. */
data class CupomLido(
    /** Chave de acesso, 44 dígitos (só quando passou na conferência do dígito verificador). */
    val chave: String?,
    /** CNPJ do posto, 14 dígitos. */
    val cnpj: String?,
    val dataHora: LocalDateTime?,
    val combustivel: Combustivel?,
    val litrosMl: Int?,
    val precoUnitario: Double?,
    /** Valor do combustível antes do desconto. */
    val totalCentavos: Long?,
    val descontoCentavos: Long?,
    /** Quanto foi pago pelo combustível (já com desconto). */
    val pagoCentavos: Long?,
    val formaPagamento: FormaPagamento?,
    val avisos: List<AvisoCupom>,
) {
    /** Quantos dados úteis foram encontrados (para escolher a melhor entre duas leituras). */
    val pontuacao: Int
        get() = listOf(litrosMl, pagoCentavos, dataHora, combustivel, cnpj, formaPagamento).count { it != null } * 2 -
            avisos.size

    val encontrouAlgo: Boolean
        get() = litrosMl != null || pagoCentavos != null || dataHora != null || combustivel != null
}

object Cupom {

    /** Maiúsculas, sem acentos e sem espaços estranhos: facilita achar os rótulos do cupom. */
    fun normalizar(texto: String): String =
        Normalizer.normalize(texto, Normalizer.Form.NFD)
            .replace(Regex("\\p{M}+"), "")
            .replace(' ', ' ')
            .uppercase(Locale.ROOT)

    // ---------- CPF (nunca é lido: é escondido no texto mostrado ao usuário) ----------

    private val REGEX_CPF_PONTUADO = Regex("""\d{3}\.\d{3}\.\d{3}-\d{2}""")
    private val REGEX_CPF_ROTULADO = Regex("""(?i)(CPF[^0-9\n]{0,8})\d{11}(?!\d)""")

    fun ocultarCpf(texto: String): String =
        texto
            .replace(REGEX_CPF_PONTUADO, "***.***.***-**")
            .replace(REGEX_CPF_ROTULADO, "$1***********")

    // ---------- chave de acesso e CNPJ ----------

    fun cnpjValido(cnpj: String): Boolean {
        if (cnpj.length != 14 || !cnpj.all { it.isDigit() } || cnpj.all { it == cnpj[0] }) return false
        fun digito(base: String, pesos: IntArray): Int {
            val soma = base.indices.sumOf { (base[it] - '0') * pesos[it] }
            val resto = soma % 11
            return if (resto < 2) 0 else 11 - resto
        }
        val p1 = intArrayOf(5, 4, 3, 2, 9, 8, 7, 6, 5, 4, 3, 2)
        val p2 = intArrayOf(6, 5, 4, 3, 2, 9, 8, 7, 6, 5, 4, 3, 2)
        return digito(cnpj.substring(0, 12), p1) == cnpj[12] - '0' &&
            digito(cnpj.substring(0, 13), p2) == cnpj[13] - '0'
    }

    /** 44 dígitos: UF, ano e mês, CNPJ, modelo (55 ou 65), série, número, tipo, código e dígito verificador. */
    fun chaveValida(chave: String): Boolean {
        if (chave.length != 44 || !chave.all { it.isDigit() }) return false
        val mes = chave.substring(4, 6).toInt()
        if (mes !in 1..12) return false
        if (chave.substring(20, 22) !in setOf("55", "65")) return false
        if (!cnpjValido(chave.substring(6, 20))) return false
        var peso = 2
        var soma = 0
        for (i in 42 downTo 0) {
            soma += (chave[i] - '0') * peso
            peso = if (peso == 9) 2 else peso + 1
        }
        val resto = soma % 11
        val digito = if (resto < 2) 0 else 11 - resto
        return digito == chave[43] - '0'
    }

    /** Procura uma chave válida no meio dos dígitos do texto, mesmo quebrada em linhas e grupos. */
    fun chaveDe(texto: String?): String? {
        if (texto.isNullOrBlank()) return null
        val digitos = texto.filter { it.isDigit() }
        for (inicio in 0..(digitos.length - 44)) {
            val janela = digitos.substring(inicio, inicio + 44)
            if (chaveValida(janela)) return janela
        }
        return null
    }

    private val REGEX_CNPJ = Regex("""\d{2}[.\s]?\d{3}[.\s]?\d{3}\s?/\s?\d{4}\s?-?\s?\d{2}""")

    fun cnpjsDoTexto(texto: String): List<String> =
        REGEX_CNPJ.findAll(texto).map { m -> m.value.filter { it.isDigit() } }.filter { cnpjValido(it) }.toList()

    // ---------- data e hora ----------

    private val REGEX_DATA_HORA = Regex("""(\d{2})/(\d{2})/(\d{4})\s*[-T,]?\s*(\d{2}):(\d{2})(?::(\d{2}))?""")

    fun datasHoras(texto: String): List<LocalDateTime> =
        REGEX_DATA_HORA.findAll(texto).mapNotNull { m ->
            try {
                LocalDateTime.of(
                    m.groupValues[3].toInt(),
                    m.groupValues[2].toInt(),
                    m.groupValues[1].toInt(),
                    m.groupValues[4].toInt(),
                    m.groupValues[5].toInt(),
                    m.groupValues[6].ifEmpty { "0" }.toInt(),
                )
            } catch (e: DateTimeException) {
                null
            }
        }.toList()

    // ---------- números ----------

    private val REGEX_NUMERO = Regex("""\d+(?:\.\d{3})*,\d+|\d+\.\d+""")
    private val REGEX_DINHEIRO = Regex("""\d+(?:\.\d{3})*[,.]\d{2}(?!\d)""")

    fun lerNumero(token: String): Double? {
        val t = if (token.contains(',')) token.replace(".", "").replace(',', '.') else token
        return t.toDoubleOrNull()
    }

    private val REGEX_FIM_DE_ROTULO = Regex("""VALOR|TOTAL|TROCO|FORMA|PAGAR|DINHEIRO|TRIBUT|QTD|DESCONTO""")

    /**
     * Primeiro valor em reais que aparece logo depois de um rótulo (por exemplo, "VALOR A PAGAR R$ 217,57").
     * Para antes do próximo rótulo, para não pegar o valor de outra linha. Tenta cada vez que o rótulo aparece.
     */
    private fun valorDepoisDe(texto: String, rotulo: Regex, janela: Int = 45): Long? {
        for (m in rotulo.findAll(texto)) {
            val inicio = m.range.last + 1
            var trecho = texto.substring(inicio, minOf(texto.length, inicio + janela))
            REGEX_FIM_DE_ROTULO.find(trecho)?.let { trecho = trecho.substring(0, it.range.first) }
            val numero = REGEX_DINHEIRO.find(trecho)?.let { lerNumero(it.value) } ?: continue
            return (numero * 100).roundToLong()
        }
        return null
    }

    // ---------- item (combustível, litros, preço, total) ----------

    private val REGEX_COMBUSTIVEL = Regex("""ETANOL|ALCOOL|GASOLINA|GAS\.?\s*COMUM|DIESEL|\bGNV\b""")
    private val REGEX_ADITIVADA = Regex("""ADITIV|ADIT\b|PREMIUM|PODIUM|GRID|V-?POWER|SUPREMA""")
    private val REGEX_FIM_DO_ITEM = Regex(
        """QTD\.?\s*TOTAL|TOTAL\s*DE\s*ITENS|VALOR\s*TOTAL|DESCONTO|VALOR\s*A\s*PAGAR|FORMA\s*(?:DE\s*)?PAG""",
    )

    private class Item(val litros: Double, val preco: Double, val total: Double)

    /** Acha três números tais que quantidade × preço = total, em qualquer layout de colunas. */
    private fun acharItem(numeros: List<Double>, totalConhecido: Double?): Item? {
        var melhor: Item? = null
        var melhorNota = Double.MAX_VALUE
        for (i in numeros.indices) for (j in numeros.indices) for (k in numeros.indices) {
            if (i == j || i == k || j == k) continue
            val q = numeros[i]
            val u = numeros[j]
            val t = numeros[k]
            if (q !in 0.5..400.0 || u !in 1.0..25.0 || t <= 0.0) continue
            val erro = abs(q * u - t)
            if (erro > maxOf(0.02, t * 0.0005)) continue
            // Prefere quantidade antes do preço (como nas colunas do cupom) e o total que o cupom já informou.
            val nota = erro + (if (i < j) 0.0 else 1.0) +
                (if (totalConhecido != null && abs(t - totalConhecido) < 0.011) 0.0 else 2.0)
            if (nota < melhorNota) {
                melhorNota = nota
                melhor = Item(q, u, t)
            }
        }
        return melhor
    }

    private val REGEX_LITROS_COM_UNIDADE = Regex("""(\d+[.,]\d{2,3})\s*(?:LTS?|L|LITROS?)\b""")

    // ---------- forma de pagamento ----------

    private val REGEX_PAGAMENTO = Regex("""DINHEIRO|\bPIX\b|DEBITO|CREDITO|OUTROS""")

    private fun formaDePagamento(texto: String): FormaPagamento? {
        val aposForma = Regex("""FORMA\s*(?:DE\s*)?PAGAMENTO""").find(texto)?.range?.last
        val aposPagar = Regex("""VALOR\s*A\s*PAGAR""").find(texto)?.range?.last
        val inicio = (aposForma ?: aposPagar ?: 0).let { if (it > 0) it + 1 else 0 }
        val regiao = texto.substring(inicio, minOf(texto.length, inicio + 250))
        return when (REGEX_PAGAMENTO.find(regiao)?.value) {
            "DINHEIRO" -> FormaPagamento.DINHEIRO
            "PIX" -> FormaPagamento.PIX
            "DEBITO" -> FormaPagamento.DEBITO
            "CREDITO" -> FormaPagamento.CREDITO
            "OUTROS" -> FormaPagamento.OUTRO
            else -> null
        }
    }

    // ---------- a leitura inteira ----------

    fun interpretar(textoOriginal: String, textoQr: String? = null): CupomLido {
        val texto = normalizar(textoOriginal)
        val avisos = mutableListOf<AvisoCupom>()

        // Chave e CNPJ
        val chave = chaveDe(textoQr) ?: chaveDe(texto)
        val cnpjsImpressos = cnpjsDoTexto(texto)
        val cnpjDaChave = chave?.substring(6, 20)
        val cnpj = cnpjDaChave ?: cnpjsImpressos.firstOrNull()
        if (cnpjDaChave != null && cnpjsImpressos.isNotEmpty() && cnpjDaChave !in cnpjsImpressos) {
            avisos.add(AvisoCupom.CNPJ_DIFERENTE)
        }

        // Data e hora: a emissão é a mais antiga (a autorização vem uns segundos depois)
        val datas = datasHoras(texto)
        val anoMesDaChave = chave?.let { (2000 + it.substring(2, 4).toInt()) to it.substring(4, 6).toInt() }
        val compativeis = if (anoMesDaChave != null) {
            datas.filter { it.year == anoMesDaChave.first && it.monthValue == anoMesDaChave.second }
        } else {
            datas
        }
        if (anoMesDaChave != null && datas.isNotEmpty() && compativeis.isEmpty()) {
            avisos.add(AvisoCupom.DATA_DIFERENTE_DA_CHAVE)
        }
        val dataHora = (compativeis.ifEmpty { datas }).minOrNull()

        // Totais impressos
        val totalImpresso = valorDepoisDe(texto, Regex("""VALOR\s*TOTAL(?!\s*(?:DOS|DE\s*TRIB|TRIB))"""))
        val descontoImpresso = valorDepoisDe(texto, Regex("""DESCONTOS?"""))
        val pagarImpresso = valorDepoisDe(texto, Regex("""VALOR\s*A\s*PAGAR"""))

        // Combustível e a linha do item
        val achado = REGEX_COMBUSTIVEL.find(texto)
        var combustivel: Combustivel? = null
        var litrosMl: Int? = null
        var precoUnitario: Double? = null
        var totalDoItem: Long? = null
        if (achado != null) {
            val aposNome = texto.substring(achado.range.first, minOf(texto.length, achado.range.first + 45))
            combustivel = when {
                achado.value.startsWith("ETANOL") || achado.value.startsWith("ALCOOL") -> Combustivel.ETANOL
                achado.value == "DIESEL" || achado.value == "GNV" -> {
                    avisos.add(AvisoCupom.COMBUSTIVEL_NAO_SUPORTADO)
                    null
                }
                REGEX_ADITIVADA.containsMatchIn(aposNome) -> Combustivel.GASOLINA_ADITIVADA
                else -> Combustivel.GASOLINA_COMUM
            }
            if (combustivel != null) {
                val inicioRegiao = achado.range.first
                val limite = minOf(texto.length, inicioRegiao + 300)
                val fim = REGEX_FIM_DO_ITEM.find(texto.substring(inicioRegiao, limite))?.range?.first
                val regiao = texto.substring(inicioRegiao, if (fim != null) inicioRegiao + fim else limite)
                val numeros = REGEX_NUMERO.findAll(regiao).mapNotNull { lerNumero(it.value) }.toList()
                val item = acharItem(numeros, totalImpresso?.let { it / 100.0 })
                if (item != null) {
                    litrosMl = (item.litros * 1000).roundToInt()
                    precoUnitario = item.preco
                    totalDoItem = (item.total * 100).roundToLong()
                } else {
                    avisos.add(AvisoCupom.CONTA_NAO_BATE)
                    REGEX_LITROS_COM_UNIDADE.find(regiao)?.let { m ->
                        lerNumero(m.groupValues[1])?.let { litrosMl = (it * 1000).roundToInt() }
                    }
                }
            }
        }

        // Valores finais: o item manda quando a nota tem outros produtos
        var total = totalImpresso ?: totalDoItem
        var desconto = descontoImpresso
        var pago = pagarImpresso
        if (totalDoItem != null && totalImpresso != null && abs(totalDoItem - totalImpresso) > 2) {
            avisos.add(AvisoCupom.OUTROS_ITENS)
            total = totalDoItem
            desconto = null
            pago = totalDoItem
        }
        if (desconto == null && total != null && pago != null && total > pago) desconto = total - pago
        if (pago == null && total != null) pago = total - (desconto ?: 0L)
        if (total == null && pago != null) total = pago + (desconto ?: 0L)
        if (total != null && desconto != null && pago != null && abs(total - desconto - pago) > 2) {
            avisos.add(AvisoCupom.DESCONTO_NAO_BATE)
        }

        return CupomLido(
            chave = chave,
            cnpj = cnpj,
            dataHora = dataHora,
            combustivel = combustivel,
            litrosMl = litrosMl,
            precoUnitario = precoUnitario,
            totalCentavos = total,
            descontoCentavos = desconto,
            pagoCentavos = pago,
            formaPagamento = formaDePagamento(texto),
            avisos = avisos,
        )
    }
}

/** Atalho para a leitura do texto de um cupom (e, se houver, do QR code). */
fun interpretarCupom(texto: String, textoQr: String? = null): CupomLido = Cupom.interpretar(texto, textoQr)
