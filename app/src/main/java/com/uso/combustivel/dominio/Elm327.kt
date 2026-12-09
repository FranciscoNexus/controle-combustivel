package com.uso.combustivel.dominio

/**
 * Parte "pura" (sem Android) da conversa com o adaptador OBD2 (ELM327):
 * limpar respostas, achar o valor de cada PID, decodificar, e as regras de tempo da busca.
 */

/** Tempo máximo procurando o adaptador (ou esperando o carro responder) antes de parar sozinho: 2 minutos. */
const val TEMPO_BUSCA_MS = 120_000L

/** Tempo tentando reconectar depois de PERDER a conexão sem o usuário mandar parar: 10 minutos. */
const val TEMPO_RECONEXAO_MS = 600_000L

fun buscaExpirada(inicioMs: Long, agoraMs: Long, limiteMs: Long = TEMPO_BUSCA_MS): Boolean =
    agoraMs - inicioMs >= limiteMs

fun buscaRestanteMs(inicioMs: Long, agoraMs: Long, limiteMs: Long = TEMPO_BUSCA_MS): Long =
    (limiteMs - (agoraMs - inicioMs)).coerceIn(0L, limiteMs)

/** Por que a leitura parou. */
enum class MotivoParada {
    /** O usuário tocou no X durante a busca. */
    CANCELADO,

    /** Passaram 2 minutos e o adaptador não apareceu. */
    NAO_ENCONTRADO,

    /** O adaptador conectou, mas o carro não respondeu em 2 minutos (ignição desligada?). */
    CARRO_SEM_RESPOSTA,

    /** A conexão caiu (sem o usuário mandar parar) e o adaptador não voltou em 10 minutos. */
    CONEXAO_PERDIDA,

    /** O usuário mandou parar a gravação. */
    PARADO_PELO_USUARIO,

    /** Algo deu errado (veja o detalhe). */
    ERRO,
}

/** Estado da conexão com o adaptador. */
sealed interface EstadoObd2 {
    /** Ainda não tentou nesta abertura do app. */
    data object Inativo : EstadoObd2

    /**
     * [limiteMs] é quanto tempo a busca dura (2 min ao abrir, 10 min depois de perder a conexão).
     * [reconectando] = a conexão estava funcionando e caiu. [semBluetooth] = o Bluetooth do celular está desligado.
     */
    data class Procurando(
        val inicioMs: Long,
        val limiteMs: Long = TEMPO_BUSCA_MS,
        val reconectando: Boolean = false,
        val semBluetooth: Boolean = false,
    ) : EstadoObd2

    data class Conectando(val nome: String?) : EstadoObd2

    /** [carroRespondendo] falso = o adaptador está conectado, mas o carro ainda não respondeu. */
    data class Conectado(
        val nome: String?,
        val protocolo: String?,
        val carroRespondendo: Boolean,
    ) : EstadoObd2

    data class Parado(val motivo: MotivoParada, val detalhe: String? = null) : EstadoObd2
}

/** Valores lidos do carro (null = o carro não informa ou ainda não leu). */
data class LeituraObd2(
    val rpm: Double? = null,
    val velocidadeKmh: Double? = null,
    val tempAguaC: Double? = null,
    val cargaPct: Double? = null,
    /** Posição da borboleta (PID 11). Não marca 0% com o pé fora do pedal. */
    val aceleradorPct: Double? = null,
    /** Posição real do pedal do acelerador (PID 49): 0% com o pé fora. */
    val pedalPct: Double? = null,
    val tempArC: Double? = null,
    val mapKpa: Double? = null,
    val mafGs: Double? = null,
    val nivelCombustivelPct: Double? = null,
    val tensaoModuloV: Double? = null,
    val consumoLh: Double? = null,
    /** Tensão medida pelo próprio adaptador (comando ATRV). */
    val tensaoBateriaV: Double? = null,
) {
    /** Verdadeiro se pelo menos um dado do carro (não do adaptador) foi lido. */
    fun temDadoDoCarro(): Boolean = listOf(
        rpm, velocidadeKmh, tempAguaC, cargaPct, aceleradorPct, pedalPct, tempArC,
        mapKpa, mafGs, nivelCombustivelPct, tensaoModuloV, consumoLh,
    ).any { it != null }
}

enum class TipoResposta { DADOS, SEM_DADOS, SEM_CONEXAO_COM_CARRO, ERRO }

object Elm327 {
    // PIDs do modo 01 que o BORDO lê.
    const val PID_CARGA = 0x04
    const val PID_TEMP_AGUA = 0x05
    const val PID_MAP = 0x0B
    const val PID_RPM = 0x0C
    const val PID_VELOCIDADE = 0x0D
    const val PID_TEMP_AR = 0x0F
    const val PID_MAF = 0x10
    const val PID_ACELERADOR = 0x11
    const val PID_NIVEL_COMBUSTIVEL = 0x2F
    const val PID_TENSAO_MODULO = 0x42
    const val PID_CONSUMO = 0x5E
    const val PID_PEDAL = 0x49

