package com.uso.combustivel.obd2

import android.content.Context
import android.os.Build
import android.os.SystemClock
import com.uso.combustivel.dados.AmostraObdEntity
import com.uso.combustivel.dados.ObdBanco
import com.uso.combustivel.dados.SessaoObdEntity
import com.uso.combustivel.dominio.Dtc
import com.uso.combustivel.dominio.EstadoPausa
import com.uso.combustivel.dominio.proximaPausa
import com.uso.combustivel.dominio.Elm327
import com.uso.combustivel.dominio.ErroFalhas
import com.uso.combustivel.dominio.EstadoFalhas
import com.uso.combustivel.dominio.EstadoModulos
import com.uso.combustivel.dominio.ModuloLido
import com.uso.combustivel.dominio.PedidoModulos
import com.uso.combustivel.dominio.ResultadoModulos
import com.uso.combustivel.dominio.RespostaUds
import com.uso.combustivel.dominio.Uds
import com.uso.combustivel.dominio.LeituraFalhas
import com.uso.combustivel.dominio.ModoFalhas
import com.uso.combustivel.dominio.PedidoFalhas
import com.uso.combustivel.dominio.ResultadoApagar
import com.uso.combustivel.dominio.ResultadoFalhas
import com.uso.combustivel.dominio.formatarLimpeza
import com.uso.combustivel.dominio.EstadoObd2
import com.uso.combustivel.dominio.LeituraObd2
import com.uso.combustivel.dominio.MotivoParada
import com.uso.combustivel.dominio.ResumoDeSessao
import com.uso.combustivel.dominio.TEMPO_BUSCA_MS
import com.uso.combustivel.dominio.TEMPO_RECONEXAO_MS
import com.uso.combustivel.dominio.formatarResumo
import com.uso.combustivel.dominio.TipoResposta
import com.uso.combustivel.dominio.buscaExpirada
import com.uso.combustivel.dominio.buscaRestanteMs
import com.uso.combustivel.dominio.montarRelatorio
import com.uso.combustivel.dominio.DadosRelatorio
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.coroutines.coroutineContext

/**
 * Como terminou o trecho "conectado": a conexão caiu ou o adaptador ficou mudo (os dois tentam reconectar
 * por 10 minutos) ou o carro parou de responder (para depois de 2 minutos).
 */
private enum class FimDaLeitura { CONEXAO_PERDIDA, CARRO_SEM_RESPOSTA, ADAPTADOR_MUDO }

/**
 * O "cérebro" da leitura: procura o adaptador (no máximo 2 minutos), conecta, inicia o ELM327, espera o carro
 * responder, lê os dados em loop e grava as amostras. Roda dentro do [ServicoObd2].
 */
