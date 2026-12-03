package com.uso.combustivel.ui

import android.app.Application
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.uso.combustivel.R
import com.uso.combustivel.dados.BancoBordo
import com.uso.combustivel.dados.Repositorio
import com.uso.combustivel.dominio.Abastecimento
import com.uso.combustivel.dominio.CampoPreco
import com.uso.combustivel.dominio.Combustivel
import com.uso.combustivel.dominio.Cupom
import com.uso.combustivel.dominio.FormaPagamento
import com.uso.combustivel.dominio.Numeros
import com.uso.combustivel.dominio.PostosConhecidos
import com.uso.combustivel.dominio.calcularTrechos
import com.uso.combustivel.dominio.interpretarCupom
import com.uso.combustivel.dominio.ordenar
import com.uso.combustivel.dominio.postoPorLocalizacao
import com.uso.combustivel.dominio.registrarEdicao
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.LocalDateTime

/** Estado e ações da tela Abastecer. Nada é apagado até o abastecimento ser salvo de verdade. */
class AbastecerViewModel(app: Application) : AndroidViewModel(app) {

    private val repositorio = Repositorio(BancoBordo.obter(app))

    /** Histórico "ao vivo": serve para sugerir o preço, avisar o odômetro e reconhecer o posto. */
    val historico: StateFlow<List<Abastecimento>> = repositorio.abastecimentos
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    private val _form = MutableStateFlow(EstadoAbastecer())
    val form: StateFlow<EstadoAbastecer> = _form

    private val _resultado = MutableStateFlow<ResultadoAbastecimento?>(null)

    /** Resultado do último abastecimento salvo. Só some quando o usuário fecha o cartão. */
    val resultado: StateFlow<ResultadoAbastecimento?> = _resultado

    private val _erro = MutableStateFlow<String?>(null)
    val erro: StateFlow<String?> = _erro

    private val _cupom = MutableStateFlow<EstadoCupom>(EstadoCupom.Nenhum)

    /** Leitura do cupom pela câmera: o que foi lido e o que foi preenchido no formulário. */
    val cupom: StateFlow<EstadoCupom> = _cupom

    /** Formulário novo que estava em andamento quando o usuário abriu uma edição (volta quando ela acaba). */
    private var rascunho: EstadoAbastecer? = null

    init {
        viewModelScope.launch {
            val primeira = repositorio.abastecimentos.first()
            sugerirPrecoInicial(primeira)
        }
    }

    // ---------- preço ----------

    private fun precoSugerido(lista: List<Abastecimento>, combustivel: Combustivel?): String {
        val ordenada = ordenar(lista)
        val referencia = (if (combustivel != null) ordenada.lastOrNull { it.combustivel == combustivel } else null)
            ?: ordenada.lastOrNull()
        return referencia?.let { Numeros.formatarPreco(it.precoLitroEfetivo) } ?: ""
    }

    private fun sugerirPrecoInicial(lista: List<Abastecimento>) {
        _form.update { e ->
            if (e.preco.isNotEmpty() || e.editados.isNotEmpty()) {
                e
            } else {
                val sugestao = precoSugerido(lista, e.combustivel)
                if (sugestao.isEmpty()) e else e.copy(preco = sugestao, editados = listOf(CampoPreco.PRECO), precoAutomatico = true)
            }
        }
    }

    fun mudarOdometro(texto: String) {
        val filtrado = Numeros.filtrarDecimal(texto, 0)
        _form.update { it.copy(odometro = filtrado) }
    }

    fun mudarCampo(campo: CampoPreco, texto: String) {
        val casas = when (campo) {
            CampoPreco.LITROS -> 3
            CampoPreco.PRECO -> 3
            CampoPreco.VALOR -> 2
        }
        val filtrado = Numeros.filtrarDecimal(texto, casas)
        _form.update { e ->
            val comTexto = when (campo) {
                CampoPreco.LITROS -> e.copy(litros = filtrado)
                CampoPreco.PRECO -> e.copy(preco = filtrado, precoAutomatico = false)
                CampoPreco.VALOR -> e.copy(valor = filtrado)
            }
            comTexto.copy(editados = registrarEdicao(e.editados, campo)).recalculado()
        }
    }

    fun mudarBruto(texto: String) {
        val filtrado = Numeros.filtrarDecimal(texto, 2)
        _form.update { it.copy(bruto = filtrado) }
    }

