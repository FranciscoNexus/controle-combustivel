package com.uso.combustivel.ui

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.google.mlkit.vision.documentscanner.GmsDocumentScannerOptions
import com.google.mlkit.vision.documentscanner.GmsDocumentScanning
import com.google.mlkit.vision.documentscanner.GmsDocumentScanningResult
import com.uso.combustivel.R
import com.uso.combustivel.dominio.AvisoCupom
import com.uso.combustivel.dominio.CupomLido

/** Botões "Ler cupom" e "Foto da galeria" e o cartão com o que foi lido. Só aparece ao lançar um abastecimento novo. */
@Composable
internal fun BlocoCupom(modelo: AbastecerViewModel) {
    val estado by modelo.cupom.collectAsStateWithLifecycle()
    val contexto = LocalContext.current

    val lancadorEscaneador = rememberLauncherForActivityResult(ActivityResultContracts.StartIntentSenderForResult()) { retorno ->
        if (retorno.resultCode == Activity.RESULT_OK) {
            val resultado = GmsDocumentScanningResult.fromActivityResultIntent(retorno.data)
            resultado?.pages?.firstOrNull()?.imageUri?.let { modelo.lerCupom(it) }
        }
    }
    val galeria = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) modelo.lerCupom(uri)
    }

    val abrirEscaneador: () -> Unit = {
        val atividade = contexto.encontrarAtividade()
        if (atividade == null) {
            modelo.falhaNoEscaneador()
        } else {
            val opcoes = GmsDocumentScannerOptions.Builder()
                .setGalleryImportAllowed(true)
                .setPageLimit(1)
                .setResultFormats(GmsDocumentScannerOptions.RESULT_FORMAT_JPEG)
                .setScannerMode(GmsDocumentScannerOptions.SCANNER_MODE_BASE)
                .build()
            GmsDocumentScanning.getClient(opcoes).getStartScanIntent(atividade)
                .addOnSuccessListener { lancadorEscaneador.launch(IntentSenderRequest.Builder(it).build()) }
                .addOnFailureListener { modelo.falhaNoEscaneador() }
        }
    }

    val lendo = estado is EstadoCupom.Lendo
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(onClick = abrirEscaneador, enabled = !lendo, modifier = Modifier.weight(1f)) {
                Text(stringResource(R.string.cupom_botao_ler))
            }
            OutlinedButton(
                onClick = { galeria.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) },
                enabled = !lendo,
                modifier = Modifier.weight(1f),
            ) { Text(stringResource(R.string.cupom_botao_galeria)) }
        }

        when (val e = estado) {
            EstadoCupom.Nenhum -> Unit
            EstadoCupom.Lendo -> Row(
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                CircularProgressIndicator(modifier = Modifier.size(24.dp), strokeWidth = 3.dp)
                Text(
                    text = stringResource(R.string.cupom_lendo),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            is EstadoCupom.Falhou -> CartaoSimples {
                Text(
                    text = e.mensagem,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.error,
                )
                TextButton(onClick = modelo::fecharCupom) { Text(stringResource(R.string.resultado_fechar)) }
            }
            is EstadoCupom.Lido -> CartaoCupomLido(e, modelo::fecharCupom)
        }
    }
}

@Composable
private fun CartaoSimples(conteudo: @Composable () -> Unit) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
    ) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) { conteudo() }
    }
}

