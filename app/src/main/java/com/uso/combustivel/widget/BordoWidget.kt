package com.uso.combustivel.widget

import android.content.Context
import android.content.Intent
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.GlanceTheme
import androidx.glance.action.clickable
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetReceiver
import androidx.glance.appwidget.action.actionStartActivity
import androidx.glance.appwidget.cornerRadius
import androidx.glance.appwidget.provideContent
import androidx.glance.background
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
import com.uso.combustivel.dominio.calcularIndicadores
import com.uso.combustivel.dominio.resumir
import com.uso.combustivel.ui.Formatacao
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.time.LocalDate

/** O que o widget mostra. */
private class DadosDoWidget(val quantidade: Int, val mediaKmL: Double?, val gastoMesCentavos: Long)

private fun carregarDados(contexto: Context): DadosDoWidget {
    val lista = Repositorio(BancoBordo.obter(contexto)).todos()
    val resumo = resumir(lista)
    val indicadores = calcularIndicadores(lista, resumo.trechos, LocalDate.now())
    return DadosDoWidget(resumo.quantidade, resumo.mediaKmL, indicadores.gastoMesAtualCentavos)
}

/** Widget da tela inicial: média geral e gasto do mês. Tocar nele abre o app direto na aba Abastecer. */
class BordoWidget : GlanceAppWidget() {

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val dados = withContext(Dispatchers.IO) { carregarDados(context) }
        provideContent {
            GlanceTheme { Conteudo(context, dados) }
        }
    }
}

class BordoWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = BordoWidget()
}

@Composable
private fun Conteudo(contexto: Context, dados: DadosDoWidget) {
    val abrirAbastecer = Intent(contexto, MainActivity::class.java).apply {
        putExtra(MainActivity.EXTRA_ABRIR, MainActivity.ABRIR_ABASTECER)
        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
    }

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
        if (dados.quantidade == 0) {
            Text(
                text = contexto.getString(R.string.widget_sem_dados),
                style = TextStyle(color = GlanceTheme.colors.onSurface, fontSize = 14.sp, fontWeight = FontWeight.Medium),
            )
        } else {
            Text(
                text = contexto.getString(R.string.widget_media_titulo),
                style = TextStyle(color = GlanceTheme.colors.onSurfaceVariant, fontSize = 12.sp),
            )
            Text(
                text = dados.mediaKmL?.let { contexto.getString(R.string.inicio_kml_valor, Formatacao.decimal(it)) } ?: "-",
                style = TextStyle(color = GlanceTheme.colors.primary, fontSize = 28.sp, fontWeight = FontWeight.Bold),
            )
            Spacer(modifier = GlanceModifier.height(4.dp))
            Text(
                text = contexto.getString(R.string.widget_gasto_mes, Formatacao.moeda(dados.gastoMesCentavos)),
                style = TextStyle(color = GlanceTheme.colors.onSurface, fontSize = 14.sp),
            )
        }
        Spacer(modifier = GlanceModifier.height(6.dp))
        Text(
            text = contexto.getString(R.string.widget_toque),
            style = TextStyle(color = GlanceTheme.colors.onSurfaceVariant, fontSize = 11.sp),
        )
    }
}
