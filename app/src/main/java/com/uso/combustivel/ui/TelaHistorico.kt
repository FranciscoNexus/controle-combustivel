package com.uso.combustivel.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.uso.combustivel.R
import com.uso.combustivel.dominio.Abastecimento

/** Lista de todos os abastecimentos, com editar e excluir (a exclusão pode ser desfeita). */
@Composable
fun TelaHistorico(
    modelo: HistoricoViewModel,
    aoEditar: (Abastecimento) -> Unit,
    modifier: Modifier = Modifier,
) {
    val itens by modelo.itens.collectAsStateWithLifecycle()
    val excluido by modelo.excluido.collectAsStateWithLifecycle()
    val avisos = remember { SnackbarHostState() }
    val textoExcluido = stringResource(R.string.historico_excluido)
    val textoDesfazer = stringResource(R.string.botao_desfazer)
    var aExcluir by remember { mutableStateOf<Abastecimento?>(null) }

    LaunchedEffect(excluido) {
        val apagado = excluido
        if (apagado != null) {
            val resposta = avisos.showSnackbar(
                message = textoExcluido,
                actionLabel = textoDesfazer,
                duration = SnackbarDuration.Long,
            )
            if (resposta == SnackbarResult.ActionPerformed) modelo.desfazer(apagado)
            modelo.limparExcluido()
        }
    }

    aExcluir?.let { alvo ->
        AlertDialog(
            onDismissRequest = { aExcluir = null },
            title = { Text(stringResource(R.string.excluir_confirmar_titulo)) },
            text = {
                Text(
                    stringResource(
                        R.string.excluir_confirmar_msg,
                        Formatacao.dataHora(alvo.dataHora),
                        Formatacao.inteiro(alvo.odometroKm),
                        Formatacao.moeda(alvo.valorPagoCentavos),
                    ),
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    aExcluir = null
                    modelo.excluir(alvo)
                }) { Text(stringResource(R.string.botao_excluir), color = MaterialTheme.colorScheme.error) }
            },
            dismissButton = {
                TextButton(onClick = { aExcluir = null }) { Text(stringResource(R.string.cancelar)) }
            },
        )
    }

    Box(modifier = modifier.fillMaxSize()) {
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(start = 16.dp, top = 16.dp, end = 16.dp, bottom = 96.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            val lista = itens
            if (lista != null) {
                if (lista.isEmpty()) {
                    item {
                        Text(
                            text = stringResource(R.string.historico_vazio),
                            style = MaterialTheme.typography.bodyLarge,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                } else {
                    item {
                        Text(
                            text = stringResource(R.string.historico_contagem, lista.size),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    items(lista, key = { it.abastecimento.id }) { linha ->
                        CartaoAbastecimento(
                            item = linha,
                            aoEditar = { aoEditar(linha.abastecimento) },
                            aoExcluir = { aExcluir = linha.abastecimento },
                        )
                    }
                }
            }
        }
        SnackbarHost(
            hostState = avisos,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(16.dp),
        )
    }
}

@Composable
private fun CartaoAbastecimento(item: ItemHistorico, aoEditar: () -> Unit, aoExcluir: () -> Unit) {
    val a = item.abastecimento
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
    ) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = Formatacao.dataHora(a.dataHora),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                item.mediaKmL?.let {
                    Text(
                        text = stringResource(R.string.resultado_media_valor, Formatacao.decimal(it)),
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.primary,
                    )
                }
            }
            Text(
                text = stringResource(R.string.historico_odometro, Formatacao.inteiro(a.odometroKm)),
                style = MaterialTheme.typography.titleLarge,
                color = MaterialTheme.colorScheme.onSurface,
            )
            Text(
                text = stringResource(
                    R.string.historico_linha,
                    nomeDe(a.combustivel),
                    Formatacao.decimal(a.litros),
                    Formatacao.moeda(a.valorPagoCentavos),
                ),
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurface,
            )

            val detalhes = mutableListOf<String>()
            detalhes.add(stringResource(R.string.historico_preco_litro, Formatacao.moeda(a.precoLitroEfetivo)))
            detalhes.add(stringResource(if (a.tanqueCheio) R.string.tanque_cheio else R.string.tanque_parcial))
            a.posto?.let { detalhes.add(it) }
            a.formaPagamento?.let { detalhes.add(nomeDe(it)) }
            if (a.descontoCentavos > 0) {
                detalhes.add(stringResource(R.string.abastecer_desconto, Formatacao.moeda(a.descontoCentavos)))
            }
            Text(
                text = detalhes.joinToString(" · "),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )

            item.kmRodados?.let {
                Text(
                    text = stringResource(R.string.historico_trecho, Formatacao.inteiro(it)),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            if (item.misto) {
                Text(
                    text = stringResource(R.string.historico_misto),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.tertiary,
                )
            }
            if (item.pontoDePartida) {
                Text(
                    text = stringResource(R.string.historico_partida),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }

            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                TextButton(onClick = aoEditar) { Text(stringResource(R.string.botao_editar)) }
                TextButton(onClick = aoExcluir) {
                    Text(stringResource(R.string.botao_excluir), color = MaterialTheme.colorScheme.error)
                }
            }
        }
    }
}
