package com.uso.combustivel.dominio

import java.util.Locale

/**
 * Falhas dos OUTROS módulos do carro (carroceria, direção, ABS...), só LEITURA (Etapa 3b).
 * Usa o serviço UDS 19 02 ("ler falhas") em cada endereço CAN que responder. Nada é escrito nem apagado.
 * Parte "pura" (sem Android), testada.
 */

/** O que o usuário pede enquanto está conectado. */
enum class PedidoModulos {
    /** Lê os módulos já conhecidos; se ainda não há nenhum, faz a busca padrão (0x700 a 0x7FF). */
    LER,

    /** Busca ampliada (0x200 a 0x2FF, 0x600 a 0x6FF e 0x700 a 0x7FF): demora uns 3 minutos. */
    BUSCA_AMPLIADA,
}

/** Uma falha no formato do UDS: 3 bytes do código + 1 byte de estado. */
data class FalhaUds(val codigo: String, val tipoDeFalha: Int, val estado: Int) {
    /** Falhando agora (bit 0 do estado). */
    val ativa: Boolean get() = (estado and 0x01) != 0
    val confirmada: Boolean get() = (estado and 0x08) != 0
    val pendente: Boolean get() = (estado and 0x04) != 0
}

sealed interface RespostaUds {
    data class Falhas(val lista: List<FalhaUds>) : RespostaUds

    /** O módulo respondeu, mas recusou o pedido (código de recusa NRC). */
    data class Negativa(val nrc: Int) : RespostaUds

    data object SemResposta : RespostaUds
}

/** Um módulo que respondeu: endereço de pedido, de resposta e o que disse. [bruto] é a resposta crua, para o relatório. */
data class ModuloLido(
    val pedido: Int,
    val resposta: Int,
    val falhas: RespostaUds,
    val bruto: String,
)

data class ResultadoModulos(
    val lidoEmMs: Long,
    val modulos: List<ModuloLido>,
    val buscaAmpliada: Boolean,
    /** Falso se usou os módulos já conhecidos, sem varrer endereços. */
    val varreu: Boolean,
)

sealed interface EstadoModulos {
    data object Nada : EstadoModulos

    /** [percentual] 0 a 100; [procurando] = está varrendo endereços (senão está lendo os módulos). */
    data class Escaneando(val percentual: Int, val encontrados: Int, val procurando: Boolean) : EstadoModulos
    data class Pronto(val resultado: ResultadoModulos) : EstadoModulos
    data class Erro(val erro: ErroFalhas, val anterior: ResultadoModulos? = null) : EstadoModulos
}

object Uds {
    private val RESPOSTA_PROBE = Regex("""^([0-9A-F]{3})(?:[0-9A-F]{2}|10[0-9A-F]{2})(?:5902|7F19)""")

    /**
     * Endereços CAN de pedido que a busca testa, na ordem: primeiro os padrão da norma (0x7E0 a 0x7E7), depois o resto
     * da faixa 0x700-0x7FF e, na busca ampliada, 0x600-0x6FF e 0x200-0x2FF. Nunca o 0x7DF (endereço de todos).
     */
    fun candidatos(ampliada: Boolean): List<Int> {
        val lista = LinkedHashSet<Int>()
        lista += 0x7E0..0x7E7
        lista += (0x700..0x7FF).filter { it != 0x7DF }
        if (ampliada) {
            lista += 0x600..0x6FF
            lista += 0x200..0x2FF
        }
        return lista.toList()
    }

    /**
     * Procura, na resposta de teste (com cabeçalhos ligados, sem espaços), o endereço de quem respondeu.
     * Só vale resposta de "ler falhas" (59 02) ou recusa dele (7F 19): qualquer outra coisa é ruído.
     */
    fun enderecoDaResposta(linhas: List<String>): Int? {
        for (linha in linhas) {
            val m = RESPOSTA_PROBE.find(linha) ?: continue
            val id = m.groupValues[1].toInt(16)
            if (id in 0x100..0x7FF) return id
        }
        return null
    }

    private fun ehHex(s: String) = s.isNotEmpty() && s.all { it in '0'..'9' || it in 'A'..'F' }

