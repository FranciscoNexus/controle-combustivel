package com.uso.combustivel.widget

import android.content.Context
import android.content.Intent
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.datastore.preferences.core.Preferences
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.GlanceTheme
import androidx.glance.LocalSize
import androidx.glance.action.clickable
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetReceiver
import androidx.glance.appwidget.SizeMode
import androidx.glance.appwidget.action.actionStartActivity
import androidx.glance.appwidget.cornerRadius
import androidx.glance.appwidget.provideContent
import androidx.glance.background
import androidx.glance.currentState
import androidx.glance.layout.Alignment
import androidx.glance.layout.Column
import androidx.glance.layout.Spacer
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.height
import androidx.glance.layout.padding
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextStyle
import com.uso.combustivel.MainActivity
import com.uso.combustivel.R
import com.uso.combustivel.dados.BancoBordo
import com.uso.combustivel.dados.Repositorio
import com.uso.combustivel.dominio.Combustivel
import com.uso.combustivel.dominio.DadosWidget
import com.uso.combustivel.dominio.calcularDadosWidget
import com.uso.combustivel.ui.Formatacao
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.time.LocalDate

/** Uma linha do widget: [rotulo] e [valor], com uma data (ou similar) opcional em [complemento]. */
private class Linha(val rotulo: String, val valor: String, val complemento: String? = null)

/** Monta as linhas dos itens marcados, na ordem da lista de opções. Itens sem valor (ainda) ficam de fora. */
private fun montarLinhas(c: Context, d: DadosWidget, opcoes: Set<OpcaoWidget>): List<Linha> =
    OpcaoWidget.entries.filter { it in opcoes }.mapNotNull { opcao ->
        val ultimo = d.ultimoAbastecimento
        when (opcao) {
            OpcaoWidget.MEDIA_GERAL -> d.mediaGeralKmL?.let {
                Linha(c.getString(R.string.widget_r_media_geral), c.getString(R.string.inicio_kml_valor, Formatacao.decimal(it)))
            }
            OpcaoWidget.MEDIA_ULTIMO -> d.mediaUltimoTrechoKmL?.let {
                Linha(
                    c.getString(R.string.widget_r_media_ultimo),
                    c.getString(R.string.inicio_kml_valor, Formatacao.decimal(it)),
                    d.dataUltimoTrecho?.let { data -> Formatacao.diaMes(data) },
                )
            }
            OpcaoWidget.COMBUSTIVEL_ULTIMO -> ultimo?.let {
                val nome = when (it.combustivel) {
                    Combustivel.ETANOL -> R.string.combustivel_etanol
                    Combustivel.GASOLINA_COMUM -> R.string.combustivel_gasolina_comum
                    Combustivel.GASOLINA_ADITIVADA -> R.string.combustivel_gasolina_aditivada
                }
                Linha(c.getString(R.string.widget_r_combustivel), c.getString(nome), Formatacao.diaMes(it.dataHora))
            }
            OpcaoWidget.GASTO_MES ->
                Linha(c.getString(R.string.widget_r_gasto_mes), Formatacao.moeda(d.gastoMesCentavos))
            OpcaoWidget.PROJECAO_MES ->
                Linha(c.getString(R.string.widget_r_projecao), Formatacao.moeda(d.projecaoMesCentavos))
            OpcaoWidget.PRECO_ULTIMO -> ultimo?.takeIf { it.litrosMl > 0 }?.let {
                Linha(c.getString(R.string.widget_r_preco), Formatacao.moeda(it.precoLitroEfetivo), Formatacao.diaMes(it.dataHora))
            }
            OpcaoWidget.ULTIMO_ABASTECIMENTO -> ultimo?.let {
                Linha(
                    c.getString(R.string.widget_r_ultimo),
                    c.getString(
                        R.string.widget_valor_ultimo,
                        Formatacao.litros(it.litrosMl.toLong()),
                        Formatacao.moeda(it.valorPagoCentavos),
                    ),
                    Formatacao.diaMes(it.dataHora),
                )
            }
            OpcaoWidget.CUSTO_KM -> d.custoPorKm?.let {
                Linha(c.getString(R.string.widget_r_custo_km), Formatacao.moeda(it))
            }
            OpcaoWidget.AUTONOMIA -> d.autonomiaKm?.let {
                Linha(
                    c.getString(R.string.widget_r_autonomia),
                    c.getString(R.string.inicio_card_autonomia_valor, Formatacao.arredondado(it)),
                )
            }
        }
    }

