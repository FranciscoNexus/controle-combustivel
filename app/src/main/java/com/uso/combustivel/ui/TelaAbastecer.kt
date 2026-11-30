@file:OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)

package com.uso.combustivel.ui

import android.Manifest
import android.app.Activity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimePicker
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.uso.combustivel.R
import com.uso.combustivel.dominio.AvisoOdometro
import com.uso.combustivel.dominio.CampoPreco
import com.uso.combustivel.dominio.Combustivel
import com.uso.combustivel.dominio.FormaPagamento
import com.uso.combustivel.dominio.avisoDeOdometro
import com.uso.combustivel.dominio.ordenar
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneOffset
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private enum class Seletor { NENHUM, DATA, HORA }

/** Tela de lançamento. Nada do que foi digitado é apagado até o abastecimento ser salvo. */
@Composable
fun TelaAbastecer(
    modelo: AbastecerViewModel,
    aoSairDaEdicao: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val form by modelo.form.collectAsStateWithLifecycle()
    val resultado by modelo.resultado.collectAsStateWithLifecycle()
    val historico by modelo.historico.collectAsStateWithLifecycle()
    val erro by modelo.erro.collectAsStateWithLifecycle()
    val editando = form.editandoId != null

    val contexto = LocalContext.current
    val foco = LocalFocusManager.current
    val rolagem = rememberScrollState()
    var seletor by remember { mutableStateOf(Seletor.NENHUM) }
    var diaEscolhido by remember { mutableStateOf<LocalDate?>(null) }

    val escopo = rememberCoroutineScope()
    var agoraNaTela by remember { mutableStateOf(LocalDateTime.now()) }

    // Aviso do sistema "Ativar localização?": um toque em Ativar liga o GPS sem sair do app.
    val ativarLocalizacao = rememberLauncherForActivityResult(ActivityResultContracts.StartIntentSenderForResult()) { retorno ->
        if (retorno.resultCode == Activity.RESULT_OK) modelo.detectarLocalizacao() else modelo.localizacaoDesligada()
    }

    // Confere se a localização do celular está ligada; se não estiver, pede para ativar.
    val buscarLocalizacao: () -> Unit = {
        escopo.launch {
            when (val configuracao = Localizador.verificarConfiguracao(contexto)) {
                is ConfiguracaoGps.PrecisaAtivar -> ativarLocalizacao.launch(configuracao.pedido)
                ConfiguracaoGps.Ligada -> modelo.detectarLocalizacao()
                ConfiguracaoGps.Indisponivel -> modelo.detectarLocalizacao()
            }
        }
    }

    val pedirPermissao = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { concedida ->
        if (concedida) buscarLocalizacao() else modelo.semPermissao()
    }

    // Relógio da tela: só para mostrar a hora de agora (ao salvar vale o horário exato).
    LaunchedEffect(Unit) {
        while (true) {
            delay(10_000)
            agoraNaTela = LocalDateTime.now()
        }
    }

    // Ao abrir a tela: se a permissão já foi dada, reconhece o posto sozinho.
    LaunchedEffect(Unit) {
        if (Localizador.temPermissao(contexto)) modelo.detectarAoEntrar()
    }
    // Depois de salvar, volta ao topo para o resultado aparecer.
    LaunchedEffect(resultado) {
        if (resultado != null) rolagem.animateScrollTo(0)
    }

    Column(
        modifier = modifier
            .imePadding()
            .verticalScroll(rolagem)
            .padding(horizontal = 16.dp, vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Text(
            text = stringResource(if (editando) R.string.abastecer_titulo_editar else R.string.abastecer_titulo),
            style = MaterialTheme.typography.headlineMedium,
            color = MaterialTheme.colorScheme.onSurface,
        )

        if (!editando) {
            resultado?.let { CartaoResultado(it, modelo::fecharResultado) }
        }

        // ---------- Odômetro ----------
        val ultimo = remember(historico) { ordenar(historico).lastOrNull() }
        val dataEfetiva = if (form.dataHoraManual) form.dataHora else LocalDateTime.now()
        val aviso = form.odometroKm?.let { avisoDeOdometro(historico, it, dataEfetiva, form.editandoId) }
        Secao(R.string.abastecer_secao_odometro) {
            val apoio = when (aviso) {
                AvisoOdometro.MENOR_QUE_ANTERIOR -> stringResource(R.string.aviso_odometro_menor)
                AvisoOdometro.MAIOR_QUE_SEGUINTE -> stringResource(R.string.aviso_odometro_maior)
                null -> if (ultimo != null) {
                    stringResource(R.string.abastecer_ultimo_registro, Formatacao.inteiro(ultimo.odometroKm))
                } else {
                    stringResource(R.string.abastecer_primeiro_registro)
                }
            }
            OutlinedTextField(
                value = form.odometro,
                onValueChange = modelo::mudarOdometro,
                label = { Text(stringResource(R.string.abastecer_odometro_label)) },
                suffix = { Text("km") },
                supportingText = { Text(apoio) },
                isError = aviso != null,
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number, imeAction = ImeAction.Next),
                modifier = Modifier.fillMaxWidth(),
            )
        }

        // ---------- Combustível e tanque ----------
        Secao(R.string.abastecer_secao_combustivel) {
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                for (c in Combustivel.values()) {
                    FilterChip(
                        selected = form.combustivel == c,
                        onClick = { modelo.escolherCombustivel(c) },
                        label = { Text(nomeDe(c)) },
                    )
                }
            }
            Text(
                text = stringResource(R.string.abastecer_tanque),
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(
                    selected = form.tanqueCheio,
                    onClick = { modelo.escolherTanque(true) },
                    label = { Text(stringResource(R.string.tanque_cheio)) },
                )
                FilterChip(
                    selected = !form.tanqueCheio,
                    onClick = { modelo.escolherTanque(false) },
                    label = { Text(stringResource(R.string.tanque_parcial)) },
                )
            }
        }

        // ---------- Litros, preço e valor ----------
        Secao(R.string.abastecer_secao_valores) {
            Text(
                text = stringResource(R.string.abastecer_valores_dica),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )

            fun calculado(campo: CampoPreco, texto: String): Boolean =
                form.editados.size >= 2 && campo !in form.editados && texto.isNotBlank()

            val textoCalculado = stringResource(R.string.campo_calculado)
            val textoSugestao = stringResource(R.string.campo_preco_sugerido)

            CampoDecimal(
                valor = form.litros,
                aoMudar = { modelo.mudarCampo(CampoPreco.LITROS, it) },
                rotulo = R.string.campo_litros,
                sufixo = R.string.unidade_litros,
                apoio = if (calculado(CampoPreco.LITROS, form.litros)) textoCalculado else null,
            )
            CampoDecimal(
                valor = form.preco,
                aoMudar = { modelo.mudarCampo(CampoPreco.PRECO, it) },
                rotulo = R.string.campo_preco,
                sufixo = R.string.unidade_reais_litro,
                apoio = when {
                    calculado(CampoPreco.PRECO, form.preco) -> textoCalculado
                    form.precoAutomatico && form.preco.isNotBlank() -> textoSugestao
                    else -> null
                },
            )
            CampoDecimal(
                valor = form.valor,
                aoMudar = { modelo.mudarCampo(CampoPreco.VALOR, it) },
                rotulo = R.string.campo_valor_pago,
                sufixo = R.string.unidade_reais,
                apoio = if (calculado(CampoPreco.VALOR, form.valor)) textoCalculado else null,
            )

            val bruto = form.brutoCentavos
            val pago = form.valorCentavos
            val apoioBruto = when {
                form.brutoInvalido -> stringResource(R.string.abastecer_bruto_invalido)
                bruto != null && pago != null && bruto > pago ->
                    stringResource(R.string.abastecer_desconto, Formatacao.moeda(bruto - pago))
                else -> null
            }
            CampoDecimal(
                valor = form.bruto,
                aoMudar = modelo::mudarBruto,
                rotulo = R.string.campo_bruto,
                sufixo = R.string.unidade_reais,
                apoio = apoioBruto,
                erro = form.brutoInvalido,
                ultimo = true,
            )
        }

        // ---------- Data e hora ----------
        Secao(R.string.abastecer_secao_data_hora) {
            Text(
                text = if (form.dataHoraManual) {
                    Formatacao.dataHora(form.dataHora)
                } else {
                    stringResource(R.string.abastecer_data_hora_agora, Formatacao.dataHora(agoraNaTela))
                },
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurface,
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(onClick = { seletor = Seletor.DATA }) {
                    Text(stringResource(R.string.botao_alterar))
                }
                if (form.dataHoraManual && !editando) {
                    TextButton(onClick = modelo::usarAgora) {
                        Text(stringResource(R.string.botao_usar_agora))
                    }
                }
            }
        }

        // ---------- Posto e pagamento ----------
        Secao(R.string.abastecer_secao_posto) {
            // Na edição o posto e a localização gravados são mantidos: só o nome pode ser mudado.
            if (!editando) {
            val textoStatus = if (form.dataHoraManual) {
                R.string.local_data_manual
            } else {
                when (form.statusLocal) {
                    StatusLocal.NENHUM -> R.string.local_nenhum
                    StatusLocal.BUSCANDO -> R.string.local_buscando
                    StatusLocal.RECONHECIDO -> R.string.local_reconhecido
                    StatusLocal.NOVO -> R.string.local_novo
                    StatusLocal.SEM_PERMISSAO -> R.string.local_sem_permissao
                    StatusLocal.DESLIGADO -> R.string.local_desligado
                    StatusLocal.FALHOU -> R.string.local_falhou
                    StatusLocal.IMPRECISO -> R.string.local_impreciso
                }
            }
            Text(
                text = stringResource(textoStatus),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            if (!form.dataHoraManual && form.statusLocal == StatusLocal.BUSCANDO) {
                LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
            }
            if (!form.dataHoraManual) {
                if (form.latitude == null) {
                    OutlinedButton(
                        onClick = {
                            if (Localizador.temPermissao(contexto)) {
                                buscarLocalizacao()
                            } else {
                                pedirPermissao.launch(Manifest.permission.ACCESS_FINE_LOCATION)
                            }
                        },
                        enabled = form.statusLocal != StatusLocal.BUSCANDO,
                        modifier = Modifier.fillMaxWidth(),
                    ) { Text(stringResource(R.string.botao_usar_localizacao)) }
                } else {
                    TextButton(
                        onClick = modelo::descartarLocalizacao,
                        modifier = Modifier.fillMaxWidth(),
                    ) { Text(stringResource(R.string.botao_descartar_localizacao)) }
                }
            }
            }
            OutlinedTextField(
                value = form.posto,
                onValueChange = modelo::mudarPosto,
                label = { Text(stringResource(R.string.posto_campo)) },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )
            Text(
                text = stringResource(R.string.abastecer_pagamento),
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                for (f in FormaPagamento.values()) {
                    FilterChip(
                        selected = form.pagamento == f,
                        onClick = { modelo.escolherPagamento(f) },
                        label = { Text(nomeDe(f)) },
                    )
                }
            }
        }

        // ---------- Salvar ----------
        erro?.let {
            Text(text = it, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.error)
        }
        if (!form.valido) {
            Text(
                text = stringResource(R.string.abastecer_faltam),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Button(
            onClick = {
                foco.clearFocus()
                modelo.salvar(aoSairDaEdicao)
            },
            enabled = form.valido && !form.salvando,
            modifier = Modifier
                .fillMaxWidth()
                .height(56.dp),
        ) {
            Text(
                stringResource(
                    if (editando) R.string.botao_salvar_alteracoes else R.string.botao_salvar_abastecimento,
                ),
            )
        }
        if (editando) {
            OutlinedButton(
                onClick = {
                    foco.clearFocus()
                    modelo.cancelarEdicao()
                    aoSairDaEdicao()
                },
                modifier = Modifier.fillMaxWidth(),
            ) { Text(stringResource(R.string.botao_cancelar_edicao)) }
        }
    }

    when (seletor) {
        Seletor.DATA -> SeletorDeData(
            inicial = if (form.dataHoraManual) form.dataHora.toLocalDate() else LocalDate.now(),
            aoConfirmar = {
                diaEscolhido = it
                seletor = Seletor.HORA
            },
            aoFechar = { seletor = Seletor.NENHUM },
        )
        Seletor.HORA -> SeletorDeHora(
            inicial = if (form.dataHoraManual) form.dataHora.toLocalTime() else LocalTime.now(),
            aoConfirmar = { hora ->
                val dia = diaEscolhido ?: LocalDate.now()
                modelo.definirDataHora(LocalDateTime.of(dia, hora.withSecond(0).withNano(0)))
                seletor = Seletor.NENHUM
            },
            aoFechar = { seletor = Seletor.NENHUM },
        )
        Seletor.NENHUM -> Unit
    }
}

@Composable
private fun Secao(titulo: Int, conteudo: @Composable ColumnScope.() -> Unit) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
    ) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text(
                text = stringResource(titulo),
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface,
            )
            conteudo()
        }
    }
}

