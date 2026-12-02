package com.uso.combustivel.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.uso.combustivel.R
import com.uso.combustivel.dominio.Familia
import com.uso.combustivel.dominio.Numeros
import com.uso.combustivel.dominio.REGRA_DOS_70
import com.uso.combustivel.dominio.Resumo
import com.uso.combustivel.dominio.UltimosPrecos
import com.uso.combustivel.dominio.Veredito
import com.uso.combustivel.dominio.compararCombustiveis
import kotlin.math.roundToInt

/** Compara etanol e gasolina com os preços digitados (começam com os últimos pagos) e as médias reais do carro. */
@Composable
internal fun CartaoComparador(resumo: Resumo, precos: UltimosPrecos) {
    var etanol by rememberSaveable { mutableStateOf(precos.etanol?.let { Numeros.formatarPreco(it) } ?: "") }
    var gasolina by rememberSaveable { mutableStateOf(precos.gasolina?.let { Numeros.formatarPreco(it) } ?: "") }

    val mediaEtanol = resumo.porFamilia.firstOrNull { it.familia == Familia.ETANOL }?.mediaKmL
    val mediaGasolina = resumo.porFamilia.firstOrNull { it.familia == Familia.GASOLINA }?.mediaKmL
    val comparacao = remember(etanol, gasolina, mediaEtanol, mediaGasolina) {
        val e = Numeros.lerPreco(etanol)
        val g = Numeros.lerPreco(gasolina)
        if (e != null && g != null) compararCombustiveis(e, g, mediaEtanol, mediaGasolina) else null
    }

    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
    ) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text(
                text = stringResource(R.string.inicio_comp_titulo),
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface,
            )
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                OutlinedTextField(
                    value = etanol,
                    onValueChange = { etanol = Numeros.filtrarDecimal(it, 3) },
                    label = { Text(stringResource(R.string.familia_etanol)) },
                    prefix = { Text(stringResource(R.string.inicio_comp_prefixo)) },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    modifier = Modifier.weight(1f),
                )
                OutlinedTextField(
                    value = gasolina,
                    onValueChange = { gasolina = Numeros.filtrarDecimal(it, 3) },
                    label = { Text(stringResource(R.string.familia_gasolina)) },
                    prefix = { Text(stringResource(R.string.inicio_comp_prefixo)) },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    modifier = Modifier.weight(1f),
                )
            }

            if (comparacao == null) {
                Text(
                    text = stringResource(R.string.inicio_comp_dica),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            } else {
                Text(
                    text = stringResource(
                        when (comparacao.veredito) {
                            Veredito.ETANOL -> R.string.inicio_comp_veredito_etanol
                            Veredito.GASOLINA -> R.string.inicio_comp_veredito_gasolina
                            Veredito.EMPATE -> R.string.inicio_comp_veredito_empate
                        },
                    ),
                    style = MaterialTheme.typography.headlineSmall,
                    color = MaterialTheme.colorScheme.primary,
                )

                val custoE = comparacao.custoKmEtanol
                val custoG = comparacao.custoKmGasolina
                if (comparacao.baseadoNoCarro && custoE != null && custoG != null && mediaEtanol != null && mediaGasolina != null) {
                    LinhaTexto(
                        stringResource(
                            R.string.inicio_comp_custo_km,
                            stringResource(R.string.familia_etanol),
                            Formatacao.moeda(custoE),
                            Formatacao.decimal(mediaEtanol),
                        ),
                    )
                    LinhaTexto(
                        stringResource(
                            R.string.inicio_comp_custo_km,
                            stringResource(R.string.familia_gasolina),
                            Formatacao.moeda(custoG),
                            Formatacao.decimal(mediaGasolina),
                        ),
                    )
                    if (comparacao.veredito != Veredito.EMPATE) {
                        val aFavorDe = stringResource(
                            if (comparacao.veredito == Veredito.ETANOL) R.string.inicio_comp_favor_etanol else R.string.inicio_comp_favor_gasolina,
                        )
                        LinhaTexto(
                            stringResource(
                                R.string.inicio_comp_diferenca,
                                Formatacao.moeda(Math.abs(custoE - custoG) * 100.0),
                                aFavorDe,
                            ),
                        )
                    }
                    LinhaTexto(
                        stringResource(
                            R.string.inicio_comp_equilibrio_carro,
                            Formatacao.percentual(comparacao.pontoDeEquilibrio),
                            Formatacao.percentual(comparacao.relacaoAtual),
                        ),
                        secundario = true,
                    )
                    LinhaTexto(
                        stringResource(
                            if (comparacao.etanolPelaRegraDos70) R.string.inicio_comp_regra70_sim else R.string.inicio_comp_regra70_nao,
                            (REGRA_DOS_70 * 100).roundToInt(),
                        ),
                        secundario = true,
                    )
                } else {
                    LinhaTexto(
                        stringResource(
                            R.string.inicio_comp_equilibrio_regra,
                            (REGRA_DOS_70 * 100).roundToInt(),
                            Formatacao.percentual(comparacao.relacaoAtual),
                        ),
                        secundario = true,
                    )
                }
            }
        }
    }
}

@Composable
private fun LinhaTexto(texto: String, secundario: Boolean = false) {
    Text(
        text = texto,
        style = if (secundario) MaterialTheme.typography.bodySmall else MaterialTheme.typography.bodyLarge,
        color = if (secundario) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurface,
    )
}
