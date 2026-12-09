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
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.vector.ImageVector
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

/**
 * Faixa fina logo abaixo do cabeçalho, em todas as abas:
 * - procurando/conectando: animação + X para cancelar;
 * - conectado: "gravando" + Parar;
 * - desconectado: o motivo + botão Conectar;
 * - sem permissão ou Bluetooth desligado: aviso + botão para resolver.
 */
@Composable
fun FaixaObd2(
    estado: EstadoObd2,
    controle: ControleObd2,
    modifier: Modifier = Modifier,
) {
    val procurando = estado is EstadoObd2.Procurando || estado is EstadoObd2.Conectando
    val conectado = estado is EstadoObd2.Conectado
    val emAtividade = procurando || conectado

    val texto: String
    var rotuloBotao: String? = null
    var acaoBotao: () -> Unit = {}
    var icone: ImageVector = Icons.Filled.Build

    when {
        estado is EstadoObd2.Procurando -> texto = stringResource(R.string.obd2_faixa_procurando)
        estado is EstadoObd2.Conectando -> texto = stringResource(R.string.obd2_faixa_conectando)
        estado is EstadoObd2.Conectado -> {
            texto = stringResource(
                if (estado.carroRespondendo) R.string.obd2_faixa_conectado else R.string.obd2_faixa_esperando_carro,
            )
            icone = Icons.Filled.Check
            rotuloBotao = stringResource(R.string.obd2_parar)
            acaoBotao = controle.acoes.parar
        }
        controle.status == StatusSistemaObd2.SEM_RECURSO -> {
            texto = stringResource(R.string.obd2_faixa_sem_bluetooth)
            icone = Icons.Filled.Warning
        }
        controle.status == StatusSistemaObd2.SEM_PERMISSAO -> {
            texto = stringResource(R.string.obd2_faixa_sem_permissao)
            icone = Icons.Filled.Warning
            rotuloBotao = stringResource(
                if (controle.permissaoSoNosAjustes) R.string.obd2_abrir_ajustes else R.string.obd2_permitir,
            )
            acaoBotao = controle.acoes.conectar
        }
        controle.status == StatusSistemaObd2.BLUETOOTH_DESLIGADO -> {
            texto = stringResource(R.string.obd2_faixa_bluetooth_desligado)
            icone = Icons.Filled.Warning
            rotuloBotao = stringResource(R.string.obd2_ligar)
            acaoBotao = controle.acoes.conectar
        }
        else -> {
            texto = when (estado) {
                is EstadoObd2.Parado -> when (estado.motivo) {
                    MotivoParada.NAO_ENCONTRADO -> stringResource(R.string.obd2_faixa_nao_encontrado)
                    MotivoParada.CANCELADO -> stringResource(R.string.obd2_faixa_cancelado)
                    MotivoParada.CARRO_SEM_RESPOSTA -> stringResource(R.string.obd2_faixa_carro_sem_resposta)
                    MotivoParada.PARADO_PELO_USUARIO -> stringResource(R.string.obd2_faixa_parado)
                    MotivoParada.ERRO -> stringResource(
                        R.string.obd2_faixa_erro,
                        estado.detalhe ?: "",
                    )
                }
                else -> stringResource(R.string.obd2_faixa_desconectado)
            }
            rotuloBotao = stringResource(R.string.obd2_conectar)
            acaoBotao = controle.acoes.conectar
        }
    }

    val rotuloFinal: String? = rotuloBotao
    val acaoFinal: () -> Unit = acaoBotao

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
                if (procurando) {
                    LupaPulsante()
                } else {
                    Icon(
                        imageVector = icone,
                        contentDescription = null,
                        tint = if (conectado) {
                            MaterialTheme.colorScheme.onSecondaryContainer
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        },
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
                    modifier = Modifier.weight(1f),
                )
                if (procurando) {
                    IconButton(onClick = controle.acoes.cancelar) {
                        Icon(
                            imageVector = Icons.Filled.Close,
                            contentDescription = stringResource(R.string.obd2_cancelar),
                            tint = MaterialTheme.colorScheme.onSecondaryContainer,
                        )
                    }
                } else if (rotuloFinal != null) {
                    TextButton(onClick = acaoFinal) { Text(rotuloFinal) }
                }
            }
            if (procurando) {
                LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
            }
        }
    }
}
