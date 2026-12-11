package com.uso.combustivel.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import kotlinx.coroutines.launch
import androidx.compose.ui.text.AnnotatedString
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.uso.combustivel.dominio.EstadoObd2
import com.uso.combustivel.dominio.LeituraObd2
import com.uso.combustivel.obd2.MotorObd2
import com.uso.combustivel.obd2.Obd2Estado
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.uso.combustivel.R

/** Um grupo de funções do scanner OBD2. Para liberar uma função no futuro, basta trocar o item por uma tela. */
private class SecaoObd2(val titulo: Int, val descricao: Int, val itens: List<Int>)

private val secoesObd2 = listOf(
    SecaoObd2(
        R.string.obd2_diagnostico_titulo,
        R.string.obd2_diagnostico_desc,
        listOf(
            R.string.obd2_item_dados_congelados,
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
        ),
    ),
)

/** Aba OBD2: conexão e painel ao vivo já funcionam; o resto continua organizado como "em breve". */
@Composable
fun TelaObd2(controle: ControleObd2, modifier: Modifier = Modifier) {
    val contexto = LocalContext.current
    val escopo = rememberCoroutineScope()
    val estado by Obd2Estado.estado.collectAsStateWithLifecycle()
    val leitura by Obd2Estado.leitura.collectAsStateWithLifecycle()
    val info by Obd2Estado.info.collectAsStateWithLifecycle()
    val pausada by Obd2Estado.gravacaoPausada.collectAsStateWithLifecycle()
    val areaDeTransferencia = LocalClipboardManager.current
    var copiado by remember { mutableStateOf(false) }
    val versao = remember {
        try {
            @Suppress("DEPRECATION")
            contexto.packageManager.getPackageInfo(contexto.packageName, 0).versionName ?: ""
        } catch (e: Exception) {
            ""
        }
    }

    Column(
        modifier = modifier
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        CartaoConexaoObd2(
            estado = estado,
            adaptador = info.adaptador,
            protocolo = info.protocolo,
            quantidadePids = info.pidsSuportados.size,
            amostras = info.amostrasGravadas,
            gravacaoPausada = pausada,
            copiado = copiado,
            aoCopiar = {
                escopo.launch {
                    areaDeTransferencia.setText(AnnotatedString(MotorObd2.relatorioAtual(contexto, versao)))
                    copiado = true
                }
            },
            controle = controle,
        )

        CartaoPainelObd2(leitura = leitura, ativo = estado is EstadoObd2.Conectado)

        CartoesConsumoObd2(conectado = estado is EstadoObd2.Conectado, versaoApp = versao)

        CartaoFalhasObd2(conectado = estado, versaoApp = versao)

        CartaoModulosObd2(conectado = estado, versaoApp = versao)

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

@Composable
private fun CartaoConexaoObd2(
    estado: EstadoObd2,
    adaptador: String?,
    protocolo: String?,
    quantidadePids: Int,
    amostras: Int,
    gravacaoPausada: Boolean,
    copiado: Boolean,
    aoCopiar: () -> Unit,
    controle: ControleObd2,
) {
    val textoEstado = textoEstadoObd2(estado, controle)
    var mostrandoAjuda by remember { mutableStateOf(false) }
    val procurando = estado is EstadoObd2.Procurando || estado is EstadoObd2.Conectando
    val conectado = estado is EstadoObd2.Conectado

    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
    ) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = stringResource(R.string.obd2_cartao_conexao_titulo),
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                IconButton(onClick = { mostrandoAjuda = true }) {
                    Text(
                        text = "?",
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.primary,
                    )
                }
            }
            LinhaObd2(stringResource(R.string.obd2_linha_estado), textoEstado)
            LinhaObd2(stringResource(R.string.obd2_linha_adaptador), adaptador ?: "—")
            LinhaObd2(stringResource(R.string.obd2_linha_protocolo), protocolo ?: "—")
            LinhaObd2(
                stringResource(R.string.obd2_linha_pids),
                if (quantidadePids > 0) stringResource(R.string.obd2_pids_valor, quantidadePids) else "—",
            )
            LinhaObd2(
                stringResource(R.string.obd2_linha_amostras),
                if (gravacaoPausada) stringResource(R.string.obd2_amostras_pausada, amostras) else amostras.toString(),
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                when {
                    procurando -> TextButton(onClick = controle.acoes.cancelar) {
                        Text(stringResource(R.string.obd2_cancelar))
                    }
                    conectado -> TextButton(onClick = controle.acoes.parar) {
                        Text(stringResource(R.string.obd2_parar))
                    }
                    else -> TextButton(onClick = controle.acoes.conectar) {
                        Text(
                            stringResource(
                                when (controle.status) {
                                    StatusSistemaObd2.SEM_PERMISSAO ->
                                        if (controle.permissaoSoNosAjustes) R.string.obd2_abrir_ajustes else R.string.obd2_permitir
                                    StatusSistemaObd2.BLUETOOTH_DESLIGADO -> R.string.obd2_ligar
                                    else -> R.string.obd2_conectar
                                },
                            ),
                        )
                    }
                }
                TextButton(onClick = aoCopiar) { Text(stringResource(R.string.obd2_copiar_relatorio)) }
            }
            if (copiado) {
                Text(
                    text = stringResource(R.string.obd2_relatorio_copiado),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.tertiary,
                )
            }
            Text(
                text = stringResource(R.string.obd2_dica_bateria),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }

    if (mostrandoAjuda) {
        AlertDialog(
            onDismissRequest = { mostrandoAjuda = false },
            title = { Text(stringResource(R.string.obd2_ajuda_titulo)) },
            text = { Text(stringResource(R.string.obd2_intro)) },
            confirmButton = {
                TextButton(onClick = { mostrandoAjuda = false }) {
                    Text(stringResource(R.string.resultado_fechar))
                }
            },
        )
    }
}

