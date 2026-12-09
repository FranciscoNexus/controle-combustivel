package com.uso.combustivel.ui

import android.content.Context
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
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
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.uso.combustivel.R
import com.uso.combustivel.dominio.Dtc
import com.uso.combustivel.dominio.ErroFalhas
import com.uso.combustivel.dominio.EstadoFalhas
import com.uso.combustivel.dominio.EstadoObd2
import com.uso.combustivel.dominio.PedidoFalhas
import com.uso.combustivel.dominio.ResultadoFalhas
import com.uso.combustivel.dominio.lerLimpeza
import com.uso.combustivel.dominio.montarRelatorioFalhas
import com.uso.combustivel.obd2.MotorObd2
import com.uso.combustivel.obd2.Obd2Estado
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private fun hora(ms: Long, padrao: String): String = SimpleDateFormat(padrao, Locale.US).format(Date(ms))

@Composable
private fun textoDoErro(erro: ErroFalhas): String = stringResource(
    when (erro) {
        ErroFalhas.SEM_CONEXAO -> R.string.obd2_falhas_erro_conexao
        ErroFalhas.CARRO_NAO_RESPONDEU -> R.string.obd2_falhas_erro_sem_resposta
        ErroFalhas.CARRO_EM_MOVIMENTO -> R.string.obd2_falhas_erro_movimento
        ErroFalhas.RECUSOU_APAGAR -> R.string.obd2_falhas_erro_recusou
        ErroFalhas.SEM_RESPOSTA_APAGAR -> R.string.obd2_falhas_erro_apagar_sem_resposta
    },
)

/**
 * Cartão "Falhas do carro": lê as falhas da central do MOTOR (armazenadas, pendentes e permanentes), mostra cada
 * código em português e permite apagar, com duas confirmações. Os pedidos vão ao motor OBD2, que atende
 * entre uma leitura e outra do painel.
 */
