package com.uso.combustivel

import android.content.Context
import android.os.Bundle
import android.text.InputType
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity

// Tela provisória da fase 1: só garante que o app compila e abre.
// Será substituída por banco de dados + telas novas nas fases 2 e 3.
class MainActivity : AppCompatActivity() {

    // Aceita vírgula ou ponto como separador decimal (teclado brasileiro).
    private fun EditText.numero(): Float =
        text.toString().trim().replace(',', '.').toFloatOrNull() ?: 0f

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        val prefs = getSharedPreferences("FuelData", Context.MODE_PRIVATE)
        val tipoNumero = InputType.TYPE_CLASS_NUMBER or InputType.TYPE_NUMBER_FLAG_DECIMAL

        val layout = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(48, 48, 48, 48)
        }

        val title = TextView(this).apply {
            text = getString(R.string.registrar_titulo)
            textSize = 22f
            setPadding(0, 0, 0, 32)
        }

        val inputKm = EditText(this).apply {
            hint = getString(R.string.hint_km)
            inputType = tipoNumero
        }

        val inputLitros = EditText(this).apply {
            hint = getString(R.string.hint_litros)
            inputType = tipoNumero
        }

        val inputValor = EditText(this).apply {
            hint = getString(R.string.hint_valor)
            inputType = tipoNumero
        }

        val btnSalvar = Button(this).apply {
            text = getString(R.string.botao_salvar)
            setOnClickListener {
                val km = inputKm.numero()
                val litros = inputLitros.numero()
                val valor = inputValor.numero()

                if (km > 0 && litros > 0) {
                    val media = km / litros
                    val custoPorKm = if (valor > 0) valor / km else 0f

                    prefs.edit().apply {
                        putFloat("ultima_media", media)
                        putFloat("ultimo_gasto", valor)
                        putFloat("custo_km", custoPorKm)
                        putFloat("ultimo_km", km)
                        apply()
                    }
                    Toast.makeText(
                        this@MainActivity,
                        getString(R.string.msg_salvo, media),
                        Toast.LENGTH_LONG
                    ).show()
                    inputKm.text.clear()
                    inputLitros.text.clear()
                    inputValor.text.clear()
                } else {
                    Toast.makeText(
                        this@MainActivity,
                        getString(R.string.msg_preencha),
                        Toast.LENGTH_SHORT
                    ).show()
                }
            }
        }

        layout.addView(title)
        layout.addView(inputKm)
        layout.addView(inputLitros)
        layout.addView(inputValor)
        layout.addView(btnSalvar)

        setContentView(layout)
    }
}
