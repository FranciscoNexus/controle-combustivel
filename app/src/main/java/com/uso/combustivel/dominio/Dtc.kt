package com.uso.combustivel.dominio

/**
 * Falhas do carro (códigos DTC) lidas da central do MOTOR pelos modos padrão do OBD2:
 * 03 (armazenadas), 07 (pendentes) e 0A (permanentes). Apagar usa o modo 04.
 * Parte "pura" (sem Android), testada no computador.
 */

/** Os três tipos de lista de falhas. */
enum class ModoFalhas(val comando: String, val servicoResposta: Int) {
    ARMAZENADAS("03", 0x43),
    PENDENTES("07", 0x47),
    PERMANENTES("0A", 0x4A),
}

/** O que o usuário pede ao motor OBD2 enquanto está conectado. */
enum class PedidoFalhas { LER, APAGAR }

/** Por que uma leitura ou limpeza não deu certo. */
enum class ErroFalhas {
    /** A conexão caiu no meio do pedido. */
    SEM_CONEXAO,

    /** O carro não respondeu à lista de falhas. */
    CARRO_NAO_RESPONDEU,

    /** Só apaga com o carro parado. */
    CARRO_EM_MOVIMENTO,

    /** O carro recusou apagar (normalmente por causa das condições: motor ligado, por exemplo). */
    RECUSOU_APAGAR,

    /** O carro não respondeu ao pedido de apagar. */
    SEM_RESPOSTA_APAGAR,
}

/** Luz de injeção (MIL) e quantidade de falhas que a central anuncia (PID 01). */
data class StatusMil(val acesa: Boolean, val quantidade: Int)

/**
 * Resultado de uma leitura. Lista null = o carro não informa esse tipo (por exemplo, permanentes em carro antigo).
 */
data class ResultadoFalhas(
    val lidoEmMs: Long,
    val mil: StatusMil?,
    val armazenadas: List<String>?,
    val pendentes: List<String>?,
    val permanentes: List<String>?,
    /** Se acabou de apagar: quando, e quantas falhas armazenadas havia antes. */
    val apagadoEmMs: Long? = null,
    val apagadasAntes: Int = 0,
) {
    val total: Int get() = (armazenadas ?: emptyList()).size
    val temFalhas: Boolean
        get() = !armazenadas.isNullOrEmpty() || !pendentes.isNullOrEmpty() || mil?.acesa == true
}

sealed interface EstadoFalhas {
    data object Nada : EstadoFalhas
    data object Lendo : EstadoFalhas
    data object Apagando : EstadoFalhas
    data class Pronto(val resultado: ResultadoFalhas) : EstadoFalhas
    data class Erro(val erro: ErroFalhas, val anterior: ResultadoFalhas? = null) : EstadoFalhas
}

/** O que veio de uma lista de falhas. */
sealed interface LeituraFalhas {
    data class Codigos(val lista: List<String>) : LeituraFalhas

    /** O carro respondeu "sem dados" ou recusou esse modo. */
    data object NaoSuportado : LeituraFalhas

    /** Nada utilizável chegou (sem resposta ou erro do adaptador). */
    data object SemResposta : LeituraFalhas
}

enum class ResultadoApagar { APAGADO, RECUSADO, SEM_RESPOSTA }

object Dtc {
    /** CAN responde com um byte extra: a quantidade de falhas. */
    fun protocoloEhCan(nomeProtocolo: String?): Boolean = nomeProtocolo?.contains("CAN") == true

    /** Transforma 2 bytes no código de texto: 0x0133 vira "P0133", 0xC140 vira "U0140". */
    fun codigo(alto: Int, baixo: Int): String {
        val letra = when ((alto shr 6) and 0x03) {
            0 -> 'P'
            1 -> 'C'
            2 -> 'B'
            else -> 'U'
        }
        val digito = (alto shr 4) and 0x03
        return "%c%d%X%02X".format(letra, digito, alto and 0x0F, baixo and 0xFF)
    }

    private fun ehHex(s: String): Boolean = s.isNotEmpty() && s.all { it in '0'..'9' || it in 'A'..'F' }

    /**
     * Junta as linhas (já passadas por [Elm327.limpar]) em mensagens. Respostas longas do CAN vêm como
     * uma linha de tamanho ("00A") seguida de "0:...", "1:...": viram uma mensagem só. Respostas de
     * várias centrais viram várias mensagens.
     */
    fun mensagens(linhas: List<String>): List<String> {
        val saida = mutableListOf<StringBuilder>()
        for (linha in linhas) {
            val doisPontos = linha.indexOf(':')
            if (doisPontos > 0) {
                val indice = linha.substring(0, doisPontos)
                val conteudo = linha.substring(doisPontos + 1)
                if (indice == "0" || saida.isEmpty()) saida += StringBuilder(conteudo) else saida.last().append(conteudo)
            } else if (linha.length == 3 && ehHex(linha)) {
                continue // só a contagem de bytes
            } else {
                saida += StringBuilder(linha)
            }
        }
        return saida.map { it.toString() }
    }