@Composable
private fun CartaoPainelObd2(leitura: LeituraObd2, ativo: Boolean) {
    val indisponivel = stringResource(R.string.obd2_painel_indisponivel)
    fun valor(v: Double?, casas: Int, unidade: String): String =
        if (v == null) indisponivel else String.format(java.util.Locale("pt", "BR"), "%.${casas}f %s", v, unidade)

    val rpm = stringResource(R.string.obd2_unidade_rpm)
    val kmh = stringResource(R.string.obd2_unidade_kmh)
    val graus = stringResource(R.string.obd2_unidade_celsius)
    val pct = stringResource(R.string.obd2_unidade_porcento)
    val volt = stringResource(R.string.obd2_unidade_volt)
    val litrosHora = stringResource(R.string.obd2_unidade_litros_hora)

    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
    ) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(
                text = stringResource(R.string.obd2_cartao_painel_titulo),
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface,
            )
            if (!ativo && !leitura.temDadoDoCarro()) {
                Text(
                    text = stringResource(R.string.obd2_painel_vazio),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            LinhaObd2(stringResource(R.string.obd2_painel_rpm), valor(leitura.rpm, 0, rpm))
            LinhaObd2(stringResource(R.string.obd2_painel_velocidade), valor(leitura.velocidadeKmh, 0, kmh))
            LinhaObd2(stringResource(R.string.obd2_painel_agua), valor(leitura.tempAguaC, 0, graus))
            LinhaObd2(stringResource(R.string.obd2_painel_carga), valor(leitura.cargaPct, 0, pct))
            if (leitura.pedalPct != null) {
                LinhaObd2(stringResource(R.string.obd2_painel_pedal), valor(leitura.pedalPct, 0, pct))
                LinhaObd2(stringResource(R.string.obd2_painel_borboleta), valor(leitura.aceleradorPct, 0, pct))
            } else {
                LinhaObd2(stringResource(R.string.obd2_painel_acelerador), valor(leitura.aceleradorPct, 0, pct))
            }
            LinhaObd2(stringResource(R.string.obd2_painel_ar), valor(leitura.tempArC, 0, graus))
            LinhaObd2(stringResource(R.string.obd2_painel_bateria), valor(leitura.tensaoBateriaV, 1, volt))
            if (leitura.nivelCombustivelPct != null) {
                LinhaObd2(stringResource(R.string.obd2_painel_nivel), valor(leitura.nivelCombustivelPct, 0, pct))
            }
            if (leitura.consumoLh != null) {
                LinhaObd2(stringResource(R.string.obd2_painel_consumo), valor(leitura.consumoLh, 1, litrosHora))
            }
        }
    }
}

@Composable
internal fun LinhaObd2(rotulo: String, valor: String) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.Top,
    ) {
        Text(
            text = rotulo,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(end = 12.dp),
        )
        Text(
            text = valor,
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurface,
        )
    }
}
