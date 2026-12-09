package com.uso.combustivel.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.unit.dp
import com.uso.combustivel.R
import com.uso.combustivel.dominio.Acumulado
import com.uso.combustivel.dominio.ComparacaoTanque
import com.uso.combustivel.dominio.Familia
import com.uso.combustivel.dominio.RelatorioConsumo
import com.uso.combustivel.dominio.ResumoDia
import com.uso.combustivel.dominio.calibracaoDe
import com.uso.combustivel.dominio.montarRelatorioConsumo
import com.uso.combustivel.obd2.CarregadorConsumo
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale

private val formatoDiaMes: DateTimeFormatter = DateTimeFormatter.ofPattern("dd/MM", Locale.forLanguageTag("pt-BR"))
private val formatoDiaMesHora: DateTimeFormatter = DateTimeFormatter.ofPattern("dd/MM HH:mm", Locale.forLanguageTag("pt-BR"))

private fun minutos(segundos: Double): Int = Math.round(segundos / 60.0).toInt()

private fun pct(fracao: Double): Int = Math.round(fracao * 100.0).toInt()

@Composable
private fun nomeDe(familia: Familia?): String = stringResource(
    when (familia) {
        Familia.ETANOL -> R.string.combustivel_etanol
        Familia.GASOLINA -> R.string.obd2_consumo_gasolina
        null -> R.string.obd2_consumo_misto
    },
)

@Composable
private fun CartaoConsumo(titulo: String, conteudo: @Composable () -> Unit) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
    ) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(
                text = titulo,
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface,
            )
            conteudo()
        }
    }
}

