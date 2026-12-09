package com.uso.combustivel.ui

import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Build
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.uso.combustivel.R
import com.uso.combustivel.dominio.EstadoObd2
import com.uso.combustivel.dominio.MotivoParada

/** Ícone de lupa que pulsa enquanto procura. A animação só existe enquanto a faixa está procurando. */
@Composable
private fun LupaPulsante() {
    val transicao = rememberInfiniteTransition(label = "busca-obd2")
    val opacidade by transicao.animateFloat(
        initialValue = 0.3f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(700), RepeatMode.Reverse),
        label = "opacidade",
    )
    Icon(
        imageVector = Icons.Filled.Search,
        contentDescription = null,
        modifier = Modifier.alpha(opacidade),
        tint = MaterialTheme.colorScheme.onSecondaryContainer,
    )
}

/** Texto que descreve o estado do OBD2 (usado na faixa e no cartão Conexão). */
@Composable
fun textoEstadoObd2(estado: EstadoObd2, controle: ControleObd2): String = when {
    estado is EstadoObd2.Procurando -> stringResource(R.string.obd2_faixa_procurando)
    estado is EstadoObd2.Conectando -> stringResource(R.string.obd2_faixa_conectando)
    estado is EstadoObd2.Conectado -> stringResource(
        if (estado.carroRespondendo) R.string.obd2_faixa_conectado else R.string.obd2_faixa_esperando_carro,
    )
    controle.status == StatusSistemaObd2.SEM_RECURSO -> stringResource(R.string.obd2_faixa_sem_bluetooth)
    controle.status == StatusSistemaObd2.SEM_PERMISSAO -> stringResource(R.string.obd2_faixa_sem_permissao)
    controle.status == StatusSistemaObd2.BLUETOOTH_DESLIGADO -> stringResource(R.string.obd2_faixa_bluetooth_desligado)
    estado is EstadoObd2.Parado -> when (estado.motivo) {
        MotivoParada.NAO_ENCONTRADO -> stringResource(R.string.obd2_faixa_nao_encontrado)
        MotivoParada.CANCELADO -> stringResource(R.string.obd2_faixa_cancelado)
        MotivoParada.CARRO_SEM_RESPOSTA -> stringResource(R.string.obd2_faixa_carro_sem_resposta)
        MotivoParada.PARADO_PELO_USUARIO -> stringResource(R.string.obd2_faixa_parado)
        MotivoParada.ERRO -> stringResource(R.string.obd2_faixa_erro, estado.detalhe ?: "")
    }
    else -> stringResource(R.string.obd2_faixa_desconectado)
}

/**
 * Faixa fina logo abaixo do cabeçalho.
 * - Nas abas Início, Abastecer e Histórico: aparece só enquanto procura ou conecta (animação + X para cancelar).
 * - Na aba OBD2: mostra o estado em qualquer situação (sem botões; Conectar e Parar ficam no cartão Conexão).
 */
@Composable
fun FaixaObd2(
    estado: EstadoObd2,
    controle: ControleObd2,
    naAbaObd2: Boolean,
    modifier: Modifier = Modifier,
) {
    val procurando = estado is EstadoObd2.Procurando || estado is EstadoObd2.Conectando
    val conectado = estado is EstadoObd2.Conectado
    if (!procurando && !naAbaObd2) return

    val texto = textoEstadoObd2(estado, controle)
    val aviso = !procurando && !conectado && controle.status != StatusSistemaObd2.OK
    val emAtividade = procurando || conectado

    Surface(
        modifier = modifier.fillMaxWidth(),
        color = if (emAtividade) {
            MaterialTheme.colorScheme.secondaryContainer
        } else {
            MaterialTheme.colorScheme.surfaceContainerHighest
        },
    ) {
        Column {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 16.dp, end = 4.dp, top = 2.dp, bottom = 2.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                when {
                    procurando -> LupaPulsante()
                    conectado -> Icon(
                        imageVector = Icons.Filled.Check,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSecondaryContainer,
                    )
                    aviso -> Icon(
                        imageVector = Icons.Filled.Warning,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    else -> Icon(
                        imageVector = Icons.Filled.Build,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Spacer(Modifier.width(12.dp))
                Text(
                    text = texto,
                    style = MaterialTheme.typography.bodyMedium,
                    color = if (emAtividade) {
                        MaterialTheme.colorScheme.onSecondaryContainer
                    } else {
                        MaterialTheme.colorScheme.onSurface
                    },
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier
                        .weight(1f)
                        .padding(vertical = 12.dp),
                )
                if (procurando) {
                    IconButton(onClick = controle.acoes.cancelar) {
                        Icon(
                            imageVector = Icons.Filled.Close,
                            contentDescription = stringResource(R.string.obd2_cancelar),
                            tint = MaterialTheme.colorScheme.onSecondaryContainer,
                        )
                    }
                } else {
                    Spacer(Modifier.width(12.dp))
                }
            }
            if (procurando) {
                LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
            }
        }
    }
}
