package com.uso.combustivel.ui

import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.List
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Home
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.viewmodel.compose.viewModel
import com.uso.combustivel.R

private enum class Aba(val rotulo: Int, val icone: ImageVector) {
    INICIO(R.string.aba_inicio, Icons.Filled.Home),
    ABASTECER(R.string.aba_abastecer, Icons.Filled.Add),
    HISTORICO(R.string.aba_historico, Icons.AutoMirrored.Filled.List),
}

/** Raiz do app: barra de navegação embaixo com as 3 abas. */
@Composable
fun BordoApp() {
    val modelo: BordoViewModel = viewModel()
    val modeloAbastecer: AbastecerViewModel = viewModel()
    val modeloHistorico: HistoricoViewModel = viewModel()
    val abas = Aba.entries
    var abaAtual by rememberSaveable { mutableIntStateOf(0) }
    val tecladoAberto = WindowInsets.ime.getBottom(LocalDensity.current) > 0

    Scaffold(
        bottomBar = {
            NavigationBar {
                abas.forEachIndexed { indice, aba ->
                    NavigationBarItem(
                        selected = abaAtual == indice,
                        onClick = { abaAtual = indice },
                        icon = { Icon(aba.icone, contentDescription = null) },
                        label = { Text(stringResource(aba.rotulo)) },
                    )
                }
            }
        },
    ) { margens ->
        // Com o teclado aberto, a barra de baixo fica escondida atrás dele: não reserva o espaço dela,
        // senão sobra uma faixa vazia entre o conteúdo e o teclado.
        val moldura = if (tecladoAberto) {
            Modifier.padding(top = margens.calculateTopPadding())
        } else {
            Modifier.padding(margens)
        }
        when (abas[abaAtual]) {
            Aba.INICIO -> TelaInicio(modelo, moldura)
            Aba.ABASTECER -> TelaAbastecer(
                modelo = modeloAbastecer,
                aoSairDaEdicao = { abaAtual = Aba.HISTORICO.ordinal },
                modifier = moldura,
            )
            Aba.HISTORICO -> TelaHistorico(
                modelo = modeloHistorico,
                aoEditar = { abastecimento ->
                    modeloAbastecer.iniciarEdicao(abastecimento)
                    abaAtual = Aba.ABASTECER.ordinal
                },
                modifier = moldura,
            )
        }
    }
}