@Composable
private fun CampoDecimal(
    valor: String,
    aoMudar: (String) -> Unit,
    rotulo: Int,
    sufixo: Int,
    apoio: String?,
    erro: Boolean = false,
    ultimo: Boolean = false,
) {
    OutlinedTextField(
        value = valor,
        onValueChange = aoMudar,
        label = { Text(stringResource(rotulo)) },
        suffix = { Text(stringResource(sufixo)) },
        supportingText = if (apoio != null) {
            { Text(apoio) }
        } else {
            null
        },
        isError = erro,
        singleLine = true,
        keyboardOptions = KeyboardOptions(
            keyboardType = KeyboardType.Decimal,
            imeAction = if (ultimo) ImeAction.Done else ImeAction.Next,
        ),
        modifier = Modifier.fillMaxWidth(),
    )
}

/** Cartão fixo com o resultado do último abastecimento salvo. Só some quando o usuário fecha. */
@Composable
private fun CartaoResultado(r: ResultadoAbastecimento, aoFechar: () -> Unit) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.primaryContainer,
            contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
        ),
    ) {
        Column(modifier = Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(text = stringResource(R.string.resultado_titulo), style = MaterialTheme.typography.titleMedium)
            Text(
                text = stringResource(
                    R.string.resultado_linha_abastecimento,
                    Formatacao.inteiro(r.odometroKm),
                    Formatacao.decimal(r.litros),
                    Formatacao.moeda(r.valorPagoCentavos),
                ),
                style = MaterialTheme.typography.bodyMedium,
            )

            when (r.tipo) {
                TipoResultado.MEDIA -> {
                    Text(
                        text = stringResource(R.string.resultado_media_valor, Formatacao.decimal(r.mediaKmL ?: 0.0)),
                        style = MaterialTheme.typography.displaySmall,
                    )
                    val km = r.kmRodados
                    val litrosTrecho = r.litrosDoTrecho
                    if (km != null && litrosTrecho != null) {
                        Text(
                            text = stringResource(
                                R.string.resultado_trecho,
                                Formatacao.inteiro(km),
                                Formatacao.decimal(litrosTrecho),
                            ),
                            style = MaterialTheme.typography.bodyLarge,
                        )
                    }
                    r.custoPorKm?.let {
                        Text(
                            text = stringResource(R.string.resultado_custo_km, Formatacao.moeda(it)),
                            style = MaterialTheme.typography.bodyLarge,
                        )
                    }
                }
                TipoResultado.PARCIAL -> Text(
                    text = stringResource(R.string.resultado_parcial),
                    style = MaterialTheme.typography.bodyLarge,
                )
                TipoResultado.PONTO_DE_PARTIDA -> Text(
                    text = stringResource(R.string.resultado_partida),
                    style = MaterialTheme.typography.bodyLarge,
                )
                TipoResultado.SEM_MEDIA -> Text(
                    text = stringResource(R.string.resultado_sem_media),
                    style = MaterialTheme.typography.bodyLarge,
                )
            }

            Text(
                text = stringResource(R.string.resultado_preco, Formatacao.moeda(r.precoLitroEfetivo)),
                style = MaterialTheme.typography.bodyLarge,
            )
            if (r.descontoCentavos > 0) {
                Text(
                    text = stringResource(R.string.resultado_desconto, Formatacao.moeda(r.descontoCentavos)),
                    style = MaterialTheme.typography.bodyLarge,
                )
            }
            if (r.misto) {
                Text(text = stringResource(R.string.resultado_misto), style = MaterialTheme.typography.bodyMedium)
            }
            TextButton(onClick = aoFechar, modifier = Modifier.align(Alignment.End)) {
                Text(stringResource(R.string.resultado_fechar))
            }
        }
    }
}