@Composable
fun CartaoFalhasObd2(conectado: EstadoObd2, versaoApp: String) {
    val contexto = LocalContext.current
    val areaDeTransferencia = LocalClipboardManager.current
    val estado by Obd2Estado.falhas.collectAsStateWithLifecycle()
    val info by Obd2Estado.info.collectAsStateWithLifecycle()
    var etapaApagar by remember { mutableIntStateOf(0) }
    var copiado by remember { mutableStateOf(false) }

    val pronto = (conectado as? EstadoObd2.Conectado)?.carroRespondendo == true
    val ocupado = estado is EstadoFalhas.Lendo || estado is EstadoFalhas.Apagando
    val resultado: ResultadoFalhas? = when (val e = estado) {
        is EstadoFalhas.Pronto -> e.resultado
        is EstadoFalhas.Erro -> e.anterior
        else -> null
    }
    val ultimaLimpeza = remember(estado) {
        lerLimpeza(
            contexto.getSharedPreferences("bordo_obd", Context.MODE_PRIVATE).getString(MotorObd2.CHAVE_LIMPEZA, null),
        )
    }

    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
    ) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(
                text = stringResource(R.string.obd2_falhas_titulo),
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface,
            )
            Text(
                text = stringResource(R.string.obd2_falhas_desc),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )

            Button(
                onClick = {
                    copiado = false
                    Obd2Estado.pedidosFalhas.trySend(PedidoFalhas.LER)
                    Obd2Estado.falhas.value = EstadoFalhas.Lendo
                },
                enabled = pronto && !ocupado,
            ) {
                Text(
                    stringResource(
                        when (estado) {
                            is EstadoFalhas.Lendo -> R.string.obd2_falhas_lendo
                            is EstadoFalhas.Apagando -> R.string.obd2_falhas_apagando
                            else -> R.string.obd2_falhas_ler
                        },
                    ),
                )
            }
            if (!pronto) {
                Text(
                    text = stringResource(R.string.obd2_falhas_conecte),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }

            (estado as? EstadoFalhas.Erro)?.let {
                Text(
                    text = textoDoErro(it.erro),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.error,
                )
            }

            if (resultado != null) {
                ResultadoDasFalhas(resultado)

                Text(
                    text = stringResource(R.string.obd2_falhas_lido_em, hora(resultado.lidoEmMs, "dd/MM HH:mm:ss")),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                resultado.apagadoEmMs?.let {
                    Text(
                        text = stringResource(
                            R.string.obd2_falhas_apagadas,
                            hora(it, "HH:mm"),
                            resultado.apagadasAntes,
                        ),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.tertiary,
                    )
                }

                if (resultado.temFalhas) {
                    OutlinedButton(
                        onClick = { etapaApagar = 1 },
                        enabled = pronto && !ocupado,
                    ) { Text(stringResource(R.string.obd2_falhas_apagar)) }
                }
                TextButton(
                    onClick = {
                        areaDeTransferencia.setText(
                            AnnotatedString(
                                montarRelatorioFalhas(resultado, versaoApp, info.protocolo, ultimaLimpeza) {
                                    hora(it, "dd/MM/yyyy HH:mm")
                                },
                            ),
                        )
                        copiado = true
                    },
                ) { Text(stringResource(R.string.obd2_falhas_copiar)) }
                if (copiado) {
                    Text(
                        text = stringResource(R.string.obd2_falhas_copiado),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.tertiary,
                    )
                }
            }

            ultimaLimpeza?.let { (quando, codigos) ->
                Text(
                    text = stringResource(
                        R.string.obd2_falhas_ultima_limpeza,
                        hora(quando, "dd/MM HH:mm"),
                        if (codigos.isEmpty()) stringResource(R.string.obd2_falhas_nenhuma_curta) else codigos.joinToString(", "),
                    ),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }

    if (etapaApagar == 1) {
        AlertDialog(
            onDismissRequest = { etapaApagar = 0 },
            title = { Text(stringResource(R.string.obd2_falhas_apagar_titulo1)) },
            text = { Text(stringResource(R.string.obd2_falhas_apagar_texto1)) },
            confirmButton = {
                TextButton(onClick = { etapaApagar = 2 }) { Text(stringResource(R.string.obd2_falhas_continuar)) }
            },
            dismissButton = {
                TextButton(onClick = { etapaApagar = 0 }) { Text(stringResource(R.string.obd2_falhas_cancelar)) }
            },
        )
    }
    if (etapaApagar == 2) {
        AlertDialog(
            onDismissRequest = { etapaApagar = 0 },
            title = { Text(stringResource(R.string.obd2_falhas_apagar_titulo2)) },
            text = { Text(stringResource(R.string.obd2_falhas_apagar_texto2)) },
            confirmButton = {
                TextButton(
                    onClick = {
                        etapaApagar = 0
                        copiado = false
                        Obd2Estado.pedidosFalhas.trySend(PedidoFalhas.APAGAR)
                        Obd2Estado.falhas.value = EstadoFalhas.Apagando
                    },
                ) { Text(stringResource(R.string.obd2_falhas_apagar_agora)) }
            },
            dismissButton = {
                TextButton(onClick = { etapaApagar = 0 }) { Text(stringResource(R.string.obd2_falhas_cancelar)) }
            },
        )
    }
}

@Composable
private fun ResultadoDasFalhas(r: ResultadoFalhas) {
    r.mil?.let {
        LinhaObd2(
            stringResource(R.string.obd2_falhas_luz),
            stringResource(if (it.acesa) R.string.obd2_falhas_luz_acesa else R.string.obd2_falhas_luz_apagada),
        )
    }
    ListaDeFalhas(stringResource(R.string.obd2_falhas_armazenadas), null, r.armazenadas)
    ListaDeFalhas(
        stringResource(R.string.obd2_falhas_pendentes),
        stringResource(R.string.obd2_falhas_pendentes_desc),
        r.pendentes,
    )
    ListaDeFalhas(
        stringResource(R.string.obd2_falhas_permanentes),
        stringResource(R.string.obd2_falhas_permanentes_desc),
        r.permanentes,
    )
}

@Composable
private fun ListaDeFalhas(titulo: String, explicacao: String?, codigos: List<String>?) {
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(
            text = titulo + (codigos?.let { " (${it.size})" } ?: ""),
            style = MaterialTheme.typography.titleSmall,
            color = MaterialTheme.colorScheme.onSurface,
        )
        if (explicacao != null) {
            Text(
                text = explicacao,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        when {
            codigos == null -> Text(
                text = stringResource(R.string.obd2_falhas_nao_informa),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            codigos.isEmpty() -> Text(
                text = stringResource(R.string.obd2_falhas_nenhuma),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurface,
            )
            else -> for (codigo in codigos) {
                Column(modifier = Modifier.padding(top = 4.dp)) {
                    Text(
                        text = codigo,
                        style = MaterialTheme.typography.bodyLarge,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    Text(
                        text = Dtc.descrever(codigo),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
    }
}
