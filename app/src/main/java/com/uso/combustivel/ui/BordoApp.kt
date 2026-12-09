package com.uso.combustivel.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.List
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Build
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.uso.combustivel.MainActivity
import com.uso.combustivel.R
import com.uso.combustivel.dominio.EstadoObd2
import com.uso.combustivel.obd2.Obd2Estado

private enum class Aba(val rotulo: Int, val icone: ImageVector) {
    INICIO(R.string.aba_inicio, Icons.Filled.Home),
    ABASTECER(R.string.aba_abastecer, Icons.Filled.Add),
    HISTORICO(R.string.aba_historico, Icons.AutoMirrored.Filled.List),
    OBD2(R.string.aba_obd2, Icons.Filled.Build),
}

/** Raiz do app: cabeçalho com a engrenagem, as 4 abas embaixo e a tela de Configurações. */
@Composable
fun BordoApp(abaPedida: String? = null, aoAtenderPedido: () -> Unit = {}) {
    val modelo: BordoViewModel = viewModel()
    val modeloAbastecer: AbastecerViewModel = viewModel()
    val modeloHistorico: HistoricoViewModel = viewModel()
    val formAbastecer by modeloAbastecer.form.collectAsStateWithLifecycle()
    val editando = formAbastecer.editandoId != null
    val abas = Aba.entries
    var abaAtual by rememberSaveable { mutableIntStateOf(0) }
    var mostrandoConfiguracoes by rememberSaveable { mutableStateOf(false) }
    val tecladoAberto = WindowInsets.ime.getBottom(LocalDensity.current) > 0

    // OBD2: busca ao abrir o app (não quando o app foi aberto pelo widget), faixa de estado e permissões.
    val controleObd2 = rememberControleObd2(buscarAoAbrir = abaPedida == null)
    val estadoObd2 by Obd2Estado.estado.collectAsStateWithLifecycle()
    // O erro de conexão na aba Início fica até o usuário dispensar; volta a valer quando houver nova tentativa.
    var erroObd2Dispensado by rememberSaveable { mutableStateOf(false) }
    val obd2Ativo = estadoObd2 is EstadoObd2.Procurando || estadoObd2 is EstadoObd2.Conectando ||
        estadoObd2 is EstadoObd2.Conectado
    LaunchedEffect(obd2Ativo) { if (obd2Ativo) erroObd2Dispensado = false }

    // Pedido de quem abriu o app (o widget abre direto na aba Abastecer).
    LaunchedEffect(abaPedida) {
        if (abaPedida == MainActivity.ABRIR_ABASTECER) {
            abaAtual = Aba.ABASTECER.ordinal
            mostrandoConfiguracoes = false
        }
        if (abaPedida != null) aoAtenderPedido()
    }

    if (mostrandoConfiguracoes) {
        TelaConfiguracoes(modelo = modelo, aoVoltar = { mostrandoConfiguracoes = false })
        return
    }

    val titulo = stringResource(
        when (abas[abaAtual]) {
            Aba.INICIO -> R.string.inicio_titulo
            Aba.ABASTECER -> if (editando) R.string.abastecer_titulo_editar else R.string.abastecer_titulo
            Aba.HISTORICO -> R.string.historico_titulo
            Aba.OBD2 -> R.string.obd2_titulo
        },
    )

    Scaffold(
        topBar = {
            Column {
                Cabecalho(titulo = titulo, aoAbrirConfiguracoes = { mostrandoConfiguracoes = true })
                FaixaObd2(
                    estado = estadoObd2,
                    controle = controleObd2,
                    naAbaInicio = abas[abaAtual] == Aba.INICIO,
                    naAbaObd2 = abas[abaAtual] == Aba.OBD2,
                    erroDispensado = erroObd2Dispensado,
                    aoDispensarErro = { erroObd2Dispensado = true },
                )
            }
        },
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
            Aba.OBD2 -> TelaObd2(controleObd2, moldura)
        }
    }
}

/** Título da aba à esquerda e a engrenagem das Configurações à direita (visível em qualquer aba). */
@Composable
private fun Cabecalho(titulo: String, aoAbrirConfiguracoes: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .statusBarsPadding()
            .padding(start = 16.dp, end = 4.dp, top = 8.dp, bottom = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Text(
            text = titulo,
            style = MaterialTheme.typography.headlineMedium,
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
        IconButton(onClick = aoAbrirConfiguracoes) {
            Icon(
                imageVector = Icons.Filled.Settings,
                contentDescription = stringResource(R.string.configuracoes_titulo),
            )
        }
    }
}
