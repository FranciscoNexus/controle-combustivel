package com.uso.combustivel

import android.net.Uri
import android.os.Bundle
import android.view.ViewGroup
import android.widget.Button
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import com.uso.combustivel.dados.BancoBordo
import com.uso.combustivel.dados.Repositorio
import com.uso.combustivel.dominio.Csv
import com.uso.combustivel.dominio.Familia
import com.uso.combustivel.dominio.MotivoErro
import com.uso.combustivel.dominio.Resumo
import com.uso.combustivel.dominio.resumir
import java.util.Locale
import java.util.concurrent.Executors

/**
 * Tela provisória da fase 2: serve para importar o histórico, conferir os números e exportar.
 * As telas de verdade (Compose) vêm na fase 3.
 */
class MainActivity : AppCompatActivity() {

    private val ptBR: Locale = Locale.forLanguageTag("pt-BR")
    private val executor = Executors.newSingleThreadExecutor()
    private lateinit var repositorio: Repositorio
    private lateinit var textoStatus: TextView
    private lateinit var textoResumo: TextView

    private val escolherArquivo =
        registerForActivityResult(ActivityResultContracts.OpenDocument()) { uri: Uri? ->
            if (uri != null) importar(uri)
        }

    private val criarArquivo =
        registerForActivityResult(ActivityResultContracts.CreateDocument("text/csv")) { uri: Uri? ->
            if (uri != null) exportar(uri)
        }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        repositorio = Repositorio(BancoBordo.obter(this))
        title = getString(R.string.provisoria_titulo)
        setContentView(montarTela())
        atualizarResumo()
    }

    override fun onDestroy() {
        super.onDestroy()
        executor.shutdown()
    }

    private fun montarTela(): ScrollView {
        val margem = dp(16)
        val coluna = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(margem, margem, margem, margem)
        }

        fun botao(texto: Int, acao: () -> Unit) = Button(this).apply {
            setText(texto)
            setOnClickListener { acao() }
            coluna.addView(
                this,
                LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT),
            )
        }

        botao(R.string.botao_importar) { escolherArquivo.launch(arrayOf("*/*")) }
        botao(R.string.botao_exportar) { criarArquivo.launch("bordo-abastecimentos.csv") }
        botao(R.string.botao_apagar) { confirmarApagar() }

        textoStatus = TextView(this).apply { setPadding(0, margem, 0, margem) }
        coluna.addView(textoStatus)
        textoResumo = TextView(this).apply { textSize = 16f }
        coluna.addView(textoResumo)

        return ScrollView(this).apply { addView(coluna) }
    }

    private fun dp(valor: Int): Int = (valor * resources.displayMetrics.density).toInt()

    private fun importar(uri: Uri) {
        textoStatus.setText(R.string.status_trabalhando)
        executor.execute {
            val texto = try {
                contentResolver.openInputStream(uri)?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }
            } catch (e: Exception) {
                null
            }
            if (texto == null) {
                runOnUiThread { textoStatus.setText(R.string.erro_ler_arquivo) }
                return@execute
            }
            val resultado = Csv.importar(texto)
            val (adicionados, ignorados) = repositorio.adicionarSemDuplicar(resultado.abastecimentos)
            val linhasStatus = StringBuilder(getString(R.string.status_importado, adicionados, ignorados))
            if (resultado.erros.isNotEmpty()) {
                linhasStatus.append('\n').append(getString(R.string.status_erros, resultado.erros.size))
                for (erro in resultado.erros.take(8)) {
                    linhasStatus.append('\n')
                        .append(getString(R.string.status_erro_linha, erro.linha, getString(textoDoMotivo(erro.motivo))))
                }
            }
            val resumo = resumir(repositorio.todos())
            runOnUiThread {
                textoStatus.text = linhasStatus.toString()
                textoResumo.text = montarResumo(resumo)
            }
        }
    }

    private fun exportar(uri: Uri) {
        textoStatus.setText(R.string.status_trabalhando)
        executor.execute {
            val lista = repositorio.todos()
            val ok = try {
                contentResolver.openOutputStream(uri)?.bufferedWriter(Charsets.UTF_8)?.use {
                    it.write(Csv.exportar(lista))
                } != null
            } catch (e: Exception) {
                false
            }
            runOnUiThread {
                if (ok) {
                    textoStatus.text = getString(R.string.status_exportado, lista.size)
                } else {
                    textoStatus.setText(R.string.erro_gravar_arquivo)
                }
            }
        }
    }

    private fun confirmarApagar() {
        AlertDialog.Builder(this)
            .setTitle(R.string.apagar_confirmar_titulo)
            .setMessage(R.string.apagar_confirmar_msg)
            .setPositiveButton(R.string.apagar_sim) { _, _ ->
                executor.execute {
                    repositorio.apagarTudo()
                    runOnUiThread {
                        textoStatus.setText(R.string.status_apagado)
                        textoResumo.text = montarResumo(resumir(emptyList()))
                    }
                }
            }
            .setNegativeButton(R.string.cancelar, null)
            .show()
    }

    private fun atualizarResumo() {
        executor.execute {
            val resumo = resumir(repositorio.todos())
            runOnUiThread { textoResumo.text = montarResumo(resumo) }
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

    private fun moeda(centavos: Long): String = String.format(ptBR, "R$ %,.2f", centavos / 100.0)

    private fun moeda(valor: Double): String = String.format(ptBR, "R$ %,.2f", valor)

    private fun decimal(valor: Double): String = String.format(ptBR, "%.2f", valor)

    private fun montarResumo(r: Resumo): String {
        if (r.quantidade == 0) return getString(R.string.resumo_vazio)
        val linhas = mutableListOf<String>()
        linhas.add(getString(R.string.resumo_registros, r.quantidade))
        linhas.add(getString(R.string.resumo_gasto, moeda(r.totalPagoCentavos)))
        linhas.add(getString(R.string.resumo_litros, String.format(ptBR, "%,.2f L", r.totalLitrosMl / 1000.0)))
        r.mediaKmL?.let { linhas.add(getString(R.string.resumo_media, decimal(it))) }
        r.precoMedioLitro?.let { linhas.add(getString(R.string.resumo_preco_litro, moeda(it))) }
        r.custoPorKm?.let { linhas.add(getString(R.string.resumo_custo_km, moeda(it))) }
        if (r.descontoTotalCentavos > 0) {
            linhas.add(getString(R.string.resumo_desconto, moeda(r.descontoTotalCentavos)))
        }
        linhas.add(getString(R.string.resumo_trechos, r.trechos.size, r.trechosMistos))
        for (f in r.porFamilia) {
            val nome = getString(if (f.familia == Familia.ETANOL) R.string.familia_etanol else R.string.familia_gasolina)
            linhas.add(
                getString(
                    R.string.resumo_familia,
                    nome,
                    f.mediaKmL?.let { decimal(it) } ?: "-",
                    f.custoPorKm?.let { moeda(it) } ?: "-",
                    f.trechos,
                ),
            )
        }
        return linhas.joinToString("\n")
    }
}
