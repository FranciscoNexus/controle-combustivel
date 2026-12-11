package com.uso.combustivel.dominio

import java.util.Locale

/**
 * Falhas dos OUTROS módulos do carro (carroceria, direção, ABS...), só LEITURA (Etapa 3b).
 * Este carro (GM) fala GMLAN nesses módulos: pedido "A9 81 <máscara>" (ler falhas por estado), no mesmo caminho que o
 * Car Scanner usa (visto no log dele). Nada é escrito nem apagado. Parte "pura" (sem Android), testada.
 */

/** O que o usuário pode pedir enquanto está conectado. */
enum class PedidoModulos {
    /** Lê os módulos da lista fixa [Gmlan.ENDERECOS] (uns 20 segundos). */
    LER,
}

/**
 * Uma falha no formato GMLAN: 2 bytes do código + 2 bytes de estado.
 * O significado dos bytes de estado ainda NÃO está confirmado, por isso são mostrados crus.
 */
data class FalhaGm(val codigo: String, val estado1: Int, val estado2: Int) {
    val estadoTexto: String get() = String.format(Locale.US, "%02X %02X", estado1, estado2)
}

sealed interface RespostaGm {
    data class Falhas(val lista: List<FalhaGm>) : RespostaGm

    data object SemResposta : RespostaGm
}

/** Um módulo que respondeu: endereço de pedido, de resposta e o que disse. [bruto] é a resposta crua, para o relatório. */
data class ModuloLido(
    val pedido: Int,
    val resposta: Int,
    val falhas: RespostaGm,
    val bruto: String,
)

data class ResultadoModulos(
    val lidoEmMs: Long,
    val modulos: List<ModuloLido>,
)

sealed interface EstadoModulos {
    data object Nada : EstadoModulos

    /** [percentual] 0 a 100; [encontrados] = módulos que já responderam. */
    data class Escaneando(val percentual: Int, val encontrados: Int) : EstadoModulos
    data class Pronto(val resultado: ResultadoModulos) : EstadoModulos
    data class Erro(val erro: ErroFalhas, val anterior: ResultadoModulos? = null) : EstadoModulos
}

object Gmlan {
    /**
     * Endereços de pedido testados: os mesmos que o Car Scanner testa neste carro. Nada de varrer faixas de endereços.
     * 0x7E0 motor, 0x7E1/0x7E2 câmbio, 0x241 carroceria (BCM), 0x242 direção (EPS), 0x243 ABS e outros da GM.
     */
    val ENDERECOS: List<Int> =
        listOf(0x7E0, 0x7E1, 0x7E2, 0x241, 0x242, 0x243, 0x244, 0x246, 0x247, 0x249, 0x24B, 0x24C, 0x251, 0x254)

    /** Máscaras de estado do pedido "A9 81": o Car Scanner usa 02, 12, 18 e 5A; aqui 12 e 5A bastam (mesmo resultado no log). */
    val MASCARAS: List<String> = listOf("12", "5A")

    /** Endereço em que o módulo responde às falhas: 0x7E0 -> 0x5E8; 0x241 -> 0x541. */
    fun enderecoDaResposta(pedido: Int): Int =
        if (pedido in 0x7E0..0x7E7) 0x500 + ((pedido + 8) and 0xFF) else 0x500 + (pedido and 0xFF)

    /** Filtro de recebimento (ATCF) como no Car Scanner: pega o módulo em 0x4xx a 0x7xx de mesmo final. */
    fun filtroDeRecebimento(pedido: Int): Int = 0x400 + (enderecoDaResposta(pedido) and 0xFF)

    private val PRESENTE = Regex("""^[0-9A-F]{3}(?:017E|037F3E)""")

    /** O módulo está lá? Responde ao "3E" (estou aqui) com 7E, ou recusa com 7F 3E. */
    fun moduloPresente(linhas: List<String>): Boolean = linhas.any { PRESENTE.containsMatchIn(it) }