    /** Ordem em que o painel pergunta os PIDs (os que o carro não suporta são pulados). */
    val PIDS_PAINEL = listOf(
        PID_RPM, PID_VELOCIDADE, PID_TEMP_AGUA, PID_CARGA, PID_PEDAL, PID_ACELERADOR,
        PID_TEMP_AR, PID_MAP, PID_MAF, PID_NIVEL_COMBUSTIVEL, PID_TENSAO_MODULO, PID_CONSUMO,
    )

    /**
     * Transforma a resposta bruta em linhas "limpas": sem espaços, sem o prompt ">", em maiúsculas,
     * sem "SEARCHING..." e sem linhas vazias.
     */
    fun limpar(bruto: String): List<String> =
        bruto.replace('\r', '\n')
            .split('\n')
            .map { linha ->
                linha.filter { it != '>' && it != ' ' && it != '\u0000' && it != '\t' }.uppercase()
            }
            .filter { it.isNotEmpty() }
            .filterNot { it.startsWith("SEARCHING") }

    /** Classifica a resposta de um comando de dados (as linhas já passaram por [limpar]). */
    fun classificar(linhas: List<String>): TipoResposta {
        if (linhas.isEmpty()) return TipoResposta.SEM_DADOS
        val tudo = linhas.joinToString("|")
        return when {
            tudo.contains("UNABLETOCONNECT") || tudo.contains("BUSINIT:") && tudo.contains("ERROR") ->
                TipoResposta.SEM_CONEXAO_COM_CARRO
            tudo.contains("NODATA") -> TipoResposta.SEM_DADOS
            tudo.contains("CANERROR") || tudo.contains("BUSERROR") || tudo.contains("BUSBUSY") ||
                tudo.contains("FBERROR") || tudo.contains("DATAERROR") || tudo.contains("BUFFERFULL") ||
                tudo.contains("STOPPED") || tudo.contains("LVRESET") || linhas.any { it == "?" } ->
                TipoResposta.ERRO
            else -> TipoResposta.DADOS
        }
    }

    /**
     * Acha a linha de resposta do modo 01 para o [pid] (começa com "41" + PID) e devolve os bytes de dados.
     * Devolve null se não houver resposta válida.
     */
    fun bytesDoPid(linhas: List<String>, pid: Int): ByteArray? {
        val prefixo = "41" + "%02X".format(pid)
        for (linha in linhas) {
            val inicio = linha.indexOf(prefixo)
            if (inicio < 0) continue
            val hex = linha.substring(inicio + prefixo.length)
            if (hex.isEmpty() || hex.length % 2 != 0) continue
            if (!hex.all { it in '0'..'9' || it in 'A'..'F' }) continue
            return ByteArray(hex.length / 2) { i -> hex.substring(i * 2, i * 2 + 2).toInt(16).toByte() }
        }
        return null
    }

    private fun b(dados: ByteArray, i: Int): Int = dados[i].toInt() and 0xFF

    /** O Prisma trava em ~188 km/h; acima disto a leitura é inválida (o carro manda 255 como erro). */
    const val VELOCIDADE_MAX_VALIDA_KMH = 200.0

    /** O conta-giros do Prisma vai até 8.000 rpm; acima disto a leitura é inválida. */
    const val RPM_MAX_VALIDO = 8000.0

    /** Converte os bytes de um PID no valor com unidade (veja a tabela de [LeituraObd2]). Null se faltar byte. */
    fun decodificar(pid: Int, dados: ByteArray): Double? {
        val dois = dados.size >= 2
        val um = dados.isNotEmpty()
        return when (pid) {
            PID_CARGA, PID_ACELERADOR, PID_PEDAL, PID_NIVEL_COMBUSTIVEL -> if (um) b(dados, 0) * 100.0 / 255.0 else null
            PID_TEMP_AGUA, PID_TEMP_AR -> if (um) b(dados, 0) - 40.0 else null
            PID_MAP -> if (um) b(dados, 0).toDouble() else null
            // Leitura impossível (ex.: 255 km/h) vira "sem dado": o app ignora e mantém a última boa.
            PID_VELOCIDADE -> if (um) b(dados, 0).toDouble().takeIf { it <= VELOCIDADE_MAX_VALIDA_KMH } else null
            PID_RPM -> if (dois) ((b(dados, 0) * 256 + b(dados, 1)) / 4.0).takeIf { it <= RPM_MAX_VALIDO } else null
            PID_MAF -> if (dois) (b(dados, 0) * 256 + b(dados, 1)) / 100.0 else null
            PID_TENSAO_MODULO -> if (dois) (b(dados, 0) * 256 + b(dados, 1)) / 1000.0 else null
            PID_CONSUMO -> if (dois) (b(dados, 0) * 256 + b(dados, 1)) / 20.0 else null
            else -> null
        }
    }

