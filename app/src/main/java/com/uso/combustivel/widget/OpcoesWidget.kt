package com.uso.combustivel.widget

import androidx.annotation.StringRes
import androidx.datastore.preferences.core.MutablePreferences
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.stringSetPreferencesKey
import com.uso.combustivel.R

/** Itens que o widget pode mostrar. A ordem aqui é a ordem na tela (o primeiro marcado vira o destaque). */
enum class OpcaoWidget(@StringRes val titulo: Int, @StringRes val descricao: Int) {
    MEDIA_GERAL(R.string.widget_op_media_geral, R.string.widget_op_media_geral_desc),
    MEDIA_ULTIMO(R.string.widget_op_media_ultimo, R.string.widget_op_media_ultimo_desc),
    COMBUSTIVEL_ULTIMO(R.string.widget_op_combustivel, R.string.widget_op_combustivel_desc),
    GASTO_MES(R.string.widget_op_gasto_mes, R.string.widget_op_gasto_mes_desc),
    PROJECAO_MES(R.string.widget_op_projecao, R.string.widget_op_projecao_desc),
    PRECO_ULTIMO(R.string.widget_op_preco, R.string.widget_op_preco_desc),
    ULTIMO_ABASTECIMENTO(R.string.widget_op_ultimo, R.string.widget_op_ultimo_desc),
    CUSTO_KM(R.string.widget_op_custo_km, R.string.widget_op_custo_km_desc),
    AUTONOMIA(R.string.widget_op_autonomia, R.string.widget_op_autonomia_desc),
}

/** Guarda, em cada widget, quais itens ele mostra. */
object OpcoesDoWidget {
    private val CHAVE = stringSetPreferencesKey("opcoes")

    val PADRAO: Set<OpcaoWidget> = setOf(
        OpcaoWidget.MEDIA_GERAL,
        OpcaoWidget.MEDIA_ULTIMO,
        OpcaoWidget.COMBUSTIVEL_ULTIMO,
        OpcaoWidget.GASTO_MES,
    )

    /** Widget ainda sem escolha (ou com escolha vazia/inválida) usa o padrão. */
    fun ler(preferencias: Preferences): Set<OpcaoWidget> {
        val salvas = preferencias[CHAVE] ?: return PADRAO
        val lidas = OpcaoWidget.entries.filter { it.name in salvas }.toSet()
        return if (lidas.isEmpty()) PADRAO else lidas
    }

    fun gravar(preferencias: MutablePreferences, opcoes: Set<OpcaoWidget>) {
        preferencias[CHAVE] = opcoes.map { it.name }.toSet()
    }
}