@Composable
private fun CartaoCupomLido(lido: EstadoCupom.Lido, aoFechar: () -> Unit) {
    val c = lido.cupom
    var mostrarTexto by remember { mutableStateOf(false) }
    val areaDeTransferencia = LocalClipboardManager.current

    CartaoSimples {
        Text(
            text = stringResource(R.string.cupom_titulo),
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.onSurface,
        )

        if (!c.encontrouAlgo) {
            Text(
                text = stringResource(R.string.cupom_nada),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.error,
            )
        } else {
            Text(
                text = stringResource(R.string.cupom_preenchi),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            val faltou = mutableListOf<String>()
            LinhaCupom(R.string.cupom_item_combustivel, c.combustivel?.let { nomeDe(it) }, faltou)
            LinhaCupom(R.string.cupom_item_litros, c.litrosMl?.let { Formatacao.litros(it.toLong()) }, faltou)
            LinhaCupom(R.string.cupom_item_pago, c.pagoCentavos?.let { Formatacao.moeda(it) }, faltou)
            if ((c.descontoCentavos ?: 0L) > 0L) {
                LinhaCupom(R.string.cupom_item_desconto, Formatacao.moeda(c.descontoCentavos ?: 0L), faltou)
            }
            val preco = if (c.litrosMl != null && c.pagoCentavos != null && c.litrosMl > 0) {
                Formatacao.moeda(c.pagoCentavos / 100.0 / (c.litrosMl / 1000.0))
            } else {
                null
            }
            LinhaCupom(R.string.cupom_item_preco, preco, faltou)
            val dataTexto = c.dataHora?.let { data ->
                Formatacao.dataHora(data) + " " + stringResource(if (lido.dataManual) R.string.cupom_data_do_cupom else R.string.cupom_data_de_agora)
            }
            LinhaCupom(R.string.cupom_item_data, dataTexto, faltou)
            LinhaCupom(R.string.cupom_item_pagamento, c.formaPagamento?.let { nomeDe(it) }, faltou)

            val postoTexto = when {
                lido.nomePosto != null -> lido.nomePosto
                c.cnpj != null -> stringResource(R.string.cupom_posto_novo, Formatacao.cnpj(c.cnpj))
                else -> null
            }
            LinhaCupom(R.string.cupom_item_posto, postoTexto, faltou)

            if (faltou.isNotEmpty()) {
                Text(
                    text = stringResource(R.string.cupom_faltou, faltou.joinToString(", ")),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.tertiary,
                )
            }
            for (aviso in c.avisos) {
                Text(
                    text = "• " + stringResource(textoDoAviso(aviso)),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.tertiary,
                )
            }
            Text(
                text = stringResource(R.string.cupom_conferir),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }

        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            TextButton(onClick = { mostrarTexto = !mostrarTexto }) {
                Text(stringResource(if (mostrarTexto) R.string.cupom_esconder_texto else R.string.cupom_ver_texto))
            }
            TextButton(onClick = aoFechar) { Text(stringResource(R.string.resultado_fechar)) }
        }
        if (mostrarTexto) {
            TextButton(onClick = { areaDeTransferencia.setText(AnnotatedString(lido.textoLido)) }) {
                Text(stringResource(R.string.cupom_copiar_texto))
            }
            SelectionContainer {
                Text(
                    text = lido.textoLido,
                    style = MaterialTheme.typography.bodySmall,
                    fontFamily = FontFamily.Monospace,
                    fontSize = 11.sp,
                    color = MaterialTheme.colorScheme.onSurface,
                )
            }
        }
    }
}

/** Mostra "Rótulo: valor"; se o valor não foi achado, anota o rótulo em [faltou]. */
@Composable
private fun LinhaCupom(rotulo: Int, valor: String?, faltou: MutableList<String>) {
    val nome = stringResource(rotulo)
    if (valor == null) {
        faltou.add(nome)
        return
    }
    Text(
        text = stringResource(R.string.cupom_linha, nome, valor),
        style = MaterialTheme.typography.bodyLarge,
        color = MaterialTheme.colorScheme.onSurface,
    )
}

private fun textoDoAviso(aviso: AvisoCupom): Int = when (aviso) {
    AvisoCupom.CNPJ_DIFERENTE -> R.string.cupom_aviso_cnpj
    AvisoCupom.DATA_DIFERENTE_DA_CHAVE -> R.string.cupom_aviso_data
    AvisoCupom.CONTA_NAO_BATE -> R.string.cupom_aviso_conta
    AvisoCupom.DESCONTO_NAO_BATE -> R.string.cupom_aviso_desconto
    AvisoCupom.OUTROS_ITENS -> R.string.cupom_aviso_outros_itens
    AvisoCupom.COMBUSTIVEL_NAO_SUPORTADO -> R.string.cupom_aviso_combustivel
}

private fun Context.encontrarAtividade(): Activity? {
    var atual: Context = this
    while (atual is ContextWrapper) {
        if (atual is Activity) return atual
        atual = atual.baseContext
    }
    return null
}
