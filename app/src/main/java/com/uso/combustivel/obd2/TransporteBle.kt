package com.uso.combustivel.obd2

import android.annotation.SuppressLint
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothGatt
import android.bluetooth.BluetoothGattCallback
import android.bluetooth.BluetoothGattCharacteristic
import android.bluetooth.BluetoothGattDescriptor
import android.bluetooth.BluetoothManager
import android.bluetooth.BluetoothProfile
import android.bluetooth.le.ScanCallback
import android.bluetooth.le.ScanResult
import android.bluetooth.le.ScanSettings
import android.content.Context
import android.os.Build
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withTimeoutOrNull
import java.util.UUID
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.coroutines.resume

/** O que a busca viu de cada aparelho Bluetooth Low Energy por perto. */
class AparelhoVisto(
    val nome: String?,
    val endereco: String,
    val rssi: Int,
    val servicosCurtos: List<String>,
)

class ResultadoBusca(val dispositivo: BluetoothDevice?, val erroScan: Int?)

class RespostaElm(val texto: String, val completa: Boolean)

/**
 * Conversa com um adaptador ELM327 por Bluetooth Low Energy (BLE): procura, conecta, manda comandos
 * de texto ("010C") e junta as respostas até o prompt ">".
 * Não usa nenhum UUID fixo: pega o canal que avisa (notify) e o canal de escrita do próprio adaptador.
 */
@SuppressLint("MissingPermission")
class TransporteBle(private val contexto: Context) {

    private val gerente = contexto.getSystemService(Context.BLUETOOTH_SERVICE) as BluetoothManager
    private val adaptador: BluetoothAdapter? = gerente.adapter

    private var gatt: BluetoothGatt? = null
    private var canalEscrita: BluetoothGattCharacteristic? = null
    private var tipoEscrita: Int = BluetoothGattCharacteristic.WRITE_TYPE_DEFAULT
    private var tamanhoPacote = 20

    private val aberto = AtomicBoolean(false)
    val estaAberto: Boolean get() = aberto.get()

    private val conexoes = Channel<Int>(Channel.UNLIMITED)
    private val servicosProntos = Channel<Int>(Channel.UNLIMITED)
    private val descritores = Channel<Int>(Channel.UNLIMITED)
    private val escritas = Channel<Int>(Channel.UNLIMITED)
    private val mtus = Channel<Int>(Channel.UNLIMITED)
    private val recebidos = Channel<ByteArray>(Channel.UNLIMITED)

    /** Descrição dos serviços encontrados (para o relatório). */
    var servicosDescritos: List<String> = emptyList()
        private set

    var nomeDoAdaptador: String? = null
        private set

    private val retorno = object : BluetoothGattCallback() {
        override fun onConnectionStateChange(g: BluetoothGatt, status: Int, newState: Int) {
            if (newState == BluetoothProfile.STATE_CONNECTED) {
                conexoes.trySend(1)
            } else if (newState == BluetoothProfile.STATE_DISCONNECTED) {
                aberto.set(false)
                conexoes.trySend(0)
                Obd2Estado.registrar("Bluetooth desconectou (status $status)")
            }
        }

        override fun onServicesDiscovered(g: BluetoothGatt, status: Int) {
            servicosProntos.trySend(status)
        }

        override fun onDescriptorWrite(g: BluetoothGatt, descriptor: BluetoothGattDescriptor, status: Int) {
            descritores.trySend(status)
        }

        override fun onCharacteristicWrite(g: BluetoothGatt, c: BluetoothGattCharacteristic, status: Int) {
            escritas.trySend(status)
        }

        override fun onMtuChanged(g: BluetoothGatt, mtu: Int, status: Int) {
            mtus.trySend(if (status == BluetoothGatt.GATT_SUCCESS) mtu else 0)
        }

        // Android 13 em diante entrega o valor aqui.
        override fun onCharacteristicChanged(g: BluetoothGatt, c: BluetoothGattCharacteristic, value: ByteArray) {
            recebidos.trySend(value.copyOf())
        }

        // Android 12 e anteriores entregam o valor aqui.
        @Suppress("DEPRECATION", "OVERRIDE_DEPRECATION")
        override fun onCharacteristicChanged(g: BluetoothGatt, c: BluetoothGattCharacteristic) {
            if (Build.VERSION.SDK_INT < 33) {
                c.value?.let { recebidos.trySend(it.copyOf()) }
            }
        }
    }

