package com.uso.combustivel.ui

import android.content.Context
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.uso.combustivel.R

/** Configurações: versão do app e dados (importar, exportar e apagar). */
@Composable
fun TelaConfiguracoes(modelo: BordoViewModel, aoVoltar: () -> Unit) {
    val contexto = LocalContext.current
    val status by modelo.status.collectAsStateWithLifecycle()
    val ocupado by modelo.ocupado.collectAsStateWithLifecycle()
    var confirmandoApagar by remember { mutableStateOf(false) }
    val versao = remember { versaoDoApp(contexto) }

    BackHandler(onBack = aoVoltar)

    val escolherArquivo = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) modelo.importar(uri)
    }
    val criarArquivo = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("text/csv")) { uri ->
        if (uri != null) modelo.exportar(uri)
    }

    Scaffold { margens ->
        Column(
            modifier = Modifier
                .padding(margens)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            // Cabeçalho: voltar, título e a versão com o botão de atualização ao lado.
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = aoVoltar) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = stringResource(R.string.botao_voltar),
                        )
                    }
                    Text(
                        text = stringResource(R.string.configuracoes_titulo),
                        style = MaterialTheme.typography.headlineMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                }
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text(
                        text = stringResource(R.string.config_versao, versao),
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    // Fica desativado até existir a primeira Release publicada.
                    OutlinedButton(onClick = {}, enabled = false) {
                        Text(stringResource(R.string.config_procurar_atualizacao))
                    }
                }
                Text(
                    text = stringResource(R.string.config_atualizacao_em_breve),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(start = 16.dp),
                )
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

/** Nome da versão instalada (por exemplo, 0.1.29: o último número é o da execução do Actions). */
private fun versaoDoApp(contexto: Context): String = try {
    @Suppress("DEPRECATION")
    contexto.packageManager.getPackageInfo(contexto.packageName, 0).versionName ?: ""
} catch (e: Exception) {
    ""
}
