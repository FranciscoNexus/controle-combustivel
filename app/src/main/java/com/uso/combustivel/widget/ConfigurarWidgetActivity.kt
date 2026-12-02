package com.uso.combustivel.widget

import android.appwidget.AppWidgetManager
import android.content.Context
import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.glance.appwidget.GlanceAppWidgetManager
import androidx.glance.appwidget.state.getAppWidgetState
import androidx.glance.appwidget.state.updateAppWidgetState
import androidx.glance.state.PreferencesGlanceStateDefinition
import com.uso.combustivel.R
import com.uso.combustivel.ui.BordoTheme
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

/** Abre ao adicionar o widget (e ao reconfigurar): o usuário marca o que ele vai mostrar. */
class ConfigurarWidgetActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        // Se o usuário sair sem salvar, o Android desiste de adicionar o widget.
        setResult(RESULT_CANCELED)

        val idWidget = intent?.extras?.getInt(AppWidgetManager.EXTRA_APPWIDGET_ID, AppWidgetManager.INVALID_APPWIDGET_ID)
            ?: AppWidgetManager.INVALID_APPWIDGET_ID
        if (idWidget == AppWidgetManager.INVALID_APPWIDGET_ID) {
            finish()
            return
        }

        setContent {
            BordoTheme {
                TelaConfigurarWidget(
                    idWidget = idWidget,
                    aoConcluir = {
                        setResult(RESULT_OK, Intent().putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, idWidget))
                        finish()
                    },
                )
            }
        }
    }
}

@Composable
private fun TelaConfigurarWidget(idWidget: Int, aoConcluir: () -> Unit) {
    val contexto = LocalContext.current
    val escopo = rememberCoroutineScope()
    // null enquanto carrega o que o widget já mostra (na reconfiguração).
    var marcadas by rememberSaveable { mutableStateOf<List<String>?>(null) }
    var salvando by rememberSaveable { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        if (marcadas == null) marcadas = lerOpcoesAtuais(contexto, idWidget).map { it.name }
    }

    Scaffold { margens ->
        Column(
            modifier = Modifier
                .padding(margens)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(
                text = stringResource(R.string.widget_config_titulo),
                style = MaterialTheme.typography.headlineMedium,
                color = MaterialTheme.colorScheme.onSurface,
            )
            Text(
                text = stringResource(R.string.widget_config_dica),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )

            val atuais = marcadas
            if (atuais != null) {
                for (opcao in OpcaoWidget.entries) {
                    val marcada = opcao.name in atuais
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .toggleable(
                                value = marcada,
                                role = Role.Checkbox,
                                onValueChange = { ligar ->
                                    marcadas = if (ligar) atuais + opcao.name else atuais - opcao.name
                                },
                            )
                            .padding(vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Checkbox(checked = marcada, onCheckedChange = null)
                        Column {
                            Text(
                                text = stringResource(opcao.titulo),
                                style = MaterialTheme.typography.bodyLarge,
                                color = MaterialTheme.colorScheme.onSurface,
                            )
                            Text(
                                text = stringResource(opcao.descricao),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }

                Button(
                    onClick = {
                        salvando = true
                        escopo.launch {
                            val escolhidas = OpcaoWidget.entries.filter { it.name in atuais }.toSet()
                            salvarOpcoes(contexto, idWidget, escolhidas)
                            aoConcluir()
                        }
                    },
                    enabled = atuais.isNotEmpty() && !salvando,
                    modifier = Modifier.fillMaxWidth(),
                ) { Text(stringResource(R.string.widget_config_salvar)) }
            }
        }
    }
}

private suspend fun lerOpcoesAtuais(contexto: Context, idWidget: Int): Set<OpcaoWidget> = try {
    val glanceId = GlanceAppWidgetManager(contexto).getGlanceIdBy(idWidget)
    OpcoesDoWidget.ler(getAppWidgetState(contexto, PreferencesGlanceStateDefinition, glanceId))
} catch (e: CancellationException) {
    throw e
} catch (e: Exception) {
    OpcoesDoWidget.PADRAO
}

private suspend fun salvarOpcoes(contexto: Context, idWidget: Int, opcoes: Set<OpcaoWidget>) {
    val glanceId = GlanceAppWidgetManager(contexto).getGlanceIdBy(idWidget)
    updateAppWidgetState(contexto, glanceId) { OpcoesDoWidget.gravar(it, opcoes) }
    BordoWidget().update(contexto, glanceId)
}
