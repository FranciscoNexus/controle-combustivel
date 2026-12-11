package com.uso.combustivel.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.uso.combustivel.R
import com.uso.combustivel.dominio.Dtc
import com.uso.combustivel.dominio.ErroFalhas
import com.uso.combustivel.dominio.EstadoModulos
import com.uso.combustivel.dominio.EstadoObd2
import com.uso.combustivel.dominio.ModuloLido
import com.uso.combustivel.dominio.PedidoModulos
import com.uso.combustivel.dominio.ResultadoModulos
import com.uso.combustivel.dominio.RespostaUds
import com.uso.combustivel.dominio.Uds
import com.uso.combustivel.obd2.Obd2Estado
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private fun hora(ms: Long, padrao: String): String = SimpleDateFormat(padrao, Locale.US).format(Date(ms))

/**
 * Cartão "Outros módulos do carro": procura as outras centrais (carroceria, direção, ABS...) e lê as falhas delas.
 * SÓ LEITURA: não apaga nada. Só com o carro parado; durante a busca a gravação do painel fica parada.
 */
@Composable
fun CartaoModulosObd2(conectado: EstadoObd2, versaoApp: String) {
    val areaDeTransferencia = LocalClipboardManager.current
    val estado by Obd2Estado.modulos.collectAsStateWithLifecycle()
    val info by Obd2Estado.info.collectAsStateWithLifecycle()
    var copiado by remember { mutableStateOf(false) }

    val pronto = (conectado as? EstadoObd2.Conectado)?.carroRespondendo == true
    val ocupado = estado is EstadoModulos.Escaneando
    val resultado: ResultadoModulos? = when (val e = estado) {
        is EstadoModulos.Pronto -> e.resultado
        is EstadoModulos.Erro -> e.anterior
        else -> null
    }

    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
    ) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(
                text = stringResource(R.string.obd2_modulos_titulo),
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface,
            )
            Text(
                text = stringResource(R.string.obd2_modulos_desc),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )

            Button(
                onClick = {
                    copiado = false
                    Obd2Estado.pedidosModulos.trySend(PedidoModulos.LER)
                    Obd2Estado.modulos.value = EstadoModulos.Escaneando(0, 0, true)
                },
                enabled = pronto && !ocupado,
            ) { Text(stringResource(R.string.obd2_modulos_ler)) }
            TextButton(
                onClick = {
                    copiado = false
                    Obd2Estado.pedidosModulos.trySend(PedidoModulos.BUSCA_AMPLIADA)
                    Obd2Estado.modulos.value = EstadoModulos.Escaneando(0, 0, true)
                },
                enabled = pronto && !ocupado,
            ) { Text(stringResource(R.string.obd2_modulos_ampliada)) }
            if (!pronto) {
                Text(
                    text = stringResource(R.string.obd2_falhas_conecte),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }

            (estado as? EstadoModulos.Escaneando)?.let {
                Text(
                    text = stringResource(
                        if (it.procurando) R.string.obd2_modulos_procurando else R.string.obd2_modulos_lendo,
                        it.percentual,
                        it.encontrados,
                    ),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.tertiary,
                )
            }
            (estado as? EstadoModulos.Erro)?.let {
                Text(
                    text = stringResource(
                        when (it.erro) {
                            ErroFalhas.CARRO_EM_MOVIMENTO -> R.string.obd2_falhas_erro_movimento_modulos
                            else -> R.string.obd2_falhas_erro_conexao
                        },
                    ),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.error,
                )
            }

            if (resultado != null) {
                if (resultado.modulos.isEmpty()) {
                    Text(
                        text = stringResource(R.string.obd2_modulos_nenhum),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                }
                for (m in resultado.modulos) ModuloNaTela(m)
                Text(
                    text = stringResource(R.string.obd2_falhas_lido_em, hora(resultado.lidoEmMs, "dd/MM HH:mm:ss")),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                TextButton(
                    onClick = {
                        areaDeTransferencia.setText(
                            AnnotatedString(
                                Uds.montarRelatorio(resultado, versaoApp, info.protocolo) { hora(it, "dd/MM/yyyy HH:mm") },
                            ),
                        )
                        copiado = true
                    },
                ) { Text(stringResource(R.string.obd2_modulos_copiar)) }
                if (copiado) {
                    Text(
                        text = stringResource(R.string.obd2_modulos_copiado),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.tertiary,
                    )
                }
            }
        }
    }
}

@Composable
private fun ModuloNaTela(m: ModuloLido) {
    Column(modifier = Modifier.padding(top = 6.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(
            text = Uds.nomeDoModulo(m.pedido),
            style = MaterialTheme.typography.titleSmall,
            color = MaterialTheme.colorScheme.onSurface,
        )
        when (val f = m.falhas) {
            is RespostaUds.Falhas -> {
                if (f.lista.isEmpty()) {
                    Text(
                        text = stringResource(R.string.obd2_falhas_nenhuma),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                }
                for (falha in f.lista) {
                    Text(
                        text = falha.codigo,
                        style = MaterialTheme.typography.bodyLarge,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    Text(
                        text = Dtc.descrever(falha.codigo),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Text(
                        text = stringResource(
                            if (falha.ativa) R.string.obd2_modulos_ativa else R.string.obd2_modulos_historica,
                        ),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            is RespostaUds.Negativa -> Text(
                text = stringResource(R.string.obd2_modulos_recusou, f.nrc),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            RespostaUds.SemResposta -> Text(
                text = stringResource(R.string.obd2_modulos_sem_resposta),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}
