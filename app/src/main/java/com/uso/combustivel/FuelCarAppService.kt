package com.uso.combustivel

import android.content.Context
import android.content.Intent
import androidx.car.app.CarAppService
import androidx.car.app.CarContext
import androidx.car.app.Screen
import androidx.car.app.Session
import androidx.car.app.SessionInfo
import androidx.car.app.model.Action
import androidx.car.app.model.Pane
import androidx.car.app.model.PaneTemplate
import androidx.car.app.model.Row
import androidx.car.app.model.Template
import androidx.car.app.validation.HostValidator

class FuelCarAppService : CarAppService() {
    override fun createHostValidator(): HostValidator {
        return HostValidator.ALLOW_ALL_HOSTS_VALIDATOR
    }

    override fun onCreateSession(sessionInfo: SessionInfo): Session {
        return object : Session() {
            override fun onCreateScreen(intent: Intent): Screen {
                return FuelScreen(carContext)
            }
        }
    }
}

class FuelScreen(carContext: CarContext) : Screen(carContext) {
    override fun onGetTemplate(): Template {
        val prefs = carContext.getSharedPreferences("FuelData", Context.MODE_PRIVATE)
        val media = prefs.getFloat("ultima_media", 0f)
        val gasto = prefs.getFloat("ultimo_gasto", 0f)
        val custoKm = prefs.getFloat("custo_km", 0f)

        val rowMedia = Row.Builder()
            .setTitle("Média de Consumo")
            .addText(if (media > 0) "%.2f km/L".format(media) else "Nenhum dado registrado")
            .build()

        val rowCustos = Row.Builder()
            .setTitle("Último Abastecimento e Custo/Km")
            .addText("Gasto: R$ %.2f | Custo: R$ %.2f/km".format(gasto, custoKm))
            .build()

        val pane = Pane.Builder()
            .addRow(rowMedia)
            .addRow(rowCustos)
            .addAction(
                Action.Builder()
                    .setTitle("Atualizar Tela")
                    .setOnClickListener { invalidate() }
                    .build()
            )
            .build()

        return PaneTemplate.Builder(pane)
            .setTitle("Controle de Combustível")
            .build()
    }
}
