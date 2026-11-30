package com.uso.combustivel.ui

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.uso.combustivel.R
import com.uso.combustivel.dominio.Familia
import com.uso.combustivel.dominio.Resumo

/**
 * Início. Por enquanto mostra o resumo em um cartão de destaque e os botões de dados
 * (importar, exportar, apagar). Os cartões de indicadores de verdade entram na etapa 3D.
 */
@Composable
fun TelaInicio(modelo: BordoViewModel, modifier: Modifier = Modifier) {
    val resumo by modelo.resumo.collectAsStateWithLifecycle()
    val status by modelo.status.collectAsStateWithLifecycle()
    val ocupado by modelo.ocupado.collectAsStateWithLifecycle()
    var confirmandoApagar by remember { mutableStateOf(false) }

    val escolherArquivo = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) modelo.importar(uri)
    }
    val criarArquivo = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("text/csv")) { uri ->
        if (uri != null) modelo.exportar(uri)
    }

    Column(
        modifier = modifier
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Text(
            text = stringResource(R.string.inicio_titulo),
            style = MaterialTheme.typography.headlineMedium,
            color = MaterialTheme.colorScheme.onSurface,
        )

        val r = resumo
        if (r != null) {
            if (r.quantidade == 0) {
                Text(
                    text = stringResource(R.string.resumo_vazio),
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            } else {
                CartaoDestaque(r)
                CartaoNumeros(r)
            }
        }

        Card(
            modifier = Modifier.fillMaxWidth(),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
        ) {
            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = stringResource(R.string.inicio_dados_titulo),
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Text(
                    text = stringResource(R.string.inicio_dados_msg),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Button(
                    onClick = { escolherArquivo.launch(arrayOf("*/*")) },
                    enabled = !ocupado,
                    modifier = Modifier.fillMaxWidth(),
                ) { Text(stringResource(R.string.botao_importar)) }
                OutlinedButton(
                    onClick = { criarArquivo.launch("bordo-abastecimentos.csv") },
                    enabled = !ocupado,
                    modifier = Modifier.fillMaxWidth(),
                ) { Text(stringResource(R.string.botao_exportar)) }
                TextButton(
                    onClick = { confirmandoApagar = true },
                    enabled = !ocupado,
                    modifier = Modifier.fillMaxWidth(),
                ) { Text(stringResource(R.string.botao_apagar), color = MaterialTheme.colorScheme.error) }
                status?.let {
                    Text(
                        text = it,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                }
            }
        }
    }

    if (confirmandoApagar) {
        AlertDialog(
            onDismissRequest = { confirmandoApagar = false },
            title = { Text(stringResource(R.string.apagar_confirmar_titulo)) },
            text = { Text(stringResource(R.string.apagar_confirmar_msg)) },
            confirmButton = {
                TextButton(onClick = {
                    confirmandoApagar = false
                    modelo.apagarTudo()
                }) { Text(stringResource(R.string.apagar_sim), color = MaterialTheme.colorScheme.error) }
            },
            dismissButton = {
                TextButton(onClick = { confirmandoApagar = false }) { Text(stringResource(R.string.cancelar)) }
            },
        )
    }
}

@Composable
private fun CartaoDestaque(r: Resumo) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.primaryContainer,
            contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
        ),
    ) {
        Column(modifier = Modifier.padding(20.dp)) {
            Text(
                text = stringResource(R.string.inicio_media_titulo),
                style = MaterialTheme.typography.titleMedium,
            )
            Text(
                text = r.mediaKmL?.let { Formatacao.decimal(it) } ?: "-",
                style = MaterialTheme.typography.displayMedium,
            )
            Text(
                text = stringResource(R.string.inicio_unidade_km_l),
                style = MaterialTheme.typography.titleMedium,
            )
        }
    }
}

@Composable
private fun CartaoNumeros(r: Resumo) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
    ) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            val linhas = mutableListOf<String>()
            linhas.add(stringResource(R.string.resumo_registros, r.quantidade))
            linhas.add(stringResource(R.string.resumo_gasto, Formatacao.moeda(r.totalPagoCentavos)))
            linhas.add(stringResource(R.string.resumo_litros, Formatacao.litros(r.totalLitrosMl)))
            r.precoMedioLitro?.let { linhas.add(stringResource(R.string.resumo_preco_litro, Formatacao.moeda(it))) }
            r.custoPorKm?.let { linhas.add(stringResource(R.string.resumo_custo_km, Formatacao.moeda(it))) }
            if (r.descontoTotalCentavos > 0) {
                linhas.add(stringResource(R.string.resumo_desconto, Formatacao.moeda(r.descontoTotalCentavos)))
            }
            linhas.add(stringResource(R.string.resumo_trechos, r.trechos.size, r.trechosMistos))
            for (f in r.porFamilia) {
                val nome = stringResource(if (f.familia == Familia.ETANOL) R.string.familia_etanol else R.string.familia_gasolina)
                linhas.add(
                    stringResource(
                        R.string.resumo_familia,
                        nome,
                        f.mediaKmL?.let { Formatacao.decimal(it) } ?: "-",
                        f.custoPorKm?.let { Formatacao.moeda(it) } ?: "-",
                        f.trechos,
                    ),
                )
            }
            for (linha in linhas) {
                Text(
                    text = linha,
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurface,
                )
            }
        }
    }
}