    /** Põe um valor lido na [LeituraObd2] certa. */
    fun aplicar(leitura: LeituraObd2, pid: Int, valor: Double): LeituraObd2 = when (pid) {
        PID_RPM -> leitura.copy(rpm = valor)
        PID_VELOCIDADE -> leitura.copy(velocidadeKmh = valor)
        PID_TEMP_AGUA -> leitura.copy(tempAguaC = valor)
        PID_CARGA -> leitura.copy(cargaPct = valor)
        PID_ACELERADOR -> leitura.copy(aceleradorPct = valor)
        PID_PEDAL -> leitura.copy(pedalPct = valor)
        PID_TEMP_AR -> leitura.copy(tempArC = valor)
        PID_MAP -> leitura.copy(mapKpa = valor)
        PID_MAF -> leitura.copy(mafGs = valor)
        PID_NIVEL_COMBUSTIVEL -> leitura.copy(nivelCombustivelPct = valor)
        PID_TENSAO_MODULO -> leitura.copy(tensaoModuloV = valor)
        PID_CONSUMO -> leitura.copy(consumoLh = valor)
        else -> leitura
    }

    /** Lê a resposta do ATRV ("12.4V"). */
    fun tensao(linhas: List<String>): Double? {
        val regra = Regex("""^(\d{1,2}(?:\.\d{1,2})?)V?$""")
        for (linha in linhas) {
            val achou = regra.find(linha) ?: continue
            if (!linha.contains('.') && !linha.endsWith("V")) continue
            return achou.groupValues[1].toDoubleOrNull()
        }
        return null
    }

    /** Lista de PIDs que o carro informa, a partir da resposta do PID 00/20/40 (4 bytes), com [base] = 0x00/0x20/0x40. */
    fun pidsSuportados(base: Int, dados: ByteArray): List<Int> {
        if (dados.size < 4) return emptyList()
        val lista = mutableListOf<Int>()
        for (byteIdx in 0 until 4) {
            val valor = b(dados, byteIdx)
            for (bit in 7 downTo 0) {
                if ((valor shr bit) and 1 == 1) {
                    lista += base + byteIdx * 8 + (7 - bit) + 1
                }
            }
        }
        return lista
    }

    /** Nome do protocolo a partir da resposta do ATDPN (por exemplo "A6" = CAN 11 bits, 500 kbps). */
    fun nomeProtocolo(linhas: List<String>): String? {
        val regra = Regex("""^A?([0-9A-C])$""")
        val codigo = linhas.firstNotNullOfOrNull { regra.find(it)?.groupValues?.get(1) } ?: return null
        return when (codigo) {
            "1" -> "SAE J1850 PWM"
            "2" -> "SAE J1850 VPW"
            "3" -> "ISO 9141-2"
            "4" -> "ISO 14230-4 (KWP lento)"
            "5" -> "ISO 14230-4 (KWP rápido)"
            "6" -> "ISO 15765-4 CAN (11 bits, 500 kbps)"
            "7" -> "ISO 15765-4 CAN (29 bits, 500 kbps)"
            "8" -> "ISO 15765-4 CAN (11 bits, 250 kbps)"
            "9" -> "ISO 15765-4 CAN (29 bits, 250 kbps)"
            "0" -> null
            else -> null
        }
    }

    /** Nomes que os adaptadores OBD2 BLE costumam anunciar. */
    private val NOMES_OBD = listOf("icar", "vgate", "vlink", "obd", "elm327", "elm 327")

    fun ehAdaptadorObd(nome: String?): Boolean {
        val n = nome?.lowercase() ?: return false
        return NOMES_OBD.any { n.contains(it) }
    }

    /** Serviços BLE usados por adaptadores ELM327 (forma curta, 4 dígitos). */
    val SERVICOS_OBD = listOf("FFF0", "FFE0", "18F0")
}

/** Tudo o que entra no relatório de conexão (para o usuário copiar e mandar). */
/** Números de uma sessão de gravação (um trecho em que o app ficou conectado ao carro). */
data class ResumoDeSessao(
    val id: Long,
    val inicioMs: Long,
    val fimMs: Long?,
    val amostras: Int,
    val amostrasMovendo: Int,
    val velMediaKmh: Double?,
    val velMediaMovendoKmh: Double?,
    val velMaxKmh: Double?,
    val rpmMax: Double?,
    val pedalMinPct: Double?,
    val pedalMaxPct: Double?,
    val cargaMaxPct: Double?,
    val mafMedioGs: Double?,
    val mafMaxGs: Double?,
)