    // ---------------------------------------------------------------- busca

    /**
     * Procura um aparelho BLE por até [prazoMs]. Para cada aparelho visto chama [escolher]; o primeiro
     * para o qual devolver true é o resultado. Devolve dispositivo nulo se o tempo acabar ou a busca falhar.
     */
    suspend fun procurar(prazoMs: Long, escolher: (AparelhoVisto) -> Boolean): ResultadoBusca {
        val scanner = adaptador?.bluetoothLeScanner ?: return ResultadoBusca(null, -1)
        var erro: Int? = null
        val achado = withTimeoutOrNull(prazoMs) {
            suspendCancellableCoroutine<BluetoothDevice?> { cont ->
                val retornoBusca = object : ScanCallback() {
                    override fun onScanResult(callbackType: Int, resultado: ScanResult) {
                        val registro = resultado.scanRecord
                        val nome = registro?.deviceName ?: try {
                            resultado.device.name
                        } catch (e: SecurityException) {
                            null
                        }
                        val curtos = registro?.serviceUuids.orEmpty().map { curto(it.uuid) }
                        val visto = AparelhoVisto(nome, resultado.device.address, resultado.rssi, curtos)
                        if (escolher(visto) && cont.isActive) {
                            try {
                                scanner.stopScan(this)
                            } catch (e: Exception) {
                                // sem problema: já parou
                            }
                            cont.resume(resultado.device)
                        }
                    }

                    override fun onScanFailed(errorCode: Int) {
                        erro = errorCode
                        Obd2Estado.registrar("Busca Bluetooth falhou (código $errorCode)")
                        if (cont.isActive) cont.resume(null)
                    }
                }
                cont.invokeOnCancellation {
                    try {
                        scanner.stopScan(retornoBusca)
                    } catch (e: Exception) {
                        // sem problema
                    }
                }
                val ajustes = ScanSettings.Builder().setScanMode(ScanSettings.SCAN_MODE_BALANCED).build()
                try {
                    scanner.startScan(null, ajustes, retornoBusca)
                } catch (e: Exception) {
                    erro = -2
                    Obd2Estado.registrar("Não consegui iniciar a busca: ${e.javaClass.simpleName}")
                    if (cont.isActive) cont.resume(null)
                }
            }
        }
        return ResultadoBusca(achado, erro)
    }

    // ---------------------------------------------------------------- conexão

    /** Conecta no [dispositivo], descobre os canais e liga o recebimento. Devolve true se ficou pronto. */
    suspend fun conectar(dispositivo: BluetoothDevice, timeoutMs: Long): Boolean {
        fechar()
        limparCanais()
        nomeDoAdaptador = try {
            dispositivo.name
        } catch (e: SecurityException) {
            null
        }
        val g = dispositivo.connectGatt(contexto, false, retorno, BluetoothDevice.TRANSPORT_LE)
        gatt = g
        if (withTimeoutOrNull(timeoutMs) { conexoes.receive() } != 1) {
            Obd2Estado.registrar("Não consegui abrir a conexão com o adaptador")
            fechar()
            return false
        }
        aberto.set(true)

        if (!g.discoverServices()) {
            Obd2Estado.registrar("discoverServices recusado")
            fechar()
            return false
        }
        val statusServicos = withTimeoutOrNull(10_000) { servicosProntos.receive() }
        if (statusServicos != BluetoothGatt.GATT_SUCCESS) {
            Obd2Estado.registrar("Serviços não descobertos (status $statusServicos)")
            fechar()
            return false
        }

        val notificacao = escolherCanais(g)
        if (notificacao == null || canalEscrita == null) {
            Obd2Estado.registrar("Não achei canais de leitura/escrita no adaptador")
            fechar()
            return false
        }

        g.setCharacteristicNotification(notificacao, true)
        val descritor = notificacao.getDescriptor(CCCD)
        if (descritor != null) {
            val usaIndicacao = notificacao.properties and BluetoothGattCharacteristic.PROPERTY_NOTIFY == 0
            val valor = if (usaIndicacao) {
                BluetoothGattDescriptor.ENABLE_INDICATION_VALUE
            } else {
                BluetoothGattDescriptor.ENABLE_NOTIFICATION_VALUE
            }
            val pedido = escreverDescritor(g, descritor, valor)
            if (!pedido) {
                Obd2Estado.registrar("Escrita do descritor recusada")
                fechar()
                return false
            }
            val statusDescritor = withTimeoutOrNull(5_000) { descritores.receive() }
            if (statusDescritor != BluetoothGatt.GATT_SUCCESS) {
                Obd2Estado.registrar("Não consegui ligar o recebimento (status $statusDescritor)")
                fechar()
                return false
            }
        } else {
            Obd2Estado.registrar("Canal sem descritor de notificação; seguindo assim mesmo")
        }

        // Pacotes maiores deixam a conversa mais rápida; se o adaptador não aceitar, fica em 20 bytes.
        if (g.requestMtu(247)) {
            val mtu = withTimeoutOrNull(3_000) { mtus.receive() }
            if (mtu != null && mtu > 23) tamanhoPacote = mtu - 3
        }
        Obd2Estado.registrar("Adaptador pronto (pacote de $tamanhoPacote bytes)")
        return true
    }

