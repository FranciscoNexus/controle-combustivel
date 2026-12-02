package com.uso.combustivel.ui

import android.app.Application
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.uso.combustivel.R
import com.uso.combustivel.widget.BordoWidget
import com.uso.combustivel.dados.BancoBordo
import com.uso.combustivel.dados.Repositorio
import androidx.glance.appwidget.updateAll
import com.uso.combustivel.dominio.Csv
import com.uso.combustivel.dominio.MotivoErro
import com.uso.combustivel.dominio.Indicadores
import com.uso.combustivel.dominio.PontoMedia
import com.uso.combustivel.dominio.UltimosPrecos
import com.uso.combustivel.dominio.Resumo
import com.uso.combustivel.dominio.calcularIndicadores
import com.uso.combustivel.dominio.pontosDeMedia
import com.uso.combustivel.dominio.resumir
import com.uso.combustivel.dominio.ultimosPrecos
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.LocalDate

/** Tudo o que a tela Início mostra. */
class PainelInicio(
    val resumo: Resumo,
    val indicadores: Indicadores,
    val pontosKmL: List<PontoMedia>,
    val precos: UltimosPrecos,
)

/**
 * Guarda o estado do app fora das telas: girar o celular ou trocar de aba não apaga nada.
 * O resumo é recalculado sozinho sempre que o banco muda.
 */
class BordoViewModel(app: Application) : AndroidViewModel(app) {

    private val repositorio = Repositorio(BancoBordo.obter(app))

    /** Resumo geral e indicadores. Fica nulo só até o banco responder pela primeira vez. */
    val painel: StateFlow<PainelInicio?> = repositorio.abastecimentos
        .map {
            val resumo = resumir(it)
            PainelInicio(
                resumo = resumo,
                indicadores = calcularIndicadores(it, resumo.trechos, LocalDate.now()),
                pontosKmL = pontosDeMedia(resumo.trechos),
                precos = ultimosPrecos(it),
            )
        }
        .flowOn(Dispatchers.Default)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    init {
        // Sempre que o banco muda (salvar, editar, excluir, importar, apagar), o widget acompanha.
        viewModelScope.launch {
            repositorio.abastecimentos.collect {
                try {
                    BordoWidget().updateAll(app)
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    // Sem widget na tela ou falha ao atualizar: não atrapalha o app.
                }
            }
        }
    }

    private val _status = MutableStateFlow<String?>(null)

    /** Mensagem da última operação de importar, exportar ou apagar. */
    val status: StateFlow<String?> = _status

    private val _ocupado = MutableStateFlow(false)
    val ocupado: StateFlow<Boolean> = _ocupado

    private fun texto(id: Int, vararg args: Any): String = getApplication<Application>().getString(id, *args)

    fun importar(uri: Uri) {
        viewModelScope.launch {
            _ocupado.value = true
            _status.value = texto(R.string.status_trabalhando)
            _status.value = withContext(Dispatchers.IO) { importarAgora(uri) }
            _ocupado.value = false
        }
    }

    private fun importarAgora(uri: Uri): String {
        val lido: String? = try {
            getApplication<Application>().contentResolver.openInputStream(uri)
                ?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }
        } catch (e: Exception) {
            null
        }
        val conteudo = lido ?: return texto(R.string.erro_ler_arquivo)

        val resultado = Csv.importar(conteudo)
        val (adicionados, ignorados) = repositorio.adicionarSemDuplicar(resultado.abastecimentos)
        val linhas = StringBuilder(texto(R.string.status_importado, adicionados, ignorados))
        if (resultado.erros.isNotEmpty()) {
            linhas.append('\n').append(texto(R.string.status_erros, resultado.erros.size))
            for (erro in resultado.erros.take(8)) {
                linhas.append('\n').append(texto(R.string.status_erro_linha, erro.linha, texto(textoDoMotivo(erro.motivo))))
            }
        }
        return linhas.toString()
    }

    fun exportar(uri: Uri) {
        viewModelScope.launch {
            _ocupado.value = true
            _status.value = texto(R.string.status_trabalhando)
            _status.value = withContext(Dispatchers.IO) { exportarAgora(uri) }
            _ocupado.value = false
        }
    }

    private fun exportarAgora(uri: Uri): String {
        val lista = repositorio.todos()
        val ok = try {
            getApplication<Application>().contentResolver.openOutputStream(uri)
                ?.bufferedWriter(Charsets.UTF_8)?.use { it.write(Csv.exportar(lista)) } != null
        } catch (e: Exception) {
            false
        }
        return if (ok) texto(R.string.status_exportado, lista.size) else texto(R.string.erro_gravar_arquivo)
    }

    fun apagarTudo() {
        viewModelScope.launch {
            _ocupado.value = true
            withContext(Dispatchers.IO) { repositorio.apagarTudo() }
            _status.value = texto(R.string.status_apagado)
            _ocupado.value = false
        }
    }

    private fun textoDoMotivo(motivo: MotivoErro): Int = when (motivo) {
        MotivoErro.CABECALHO_INVALIDO -> R.string.motivo_cabecalho
        MotivoErro.DATA_INVALIDA -> R.string.motivo_data
        MotivoErro.ODOMETRO_INVALIDO -> R.string.motivo_odometro
        MotivoErro.COMBUSTIVEL_INVALIDO -> R.string.motivo_combustivel
        MotivoErro.LITROS_INVALIDOS -> R.string.motivo_litros
        MotivoErro.VALOR_INVALIDO -> R.string.motivo_valor
        MotivoErro.TANQUE_INVALIDO -> R.string.motivo_tanque
        MotivoErro.PAGAMENTO_INVALIDO -> R.string.motivo_pagamento
    }
}