@Composable
private fun TextoSuave(texto: String) {
    Text(
        text = texto,
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
}

/**
 * Os cartões de consumo da aba OBD2: tanque atual, comparação por tanque cheio e resumo por dia.
 * Só leem o que já foi gravado (não ligam nada). Recarregam ao abrir a aba, ao conectar/desconectar e, conectado,
 * a cada 2 minutos.
 */
@Composable
fun CartoesConsumoObd2(conectado: Boolean, versaoApp: String) {
    val contexto = LocalContext.current
    val areaDeTransferencia = LocalClipboardManager.current
    var relatorio by remember { mutableStateOf<RelatorioConsumo?>(null) }
    var copiado by remember { mutableStateOf(false) }

    LaunchedEffect(conectado) {
        while (true) {
            try {
                relatorio = CarregadorConsumo.carregar(contexto)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                // mantém o que já estava na tela
            }
            if (!conectado) break
            delay(120_000)
        }
    }

    val r = relatorio ?: return
    val ptBR = Locale.forLanguageTag("pt-BR")
    fun n(v: Double?, casas: Int = 1): String = if (v == null) "—" else String.format(ptBR, "%.${casas}f", v)

    // ---- tanque atual
    CartaoConsumo(stringResource(R.string.obd2_consumo_atual_titulo)) {
        val atual = r.atual
        if (!r.temAbastecimento || atual == null) {
            TextoSuave(stringResource(R.string.obd2_consumo_sem_abastecimento))
        } else {
            val acum = atual.resumos.fold(Acumulado()) { s, d -> s + d.acum }
            val litros = atual.resumos.sumOf { it.acum.litros(it.familia, r.fatores[it.familia]?.valor ?: 1.0) }
            val familiaAtual = atual.combustivel.familia
            LinhaObd2(
                stringResource(R.string.obd2_consumo_linha_desde),
                stringResource(
                    R.string.obd2_consumo_valor_desde,
                    atual.desde.format(formatoDiaMesHora),
                    nomeDe(atual.combustivel),
                ),
            )
            if (acum.km < Acumulado.KM_MINIMO) {
                TextoSuave(stringResource(R.string.obd2_consumo_sem_gravacao))
            } else {
                LinhaObd2(
                    stringResource(R.string.obd2_consumo_linha_gravado),
                    stringResource(R.string.obd2_consumo_valor_gravado, n(acum.km), minutos(acum.segundos)),
                )
                val ajuste = r.fatores[familiaAtual]
                LinhaObd2(
                    stringResource(R.string.obd2_consumo_linha_estimado),
                    stringResource(
                        R.string.obd2_consumo_valor_km_l,
                        n(if (litros > 0.0) acum.km / litros else null),
                    ),
                )
                LinhaObd2(
                    stringResource(R.string.obd2_consumo_linha_litros),
                    stringResource(R.string.obd2_consumo_valor_litros, n(litros, 2)),
                )
                LinhaObd2(
                    stringResource(R.string.obd2_consumo_linha_parado),
                    stringResource(
                        R.string.obd2_consumo_valor_parado,
                        pct(acum.fracaoTempoParado),
                        pct(acum.fracaoArParado),
                    ),
                )
                LinhaObd2(
                    stringResource(R.string.obd2_consumo_linha_ajuste),
                    if (ajuste == null) {
                        stringResource(R.string.obd2_consumo_sem_ajuste)
                    } else {
                        stringResource(R.string.obd2_consumo_valor_ajuste, n(ajuste.valor, 2), ajuste.tanques)
                    },
                )
            }
            TextoSuave(stringResource(R.string.obd2_consumo_nota_ajuste))
        }
    }

    // ---- por tanque cheio
    CartaoConsumo(stringResource(R.string.obd2_consumo_tanques_titulo)) {
        if (r.tanques.isEmpty()) {
            TextoSuave(stringResource(R.string.obd2_consumo_tanques_vazio))
        }
        for (t in r.tanques) {
            LinhaTanque(t, ::n)
        }
    }

    // ---- por dia
    CartaoConsumo(stringResource(R.string.obd2_consumo_dias_titulo)) {
        if (r.dias.isEmpty()) {
            TextoSuave(stringResource(R.string.obd2_consumo_dias_vazio))
        }
        for (d in r.dias) {
            LinhaDia(d, r.fatores[d.familia]?.valor ?: 1.0, ::n)
        }
        TextButton(
            onClick = {
                val formato = java.text.SimpleDateFormat("dd/MM/yyyy HH:mm:ss", Locale.US)
                areaDeTransferencia.setText(
                    AnnotatedString(montarRelatorioConsumo(r, versaoApp, formato.format(java.util.Date()))),
                )
                copiado = true
            },
        ) { Text(stringResource(R.string.obd2_consumo_copiar)) }
        if (copiado) {
            Text(
                text = stringResource(R.string.obd2_consumo_copiado),
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.tertiary,
            )
        }
    }
}

@Composable
private fun LinhaTanque(t: ComparacaoTanque, n: (Double?, Int) -> String) {
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(
            text = stringResource(
                R.string.obd2_consumo_tanque_periodo,
                t.inicio.format(formatoDiaMes),
                t.fim.format(formatoDiaMes),
                nomeDe(t.familia),
            ),
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurface,
        )
        TextoSuave(stringResource(R.string.obd2_consumo_tanque_real, n(t.mediaRealKmL, 2), t.kmReais))
        TextoSuave(
            stringResource(
                R.string.obd2_consumo_tanque_estimado,
                n(t.estimadoKmL, 2),
                n(t.kmGravados, 1),
                pct(t.cobertura),
            ),
        )
        TextoSuave(
            when {
                t.familia == null -> stringResource(R.string.obd2_consumo_tanque_misto)
                calibracaoDe(t) != null -> stringResource(R.string.obd2_consumo_tanque_ajusta, n(t.fator, 2))
                else -> stringResource(R.string.obd2_consumo_tanque_nao_ajusta, n(t.fator, 2))
            },
        )
    }
}

@Composable
private fun LinhaDia(d: ResumoDia, fator: Double, n: (Double?, Int) -> String) {
    val hoje = LocalDate.now()
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(
            text = stringResource(
                R.string.obd2_consumo_dia_titulo,
                d.dia.format(formatoDiaMes),
                nomeDe(d.familia),
                n(d.acum.km, 1),
                minutos(d.acum.segundos),
            ) + if (d.dia == hoje) " · " + stringResource(R.string.obd2_consumo_hoje) else "",
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurface,
        )
        TextoSuave(
            stringResource(
                R.string.obd2_consumo_dia_detalhe,
                n(d.acum.kmPorLitro(d.familia, fator), 1),
                n(d.acum.litros(d.familia, fator), 2),
                pct(d.acum.fracaoTempoParado),
            ),
        )
    }
}