@Composable
private fun SeletorDeData(inicial: LocalDate, aoConfirmar: (LocalDate) -> Unit, aoFechar: () -> Unit) {
    val estado = rememberDatePickerState(
        initialSelectedDateMillis = inicial.atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli(),
    )
    DatePickerDialog(
        onDismissRequest = aoFechar,
        confirmButton = {
            TextButton(
                onClick = {
                    val milissegundos = estado.selectedDateMillis
                    if (milissegundos != null) {
                        aoConfirmar(Instant.ofEpochMilli(milissegundos).atZone(ZoneOffset.UTC).toLocalDate())
                    } else {
                        aoFechar()
                    }
                },
            ) { Text(stringResource(R.string.botao_ok)) }
        },
        dismissButton = {
            TextButton(onClick = aoFechar) { Text(stringResource(R.string.cancelar)) }
        },
    ) {
        DatePicker(state = estado)
    }
}

@Composable
private fun SeletorDeHora(inicial: LocalTime, aoConfirmar: (LocalTime) -> Unit, aoFechar: () -> Unit) {
    val estado = rememberTimePickerState(
        initialHour = inicial.hour,
        initialMinute = inicial.minute,
        is24Hour = true,
    )
    AlertDialog(
        onDismissRequest = aoFechar,
        confirmButton = {
            TextButton(onClick = { aoConfirmar(LocalTime.of(estado.hour, estado.minute)) }) {
                Text(stringResource(R.string.botao_ok))
            }
        },
        dismissButton = {
            TextButton(onClick = aoFechar) { Text(stringResource(R.string.cancelar)) }
        },
        text = {
            Box(modifier = Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                TimePicker(state = estado)
            }
        },
    )
}