    /**
     * Lê a lista de falhas de uma resposta ao modo 03, 07 ou 0A.
     * [servico] é o byte de resposta (0x43, 0x47 ou 0x4A) e [can] diz se o protocolo é CAN (tem o byte de quantidade).
     */
    fun interpretar(linhas: List<String>, servico: Int, can: Boolean): LeituraFalhas {
        if (linhas.isEmpty()) return LeituraFalhas.SemResposta
        val tudo = linhas.joinToString("|")
        val cabeca = "%02X".format(servico)
        val recusa = "7F%02X".format(servico - 0x40)
        val codigos = LinkedHashSet<String>()
        var respondeu = false
        for (m in mensagens(linhas)) {
            if (m.startsWith(recusa)) continue
            if (!m.startsWith(cabeca) || !ehHex(m)) continue
            respondeu = true
            val dados = m.substring(2)
            val bytes = IntArray(dados.length / 2) { dados.substring(it * 2, it * 2 + 2).toInt(16) }
            var inicio = 0
            var maximo = Int.MAX_VALUE
            if (can && bytes.isNotEmpty()) {
                maximo = bytes[0]
                inicio = 1
            }
            var lidos = 0
            var i = inicio
            while (i + 1 < bytes.size && lidos < maximo) {
                val alto = bytes[i]
                val baixo = bytes[i + 1]
                i += 2
                if (alto == 0 && baixo == 0) continue
                codigos += codigo(alto, baixo)
                lidos++
            }
        }
        if (respondeu) return LeituraFalhas.Codigos(codigos.toList())
        return when {
            tudo.contains("NODATA") || tudo.contains(recusa) -> LeituraFalhas.NaoSuportado
            else -> LeituraFalhas.SemResposta
        }
    }

    /** Resposta ao modo 04 (apagar): "44" é sucesso; "7F04..." é recusa. */
    fun interpretarApagar(linhas: List<String>): ResultadoApagar {
        if (linhas.isEmpty()) return ResultadoApagar.SEM_RESPOSTA
        val msgs = mensagens(linhas)
        if (msgs.any { it.startsWith("44") && ehHex(it) }) return ResultadoApagar.APAGADO
        if (msgs.any { it.startsWith("7F04") }) return ResultadoApagar.RECUSADO
        return ResultadoApagar.SEM_RESPOSTA
    }

    /** PID 01: o bit mais alto do primeiro byte é a luz de injeção; os outros 7 bits, a quantidade de falhas. */
    fun statusMil(bytes: ByteArray?): StatusMil? {
        if (bytes == null || bytes.isEmpty()) return null
        val a = bytes[0].toInt() and 0xFF
        return StatusMil(acesa = (a and 0x80) != 0, quantidade = a and 0x7F)
    }

    // ------------------------------------------------------------------ descrições

    /** Quando o app não conhece o código, diz pelo menos de que parte do motor ele é. */
    fun descricaoGenerica(codigo: String): String {
        val c = codigo.uppercase()
        if (c.length != 5) return "Código sem descrição no app."
        val sistema = when (c[0]) {
            'P' -> when (c[2]) {
                '0', '1', '2' -> "mistura de ar e combustível"
                '3' -> "ignição ou falha de queima"
                '4' -> "controle de emissões"
                '5' -> "velocidade ou marcha lenta"
                '6' -> "computador de bordo (central)"
                else -> "câmbio"
            }
            'C' -> "chassi (freios e direção)"
            'B' -> "carroceria"
            else -> "comunicação entre módulos"
        }
        val origem = if (c[0] == 'P' && (c[1] == '1' || c[1] == '3')) "específico do fabricante" else "padrão"
        return "Código $origem, ligado a $sistema. O app ainda não tem a descrição exata."
    }

    /** Descrição em português; se o código não está na tabela, a descrição genérica. */
    fun descrever(codigo: String): String = DESCRICOES[codigo.uppercase()] ?: descricaoGenerica(codigo)

    fun conhecido(codigo: String): Boolean = DESCRICOES.containsKey(codigo.uppercase())

