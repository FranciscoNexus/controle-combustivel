package com.uso.combustivel.dominio

/**
 * Pausa da gravação com o motor desligado: depois de 2 minutos seguidos com rpm 0 (ignição ligada, carro
 * respondendo) a gravação para, mas a conexão continua. Quando o rpm volta a subir, grava de novo.
 */
const val TEMPO_MOTOR_DESLIGADO_MS = 120_000L

/** [ultimoMotorLigadoMs]: último instante com rpm acima de 0 (ou o início da sessão). */
data class EstadoPausa(val ultimoMotorLigadoMs: Long, val pausada: Boolean = false)

/**
 * Atualiza o estado a cada ciclo de leitura. rpm null (o carro não informou) não conta como motor desligado:
 * só rpm exatamente 0 conta.
 */
fun proximaPausa(
    atual: EstadoPausa,
    rpm: Double?,
    agoraMs: Long,
    limiteMs: Long = TEMPO_MOTOR_DESLIGADO_MS,
): EstadoPausa = when {
    rpm == null -> atual
    rpm > 0.0 -> EstadoPausa(agoraMs, pausada = false)
    atual.pausada -> atual
    agoraMs - atual.ultimoMotorLigadoMs >= limiteMs -> atual.copy(pausada = true)
    else -> atual
}