/** Widget da tela inicial. Cada widget mostra os itens que o usuário marcou; tocar abre a aba Abastecer. */
class BordoWidget : GlanceAppWidget() {

    // Três tamanhos de referência: quanto maior o widget, mais linhas aparecem.
    override val sizeMode = SizeMode.Responsive(
        setOf(DpSize(180.dp, 110.dp), DpSize(180.dp, 180.dp), DpSize(250.dp, 260.dp)),
    )

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val dados = withContext(Dispatchers.IO) {
            calcularDadosWidget(Repositorio(BancoBordo.obter(context)).todos(), LocalDate.now())
        }
        provideContent {
            val opcoes = OpcoesDoWidget.ler(currentState<Preferences>())
            GlanceTheme { Conteudo(context, dados, opcoes) }
        }
    }
}

class BordoWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = BordoWidget()
}

@Composable
private fun Conteudo(contexto: Context, dados: DadosWidget, opcoes: Set<OpcaoWidget>) {
    val abrirAbastecer = Intent(contexto, MainActivity::class.java).apply {
        putExtra(MainActivity.EXTRA_ABRIR, MainActivity.ABRIR_ABASTECER)
        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
    }
    val altura = LocalSize.current.height
    val maxSecundarias = when {
        altura < 140.dp -> 1
        altura < 200.dp -> 3
        altura < 270.dp -> 5
        else -> 8
    }
    val mostrarRodape = altura >= 140.dp
    val linhas = if (dados.quantidade == 0) emptyList() else montarLinhas(contexto, dados, opcoes)

    Column(
        modifier = GlanceModifier
            .fillMaxSize()
            .background(GlanceTheme.colors.widgetBackground)
            .cornerRadius(20.dp)
            .padding(14.dp)
            .clickable(actionStartActivity(abrirAbastecer)),
        verticalAlignment = Alignment.Vertical.CenterVertically,
        horizontalAlignment = Alignment.Horizontal.Start,
    ) {
        if (linhas.isEmpty()) {
            Text(
                text = contexto.getString(R.string.widget_sem_dados),
                style = TextStyle(color = GlanceTheme.colors.onSurface, fontSize = 14.sp, fontWeight = FontWeight.Medium),
            )
        } else {
            val destaque = linhas.first()
            Text(
                text = destaque.complemento?.let { contexto.getString(R.string.widget_titulo_data, destaque.rotulo, it) }
                    ?: destaque.rotulo,
                style = TextStyle(color = GlanceTheme.colors.onSurfaceVariant, fontSize = 12.sp),
            )
            Text(
                text = destaque.valor,
                style = TextStyle(
                    color = GlanceTheme.colors.primary,
                    fontSize = if (destaque.valor.length > 12) 20.sp else 28.sp,
                    fontWeight = FontWeight.Bold,
                ),
            )
            val demais = linhas.drop(1).take(maxSecundarias)
            if (demais.isNotEmpty()) Spacer(modifier = GlanceModifier.height(4.dp))
            for (linha in demais) {
                Text(
                    text = if (linha.complemento != null) {
                        contexto.getString(R.string.widget_linha_data, linha.rotulo, linha.valor, linha.complemento)
                    } else {
                        contexto.getString(R.string.widget_linha, linha.rotulo, linha.valor)
                    },
                    style = TextStyle(color = GlanceTheme.colors.onSurface, fontSize = 13.sp),
                    maxLines = 1,
                )
            }
        }
        if (mostrarRodape) {
            Spacer(modifier = GlanceModifier.height(6.dp))
            Text(
                text = contexto.getString(R.string.widget_toque),
                style = TextStyle(color = GlanceTheme.colors.onSurfaceVariant, fontSize = 11.sp),
            )
        }
    }
}