    /** Interpreta a resposta ao 19 02 FF (cabeçalhos desligados; as linhas já passaram por [Elm327.limpar]). */
    fun interpretar(linhas: List<String>): RespostaUds {
        var negativa: RespostaUds.Negativa? = null
        for (m in Dtc.mensagens(linhas)) {
            if (!ehHex(m)) continue
            if (m.startsWith("7F19") && m.length >= 6) {
                negativa = RespostaUds.Negativa(m.substring(4, 6).toInt(16))
                continue
            }
            if (!m.startsWith("5902") || m.length < 6) continue
            val dados = m.substring(6) // depois de 59 02 e do byte de máscara
            val lista = ArrayList<FalhaUds>()
            var i = 0
            while (i + 8 <= dados.length) {
                val alto = dados.substring(i, i + 2).toInt(16)
                val meio = dados.substring(i + 2, i + 4).toInt(16)
                val baixo = dados.substring(i + 4, i + 6).toInt(16)
                val estado = dados.substring(i + 6, i + 8).toInt(16)
                i += 8
                if (alto == 0 && meio == 0 && baixo == 0) continue
                lista += FalhaUds(Dtc.codigo(alto, meio), baixo, estado)
            }
            return RespostaUds.Falhas(lista)
        }
        return negativa ?: RespostaUds.SemResposta
    }

    fun nomeDoModulo(pedido: Int): String = when (pedido) {
        0x7E0 -> "Central do motor"
        0x7E1 -> "Central do câmbio"
        else -> String.format(Locale.US, "Módulo 0x%X", pedido)
    }

    /** "7A1:7A9,7B0:7B8" */
    fun formatarConhecidos(pares: List<Pair<Int, Int>>): String =
        pares.joinToString(",") { String.format(Locale.US, "%X:%X", it.first, it.second) }

    fun lerConhecidos(texto: String?): List<Pair<Int, Int>> =
        texto.orEmpty().split(',').mapNotNull {
            val p = it.trim().split(':')
            if (p.size != 2) return@mapNotNull null
            val a = p[0].toIntOrNull(16) ?: return@mapNotNull null
            val b = p[1].toIntOrNull(16) ?: return@mapNotNull null
            if (a !in 0x100..0x7FF || b !in 0x100..0x7FF) null else a to b
        }

    private fun textoEstado(f: FalhaUds): String =
        if (f.ativa) "falhando agora" else "histórica (não está falhando agora)"

    fun linha(f: FalhaUds): String =
        String.format(Locale.US, "%s — %s [tipo %02X; %s]", f.codigo, Dtc.descrever(f.codigo), f.tipoDeFalha, textoEstado(f))

    fun montarRelatorio(
        r: ResultadoModulos,
        versaoApp: String,
        protocolo: String?,
        formatarHora: (Long) -> String,
    ): String = buildString {
        appendLine("RELATÓRIO DE FALHAS DOS OUTROS MÓDULOS — BORDO $versaoApp")
        appendLine("Lido em: ${formatarHora(r.lidoEmMs)}")
        appendLine("Protocolo: ${protocolo ?: "não informado"}")
        appendLine(
            "Só leitura (UDS 19 02). " +
                (if (r.varreu) (if (r.buscaAmpliada) "Busca ampliada de endereços." else "Busca padrão de endereços.") else "Módulos já conhecidos."),
        )
        appendLine()
        if (r.modulos.isEmpty()) appendLine("Nenhum módulo respondeu.")
        for (m in r.modulos) {
            appendLine(
                String.format(Locale.US, "%s (pedido 0x%X, resposta 0x%X)", nomeDoModulo(m.pedido), m.pedido, m.resposta),
            )
            when (val f = m.falhas) {
                is RespostaUds.Falhas ->
                    if (f.lista.isEmpty()) appendLine("  nenhuma falha") else f.lista.forEach { appendLine("  ${linha(it)}") }
                is RespostaUds.Negativa ->
                    appendLine(String.format(Locale.US, "  o módulo respondeu, mas recusou ler as falhas (código 0x%02X)", f.nrc))
                RespostaUds.SemResposta -> appendLine("  sem resposta à leitura de falhas")
            }
            appendLine("  resposta crua: ${m.bruto.ifBlank { "(vazia)" }}")
        }
    }.trimEnd()
}
