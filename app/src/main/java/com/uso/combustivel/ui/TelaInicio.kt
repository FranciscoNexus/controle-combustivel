package com.uso.combustivel.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.uso.combustivel.R
import com.uso.combustivel.dominio.Familia
import com.uso.combustivel.dominio.Resumo

/** Início: resumo dos abastecimentos. (Importar, exportar e apagar ficam nas Configurações.) */
@Composable
fun TelaInicio(modelo: BordoViewModel, modifier: Modifier = Modifier) {
    val resumo by modelo.resumo.collectAsStateWithLifecycle()

    Column(
        modifier = modifier
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        val r = resumo
        if (r != null) {
            if (r.quantidade == 0) {
                Text(
                    text = stringResource(R.string.resumo_vazio),
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            } else {
                CartaoDestaque(r)
                CartaoNumeros(r)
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

@Composable
private fun CartaoNumeros(r: Resumo) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
    ) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            val linhas = mutableListOf<String>()
            linhas.add(stringResource(R.string.resumo_registros, r.quantidade))
            linhas.add(stringResource(R.string.resumo_gasto, Formatacao.moeda(r.totalPagoCentavos)))
            linhas.add(stringResource(R.string.resumo_litros, Formatacao.litros(r.totalLitrosMl)))
            r.precoMedioLitro?.let { linhas.add(stringResource(R.string.resumo_preco_litro, Formatacao.moeda(it))) }
            r.custoPorKm?.let { linhas.add(stringResource(R.string.resumo_custo_km, Formatacao.moeda(it))) }
            if (r.descontoTotalCentavos > 0) {
                linhas.add(stringResource(R.string.resumo_desconto, Formatacao.moeda(r.descontoTotalCentavos)))
            }
            linhas.add(stringResource(R.string.resumo_trechos, r.trechos.size, r.trechosMistos))
            for (f in r.porFamilia) {
                val nome = stringResource(if (f.familia == Familia.ETANOL) R.string.familia_etanol else R.string.familia_gasolina)
                linhas.add(
                    stringResource(
                        R.string.resumo_familia,
                        nome,
                        f.mediaKmL?.let { Formatacao.decimal(it) } ?: "-",
                        f.custoPorKm?.let { Formatacao.moeda(it) } ?: "-",
                        f.trechos,
                    ),
                )
            }
            for (linha in linhas) {
                Text(
                    text = linha,
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurface,
                )
            }
        }
    }
}