    fun escolherCombustivel(combustivel: Combustivel) {
        _form.update { e ->
            val comEscolha = e.copy(combustivel = combustivel)
            if (comEscolha.precoAutomatico) {
                val sugestao = precoSugerido(historico.value, combustivel)
                if (sugestao.isEmpty()) comEscolha else comEscolha.copy(preco = sugestao).recalculado()
            } else {
                comEscolha
            }
        }
    }

    fun escolherTanque(cheio: Boolean) {
        _form.update { it.copy(tanqueCheio = cheio) }
    }

    fun escolherPagamento(forma: FormaPagamento) {
        _form.update { it.copy(pagamento = if (it.pagamento == forma) null else forma) }
    }

    fun mudarPosto(texto: String) {
        _form.update { it.copy(posto = texto, postoReconhecido = false) }
    }

    // ---------- data e hora ----------

    fun definirDataHora(valor: LocalDateTime) {
        _form.update { e ->
            val base = if (e.editandoId != null) e else e.semLocalizacao()
            base.copy(dataHora = valor, dataHoraManual = true)
        }
    }

    fun usarAgora() {
        _form.update { it.copy(dataHoraManual = false) }
    }

    // ---------- localização ----------

    fun descartarLocalizacao() {
        _form.update { it.semLocalizacao() }
    }

    fun localizacaoDesligada() {
        _form.update { it.copy(statusLocal = StatusLocal.DESLIGADO) }
    }

    fun semPermissao() {
        _form.update { it.copy(statusLocal = StatusLocal.SEM_PERMISSAO) }
    }

    /** Ao abrir a tela: só busca se a permissão já foi dada e ainda não houve busca. */
    fun detectarAoEntrar() {
        if (_form.value.editandoId == null && _form.value.statusLocal == StatusLocal.NENHUM && _form.value.latitude == null) {
            detectarLocalizacao()
        }
    }

    fun detectarLocalizacao() {
        val atual = _form.value
        if (atual.dataHoraManual || atual.statusLocal == StatusLocal.BUSCANDO) return
        _form.update { it.copy(statusLocal = StatusLocal.BUSCANDO) }
        viewModelScope.launch {
            val resultado = Localizador.obter(getApplication())
            _form.update { aplicarLocalizacao(it, resultado) }
        }
    }

    private fun aplicarLocalizacao(e: EstadoAbastecer, r: ResultadoGps): EstadoAbastecer {
        // Se o usuário mudou a data/hora ou descartou a busca enquanto esperava, a resposta não vale mais.
        if (e.dataHoraManual || e.statusLocal != StatusLocal.BUSCANDO) return e
        return when (r) {
            ResultadoGps.Desligado -> e.copy(statusLocal = StatusLocal.DESLIGADO)
            ResultadoGps.Falhou -> e.copy(statusLocal = StatusLocal.FALHOU)
            is ResultadoGps.Obtida -> {
                if (r.precisaoMetros > PRECISAO_MAXIMA_METROS) {
                    e.copy(statusLocal = StatusLocal.IMPRECISO)
                } else {
                    val nome = postoPorLocalizacao(r.latitude, r.longitude, historico.value)
                    val usarNome = nome != null && (e.posto.isBlank() || e.postoReconhecido)
                    e.copy(
                        latitude = r.latitude,
                        longitude = r.longitude,
                        statusLocal = if (nome != null) StatusLocal.RECONHECIDO else StatusLocal.NOVO,
                        posto = if (nome != null && usarNome) nome else e.posto,
                        postoReconhecido = usarNome,
                    )
                }
            }
        }
    }

    // ---------- cupom ----------

    /** Lê a foto do cupom e preenche o formulário (o usuário confere e salva; nada é salvo sozinho). */
    fun lerCupom(imagem: Uri) {
        if (_cupom.value is EstadoCupom.Lendo || _form.value.editandoId != null) return
        _cupom.value = EstadoCupom.Lendo
        viewModelScope.launch {
            try {
                val leitura = LeitorDeCupom.ler(getApplication(), imagem)
                // Duas leituras do mesmo texto (colunas juntas e ordem original): fica a que achou mais coisas.
                val cupom = listOf(leitura.texto, leitura.bruto).distinct()
                    .map { interpretarCupom(it, leitura.qr) }
                    .maxByOrNull { it.pontuacao }
                    ?: interpretarCupom("", leitura.qr)
                val nomePosto = cupom.cnpj?.let { cnpj ->
                    withContext(Dispatchers.IO) { repositorio.nomeDoPostoPorCnpj(cnpj) } ?: PostosConhecidos.porCnpj[cnpj]
                }
                val agora = LocalDateTime.now()
                val antes = _form.value
                val depois = antes.comCupom(cupom, agora, nomePosto)
                _form.value = depois
                val texto = Cupom.ocultarCpf(leitura.texto) + "\n\n--- ordem original ---\n" + Cupom.ocultarCpf(leitura.bruto)
                _cupom.value = EstadoCupom.Lido(
                    cupom = cupom,
                    nomePosto = nomePosto,
                    dataManual = cupom.dataHora != null && depois.dataHoraManual,
                    textoLido = texto,
                )
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _cupom.value = EstadoCupom.Falhou(getApplication<Application>().getString(R.string.cupom_erro_leitura))
            }
        }
    }