    @Suppress("DEPRECATION")
    private fun escreverDescritor(g: BluetoothGatt, d: BluetoothGattDescriptor, valor: ByteArray): Boolean =
        if (Build.VERSION.SDK_INT >= 33) {
            g.writeDescriptor(d, valor) == BluetoothGatt.GATT_SUCCESS
        } else {
            d.value = valor
            g.writeDescriptor(d)
        }

    /** Escolhe o canal que avisa (notify) e o canal de escrita. Devolve o de aviso. */
    private fun escolherCanais(g: BluetoothGatt): BluetoothGattCharacteristic? {
        val descricao = mutableListOf<String>()
        var melhorAviso: BluetoothGattCharacteristic? = null
        var melhorEscrita: BluetoothGattCharacteristic? = null
        var achouConhecido = false

        for (servico in g.services.orEmpty()) {
            val servicoCurto = curto(servico.uuid)
            val canais = servico.characteristics.orEmpty()
            descricao += "serviço $servicoCurto: " + canais.joinToString(", ") {
                "${curto(it.uuid)}[${propriedades(it.properties)}]"
            }
            if (servicoCurto == "1800" || servicoCurto == "1801" || servicoCurto == "180A") continue
            if (achouConhecido) continue

            val aviso = canais.firstOrNull {
                it.properties and (BluetoothGattCharacteristic.PROPERTY_NOTIFY or
                    BluetoothGattCharacteristic.PROPERTY_INDICATE) != 0
            }
            val escrita = canais.firstOrNull {
                it.properties and (BluetoothGattCharacteristic.PROPERTY_WRITE or
                    BluetoothGattCharacteristic.PROPERTY_WRITE_NO_RESPONSE) != 0
            }
            if (aviso != null && escrita != null) {
                melhorAviso = aviso
                melhorEscrita = escrita
                // Serviços típicos de adaptador ELM327: para de procurar.
                if (servicoCurto in Elm327Servicos) achouConhecido = true
            }
        }
        servicosDescritos = descricao
        if (melhorAviso == null || melhorEscrita == null) return null

        canalEscrita = melhorEscrita
        val props = melhorEscrita.properties
        tipoEscrita = if (props and BluetoothGattCharacteristic.PROPERTY_WRITE_NO_RESPONSE != 0) {
            BluetoothGattCharacteristic.WRITE_TYPE_NO_RESPONSE
        } else {
            BluetoothGattCharacteristic.WRITE_TYPE_DEFAULT
        }
        servicosDescritos = descricao + "usando: aviso ${curto(melhorAviso.uuid)}, escrita ${curto(melhorEscrita.uuid)}"
        return melhorAviso
    }

    // ---------------------------------------------------------------- comandos