    private fun ehHex(s: String) = s.isNotEmpty() && s.all { it in '0'..'9' || it in 'A'..'F' }

    /**
     * Interpreta as respostas ao "A9 81 <máscara>" (cabeçalhos ligados, formato CAN cru, linhas já passaram por [Elm327.limpar]).
     * Cada quadro de 8 bytes: 81, código (2 bytes), estado (2 bytes), 3 de sobra. Código 0000 marca o fim.
     * Só vale quadro vindo do endereço [resposta]; o resto é ruído.
     */
    fun interpretar(linhas: List<String>, resposta: Int): RespostaGm {
        val lista = ArrayList<FalhaGm>()
        var recebeu = false
        for (linha in linhas) {
            if (linha.length < 3 + 10 || !ehHex(linha)) continue
            val cab = linha.substring(0, 3).toInt(16)
            if (cab != resposta) continue
            val dados = linha.substring(3)
            if (dados.length % 2 != 0) continue
            val b = (0 until dados.length / 2).map { dados.substring(it * 2, it * 2 + 2).toInt(16) }
            if (b[0] != 0x81) continue
            recebeu = true
            if (b[1] == 0 && b[2] == 0) continue // fim da lista
            val falha = FalhaGm(Dtc.codigo(b[1], b[2]), b[3], b[4])
            if (lista.none { it.codigo == falha.codigo }) lista += falha
        }
        return if (recebeu) RespostaGm.Falhas(lista) else RespostaGm.SemResposta
    }

    fun nomeDoModulo(pedido: Int): String = when (pedido) {
        0x7E0 -> "Central do motor"
        0x7E1, 0x7E2 -> "Central do câmbio"
        0x241 -> "Carroceria (BCM)"
        0x242 -> "Direção elétrica (EPS)"
        0x243 -> "ABS / freios"
        0x244 -> "Central multimídia"
        0x246 -> "Módulo SIC"
        0x247 -> "Airbag (SRS)"
        0x249 -> "Faróis (AHL/AFL)"
        0x24B -> "Suspensão"
        0x24C -> "Painel de instrumentos"
        0x251 -> "Ar-condicionado"
        0x254 -> "Freio de estacionamento"
        else -> String.format(Locale.US, "Módulo 0x%X", pedido)
    }

    fun linha(f: FalhaGm): String =
        String.format(Locale.US, "%s — %s [estado cru: %s]", f.codigo, Dtc.descrever(f.codigo), f.estadoTexto)

    fun montarRelatorio(
        r: ResultadoModulos,
        versaoApp: String,
        protocolo: String?,
        formatarHora: (Long) -> String,
    ): String = buildString {
        appendLine("RELATÓRIO DE FALHAS DOS OUTROS MÓDULOS — BORDO $versaoApp")
        appendLine("Lido em: ${formatarHora(r.lidoEmMs)}")
        appendLine("Protocolo: ${protocolo ?: "não informado"}")
        appendLine("Só leitura (GMLAN A9 81, como o Car Scanner). Módulos testados: ${ENDERECOS.size}.")
        appendLine("O \"estado cru\" ainda não é traduzido: não dá para dizer só por ele se a falha está ativa.")
        appendLine()
        if (r.modulos.isEmpty()) appendLine("Nenhum módulo respondeu.")
        for (m in r.modulos) {
            appendLine(
                String.format(Locale.US, "%s (pedido 0x%X, resposta 0x%X)", nomeDoModulo(m.pedido), m.pedido, m.resposta),
            )
            when (val f = m.falhas) {
                is RespostaGm.Falhas ->
                    if (f.lista.isEmpty()) appendLine("  nenhuma falha") else f.lista.forEach { appendLine("  ${linha(it)}") }
                RespostaGm.SemResposta -> appendLine("  respondeu que está presente, mas sem resposta à leitura de falhas")
            }
            appendLine("  resposta crua: ${m.bruto.ifBlank { "(vazia)" }}")
        }
    }.trimEnd()
}
