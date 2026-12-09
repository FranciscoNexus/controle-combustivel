package com.uso.combustivel.obd2

import android.Manifest
import android.bluetooth.BluetoothManager
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.content.ContextCompat

/** Permissões e estado do Bluetooth do celular. */
object Obd2Permissoes {

    /** O que pedir ao usuário na primeira abertura. */
    fun aPedir(): Array<String> = when {
        Build.VERSION.SDK_INT >= 33 -> arrayOf(
            Manifest.permission.BLUETOOTH_SCAN,
            Manifest.permission.BLUETOOTH_CONNECT,
            Manifest.permission.POST_NOTIFICATIONS,
        )
        Build.VERSION.SDK_INT >= 31 -> arrayOf(
            Manifest.permission.BLUETOOTH_SCAN,
            Manifest.permission.BLUETOOTH_CONNECT,
        )
        // Android 8 a 11: a busca Bluetooth exige a permissão de localização.
        else -> arrayOf(Manifest.permission.ACCESS_FINE_LOCATION)
    }

    /** As permissões sem as quais não dá para conectar (a de notificação não é obrigatória). */
    private fun obrigatorias(): List<String> = when {
        Build.VERSION.SDK_INT >= 31 -> listOf(
            Manifest.permission.BLUETOOTH_SCAN,
            Manifest.permission.BLUETOOTH_CONNECT,
        )
        else -> listOf(Manifest.permission.ACCESS_FINE_LOCATION)
    }

    fun concedidas(contexto: Context): Boolean = obrigatorias().all {
        ContextCompat.checkSelfPermission(contexto, it) == PackageManager.PERMISSION_GRANTED
    }

    fun bluetoothLigado(contexto: Context): Boolean {
        val gerente = contexto.getSystemService(Context.BLUETOOTH_SERVICE) as? BluetoothManager
        return gerente?.adapter?.isEnabled == true
    }

    fun temBluetooth(contexto: Context): Boolean =
        contexto.packageManager.hasSystemFeature(PackageManager.FEATURE_BLUETOOTH_LE)

    private const val PREFERENCIAS = "bordo_obd"
    private const val CHAVE_JA_PEDIU = "pediu_permissoes"

    /** Já mostramos o pedido de permissão alguma vez? (Serve para saber se o "Não" foi definitivo.) */
    fun jaPediu(contexto: Context): Boolean =
        contexto.getSharedPreferences(PREFERENCIAS, Context.MODE_PRIVATE).getBoolean(CHAVE_JA_PEDIU, false)

    fun marcarPedido(contexto: Context) {
        contexto.getSharedPreferences(PREFERENCIAS, Context.MODE_PRIVATE).edit()
            .putBoolean(CHAVE_JA_PEDIU, true).apply()
    }
}