    /** Manda um comando ("ATZ", "010C"...) e devolve a resposta completa (até o ">") ou o que veio até o tempo acabar. */
    suspend fun comando(texto: String, timeoutMs: Long): RespostaElm {
        // Joga fora qualquer sobra de resposta anterior.
        while (recebidos.tryReceive().isSuccess) { /* descartando */ }
        if (!enviar(texto + "\r")) return RespostaElm("", false)

        val acumulado = StringBuilder()
        val completo = withTimeoutOrNull(timeoutMs) {
            while (true) {
                val pedaco = recebidos.receive()
                acumulado.append(String(pedaco, Charsets.ISO_8859_1))
                if (acumulado.contains('>')) break
            }
            true
        } ?: false
        return RespostaElm(acumulado.toString(), completo)
    }

    private suspend fun enviar(texto: String): Boolean {
        val g = gatt ?: return false
        val c = canalEscrita ?: return false
        if (!aberto.get()) return false
        val bytes = texto.toByteArray(Charsets.ISO_8859_1)
        var inicio = 0
        while (inicio < bytes.size) {
            val fim = minOf(inicio + tamanhoPacote, bytes.size)
            val pedaco = bytes.copyOfRange(inicio, fim)
            while (escritas.tryReceive().isSuccess) { /* descartando */ }
            if (!escreverCanal(g, c, pedaco)) {
                Obd2Estado.registrar("Escrita recusada pelo Bluetooth")
                return false
            }
            // Alguns adaptadores não confirmam a escrita sem resposta: espera pouco e segue.
            withTimeoutOrNull(600) { escritas.receive() }
            inicio = fim
        }
        return true
    }

    @Suppress("DEPRECATION")
    private fun escreverCanal(g: BluetoothGatt, c: BluetoothGattCharacteristic, valor: ByteArray): Boolean =
        if (Build.VERSION.SDK_INT >= 33) {
            g.writeCharacteristic(c, valor, tipoEscrita) == BluetoothGatt.GATT_SUCCESS
        } else {
            c.writeType = tipoEscrita
            c.value = valor
            g.writeCharacteristic(c)
        }

    // ---------------------------------------------------------------- fim

    /** Fecha a conexão e solta os recursos do Bluetooth. Pode chamar mais de uma vez. */
    fun fechar() {
        aberto.set(false)
        val g = gatt
        gatt = null
        canalEscrita = null
        tamanhoPacote = 20
        if (g != null) {
            try {
                g.disconnect()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                // sem problema
            }
            try {
                g.close()
            } catch (e: Exception) {
                // sem problema
            }
        }
    }

    private fun limparCanais() {
        for (canal in listOf(conexoes, servicosProntos, descritores, escritas, mtus)) {
            while (canal.tryReceive().isSuccess) { /* descartando */ }
        }
        while (recebidos.tryReceive().isSuccess) { /* descartando */ }
    }

    companion object {
        private val CCCD: UUID = UUID.fromString("00002902-0000-1000-8000-00805f9b34fb")
        private val Elm327Servicos = listOf("FFF0", "FFE0", "18F0")

        /** UUID de 16 bits ("FFF0") quando for da base do Bluetooth; senão o UUID inteiro. */
        fun curto(uuid: UUID): String {
            val texto = uuid.toString().uppercase()
            return if (texto.startsWith("0000") && texto.endsWith("-0000-1000-8000-00805F9B34FB")) {
                texto.substring(4, 8)
            } else {
                texto
            }
        }

        fun propriedades(p: Int): String {
            val partes = mutableListOf<String>()
            if (p and BluetoothGattCharacteristic.PROPERTY_READ != 0) partes += "ler"
            if (p and BluetoothGattCharacteristic.PROPERTY_WRITE != 0) partes += "escrever"
            if (p and BluetoothGattCharacteristic.PROPERTY_WRITE_NO_RESPONSE != 0) partes += "escrever-sem-resp"
            if (p and BluetoothGattCharacteristic.PROPERTY_NOTIFY != 0) partes += "avisar"
            if (p and BluetoothGattCharacteristic.PROPERTY_INDICATE != 0) partes += "indicar"
            return partes.joinToString("/")
        }
    }
}
