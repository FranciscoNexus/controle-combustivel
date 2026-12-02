package com.uso.combustivel

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.uso.combustivel.ui.BordoApp
import com.uso.combustivel.ui.BordoTheme

/** Única tela do app: o Compose desenha tudo a partir de [BordoApp]. */
class MainActivity : ComponentActivity() {

    /** Aba pedida por quem abriu o app (o widget pede "abastecer"). */
    private var abaPedida by mutableStateOf<String?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        // Só na primeira abertura: ao girar a tela o pedido antigo não deve valer de novo.
        if (savedInstanceState == null) abaPedida = intent?.getStringExtra(EXTRA_ABRIR)
        setContent {
            BordoTheme {
                BordoApp(abaPedida = abaPedida, aoAtenderPedido = { abaPedida = null })
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        abaPedida = intent.getStringExtra(EXTRA_ABRIR)
    }

    companion object {
        const val EXTRA_ABRIR = "com.uso.combustivel.ABRIR"
        const val ABRIR_ABASTECER = "abastecer"
    }
}
