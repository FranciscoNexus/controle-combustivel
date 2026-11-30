package com.uso.combustivel

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import com.uso.combustivel.ui.BordoApp
import com.uso.combustivel.ui.BordoTheme

/** Única tela do app: o Compose desenha tudo a partir de [BordoApp]. */
class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        setContent {
            BordoTheme {
                BordoApp()
            }
        }
    }
}