    internal val DESCRICOES: Map<String, String> = mapOf(
        "P0016" to "Sensor de rotação e sensor de fase (comando) fora de sincronia",
        "P0030" to "Aquecimento da sonda lambda 1: circuito de controle",
        "P0036" to "Aquecimento da sonda lambda 2: circuito de controle",
        "P0100" to "Medidor de fluxo de ar (MAF): defeito no circuito",
        "P0101" to "Medidor de fluxo de ar (MAF): valor fora do esperado",
        "P0102" to "Medidor de fluxo de ar (MAF): sinal baixo",
        "P0103" to "Medidor de fluxo de ar (MAF): sinal alto",
        "P0105" to "Sensor de pressão do coletor (MAP): defeito no circuito",
        "P0106" to "Sensor de pressão do coletor (MAP): valor fora do esperado",
        "P0107" to "Sensor de pressão do coletor (MAP): sinal baixo",
        "P0108" to "Sensor de pressão do coletor (MAP): sinal alto",
        "P0110" to "Sensor de temperatura do ar de admissão: defeito no circuito",
        "P0111" to "Sensor de temperatura do ar de admissão: valor fora do esperado",
        "P0112" to "Sensor de temperatura do ar de admissão: sinal baixo",
        "P0113" to "Sensor de temperatura do ar de admissão: sinal alto",
        "P0115" to "Sensor de temperatura do motor: defeito no circuito",
        "P0116" to "Sensor de temperatura do motor: valor fora do esperado",
        "P0117" to "Sensor de temperatura do motor: sinal baixo",
        "P0118" to "Sensor de temperatura do motor: sinal alto",
        "P0119" to "Sensor de temperatura do motor: sinal instável",
        "P0120" to "Sensor de posição da borboleta ou do pedal: defeito no circuito",
        "P0121" to "Sensor de posição da borboleta ou do pedal: valor fora do esperado",
        "P0122" to "Sensor de posição da borboleta ou do pedal: sinal baixo",
        "P0123" to "Sensor de posição da borboleta ou do pedal: sinal alto",
        "P0125" to "Motor demora a esquentar o suficiente para a injeção em malha fechada",
        "P0128" to "Temperatura do motor abaixo da esperada (termostato aberto ou sensor)",
        "P0130" to "Sonda lambda 1 (antes do catalisador): defeito no circuito",
        "P0131" to "Sonda lambda 1 (antes do catalisador): tensão baixa",
        "P0132" to "Sonda lambda 1 (antes do catalisador): tensão alta",
        "P0133" to "Sonda lambda 1 (antes do catalisador): resposta lenta",
        "P0134" to "Sonda lambda 1 (antes do catalisador): sem atividade",
        "P0135" to "Sonda lambda 1 (antes do catalisador): aquecedor com defeito",
        "P0136" to "Sonda lambda 2 (depois do catalisador): defeito no circuito",
        "P0137" to "Sonda lambda 2 (depois do catalisador): tensão baixa",
        "P0138" to "Sonda lambda 2 (depois do catalisador): tensão alta",
        "P0139" to "Sonda lambda 2 (depois do catalisador): resposta lenta",
        "P0140" to "Sonda lambda 2 (depois do catalisador): sem atividade",
        "P0141" to "Sonda lambda 2 (depois do catalisador): aquecedor com defeito",
        "P0171" to "Mistura pobre demais (pouco combustível ou ar entrando a mais)",
        "P0172" to "Mistura rica demais (combustível a mais)",
        "P0178" to "Sensor de composição do combustível (flex): sinal baixo",
        "P0179" to "Sensor de composição do combustível (flex): sinal alto",
        "P0201" to "Bico injetor do cilindro 1: defeito no circuito",
        "P0202" to "Bico injetor do cilindro 2: defeito no circuito",
        "P0203" to "Bico injetor do cilindro 3: defeito no circuito",
        "P0204" to "Bico injetor do cilindro 4: defeito no circuito",
        "P0217" to "Motor superaquecido",
        "P0219" to "Rotação do motor acima do limite",
        "P0220" to "Sensor B da borboleta ou do pedal: defeito no circuito",
        "P0222" to "Sensor B da borboleta ou do pedal: sinal baixo",
        "P0223" to "Sensor B da borboleta ou do pedal: sinal alto",
        "P0230" to "Relé da bomba de combustível: defeito no circuito",
        "P0231" to "Bomba de combustível: sinal baixo no circuito",
        "P0232" to "Bomba de combustível: sinal alto no circuito",
        "P0261" to "Bico injetor do cilindro 1: sinal baixo",
        "P0262" to "Bico injetor do cilindro 1: sinal alto",
        "P0264" to "Bico injetor do cilindro 2: sinal baixo",
        "P0265" to "Bico injetor do cilindro 2: sinal alto",
        "P0267" to "Bico injetor do cilindro 3: sinal baixo",
        "P0268" to "Bico injetor do cilindro 3: sinal alto",
        "P0270" to "Bico injetor do cilindro 4: sinal baixo",
        "P0271" to "Bico injetor do cilindro 4: sinal alto",
        "P0300" to "Falhas de ignição em vários cilindros (motor falhando)",
        "P0301" to "Falha de ignição no cilindro 1",
        "P0302" to "Falha de ignição no cilindro 2",
        "P0303" to "Falha de ignição no cilindro 3",
        "P0304" to "Falha de ignição no cilindro 4",
        "P0316" to "Falha de ignição nos primeiros segundos após a partida",
        "P0325" to "Sensor de detonação (knock): defeito no circuito",
        "P0326" to "Sensor de detonação (knock): valor fora do esperado",
        "P0327" to "Sensor de detonação (knock): sinal baixo",
        "P0328" to "Sensor de detonação (knock): sinal alto",
        "P0335" to "Sensor de rotação do motor: defeito no circuito",
        "P0336" to "Sensor de rotação do motor: valor fora do esperado",
        "P0337" to "Sensor de rotação do motor: sinal baixo",
        "P0338" to "Sensor de rotação do motor: sinal alto",
        "P0339" to "Sensor de rotação do motor: sinal instável",
        "P0340" to "Sensor de fase (comando de válvulas): defeito no circuito",
        "P0341" to "Sensor de fase (comando de válvulas): valor fora do esperado",
        "P0342" to "Sensor de fase (comando de válvulas): sinal baixo",
        "P0343" to "Sensor de fase (comando de válvulas): sinal alto",
        "P0351" to "Bobina de ignição do cilindro 1: defeito no circuito",
        "P0352" to "Bobina de ignição do cilindro 2: defeito no circuito",
        "P0353" to "Bobina de ignição do cilindro 3: defeito no circuito",
        "P0354" to "Bobina de ignição do cilindro 4: defeito no circuito",
        "P0400" to "Recirculação dos gases de escape (EGR): fluxo com defeito",
        "P0401" to "Recirculação dos gases de escape (EGR): fluxo insuficiente",
        "P0420" to "Catalisador com eficiência abaixo do esperado",
        "P0440" to "Sistema de vapores de combustível (EVAP): defeito",
        "P0441" to "Sistema de vapores (EVAP): fluxo de purga incorreto",
        "P0442" to "Sistema de vapores (EVAP): vazamento pequeno",
        "P0443" to "Válvula de purga do canister: defeito no circuito",
        "P0446" to "Ventilação do sistema de vapores (EVAP): defeito no circuito",
        "P0455" to "Sistema de vapores (EVAP): vazamento grande (tampa do tanque aberta?)",
        "P0456" to "Sistema de vapores (EVAP): vazamento muito pequeno",
        "P0460" to "Sensor de nível de combustível: defeito no circuito",
        "P0461" to "Sensor de nível de combustível: valor fora do esperado",
        "P0462" to "Sensor de nível de combustível: sinal baixo",
        "P0463" to "Sensor de nível de combustível: sinal alto",
        "P0480" to "Relé do ventilador de arrefecimento 1: defeito no circuito",
        "P0481" to "Relé do ventilador de arrefecimento 2: defeito no circuito",
        "P0500" to "Sensor de velocidade do veículo: defeito",
        "P0501" to "Sensor de velocidade do veículo: valor fora do esperado",
        "P0503" to "Sensor de velocidade do veículo: sinal instável",
        "P0505" to "Controle da marcha lenta: defeito",
        "P0506" to "Marcha lenta abaixo do esperado",
        "P0507" to "Marcha lenta acima do esperado",
        "P0508" to "Atuador de marcha lenta: sinal baixo",
        "P0509" to "Atuador de marcha lenta: sinal alto",
        "P0560" to "Tensão do sistema elétrico: defeito",
        "P0562" to "Tensão do sistema elétrico baixa (bateria ou alternador)",
        "P0563" to "Tensão do sistema elétrico alta (alternador)",
        "P0571" to "Interruptor do pedal de freio: defeito no circuito",
        "P0601" to "Central do motor: erro de memória",
        "P0602" to "Central do motor: erro de programação",
        "P0604" to "Central do motor: erro de memória RAM",
        "P0605" to "Central do motor: erro de memória ROM",
        "P0606" to "Central do motor: erro no processador",
        "P0615" to "Relé do motor de partida: defeito no circuito",
        "P0620" to "Alternador: defeito no circuito de controle",
        "P0627" to "Bomba de combustível: circuito aberto",
        "P0630" to "Chassi (VIN) não programado na central do motor",
        "P0685" to "Relé principal da central do motor: defeito no circuito",
        "P2101" to "Atuador da borboleta eletrônica: defeito no circuito",
        "P2106" to "Borboleta eletrônica: controle forçado em modo limitado",
        "P2110" to "Borboleta eletrônica: rotação limitada pela central",
        "P2119" to "Corpo de borboleta eletrônica: curso fora do esperado",
        "P2122" to "Sensor D do pedal: sinal baixo",
        "P2123" to "Sensor D do pedal: sinal alto",
        "P2127" to "Sensor E do pedal: sinal baixo",
        "P2128" to "Sensor E do pedal: sinal alto",
        "P2135" to "Sensores da borboleta: sinais não conferem entre si",
        "P2138" to "Sensores do pedal: sinais não conferem entre si",
        "P2195" to "Sonda lambda 1: travada em mistura pobre",
        "P2196" to "Sonda lambda 1: travada em mistura rica",
        "B3006" to "Sensor do capô: defeito no circuito (aberto ou em curto)",
        "C0176" to "Módulo de controle: temperatura alta",
        "U0100" to "Sem comunicação com a central do motor",
        "U0101" to "Sem comunicação com a central do câmbio",
        "U0121" to "Sem comunicação com o módulo do ABS",
        "U0140" to "Sem comunicação com o módulo da carroceria (BCM)",
        "U0155" to "Sem comunicação com o painel de instrumentos",
        "U0415" to "Dados inválidos recebidos do módulo do ABS",
    )

