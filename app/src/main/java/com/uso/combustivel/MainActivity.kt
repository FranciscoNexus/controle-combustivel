package com.uso.combustivel

import android.content.Context
import android.os.Bundle
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity

class MainActivity : AppCompatActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        val prefs = getSharedPreferences("FuelData", Context.MODE_PRIVATE)

        val layout = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(48, 48, 48, 48)
        }

        val title = TextView(this).apply {
            text = "Registrar Abastecimento"
            textSize = 22f
            setPadding(0, 0, 0, 32)
        }

        val inputKm = EditText(this).apply {
            hint = "Km rodados desde o último tanque (ex: 420.5)"
            inputType = android.text.InputType.TYPE_CLASS_NUMBER or android.text.InputType.TYPE_NUMBER_FLAG_DECIMAL
        }

        val inputLitros = EditText(this).apply {
            hint = "Litros abastecidos (ex: 35.2)"
            inputType = android.text.InputType.TYPE_CLASS_NUMBER or android.text.InputType.TYPE_NUMBER_FLAG_DECIMAL
        }

        val inputValor = EditText(this).apply {
            hint = "Valor total gasto em R$ (ex: 205.00)"
            inputType = android.text.InputType.TYPE_CLASS_NUMBER or android.text.InputType.TYPE_NUMBER_FLAG_DECIMAL
        }

        val btnSalvar = Button(this).apply {
            text = "Salvar e Atualizar Android Auto"
            setOnClickListener {
                val km = inputKm.text.toString().toFloatOrNull() ?: 0f
                val litros = inputLitros.text.toString().toFloatOrNull() ?: 0f
                val valor = inputValor.text.toString().toFloatOrNull() ?: 0f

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
                    Toast.makeText(this@MainActivity, "Salvo! Média: %.2f km/L".format(media), Toast.LENGTH_LONG).show()
                    inputKm.text.clear()
                    inputLitros.text.clear()
                    inputValor.text.clear()
                } else {
                    Toast.makeText(this@MainActivity, "Preencha Km e Litros corretamente", Toast.LENGTH_SHORT).show()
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
