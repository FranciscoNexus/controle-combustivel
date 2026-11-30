package com.uso.combustivel.ui

import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import com.uso.combustivel.R
import com.uso.combustivel.dominio.Combustivel
import com.uso.combustivel.dominio.FormaPagamento

/** Nomes em português para mostrar nas telas. */
@Composable
fun nomeDe(combustivel: Combustivel): String = stringResource(
    when (combustivel) {
        Combustivel.ETANOL -> R.string.combustivel_etanol
        Combustivel.GASOLINA_COMUM -> R.string.combustivel_gasolina_comum
        Combustivel.GASOLINA_ADITIVADA -> R.string.combustivel_gasolina_aditivada
    },
)

@Composable
fun nomeDe(forma: FormaPagamento): String = stringResource(
    when (forma) {
        FormaPagamento.DINHEIRO -> R.string.pagamento_dinheiro
        FormaPagamento.PIX -> R.string.pagamento_pix
        FormaPagamento.DEBITO -> R.string.pagamento_debito
        FormaPagamento.CREDITO -> R.string.pagamento_credito
        FormaPagamento.OUTRO -> R.string.pagamento_outro
    },
)