    /** "P0133 — Sonda lambda..." */
    fun linha(codigo: String): String = "$codigo — ${descrever(codigo)}"
}

/** Texto salvo antes de apagar: "<ms>;P0133,P0420". */
fun formatarLimpeza(emMs: Long, codigos: List<String>): String = "$emMs;${codigos.joinToString(",")}"

fun lerLimpeza(texto: String?): Pair<Long, List<String>>? {
    if (texto.isNullOrBlank()) return null
    val partes = texto.split(';', limit = 2)
    val ms = partes[0].toLongOrNull() ?: return null
    val lista = partes.getOrElse(1) { "" }.split(',').map { it.trim() }.filter { it.isNotEmpty() }
    return ms to lista
}

/** O relatório de falhas, para copiar e mandar. [formatarHora] converte milissegundos em "dd/MM/yyyy HH:mm". */
fun montarRelatorioFalhas(
    r: ResultadoFalhas,
    versaoApp: String,
    protocolo: String?,
    ultimaLimpeza: Pair<Long, List<String>>?,
    formatarHora: (Long) -> String,
): String {
    val sb = StringBuilder()
    sb.appendLine("RELATÓRIO DE FALHAS DO MOTOR — BORDO $versaoApp")
    sb.appendLine("Lido em: ${formatarHora(r.lidoEmMs)}")
    sb.appendLine("Protocolo: ${protocolo ?: "não informado"}")
    sb.appendLine("Só a central do MOTOR (modos padrão 03, 07 e 0A); outros módulos (carroceria, direção, ABS) não são lidos.")
    sb.appendLine()
    r.mil?.let {
        sb.appendLine("Luz de injeção: ${if (it.acesa) "ACESA" else "apagada"}; falhas anunciadas pela central: ${it.quantidade}")
        sb.appendLine()
    }
    fun secao(titulo: String, lista: List<String>?) {
        sb.appendLine("$titulo:")
        when {
            lista == null -> sb.appendLine("  (o carro não informa)")
            lista.isEmpty() -> sb.appendLine("  nenhuma")
            else -> lista.forEach { sb.appendLine("  ${Dtc.linha(it)}") }
        }
    }
    secao("Armazenadas", r.armazenadas)
    secao("Pendentes (ainda não confirmadas)", r.pendentes)
    secao("Permanentes", r.permanentes)
    if (r.apagadoEmMs != null) {
        sb.appendLine()
        sb.appendLine("Apagadas pelo app em ${formatarHora(r.apagadoEmMs)} (${r.apagadasAntes} armazenada(s) antes).")
    }
    if (ultimaLimpeza != null) {
        sb.appendLine()
        sb.appendLine("Última limpeza feita pelo app: ${formatarHora(ultimaLimpeza.first)}")
        if (ultimaLimpeza.second.isEmpty()) {
            sb.appendLine("  (não havia falhas armazenadas)")
        } else {
            ultimaLimpeza.second.forEach { sb.appendLine("  $it — ${Dtc.descrever(it)}") }
        }
    }
    return sb.toString().trimEnd()
}
