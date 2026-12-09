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
import android.os.SystemClock
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.uso.combustivel.R
import com.uso.combustivel.dominio.EstadoObd2
import com.uso.combustivel.dominio.MotivoParada
import com.uso.combustivel.dominio.buscaRestanteMs
import kotlinx.coroutines.delay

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

/** Tempo que ainda resta da busca, no formato m:ss (atualiza a cada segundo). */
@Composable
private fun restanteDaBusca(estado: EstadoObd2.Procurando): String {
    var agora by remember { mutableLongStateOf(SystemClock.elapsedRealtime()) }
    LaunchedEffect(estado.inicioMs, estado.limiteMs) {
        while (true) {
            agora = SystemClock.elapsedRealtime()
            delay(1_000)
        }
    }
    val segundos = (buscaRestanteMs(estado.inicioMs, agora, estado.limiteMs) + 999L) / 1000L
    return "%d:%02d".format(segundos / 60, segundos % 60)
}

/** Esta parada é uma falha de conexão (e não algo que o próprio usuário pediu)? */
fun paradaPorFalha(estado: EstadoObd2): Boolean =
    estado is EstadoObd2.Parado && estado.motivo in setOf(
        MotivoParada.NAO_ENCONTRADO,
        MotivoParada.CARRO_SEM_RESPOSTA,
        MotivoParada.CONEXAO_PERDIDA,
        MotivoParada.ERRO,
    )

/** Texto que descreve o estado do OBD2 (usado na faixa e no cartão Conexão). */
@Composable
fun textoEstadoObd2(estado: EstadoObd2, controle: ControleObd2): String = when {
    estado is EstadoObd2.Procurando -> stringResource(
        when {
            estado.semBluetooth && estado.reconectando -> R.string.obd2_faixa_sem_bluetooth_reconectando
            estado.semBluetooth -> R.string.obd2_faixa_sem_bluetooth_procurando
            estado.reconectando -> R.string.obd2_faixa_reconectando
            else -> R.string.obd2_faixa_procurando_tempo
        },
        restanteDaBusca(estado),
    )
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
        MotivoParada.CONEXAO_PERDIDA -> stringResource(R.string.obd2_faixa_conexao_perdida)
        MotivoParada.PARADO_PELO_USUARIO -> stringResource(R.string.obd2_faixa_parado)
        MotivoParada.ERRO -> stringResource(R.string.obd2_faixa_erro, estado.detalhe ?: "")
    }
    else -> stringResource(R.string.obd2_faixa_desconectado)
}

/**
 * Faixa fina logo abaixo do cabeçalho.
 * - Aba Início: aparece enquanto procura ou reconecta (animação, motivo, tempo e X para cancelar). Se não conectou,
 *   mostra o motivo até o usuário tocar em dispensar. Depois de conectar, some.
 * - Aba OBD2: mostra o estado em qualquer situação, e o erro de conexão fica fixo (sem botões; Conectar e Parar
 *   ficam no cartão Conexão).
 * - Abas Abastecer e Histórico: não aparece.
 */
@Composable
fun FaixaObd2(
    estado: EstadoObd2,
    controle: ControleObd2,
    naAbaInicio: Boolean,
    naAbaObd2: Boolean,
    erroDispensado: Boolean,
    aoDispensarErro: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val procurando = estado is EstadoObd2.Procurando || estado is EstadoObd2.Conectando
    val conectado = estado is EstadoObd2.Conectado
    // Falha: não conectou por um motivo (Bluetooth desligado, sem permissão, não achou, carro sem resposta...).
    val falha = !procurando && !conectado &&
        (paradaPorFalha(estado) || (estado is EstadoObd2.Inativo && controle.status != StatusSistemaObd2.OK))

    val mostrar = when {
        naAbaObd2 -> true
        naAbaInicio -> procurando || (falha && !erroDispensado)
        else -> false
    }
    if (!mostrar) return

    val texto = textoEstadoObd2(estado, controle)
    val aviso = falha
    val emAtividade = procurando || conectado
    val podeDispensar = falha && !naAbaObd2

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
                when {
                    procurando -> IconButton(onClick = controle.acoes.cancelar) {
                        Icon(
                            imageVector = Icons.Filled.Close,
                            contentDescription = stringResource(R.string.obd2_cancelar),
                            tint = MaterialTheme.colorScheme.onSecondaryContainer,
                        )
                    }
                    podeDispensar -> IconButton(onClick = aoDispensarErro) {
                        Icon(
                            imageVector = Icons.Filled.Close,
                            contentDescription = stringResource(R.string.obd2_dispensar),
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    else -> Spacer(Modifier.width(12.dp))
                }
            }
            if (procurando) {
                LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
            }
        }
    }
}
