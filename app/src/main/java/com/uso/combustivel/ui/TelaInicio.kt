package com.uso.combustivel.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringArrayResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.uso.combustivel.R
import com.uso.combustivel.dominio.Familia
import com.uso.combustivel.dominio.GastoMensal
import com.uso.combustivel.dominio.Indicadores
import com.uso.combustivel.dominio.Resumo

/** Início: média geral, indicadores, gasto por mês e médias por combustível. */
@Composable
fun TelaInicio(modelo: BordoViewModel, modifier: Modifier = Modifier) {
    val painel by modelo.painel.collectAsStateWithLifecycle()

    Column(
        modifier = modifier
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        val p = painel
        if (p != null) {
            if (p.resumo.quantidade == 0) {
                Text(
                    text = stringResource(R.string.resumo_vazio),
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            } else {
                CartaoDestaque(p.resumo)
                GradeDeIndicadores(listaDeIndicadores(p.resumo, p.indicadores))
                GraficoGastoMensal(p.indicadores.gastoPorMes)
                GraficoKmL(p.pontosKmL, p.resumo.mediaKmL)
                if (p.resumo.porFamilia.isNotEmpty()) CartaoPorCombustivel(p.resumo)
                CartaoComparador(p.resumo, p.precos)
                CartaoExtremos(p.indicadores)
            }
        }
    }
}

private class Indicador(val rotulo: String, val valor: String, val detalhe: String? = null)

@Composable
private fun listaDeIndicadores(r: Resumo, i: Indicadores): List<Indicador> {
    val lista = mutableListOf<Indicador>()
    lista.add(
        Indicador(
            stringResource(R.string.inicio_card_custo_total),
            Formatacao.moeda(r.totalPagoCentavos),
            stringResource(R.string.inicio_card_custo_total_det, r.quantidade),
        ),
    )
    lista.add(
        Indicador(
            stringResource(R.string.inicio_card_mes),
            Formatacao.moeda(i.gastoMesAtualCentavos),
            stringResource(R.string.inicio_card_mes_det, Formatacao.moeda(i.projecaoMesAtualCentavos)),
        ),
    )
    r.custoPorKm?.let { lista.add(Indicador(stringResource(R.string.inicio_card_custo_km), Formatacao.moeda(it))) }
    i.custoPorDia?.let { lista.add(Indicador(stringResource(R.string.inicio_card_custo_dia), Formatacao.moeda(it))) }
    r.precoMedioLitro?.let { lista.add(Indicador(stringResource(R.string.inicio_card_preco_litro), Formatacao.moeda(it))) }
    i.litrosPorAbastecimento?.let {
        lista.add(
            Indicador(
                stringResource(R.string.inicio_card_litros),
                stringResource(R.string.inicio_card_litros_valor, Formatacao.umaCasa(it)),
            ),
        )
    }
    i.autonomiaKm?.let {
        lista.add(
            Indicador(
                stringResource(R.string.inicio_card_autonomia),
                stringResource(R.string.inicio_card_autonomia_valor, Formatacao.arredondado(it)),
            ),
        )
    }
    i.frequenciaDias?.let {
        lista.add(
            Indicador(
                stringResource(R.string.inicio_card_frequencia),
                stringResource(R.string.inicio_card_frequencia_valor, Formatacao.umaCasa(it)),
                stringResource(R.string.inicio_card_frequencia_det),
            ),
        )
    }
    return lista
}

/** Cartões pequenos, dois por linha. */
@Composable
private fun GradeDeIndicadores(indicadores: List<Indicador>) {
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        for (linha in indicadores.chunked(2)) {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                for (ind in linha) {
                    CartaoIndicador(ind, Modifier.weight(1f))
                }
                if (linha.size == 1) Spacer(modifier = Modifier.weight(1f))
            }
        }
    }
}

