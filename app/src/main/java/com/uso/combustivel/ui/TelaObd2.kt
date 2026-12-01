package com.uso.combustivel.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.uso.combustivel.R

/** Um grupo de funções do scanner OBD2. Para liberar uma função no futuro, basta trocar o item por uma tela. */
private class SecaoObd2(val titulo: Int, val descricao: Int, val itens: List<Int>)

private val secoesObd2 = listOf(
    SecaoObd2(
        R.string.obd2_conexao_titulo,
        R.string.obd2_conexao_desc,
        listOf(
            R.string.obd2_item_adaptador,
            R.string.obd2_item_estado_conexao,
            R.string.obd2_item_protocolo,
            R.string.obd2_item_pids,
        ),
    ),
    SecaoObd2(
        R.string.obd2_painel_titulo,
        R.string.obd2_painel_desc,
        listOf(
            R.string.obd2_item_rpm,
            R.string.obd2_item_velocidade,
            R.string.obd2_item_temp_motor,
            R.string.obd2_item_temp_ar,
            R.string.obd2_item_carga,
            R.string.obd2_item_acelerador,
            R.string.obd2_item_bateria,
            R.string.obd2_item_consumo,
        ),
    ),
    SecaoObd2(
        R.string.obd2_diagnostico_titulo,
        R.string.obd2_diagnostico_desc,
        listOf(
            R.string.obd2_item_falhas,
            R.string.obd2_item_falhas_pendentes,
            R.string.obd2_item_dados_congelados,
            R.string.obd2_item_apagar_falhas,
        ),
    ),
    SecaoObd2(
        R.string.obd2_injecao_titulo,
        R.string.obd2_injecao_desc,
        listOf(
            R.string.obd2_item_lambda,
            R.string.obd2_item_ajuste_combustivel,
            R.string.obd2_item_prontidao,
            R.string.obd2_item_map_maf,
        ),
    ),
    SecaoObd2(
        R.string.obd2_info_titulo,
        R.string.obd2_info_desc,
        listOf(
            R.string.obd2_item_vin,
            R.string.obd2_item_ecu,
            R.string.obd2_item_calibracao,
        ),
    ),
    SecaoObd2(
        R.string.obd2_viagens_titulo,
        R.string.obd2_viagens_desc,
        listOf(
            R.string.obd2_item_viagens,
            R.string.obd2_item_consumo_viagem,
            R.string.obd2_item_calibrar_consumo,
        ),
    ),
)

/** Área reservada para a leitura do carro por OBD2: tudo organizado, ainda sem funções. */
@Composable
fun TelaObd2(modifier: Modifier = Modifier) {
    Column(
        modifier = modifier
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Card(
            modifier = Modifier.fillMaxWidth(),
            colors = CardDefaults.cardColors(
                containerColor = MaterialTheme.colorScheme.primaryContainer,
                contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
            ),
        ) {
            Text(
                text = stringResource(R.string.obd2_intro),
                style = MaterialTheme.typography.bodyLarge,
                modifier = Modifier.padding(16.dp),
            )
        }

        for (secao in secoesObd2) {
            Card(
                modifier = Modifier.fillMaxWidth(),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = stringResource(secao.titulo),
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                        Text(
                            text = stringResource(R.string.obd2_em_breve),
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.tertiary,
                        )
                    }
                    Text(
                        text = stringResource(secao.descricao),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    for (item in secao.itens) {
                        Text(
                            text = stringResource(R.string.obd2_marcador, stringResource(item)),
                            style = MaterialTheme.typography.bodyLarge,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                    }
                }
            }
        }
    }
}
