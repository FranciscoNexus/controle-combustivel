package com.uso.combustivel.ui

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.location.Location
import android.location.LocationListener
import android.location.LocationManager
import android.os.Build
import android.os.Bundle
import android.os.CancellationSignal
import android.os.Looper
import androidx.activity.result.IntentSenderRequest
import androidx.core.content.ContextCompat
import com.google.android.gms.common.api.ResolvableApiException
import com.google.android.gms.location.LocationRequest
import com.google.android.gms.location.LocationServices
import com.google.android.gms.location.LocationSettingsRequest
import com.google.android.gms.location.Priority
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.coroutines.resume

sealed interface ResultadoGps {
    data class Obtida(val latitude: Double, val longitude: Double, val precisaoMetros: Float) : ResultadoGps
    object Desligado : ResultadoGps
    object Falhou : ResultadoGps
}

/** Resultado de "a localização do celular está ligada?". */
sealed interface ConfiguracaoGps {
    object Ligada : ConfiguracaoGps

    /** Está desligada, mas o sistema pode perguntar "Ativar localização?" com um toque. */
    data class PrecisaAtivar(val pedido: IntentSenderRequest) : ConfiguracaoGps

    /** Sem como perguntar (por exemplo, sem serviços do Google). */
    object Indisponivel : ConfiguracaoGps
}

/** Pega a localização atual com o GPS nativo do Android (sem serviços pagos nem bibliotecas extras). */
object Localizador {

    fun temPermissao(contexto: Context): Boolean =
        ContextCompat.checkSelfPermission(contexto, Manifest.permission.ACCESS_FINE_LOCATION) ==
            PackageManager.PERMISSION_GRANTED

    /**
     * Confere se a localização do celular está ligada. Se não estiver, devolve o pedido para mostrar
     * o aviso do sistema "Ativar localização?" (o Android não deixa nenhum app ligar sem esse toque).
     */
    suspend fun verificarConfiguracao(contexto: Context): ConfiguracaoGps =
        suspendCancellableCoroutine<ConfiguracaoGps> { cont ->
            try {
                val pedido = LocationRequest.Builder(Priority.PRIORITY_HIGH_ACCURACY, 5_000L).build()
                val configuracao = LocationSettingsRequest.Builder()
                    .addLocationRequest(pedido)
                    .setAlwaysShow(true)
                    .build()
                LocationServices.getSettingsClient(contexto).checkLocationSettings(configuracao)
                    .addOnSuccessListener {
                        if (cont.isActive) cont.resume(ConfiguracaoGps.Ligada)
                    }
                    .addOnFailureListener { erro ->
                        val resposta: ConfiguracaoGps = if (erro is ResolvableApiException) {
                            ConfiguracaoGps.PrecisaAtivar(IntentSenderRequest.Builder(erro.resolution).build())
                        } else {
                            ConfiguracaoGps.Indisponivel
                        }
                        if (cont.isActive) cont.resume(resposta)
                    }
            } catch (e: Exception) {
                if (cont.isActive) cont.resume(ConfiguracaoGps.Indisponivel)
            }
        }

    /** Tenta o GPS e, se não vier, a localização por rede. Pode demorar até cerca de 25 segundos. */
    suspend fun obter(contexto: Context): ResultadoGps {
        if (!temPermissao(contexto)) return ResultadoGps.Falhou
        val gerente = contexto.getSystemService(Context.LOCATION_SERVICE) as? LocationManager
            ?: return ResultadoGps.Falhou
        val ligados = listOf(LocationManager.GPS_PROVIDER, LocationManager.NETWORK_PROVIDER).filter {
            try {
                gerente.isProviderEnabled(it)
            } catch (e: Exception) {
                false
            }
        }
        if (ligados.isEmpty()) return ResultadoGps.Desligado

        for (provedor in ligados) {
            val limite = if (provedor == LocationManager.GPS_PROVIDER) 15_000L else 10_000L
            val local = try {
                pedirLocalizacao(contexto, gerente, provedor, limite)
            } catch (e: Exception) {
                null
            }
            if (local != null) {
                val precisao = if (local.hasAccuracy()) local.accuracy else 0f
                return ResultadoGps.Obtida(local.latitude, local.longitude, precisao)
            }
        }
        return ResultadoGps.Falhou
    }

    @SuppressLint("MissingPermission")
    private suspend fun pedirLocalizacao(
        contexto: Context,
        gerente: LocationManager,
        provedor: String,
        limiteMs: Long,
    ): Location? = withTimeoutOrNull(limiteMs) {
        suspendCancellableCoroutine<Location?> { cont ->
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                val sinal = CancellationSignal()
                cont.invokeOnCancellation { sinal.cancel() }
                gerente.getCurrentLocation(provedor, sinal, ContextCompat.getMainExecutor(contexto)) { local ->
                    if (cont.isActive) cont.resume(local)
                }
            } else {
                val ouvinte = object : LocationListener {
                    override fun onLocationChanged(local: Location) {
                        gerente.removeUpdates(this)
                        if (cont.isActive) cont.resume(local)
                    }

                    override fun onProviderEnabled(provider: String) {}

                    override fun onProviderDisabled(provider: String) {}

                    @Deprecated("Método antigo, necessário nas versões anteriores ao Android 10")
                    override fun onStatusChanged(provider: String?, status: Int, extras: Bundle?) {}
                }
                cont.invokeOnCancellation { gerente.removeUpdates(ouvinte) }
                @Suppress("DEPRECATION")
                gerente.requestSingleUpdate(provedor, ouvinte, Looper.getMainLooper())
            }
        }
    }
}