/** Uma linha de texto com o resumo da sessão, para o relatório de conexão. [hora] formata um instante (HH:mm). */
fun formatarResumo(r: ResumoDeSessao, hora: (Long) -> String): String {
    fun n(v: Double?, casas: Int = 0): String =
        if (v == null) "—" else String.format(java.util.Locale.US, "%.${casas}f", v)
    val fim = r.fimMs
    val periodo = if (fim == null) {
        "${hora(r.inicioMs)}–em andamento"
    } else {
        val min = ((fim - r.inicioMs) / 60_000L).coerceAtLeast(0L)
        "${hora(r.inicioMs)}–${hora(fim)} ($min min)"
    }
    val movendo = if (r.amostras > 0) 100 * r.amostrasMovendo / r.amostras else 0
    return "  Sessão ${r.id} | $periodo | ${r.amostras} amostras | " +
        "vel média ${n(r.velMediaKmh)} (andando ${n(r.velMediaMovendoKmh)}) máx ${n(r.velMaxKmh)} km/h, em movimento $movendo% | " +
        "rpm máx ${n(r.rpmMax)} | pedal ${n(r.pedalMinPct)}–${n(r.pedalMaxPct)}% | carga máx ${n(r.cargaMaxPct)}% | " +
        "MAF médio ${n(r.mafMedioGs, 1)} máx ${n(r.mafMaxGs, 1)} g/s"
}

data class DadosRelatorio(
    val dataHora: String,
    val versaoApp: String,
    val aparelho: String,
    val estado: String,
    val adaptador: String?,
    val servicos: List<String>,
    val elm: String?,
    val protocolo: String?,
    val tensaoBateriaV: Double?,
    val pidsSuportados: List<Int>,
    val respostasPids: List<String>,
    val ultimaLeitura: LeituraObd2,
    val amostrasGravadas: Int,
    val dispositivosVistos: List<String>,
    val resumosSessoes: List<String>,
    val eventos: List<String>,
)

fun montarRelatorio(d: DadosRelatorio): String = buildString {
    appendLine("RELATÓRIO DE CONEXÃO OBD2 — BORDO ${d.versaoApp}")
    appendLine("Data: ${d.dataHora}")
    appendLine("Aparelho: ${d.aparelho}")
    appendLine("Estado: ${d.estado}")
    appendLine("Adaptador: ${d.adaptador ?: "—"}")
    appendLine("ELM: ${d.elm ?: "—"}")
    appendLine("Protocolo: ${d.protocolo ?: "—"}")
    appendLine("Tensão (adaptador): ${d.tensaoBateriaV?.let { "%.1f V".format(java.util.Locale.US, it) } ?: "—"}")
    appendLine("Amostras gravadas: ${d.amostrasGravadas}")
    appendLine()
    appendLine("PIDs suportados (${d.pidsSuportados.size}): " +
        if (d.pidsSuportados.isEmpty()) "—" else d.pidsSuportados.joinToString(" ") { "%02X".format(it) })
    appendLine()
    appendLine("Respostas dos PIDs do painel:")
    if (d.respostasPids.isEmpty()) appendLine("  —") else d.respostasPids.forEach { appendLine("  $it") }
    appendLine()
    val l = d.ultimaLeitura
    appendLine("Última leitura: rpm=${l.rpm} vel=${l.velocidadeKmh} agua=${l.tempAguaC} carga=${l.cargaPct} " +
        "borboleta=${l.aceleradorPct} pedal=${l.pedalPct} ar=${l.tempArC} map=${l.mapKpa} maf=${l.mafGs} nivel=${l.nivelCombustivelPct} " +
        "tensaoECU=${l.tensaoModuloV} consumoLh=${l.consumoLh}")
    appendLine()
    appendLine("Serviços BLE do adaptador:")
    if (d.servicos.isEmpty()) appendLine("  —") else d.servicos.forEach { appendLine("  $it") }
    appendLine()
    appendLine("Resumo das últimas sessões gravadas:")
    if (d.resumosSessoes.isEmpty()) appendLine("  —") else d.resumosSessoes.forEach { appendLine(it) }
    appendLine()
    appendLine("Dispositivos BLE vistos na busca:")
    if (d.dispositivosVistos.isEmpty()) appendLine("  —") else d.dispositivosVistos.forEach { appendLine("  $it") }
    appendLine()
    appendLine("Eventos:")
    if (d.eventos.isEmpty()) appendLine("  —") else d.eventos.forEach { appendLine("  $it") }
}