class MotorObd2(
    private val contexto: Context,
    private val escopo: CoroutineScope,
    private val aoTerminar: () -> Unit,
) {
    private val transporte = TransporteBle(contexto)
    private val dao = ObdBanco.obter(contexto).dao()
    private val preferencias = contexto.getSharedPreferences("bordo_obd", Context.MODE_PRIVATE)

    private var job: Job? = null

    @Volatile
    private var motivoPedido: MotivoParada? = null

    /** A busca de Bluetooth em andamento (para o app poder reiniciá-la quando volta para a tela). */
    @Volatile
    private var buscaAtual: Deferred<*>? = null

    /** Quando o app é fechado, o estado volta a "ainda não tentou" (para a próxima abertura procurar de novo). */
    @Volatile
    private var reiniciarAoTerminar = false

    private val vistos = LinkedHashMap<String, String>()
    private val respostasPids = LinkedHashMap<Int, String>()
    private var elm: String? = null
    private var protocolo: String? = null
    private var pidsSuportados: List<Int> = emptyList()
    private var amostrasNaSessao = 0
    private var sessaoId: Long? = null

    val ativo: Boolean get() = job?.isActive == true

    fun iniciar() {
        if (ativo) return
        motivoPedido = null
        reiniciarAoTerminar = false
        Obd2Estado.pedidosFalhas.tryReceive()
        Obd2Estado.pedidosModulos.tryReceive()
        job = escopo.launch(Dispatchers.Default) {
            try {
                executar()
            } catch (e: CancellationException) {
                // Cancelado pelo usuário: o estado final é definido no finally.
            } catch (e: Exception) {
                Obd2Estado.registrar("Erro: ${e.javaClass.simpleName}: ${e.message}")
                Obd2Estado.estado.value = EstadoObd2.Parado(MotivoParada.ERRO, e.message ?: e.javaClass.simpleName)
            } finally {
                withContext(NonCancellable) {
                    encerrarSessao()
                    transporte.fechar()
                    val pedido = motivoPedido
                    if (pedido != null) Obd2Estado.estado.value = EstadoObd2.Parado(pedido)
                    // Se o estado ainda era "ativo" por algum motivo, não deixa preso.
                    val atual = Obd2Estado.estado.value
                    if (atual !is EstadoObd2.Parado && atual !is EstadoObd2.Inativo) {
                        Obd2Estado.estado.value = EstadoObd2.Parado(MotivoParada.ERRO, "Leitura interrompida")
                    }
                    Obd2Estado.gravacaoPausada.value = false
                    if (Obd2Estado.modulos.value is EstadoModulos.Escaneando) {
                        Obd2Estado.modulos.value = EstadoModulos.Erro(ErroFalhas.SEM_CONEXAO)
                    }
                    val falha = Obd2Estado.falhas.value
                    if (falha is EstadoFalhas.Lendo || falha is EstadoFalhas.Apagando) {
                        Obd2Estado.falhas.value = EstadoFalhas.Erro(ErroFalhas.SEM_CONEXAO)
                    }
                    Obd2Estado.registrar("Leitura encerrada")
                    if (reiniciarAoTerminar) Obd2Estado.reiniciar()
                    aoTerminar()
                }
            }
        }
    }

    /** O app voltou para a tela: se está procurando o adaptador, recomeça a busca agora. */
    fun reforcarBusca() {
        buscaAtual?.cancel()
    }

    /** Para tudo agora (X da busca ou "Parar" da gravação). */
    fun parar(motivo: MotivoParada, reiniciarEstado: Boolean = false) {
        motivoPedido = motivo
        reiniciarAoTerminar = reiniciarEstado
        job?.cancel()
    }

    // ------------------------------------------------------------------ fluxo principal

    private suspend fun executar() {
        Obd2Estado.limparSessao()
        limparDetalhes()
        Obd2Estado.registrar("Iniciando busca (até ${TEMPO_BUSCA_MS / 1000} s)")
        limparAntigas()

        var limiteBusca = TEMPO_BUSCA_MS
        var reconectando = false
        var inicioBusca = SystemClock.elapsedRealtime()
        Obd2Estado.estado.value = EstadoObd2.Procurando(inicioBusca, limiteBusca, reconectando)

        while (coroutineContext.isActive) {
            val dispositivo = acharAdaptador(inicioBusca, limiteBusca, reconectando)
            if (dispositivo == null) {
                if (reconectando) {
                    Obd2Estado.registrar("A conexão caiu e o adaptador não voltou em 10 minutos")
                    Obd2Estado.estado.value = EstadoObd2.Parado(MotivoParada.CONEXAO_PERDIDA)
                } else {
                    Obd2Estado.registrar("Adaptador não encontrado em 2 minutos")
                    Obd2Estado.estado.value = EstadoObd2.Parado(MotivoParada.NAO_ENCONTRADO)
                }
                return
            }

            val nome = try {
                dispositivo.name
            } catch (e: SecurityException) {
                null
            }
            Obd2Estado.estado.value = EstadoObd2.Conectando(nome)
            Obd2Estado.registrar("Conectando em ${nome ?: "adaptador sem nome"}")
            val conectou = transporte.conectar(dispositivo, 12_000)
            if (!conectou) {
                transporte.fechar()
                if (buscaExpirada(inicioBusca, SystemClock.elapsedRealtime(), limiteBusca)) {
                    Obd2Estado.estado.value = EstadoObd2.Parado(
                        if (reconectando) MotivoParada.CONEXAO_PERDIDA else MotivoParada.NAO_ENCONTRADO,
                    )
                    return
                }
                Obd2Estado.estado.value = EstadoObd2.Procurando(inicioBusca, limiteBusca, reconectando)
                delay(1_500)
                continue
            }
            preferencias.edit().putString(CHAVE_ENDERECO, dispositivo.address).apply()
            publicarInfo(adaptador = descreverAdaptador(nome, dispositivo.address))

            if (!iniciarElm()) {
                Obd2Estado.registrar("O adaptador conectou, mas não respondeu aos comandos")
                Obd2Estado.estado.value = EstadoObd2.Parado(
                    MotivoParada.ERRO,
                    "O adaptador conectou, mas não respondeu. Copie o relatório de conexão.",
                )
                return
            }

            when (esperarCarroELer(nome)) {
                FimDaLeitura.CONEXAO_PERDIDA, FimDaLeitura.ADAPTADOR_MUDO -> {
                    // Perdeu a conexão sem o usuário mandar parar (Bluetooth desligado, adaptador longe...):
                    // tenta reconectar por 10 minutos.
                    encerrarSessao()
                    transporte.fechar()
                    reconectando = true
                    limiteBusca = TEMPO_RECONEXAO_MS
                    inicioBusca = SystemClock.elapsedRealtime()
                    Obd2Estado.registrar("Conexão perdida; tentando reconectar por até 10 minutos")
                    Obd2Estado.estado.value = EstadoObd2.Procurando(inicioBusca, limiteBusca, reconectando)
                }
                FimDaLeitura.CARRO_SEM_RESPOSTA -> {
                    Obd2Estado.registrar("O carro ficou 2 minutos sem responder; parando")
                    Obd2Estado.estado.value = EstadoObd2.Parado(MotivoParada.CARRO_SEM_RESPOSTA)
                    return
                }
            }
        }
    }

    // ------------------------------------------------------------------ busca

    private suspend fun acharAdaptador(
        inicioBusca: Long,
        limiteMs: Long,
        reconectando: Boolean,
    ): android.bluetooth.BluetoothDevice? {
        val salvo = preferencias.getString(CHAVE_ENDERECO, null)
        var semBluetooth = false
        while (coroutineContext.isActive) {
            val restante = buscaRestanteMs(inicioBusca, SystemClock.elapsedRealtime(), limiteMs)
            if (restante <= 0L) return null

            // Bluetooth desligado: espera você ligar, dentro do mesmo prazo, avisando o motivo.
            if (!Obd2Permissoes.bluetoothLigado(contexto)) {
                if (!semBluetooth) {
                    semBluetooth = true
                    Obd2Estado.registrar("Bluetooth desligado; esperando ligar")
                    Obd2Estado.estado.value = EstadoObd2.Procurando(inicioBusca, limiteMs, reconectando, semBluetooth = true)
                }
                delay(1_000)
                continue
            }
            if (semBluetooth) {
                semBluetooth = false
                Obd2Estado.registrar("Bluetooth ligado de novo")
                Obd2Estado.estado.value = EstadoObd2.Procurando(inicioBusca, limiteMs, reconectando)
            }

            // A busca vai em trechos de até 10 s: assim percebe se o Bluetooth foi desligado no meio dela.
            val resultado = try {
                coroutineScope {
                    val busca = async {
                        transporte.procurar(minOf(restante, 10_000L)) { visto ->
                            registrarVisto(visto)
                            Elm327.ehAdaptadorObd(visto.nome) ||
                                visto.endereco == salvo ||
                                visto.servicosCurtos.any { it in Elm327.SERVICOS_OBD }
                        }
                    }
                    buscaAtual = busca
                    busca.await()
                }
            } catch (e: CancellationException) {
                buscaAtual = null
                if (!coroutineContext.isActive) throw e
                Obd2Estado.registrar("App de volta à tela; procurando de novo agora")
                continue
            }
            buscaAtual = null
            if (resultado.dispositivo != null) return resultado.dispositivo
            if (resultado.erroScan == null) continue // este trecho acabou sem achar; o prazo total é conferido no topo
            // A busca falhou (por exemplo, "muito frequente"): espera um pouco e tenta de novo dentro do prazo.
            delay(5_000)
        }
        return null
    }

    private fun registrarVisto(v: AparelhoVisto) {
        if (vistos.containsKey(v.endereco)) return
        if (vistos.size >= 25) return
        vistos[v.endereco] = "${v.nome ?: "(sem nome)"} | ${mascarar(v.endereco)} | sinal ${v.rssi} | " +
            (if (v.servicosCurtos.isEmpty()) "sem serviços anunciados" else v.servicosCurtos.joinToString(" "))
        Obd2Estado.info.value = Obd2Estado.info.value.copy(dispositivosVistos = vistos.values.toList())
    }

    // ------------------------------------------------------------------ ELM327

    /** Configura o ELM327. Devolve false se o adaptador não responder a nada. */
    private suspend fun iniciarElm(): Boolean {
        var resposta = transporte.comando("ATZ", 4_000)
        if (resposta.texto.isBlank()) {
            delay(1_000)
            resposta = transporte.comando("ATZ", 4_000)
        }
        if (resposta.texto.isBlank()) return false
        elm = Elm327.limpar(resposta.texto).firstOrNull { it.contains("ELM") } ?: resposta.texto.trim().take(40)
        Obd2Estado.registrar("ATZ -> ${resumir(resposta.texto)}")

        for (cmd in listOf("ATE0", "ATL0", "ATS0", "ATH0", "ATAT1", "ATSP0")) {
            val r = transporte.comando(cmd, 2_000)
            Obd2Estado.registrar("$cmd -> ${resumir(r.texto)}")
        }
        publicarInfo()
        return true
    }

    /**
     * Espera o carro responder (até 2 minutos) e lê em loop. Devolve por que terminou.
     */
    private suspend fun esperarCarroELer(nome: String?): FimDaLeitura {
        val inicioEspera = SystemClock.elapsedRealtime()
        var suportadosBase: ByteArray? = null

        // 1) Espera a central do carro responder ao "0100".
        while (true) {
            if (!transporte.estaAberto || !Obd2Permissoes.bluetoothLigado(contexto)) return FimDaLeitura.CONEXAO_PERDIDA
            Obd2Estado.estado.value = EstadoObd2.Conectado(nome, protocolo, carroRespondendo = false)
            val r = transporte.comando("0100", 15_000)
            val linhas = Elm327.limpar(r.texto)
            Obd2Estado.registrar("0100 -> ${resumir(r.texto)}")
            suportadosBase = Elm327.bytesDoPid(linhas, 0x00)
            if (suportadosBase != null) break
            if (buscaExpirada(inicioEspera, SystemClock.elapsedRealtime())) return FimDaLeitura.CARRO_SEM_RESPOSTA
            delay(3_000)
        }

        // 2) Descobre protocolo, tensão e todos os PIDs que o carro informa.
        val dpn = transporte.comando("ATDPN", 2_000)
        protocolo = Elm327.nomeProtocolo(Elm327.limpar(dpn.texto))
        Obd2Estado.registrar("ATDPN -> ${resumir(dpn.texto)}")

        val todos = mutableListOf<Int>()
        todos += Elm327.pidsSuportados(0x00, suportadosBase!!)
        for (base in listOf(0x20, 0x40, 0x60)) {
            if ((base) !in todos) break
            val r = transporte.comando("01%02X".format(base), 5_000)
            val bytes = Elm327.bytesDoPid(Elm327.limpar(r.texto), base) ?: break
            todos += Elm327.pidsSuportados(base, bytes)
        }
        pidsSuportados = todos.sorted()
        val pidsLidos = Elm327.PIDS_PAINEL.filter { it in pidsSuportados }
        Obd2Estado.registrar(
            "PIDs suportados: ${pidsSuportados.size}; vou ler: " +
                pidsLidos.joinToString(" ") { "%02X".format(it) },
        )
        publicarInfo()

        // 3) Abre a sessão de gravação e lê em loop.
        abrirSessao(nome)
        Obd2Estado.gravacaoPausada.value = false
        Obd2Estado.estado.value = EstadoObd2.Conectado(nome, protocolo, carroRespondendo = true)

        var ultimoDadoDoCarro = SystemClock.elapsedRealtime()
        var ciclosMudos = 0
        var leitura = LeituraObd2()
        var pausa = EstadoPausa(ultimoMotorLigadoMs = SystemClock.elapsedRealtime())

        while (coroutineContext.isActive) {
            if (!transporte.estaAberto || !Obd2Permissoes.bluetoothLigado(contexto)) return FimDaLeitura.CONEXAO_PERDIDA

            var algumDado = false
            var algumaResposta = false
            for (pid in pidsLidos) {
                val r = transporte.comando("01%02X".format(pid), 2_500)
                if (r.texto.isNotBlank()) algumaResposta = true
                val linhas = Elm327.limpar(r.texto)
                if (!respostasPids.containsKey(pid)) {
                    respostasPids[pid] = "01%02X -> %s".format(pid, resumir(r.texto))
                }
                val bytes = Elm327.bytesDoPid(linhas, pid) ?: continue
                val valor = Elm327.decodificar(pid, bytes) ?: continue
                leitura = Elm327.aplicar(leitura, pid, valor)
                algumDado = true
            }
            val tensao = transporte.comando("ATRV", 1_500)
            if (tensao.texto.isNotBlank()) algumaResposta = true
            Elm327.tensao(Elm327.limpar(tensao.texto))?.let { leitura = leitura.copy(tensaoBateriaV = it) }

            val agora = SystemClock.elapsedRealtime()
            if (algumDado) ultimoDadoDoCarro = agora
            ciclosMudos = if (algumaResposta) 0 else ciclosMudos + 1

            Obd2Estado.leitura.value = leitura

            // Motor desligado por 2 minutos: para de gravar (a conexão continua); religou: grava numa sessão nova.
            val estavaPausada = pausa.pausada
            pausa = proximaPausa(pausa, leitura.rpm, agora)
            if (pausa.pausada && !estavaPausada) {
                encerrarSessao()
                Obd2Estado.gravacaoPausada.value = true
                Obd2Estado.registrar("Motor desligado há 2 minutos; gravação pausada (a conexão continua)")
            } else if (!pausa.pausada && estavaPausada) {
                Obd2Estado.gravacaoPausada.value = false
                abrirSessao(nome)
                Obd2Estado.registrar("Motor ligado de novo; gravação retomada")
            }
            if (algumDado && !pausa.pausada) gravar(leitura)
            atenderPedidoFalhas(leitura)
            atenderPedidoModulos(leitura)

            if (!transporte.estaAberto || !Obd2Permissoes.bluetoothLigado(contexto)) return FimDaLeitura.CONEXAO_PERDIDA
            if (ciclosMudos >= 5) return FimDaLeitura.ADAPTADOR_MUDO
            if (buscaExpirada(ultimoDadoDoCarro, agora)) return FimDaLeitura.CARRO_SEM_RESPOSTA
            delay(1_000)
        }
        return FimDaLeitura.CONEXAO_PERDIDA
    }


    // ------------------------------------------------------------------ falhas do motor (DTC)

    /** Atende, entre um ciclo de leitura e outro, o pedido de ler ou apagar falhas feito na tela. */
    private suspend fun atenderPedidoFalhas(leitura: LeituraObd2) {
        val pedido = Obd2Estado.pedidosFalhas.tryReceive().getOrNull() ?: return
        when (pedido) {
            PedidoFalhas.LER -> {
                Obd2Estado.falhas.value = EstadoFalhas.Lendo
                Obd2Estado.falhas.value = lerFalhas()
            }
            PedidoFalhas.APAGAR -> apagarFalhas(leitura)
        }
    }

    private suspend fun listaDeFalhas(modo: ModoFalhas, can: Boolean): LeituraFalhas {
        val r = transporte.comando(modo.comando, 8_000)
        Obd2Estado.registrar("${modo.comando} -> ${resumir(r.texto)}")
        return Dtc.interpretar(Elm327.limpar(r.texto), modo.servicoResposta, can)
    }

    private suspend fun lerFalhas(apagadoEmMs: Long? = null, apagadasAntes: Int = 0): EstadoFalhas {
        val can = Dtc.protocoloEhCan(protocolo)
        val armazenadas = listaDeFalhas(ModoFalhas.ARMAZENADAS, can)
        if (armazenadas !is LeituraFalhas.Codigos) {
            Obd2Estado.registrar("Falhas: o carro não respondeu à lista de armazenadas")
            return EstadoFalhas.Erro(ErroFalhas.CARRO_NAO_RESPONDEU)
        }
        val pendentes = listaDeFalhas(ModoFalhas.PENDENTES, can)
        val permanentes = listaDeFalhas(ModoFalhas.PERMANENTES, can)
        val mil = transporte.comando("0101", 3_000)
        val status = Dtc.statusMil(Elm327.bytesDoPid(Elm327.limpar(mil.texto), 0x01))
        val resultado = ResultadoFalhas(
            lidoEmMs = System.currentTimeMillis(),
            mil = status,
            armazenadas = armazenadas.lista,
            pendentes = (pendentes as? LeituraFalhas.Codigos)?.lista,
            permanentes = (permanentes as? LeituraFalhas.Codigos)?.lista,
            apagadoEmMs = apagadoEmMs,
            apagadasAntes = apagadasAntes,
        )
        Obd2Estado.registrar(
            "Falhas lidas: ${resultado.armazenadas?.size ?: 0} armazenadas, " +
                "${resultado.pendentes?.size ?: "?"} pendentes, ${resultado.permanentes?.size ?: "?"} permanentes",
        )
        return EstadoFalhas.Pronto(resultado)
    }

    /** Só apaga com o carro parado. Guarda a lista antes, apaga (modo 04) e lê de novo para confirmar. */
    private suspend fun apagarFalhas(leitura: LeituraObd2) {
        val anterior = (Obd2Estado.falhas.value as? EstadoFalhas.Pronto)?.resultado
        if ((leitura.velocidadeKmh ?: 0.0) > 0.0) {
            Obd2Estado.registrar("Apagar falhas recusado: carro em movimento")
            Obd2Estado.falhas.value = EstadoFalhas.Erro(ErroFalhas.CARRO_EM_MOVIMENTO, anterior)
            return
        }
        Obd2Estado.falhas.value = EstadoFalhas.Apagando
        // Guarda a lista que vai ser apagada (para você poder consultar depois).
        val antes = anterior?.armazenadas ?: emptyList()
        val agora = System.currentTimeMillis()
        preferencias.edit().putString(CHAVE_LIMPEZA, formatarLimpeza(agora, antes)).apply()

        val r = transporte.comando("04", 8_000)
        Obd2Estado.registrar("04 -> ${resumir(r.texto)}")
        when (Dtc.interpretarApagar(Elm327.limpar(r.texto))) {
            ResultadoApagar.APAGADO -> {
                delay(1_500)
                Obd2Estado.falhas.value = lerFalhas(apagadoEmMs = agora, apagadasAntes = antes.size)
            }
            ResultadoApagar.RECUSADO ->
                Obd2Estado.falhas.value = EstadoFalhas.Erro(ErroFalhas.RECUSOU_APAGAR, anterior)
            ResultadoApagar.SEM_RESPOSTA ->
                Obd2Estado.falhas.value = EstadoFalhas.Erro(ErroFalhas.SEM_RESPOSTA_APAGAR, anterior)
        }
    }


    // ------------------------------------------------------------------ outros módulos (só leitura)

    /**
     * Procura os outros módulos do carro (UDS 19 02 FF em cada endereço CAN) e lê as falhas deles.
     * SÓ LEITURA: nada é escrito nem apagado. Só roda com o carro parado; a gravação do painel fica parada durante a busca.
     */
    private suspend fun atenderPedidoModulos(leitura: LeituraObd2) {
        val pedido = Obd2Estado.pedidosModulos.tryReceive().getOrNull() ?: return
        val anterior = (Obd2Estado.modulos.value as? EstadoModulos.Pronto)?.resultado
        if ((leitura.velocidadeKmh ?: 0.0) > 0.0) {
            Obd2Estado.registrar("Leitura dos outros módulos recusada: carro em movimento")
            Obd2Estado.modulos.value = EstadoModulos.Erro(ErroFalhas.CARRO_EM_MOVIMENTO, anterior)
            return
        }
        val ampliada = pedido == PedidoModulos.BUSCA_AMPLIADA
        Obd2Estado.modulos.value = EstadoModulos.Escaneando(0, 0, true)
        Obd2Estado.registrar("Outros módulos: ${if (ampliada) "busca ampliada" else "leitura"} iniciada")
        val resultado = try {
            lerOutrosModulos(ampliada)
        } finally {
            withContext(NonCancellable) { restaurarElm() }
        }
        Obd2Estado.modulos.value = resultado
    }

    private suspend fun restaurarElm() {
        if (!transporte.estaAberto) return
        for (cmd in listOf("ATCRA", "ATFCSM0", "ATSH7DF", "ATAT1", "ATST32", "ATH0")) {
            transporte.comando(cmd, 1_500)
        }
    }

    private suspend fun lerOutrosModulos(ampliada: Boolean): EstadoModulos {
        val conhecidos = if (ampliada) emptyList() else Uds.lerConhecidos(preferencias.getString(CHAVE_MODULOS, null))
        val varreu = conhecidos.isEmpty()
        val pares = if (varreu) varrerEnderecos(ampliada) ?: return EstadoModulos.Erro(ErroFalhas.SEM_CONEXAO) else conhecidos
        if (varreu) preferencias.edit().putString(CHAVE_MODULOS, Uds.formatarConhecidos(pares)).apply()

        // Lê as falhas de cada módulo achado (cabeçalho e filtro de resposta só dele).
        transporte.comando("ATAT1", 1_500)
        transporte.comando("ATST32", 1_500)
        transporte.comando("ATH0", 1_500)
        val lidos = ArrayList<ModuloLido>()
        for ((i, par) in pares.withIndex()) {
            if (!transporte.estaAberto) return EstadoModulos.Erro(ErroFalhas.SEM_CONEXAO)
            Obd2Estado.modulos.value = EstadoModulos.Escaneando(100 * i / maxOf(1, pares.size), pares.size, false)
            val (pedido, resposta) = par
            transporte.comando("ATSH%03X".format(pedido), 1_500)
            transporte.comando("ATCRA%03X".format(resposta), 1_500)
            transporte.comando("ATFCSH%03X".format(pedido), 1_500)
            transporte.comando("ATFCSD300000", 1_500)
            transporte.comando("ATFCSM1", 1_500)
            var r = transporte.comando("1902FF", 4_000)
            var uds = Uds.interpretar(Elm327.limpar(r.texto))
            if (uds is RespostaUds.SemResposta) {
                delay(300)
                r = transporte.comando("1902FF", 4_000)
                uds = Uds.interpretar(Elm327.limpar(r.texto))
            }
            Obd2Estado.registrar("Módulo %X: 1902FF -> %s".format(pedido, resumir(r.texto)))
            lidos += ModuloLido(pedido, resposta, uds, resumir(r.texto))
        }
        return EstadoModulos.Pronto(ResultadoModulos(System.currentTimeMillis(), lidos, ampliada, varreu))
    }

    /** Testa os endereços candidatos com "1902FF" (só leitura) e devolve (pedido, resposta) de quem respondeu; null se a conexão caiu. */
    private suspend fun varrerEnderecos(ampliada: Boolean): List<Pair<Int, Int>>? {
        transporte.comando("ATH1", 1_500)
        transporte.comando("ATAT0", 1_500)
        transporte.comando("ATST20", 1_500)
        val candidatos = Uds.candidatos(ampliada)
        val achados = ArrayList<Pair<Int, Int>>()
        for ((i, pedido) in candidatos.withIndex()) {
            if (!transporte.estaAberto) return null
            transporte.comando("ATSH%03X".format(pedido), 1_000)
            val r = transporte.comando("1902FF", 1_500)
            val resposta = Uds.enderecoDaResposta(Elm327.limpar(r.texto))
            if (resposta != null) {
                achados += pedido to resposta
                Obd2Estado.registrar("Módulo achado: pedido %X, resposta %X".format(pedido, resposta))
            }
            if (i % 8 == 0 || resposta != null) {
                Obd2Estado.modulos.value = EstadoModulos.Escaneando(100 * i / candidatos.size, achados.size, true)
            }
        }
        return achados
    }

    // ------------------------------------------------------------------ gravação

    private suspend fun abrirSessao(nome: String?) {
        val adaptador = Obd2Estado.info.value.adaptador ?: nome
        val id = withContext(Dispatchers.IO) {
            dao.inserirSessao(
                SessaoObdEntity(
                    inicioMs = System.currentTimeMillis(),
                    fimMs = null,
                    adaptador = adaptador,
                    protocolo = protocolo,
                    pidsSuportados = pidsSuportados.joinToString(" ") { "%02X".format(it) },
                    amostras = 0,
                ),
            )
        }
        sessaoId = id
        amostrasNaSessao = 0
        Obd2Estado.registrar("Gravação iniciada (sessão $id)")
    }

    private suspend fun gravar(l: LeituraObd2) {
        val id = sessaoId ?: return
        withContext(Dispatchers.IO) {
            dao.inserirAmostra(
                AmostraObdEntity(
                    sessaoId = id,
                    instanteMs = System.currentTimeMillis(),
                    rpm = l.rpm,
                    velocidadeKmh = l.velocidadeKmh,
                    tempAguaC = l.tempAguaC,
                    cargaPct = l.cargaPct,
                    aceleradorPct = l.pedalPct ?: l.aceleradorPct,
                    tempArC = l.tempArC,
                    mapKpa = l.mapKpa,
                    mafGs = l.mafGs,
                    nivelCombustivelPct = l.nivelCombustivelPct,
                    tensaoModuloV = l.tensaoModuloV,
                    tensaoBateriaV = l.tensaoBateriaV,
                    consumoLh = l.consumoLh,
                ),
            )
        }
        amostrasNaSessao++
        publicarInfo()
    }

    private suspend fun encerrarSessao() {
        val id = sessaoId ?: return
        sessaoId = null
        try {
            withContext(NonCancellable + Dispatchers.IO) {
                dao.fecharSessao(id, System.currentTimeMillis(), amostrasNaSessao)
            }
            Obd2Estado.registrar("Gravação encerrada (sessão $id, $amostrasNaSessao amostras)")
        } catch (e: Exception) {
            Obd2Estado.registrar("Não consegui fechar a sessão: ${e.javaClass.simpleName}")
        }
    }

    private suspend fun limparAntigas() {
        val limite = System.currentTimeMillis() - 30L * 24 * 60 * 60 * 1000
        try {
            withContext(Dispatchers.IO) {
                dao.apagarAmostrasAntigas(limite)
                dao.apagarSessoesVazias(limite)
            }
        } catch (e: Exception) {
            Obd2Estado.registrar("Limpeza de gravações antigas falhou: ${e.javaClass.simpleName}")
        }
    }

    // ------------------------------------------------------------------ informações

    private fun limparDetalhes() {
        vistos.clear()
        respostasPids.clear()
        elm = null
        protocolo = null
        pidsSuportados = emptyList()
        amostrasNaSessao = 0
        sessaoId = null
    }

    private fun publicarInfo(adaptador: String? = null) {
        val atual = Obd2Estado.info.value
        Obd2Estado.info.value = atual.copy(
            adaptador = adaptador ?: atual.adaptador,
            servicos = transporte.servicosDescritos,
            elm = elm,
            protocolo = protocolo,
            pidsSuportados = pidsSuportados,
            respostasPids = respostasPids.values.toList(),
            amostrasGravadas = atual.amostrasGravadas.let { if (sessaoId == null) it else amostrasNaSessao },
            dispositivosVistos = vistos.values.toList(),
        )
    }

    private fun descreverAdaptador(nome: String?, endereco: String): String =
        "${nome ?: "sem nome"} (${mascarar(endereco)})"

    private fun mascarar(endereco: String): String {
        val partes = endereco.split(":")
        return if (partes.size == 6) "…:${partes[4]}:${partes[5]}" else endereco
    }

    private fun resumir(texto: String): String =
        texto.replace('\r', ' ').replace('\n', ' ').replace('>', ' ').trim().replace(Regex("\\s+"), " ").take(70)

    companion object {
        private const val CHAVE_ENDERECO = "endereco"

        /** Onde fica guardada a lista de falhas da última limpeza (texto "ms;P0133,P0420"). */
        const val CHAVE_LIMPEZA = "ultima_limpeza_falhas"

        /** Módulos que já responderam ("7A1:7A9,..."), para a leitura seguinte não varrer de novo. */
        const val CHAVE_MODULOS = "modulos_conhecidos"

        /** Monta o texto do relatório de conexão com tudo o que o app sabe agora. */
        suspend fun relatorioAtual(contexto: Context, versaoApp: String): String {
            val info = Obd2Estado.info.value
            val estado = Obd2Estado.estado.value
            val formato = SimpleDateFormat("dd/MM/yyyy HH:mm:ss", Locale.US)
            val descricaoEstado = when (estado) {
                is EstadoObd2.Inativo -> "Ainda não tentou"
                is EstadoObd2.Procurando -> when {
                    estado.semBluetooth -> "Bluetooth desligado, esperando ligar"
                    estado.reconectando -> "Reconectando (a conexão caiu)"
                    else -> "Procurando"
                }
                is EstadoObd2.Conectando -> "Conectando (${estado.nome ?: "sem nome"})"
                is EstadoObd2.Conectado ->
                    if (estado.carroRespondendo) "Conectado, carro respondendo" else "Conectado, carro sem resposta"
                is EstadoObd2.Parado -> "Parado: ${estado.motivo}" + (estado.detalhe?.let { " ($it)" } ?: "")
            }
            val hora = SimpleDateFormat("HH:mm", Locale.US)
            val resumos = try {
                withContext(Dispatchers.IO) {
                    val dao = ObdBanco.obter(contexto).dao()
                    dao.ultimasSessoes(10).map { sessao ->
                        val r = dao.resumoDaSessao(sessao.id)
                        formatarResumo(
                            ResumoDeSessao(
                                id = sessao.id,
                                inicioMs = sessao.inicioMs,
                                fimMs = sessao.fimMs,
                                amostras = r.total,
                                amostrasMovendo = r.movendo ?: 0,
                                velMediaKmh = r.velMedia,
                                velMediaMovendoKmh = r.velMediaMovendo,
                                velMaxKmh = r.velMax,
                                rpmMax = r.rpmMax,
                                pedalMinPct = r.pedalMin,
                                pedalMaxPct = r.pedalMax,
                                cargaMaxPct = r.cargaMax,
                                mafMedioGs = r.mafMedio,
                                mafMaxGs = r.mafMax,
                            ),
                        ) { hora.format(Date(it)) }
                    }
                }
            } catch (e: Exception) {
                listOf("  (não consegui ler as sessões: ${e.javaClass.simpleName})")
            }
            return montarRelatorio(
                DadosRelatorio(
                    dataHora = formato.format(Date()),
                    versaoApp = versaoApp,
                    aparelho = "${Build.MANUFACTURER} ${Build.MODEL}, Android ${Build.VERSION.RELEASE} (API ${Build.VERSION.SDK_INT})",
                    estado = descricaoEstado,
                    adaptador = info.adaptador,
                    servicos = info.servicos,
                    elm = info.elm,
                    protocolo = info.protocolo,
                    tensaoBateriaV = Obd2Estado.leitura.value.tensaoBateriaV,
                    pidsSuportados = info.pidsSuportados,
                    respostasPids = info.respostasPids,
                    ultimaLeitura = Obd2Estado.leitura.value,
                    amostrasGravadas = info.amostrasGravadas,
                    dispositivosVistos = info.dispositivosVistos,
                    resumosSessoes = resumos,
                    eventos = Obd2Estado.eventosRecentes(),
                ),
            )
        }
    }
}
