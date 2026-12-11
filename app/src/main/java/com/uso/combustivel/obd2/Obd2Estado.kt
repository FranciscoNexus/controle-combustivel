package com.uso.combustivel.obd2

import com.uso.combustivel.dominio.EstadoFalhas
import com.uso.combustivel.dominio.EstadoModulos
import com.uso.combustivel.dominio.PedidoModulos
import com.uso.combustivel.dominio.EstadoObd2
import com.uso.combustivel.dominio.LeituraObd2
import com.uso.combustivel.dominio.PedidoFalhas
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.MutableStateFlow
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** O que a tela mostra sobre o adaptador conectado. */
data class InfoObd2(
    val adaptador: String? = null,
    val servicos: List<String> = emptyList(),
    val elm: String? = null,
    val protocolo: String? = null,
    val pidsSuportados: List<Int> = emptyList(),
    val respostasPids: List<String> = emptyList(),
    val amostrasGravadas: Int = 0,
    val dispositivosVistos: List<String> = emptyList(),
)

/**
 * Estado compartilhado entre o serviço (que conversa com o adaptador) e as telas (que só mostram).
 * Vive enquanto o processo do app viver; ao fechar o app, tudo volta ao começo.
 */
object Obd2Estado {
    val estado = MutableStateFlow<EstadoObd2>(EstadoObd2.Inativo)
    val leitura = MutableStateFlow(LeituraObd2())
    val info = MutableStateFlow(InfoObd2())

    /** Motor desligado há 2 minutos: a conexão segue, mas a gravação de amostras está pausada. */
    val gravacaoPausada = MutableStateFlow(false)

    /** Falhas do motor (DTC): o que a tela mostra e o pedido que ela faz ao motor OBD2 (ler ou apagar). */
    val falhas = MutableStateFlow<EstadoFalhas>(EstadoFalhas.Nada)
    val pedidosFalhas = Channel<PedidoFalhas>(Channel.CONFLATED)

    /** Falhas dos outros módulos (só leitura): estado mostrado na tela e pedido feito ao motor OBD2. */
    val modulos = MutableStateFlow<EstadoModulos>(EstadoModulos.Nada)
    val pedidosModulos = Channel<PedidoModulos>(Channel.CONFLATED)

    private val eventos = ArrayDeque<String>()
    private val formato = SimpleDateFormat("HH:mm:ss", Locale.US)

    /** Guarda uma linha no registro de eventos (só os últimos 150), usado no relatório de conexão. */
    fun registrar(mensagem: String) {
        synchronized(eventos) {
            eventos.addLast("${formato.format(Date())} $mensagem")
            while (eventos.size > 150) eventos.removeFirst()
        }
    }

    fun eventosRecentes(): List<String> = synchronized(eventos) { eventos.toList() }

    /** Começa uma tentativa nova: limpa a leitura e as informações da anterior (o registro de eventos continua). */
    fun limparSessao() {
        leitura.value = LeituraObd2()
        info.value = InfoObd2()
        gravacaoPausada.value = false
    }

    /** Fechou o app: volta ao estado de "ainda não tentou", para a próxima abertura procurar de novo. */
    fun reiniciar() {
        estado.value = EstadoObd2.Inativo
        leitura.value = LeituraObd2()
        info.value = InfoObd2()
        falhas.value = EstadoFalhas.Nada
        modulos.value = EstadoModulos.Nada
        gravacaoPausada.value = false
        pedidosFalhas.tryReceive()
        pedidosModulos.tryReceive()
    }
}
