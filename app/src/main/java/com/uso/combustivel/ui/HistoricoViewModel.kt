package com.uso.combustivel.ui

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.uso.combustivel.dados.BancoBordo
import com.uso.combustivel.dados.Repositorio
import com.uso.combustivel.dominio.Abastecimento
import com.uso.combustivel.dominio.calcularTrechos
import com.uso.combustivel.dominio.ordenar
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Uma linha do histórico, já com o que a tela precisa mostrar. */
data class ItemHistorico(
    val abastecimento: Abastecimento,
    /** Média do trecho que termina neste abastecimento (só quando é um tanque cheio com trecho válido). */
    val mediaKmL: Double?,
    val kmRodados: Int?,
    val misto: Boolean,
    /** O primeiro tanque cheio: serve só de ponto de partida, sem média. */
    val pontoDePartida: Boolean,
)

class HistoricoViewModel(app: Application) : AndroidViewModel(app) {

    private val repositorio = Repositorio(BancoBordo.obter(app))

    /** Do mais recente para o mais antigo. Nulo só até o banco responder pela primeira vez. */
    val itens: StateFlow<List<ItemHistorico>?> = repositorio.abastecimentos
        .map { montarItens(it) }
        .flowOn(Dispatchers.Default)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    private val _excluido = MutableStateFlow<Abastecimento?>(null)

    /** Último abastecimento excluído: a tela mostra "Desfazer" enquanto ele estiver aqui. */
    val excluido: StateFlow<Abastecimento?> = _excluido

    fun excluir(abastecimento: Abastecimento) {
        viewModelScope.launch {
            withContext(Dispatchers.IO) { repositorio.excluir(abastecimento.id) }
            _excluido.value = abastecimento
        }
    }

    /** Recoloca o abastecimento excluído (com o mesmo id, posto e localização). */
    fun desfazer(abastecimento: Abastecimento) {
        viewModelScope.launch {
            withContext(Dispatchers.IO) { repositorio.salvar(abastecimento) }
        }
    }

    fun limparExcluido() {
        _excluido.value = null
    }

    private fun montarItens(lista: List<Abastecimento>): List<ItemHistorico> {
        val ordenada = ordenar(lista)
        val trechoQueTerminaEm = calcularTrechos(lista).associateBy { it.fim.id }
        val primeiroCheio = ordenada.firstOrNull { it.tanqueCheio }?.id
        return ordenada.reversed().map { a ->
            val trecho = trechoQueTerminaEm[a.id]?.takeIf { it.valido }
            ItemHistorico(
                abastecimento = a,
                mediaKmL = trecho?.mediaKmL,
                kmRodados = trecho?.kmRodados,
                misto = trecho?.misto ?: false,
                pontoDePartida = a.tanqueCheio && a.id == primeiroCheio,
            )
        }
    }
}