    fun falhaNoEscaneador() {
        _cupom.value = EstadoCupom.Falhou(getApplication<Application>().getString(R.string.cupom_erro_escaneador))
    }

    fun fecharCupom() {
        _cupom.value = EstadoCupom.Nenhum
    }

    // ---------- edição ----------

    private fun formularioNovo(lista: List<Abastecimento>): EstadoAbastecer {
        val sugestao = precoSugerido(lista, null)
        return if (sugestao.isEmpty()) {
            EstadoAbastecer()
        } else {
            EstadoAbastecer(preco = sugestao, editados = listOf(CampoPreco.PRECO))
        }
    }

    /** Abre um abastecimento existente no formulário. O que estava sendo digitado fica guardado. */
    fun iniciarEdicao(abastecimento: Abastecimento) {
        val atual = _form.value
        if (atual.editandoId == null) {
            rascunho = atual.copy(
                salvando = false,
                statusLocal = if (atual.statusLocal == StatusLocal.BUSCANDO) StatusLocal.NENHUM else atual.statusLocal,
            )
        }
        _erro.value = null
        _form.value = estadoParaEdicao(abastecimento)
    }

    fun cancelarEdicao() {
        _form.value = rascunho ?: formularioNovo(historico.value)
        rascunho = null
        _erro.value = null
    }

    // ---------- salvar ----------

    fun fecharResultado() {
        _resultado.value = null
    }

    /** Salva um abastecimento novo ou, se estiver editando, as alterações (e então chama [aoConcluirEdicao]). */
    fun salvar(aoConcluirEdicao: () -> Unit = {}) {
        val agora = LocalDateTime.now()
        val atual = _form.value
        val novo = atual.paraAbastecimento(agora) ?: return
        if (atual.salvando) return
        _form.update { it.copy(salvando = true) }
        _erro.value = null
        viewModelScope.launch {
            try {
                if (atual.editandoId != null) {
                    withContext(Dispatchers.IO) { repositorio.atualizar(novo) }
                    _form.value = rascunho ?: formularioNovo(historico.value)
                    rascunho = null
                    aoConcluirEdicao()
                } else {
                    val (id, lista) = withContext(Dispatchers.IO) {
                        val idNovo = repositorio.salvar(novo, atual.cnpjPosto)
                        Pair(idNovo, repositorio.todos())
                    }
                    _resultado.value = montarResultado(id, lista)
                    _form.value = formularioNovo(lista)
                    _cupom.value = EstadoCupom.Nenhum
                }
            } catch (e: Exception) {
                _erro.value = getApplication<Application>().getString(R.string.abastecer_erro_salvar)
                _form.update { it.copy(salvando = false) }
            }
        }
    }

    private fun montarResultado(id: Long, lista: List<Abastecimento>): ResultadoAbastecimento {
        val salvo = lista.first { it.id == id }
        fun base(tipo: TipoResultado) = ResultadoAbastecimento(
            tipo = tipo,
            odometroKm = salvo.odometroKm,
            litros = salvo.litros,
            valorPagoCentavos = salvo.valorPagoCentavos,
            precoLitroEfetivo = salvo.precoLitroEfetivo,
            descontoCentavos = salvo.descontoCentavos,
        )
        if (!salvo.tanqueCheio) return base(TipoResultado.PARCIAL)

        val trecho = calcularTrechos(lista).firstOrNull { it.fim.id == id }
            ?: return base(TipoResultado.PONTO_DE_PARTIDA)
        val media = trecho.mediaKmL
        if (!trecho.valido || media == null) return base(TipoResultado.SEM_MEDIA)
        return base(TipoResultado.MEDIA).copy(
            kmRodados = trecho.kmRodados,
            litrosDoTrecho = trecho.litros,
            mediaKmL = media,
            custoPorKm = trecho.custoPorKm,
            misto = trecho.misto,
        )
    }

    private companion object {
        /** Localização mais imprecisa que isso não serve para reconhecer um posto. */
        const val PRECISAO_MAXIMA_METROS = 150f
    }
}
