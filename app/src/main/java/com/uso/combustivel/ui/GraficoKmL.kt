package com.uso.combustivel.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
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
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.uso.combustivel.R
import com.uso.combustivel.dominio.Familia
import com.uso.combustivel.dominio.PontoMedia
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.roundToInt

/** Linha com a média (km/L) de cada trecho entre tanques cheios; toque ou arraste para ver os detalhes. */
@Composable
internal fun GraficoKmL(pontos: List<PontoMedia>, mediaGeral: Double?) {
    if (pontos.isEmpty()) return

    var selecionado by rememberSaveable { mutableIntStateOf(pontos.lastIndex) }
    val indice = selecionado.coerceIn(0, pontos.lastIndex)
    val quantidade = pontos.size

    val corEtanol = MaterialTheme.colorScheme.primary
    val corGasolina = MaterialTheme.colorScheme.tertiary
    val corMisto = MaterialTheme.colorScheme.outline
    val corLinha = MaterialTheme.colorScheme.outlineVariant
    val corMedia = MaterialTheme.colorScheme.onSurfaceVariant
    val corFundoSelecao = MaterialTheme.colorScheme.surfaceContainerLow

    fun corDe(ponto: PontoMedia): Color = when (ponto.familia) {
        Familia.ETANOL -> corEtanol
        Familia.GASOLINA -> corGasolina
        null -> corMisto
    }

    // Eixo vertical com números inteiros, incluindo a média geral.
    val menor = minOf(pontos.minOf { it.mediaKmL }, mediaGeral ?: Double.MAX_VALUE)
    val maior = maxOf(pontos.maxOf { it.mediaKmL }, mediaGeral ?: 0.0)
    val baixo = floor(menor)
    val alto = if (ceil(maior) > baixo) ceil(maior) else baixo + 1.0

    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
    ) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(
                text = stringResource(R.string.inicio_kml_titulo),
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface,
            )

            val escolhido = pontos[indice]
            val nomeCombustivel = when (escolhido.familia) {
                Familia.ETANOL -> stringResource(R.string.familia_etanol)
                Familia.GASOLINA -> stringResource(R.string.familia_gasolina)
                null -> stringResource(R.string.inicio_kml_misto)
            }
            Text(
                text = stringResource(R.string.inicio_kml_valor, Formatacao.decimal(escolhido.mediaKmL)),
                style = MaterialTheme.typography.headlineSmall,
                color = corDe(escolhido),
            )
            Text(
                text = stringResource(
                    R.string.inicio_kml_detalhe,
                    Formatacao.data(escolhido.dataHora),
                    nomeCombustivel,
                    Formatacao.inteiro(escolhido.kmRodados),
                ),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )

            Row(modifier = Modifier.fillMaxWidth().height(160.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Column(
                    modifier = Modifier.fillMaxHeight(),
                    verticalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text(
                        text = alto.roundToInt().toString(),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Text(
                        text = baixo.roundToInt().toString(),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Canvas(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .pointerInput(quantidade) {
                            detectTapGestures { toque ->
                                selecionado = indiceMaisProximo(toque.x, size.width.toFloat(), quantidade)
                            }
                        }
                        .pointerInput(quantidade) {
                            detectHorizontalDragGestures { mudanca, _ ->
                                selecionado = indiceMaisProximo(mudanca.position.x, size.width.toFloat(), quantidade)
                            }
                        },
                ) {
                    val margem = 8.dp.toPx()
                    val largura = size.width - 2 * margem
                    val altura = size.height - 2 * margem

                    fun posX(i: Int): Float = if (quantidade == 1) size.width / 2f else margem + largura * i / (quantidade - 1)
                    fun posY(valor: Double): Float = margem + altura * (1f - ((valor - baixo) / (alto - baixo)).toFloat())

                    // Linhas de apoio no mínimo e no máximo do eixo.
                    drawLine(corLinha, Offset(0f, margem), Offset(size.width, margem), strokeWidth = 1.dp.toPx())
                    drawLine(corLinha, Offset(0f, size.height - margem), Offset(size.width, size.height - margem), strokeWidth = 1.dp.toPx())

                    // Média geral, tracejada.
                    if (mediaGeral != null) {
                        val y = posY(mediaGeral)
                        drawLine(
                            color = corMedia,
                            start = Offset(0f, y),
                            end = Offset(size.width, y),
                            strokeWidth = 1.dp.toPx(),
                            pathEffect = PathEffect.dashPathEffect(floatArrayOf(10f, 10f)),
                        )
                    }

                    // Linha ligando os trechos.
                    for (i in 0 until quantidade - 1) {
                        drawLine(
                            color = corLinha,
                            start = Offset(posX(i), posY(pontos[i].mediaKmL)),
                            end = Offset(posX(i + 1), posY(pontos[i + 1].mediaKmL)),
                            strokeWidth = 1.5.dp.toPx(),
                        )
                    }

                    // Marca do ponto escolhido.
                    drawLine(
                        color = corMedia.copy(alpha = 0.5f),
                        start = Offset(posX(indice), margem),
                        end = Offset(posX(indice), size.height - margem),
                        strokeWidth = 1.dp.toPx(),
                    )

                    // Pontos coloridos pelo combustível.
                    for (i in 0 until quantidade) {
                        val centro = Offset(posX(i), posY(pontos[i].mediaKmL))
                        if (i == indice) {
                            drawCircle(corFundoSelecao, radius = 7.dp.toPx(), center = centro)
                            drawCircle(corDe(pontos[i]), radius = 7.dp.toPx(), center = centro, style = Stroke(width = 2.dp.toPx()))
                        }
                        drawCircle(corDe(pontos[i]), radius = 3.dp.toPx(), center = centro)
                    }
                }
            }

            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text(
                    text = Formatacao.data(pontos.first().dataHora),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Text(
                    text = Formatacao.data(pontos.last().dataHora),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }

            Row(horizontalArrangement = Arrangement.spacedBy(16.dp), verticalAlignment = Alignment.CenterVertically) {
                Legenda(corEtanol, stringResource(R.string.familia_etanol))
                Legenda(corGasolina, stringResource(R.string.familia_gasolina))
                Legenda(corMisto, stringResource(R.string.inicio_kml_misto))
            }
            Text(
                text = stringResource(R.string.inicio_kml_dica),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun Legenda(cor: Color, texto: String) {
    Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(modifier = Modifier.size(10.dp).background(cor, CircleShape))
        Text(
            text = texto,
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

/** Qual ponto está mais perto da posição horizontal tocada. */
private fun indiceMaisProximo(x: Float, larguraTotal: Float, quantidade: Int): Int {
    if (quantidade <= 1) return 0
    val margem = 8f * (larguraTotal / 360f).coerceAtLeast(1f)
    val fracao = ((x - margem) / (larguraTotal - 2 * margem)).coerceIn(0f, 1f)
    return (fracao * (quantidade - 1)).roundToInt().coerceIn(0, quantidade - 1)
}