@Composable
private fun CartaoIndicador(ind: Indicador, modifier: Modifier) {
    Card(
        modifier = modifier,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
    ) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(
                text = ind.rotulo,
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Text(
                text = ind.valor,
                style = MaterialTheme.typography.titleLarge,
                color = MaterialTheme.colorScheme.onSurface,
            )
            ind.detalhe?.let {
                Text(
                    text = it,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

/** Barras dos últimos 12 meses; tocar em uma barra mostra o valor daquele mês. */
@Composable
private fun GraficoGastoMensal(meses: List<GastoMensal>) {
    val abreviados = stringArrayResource(R.array.meses_abreviados)
    var selecionado by rememberSaveable { mutableIntStateOf(meses.lastIndex) }
    val indice = selecionado.coerceIn(0, meses.lastIndex)
    val maximo = meses.maxOf { it.totalCentavos }.coerceAtLeast(1L)
    val corBarra = MaterialTheme.colorScheme.primary
    val corApagada = MaterialTheme.colorScheme.primary.copy(alpha = 0.35f)

    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
    ) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(
                text = stringResource(R.string.inicio_grafico_titulo),
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface,
            )
            val escolhido = meses[indice]
            Text(
                text = stringResource(
                    R.string.inicio_grafico_selecionado,
                    abreviados[escolhido.mes - 1],
                    escolhido.ano,
                    Formatacao.moeda(escolhido.totalCentavos),
                ),
                style = MaterialTheme.typography.headlineSmall,
                color = MaterialTheme.colorScheme.primary,
            )
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(140.dp),
                horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                meses.forEachIndexed { posicao, mes ->
                    val fracao = (mes.totalCentavos.toFloat() / maximo).coerceIn(0.02f, 1f)
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight()
                            .clickable { selecionado = posicao },
                        contentAlignment = Alignment.BottomCenter,
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .fillMaxHeight(fracao)
                                .background(
                                    color = if (posicao == indice) corBarra else corApagada,
                                    shape = RoundedCornerShape(topStart = 4.dp, topEnd = 4.dp),
                                ),
                        )
                    }
                }
            }
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                for (mes in meses) {
                    Text(
                        text = abreviados[mes.mes - 1],
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center,
                        maxLines = 1,
                        softWrap = false,
                        modifier = Modifier.weight(1f),
                    )
                }
            }
            Text(
                text = stringResource(R.string.inicio_grafico_dica),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun CartaoPorCombustivel(r: Resumo) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
    ) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(
                text = stringResource(R.string.inicio_combustivel_titulo),
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface,
            )
            for (f in r.porFamilia) {
                val nome = stringResource(if (f.familia == Familia.ETANOL) R.string.familia_etanol else R.string.familia_gasolina)
                Text(
                    text = stringResource(
                        R.string.resumo_familia,
                        nome,
                        f.mediaKmL?.let { Formatacao.decimal(it) } ?: "-",
                        f.custoPorKm?.let { Formatacao.moeda(it) } ?: "-",
                        f.trechos,
                    ),
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurface,
                )
            }
            Text(
                text = stringResource(R.string.resumo_trechos, r.trechos.size, r.trechosMistos),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun CartaoExtremos(i: Indicadores) {
    val menorMedia = i.menorMediaKmL
    val maiorMedia = i.maiorMediaKmL
    val menorPreco = i.menorPrecoLitro
    val maiorPreco = i.maiorPrecoLitro
    if (menorMedia == null && menorPreco == null) return
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
    ) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(
                text = stringResource(R.string.inicio_extremos_titulo),
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface,
            )
            if (menorMedia != null && maiorMedia != null) {
                Text(
                    text = stringResource(R.string.inicio_extremos_media, Formatacao.decimal(menorMedia), Formatacao.decimal(maiorMedia)),
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurface,
                )
            }
            if (menorPreco != null && maiorPreco != null) {
                Text(
                    text = stringResource(R.string.inicio_extremos_preco, Formatacao.moeda(menorPreco), Formatacao.moeda(maiorPreco)),
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurface,
                )
            }
        }
    }
}

@Composable
private fun CartaoDestaque(r: Resumo) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.primaryContainer,
            contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
        ),
    ) {
        Column(modifier = Modifier.padding(20.dp)) {
            Text(
                text = stringResource(R.string.inicio_media_titulo),
                style = MaterialTheme.typography.titleMedium,
            )
            Text(
                text = r.mediaKmL?.let { Formatacao.decimal(it) } ?: "-",
                style = MaterialTheme.typography.displayMedium,
            )
            Text(
                text = stringResource(R.string.inicio_unidade_km_l),
                style = MaterialTheme.typography.titleMedium,
            )
        }
    }
}
