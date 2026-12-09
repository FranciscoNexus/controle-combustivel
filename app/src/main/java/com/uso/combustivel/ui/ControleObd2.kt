package com.uso.combustivel.ui

import android.app.Activity
import android.bluetooth.BluetoothAdapter
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import com.uso.combustivel.dominio.EstadoObd2
import com.uso.combustivel.dominio.MotivoParada
import com.uso.combustivel.obd2.Obd2Estado
import com.uso.combustivel.obd2.Obd2Permissoes
import com.uso.combustivel.obd2.Obd2Servico

/** O que o celular permite agora para falar com o OBD2. */
enum class StatusSistemaObd2 { OK, SEM_RECURSO, SEM_PERMISSAO, BLUETOOTH_DESLIGADO }

class AcoesObd2(
    val conectar: () -> Unit,
    val cancelar: () -> Unit,
    val parar: () -> Unit,
)

class ControleObd2(
    val status: StatusSistemaObd2,
    /** O usuário já disse "Não" e o Android não pergunta mais: só dá para liberar nos Ajustes. */
    val permissaoSoNosAjustes: Boolean,
    val acoes: AcoesObd2,
)

private tailrec fun Context.acharActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.acharActivity()
    else -> null
}

/**
 * Junta tudo o que a tela precisa para o OBD2: permissões, Bluetooth ligado, os botões
 * (Conectar, Cancelar, Parar) e a busca automática ao abrir o app (só uma vez por abertura).
 */
@Composable
fun rememberControleObd2(buscarAoAbrir: Boolean): ControleObd2 {
    val contexto = LocalContext.current
    var versao by remember { mutableIntStateOf(0) }
    var buscaAutomatica by rememberSaveable { mutableStateOf(buscarAoAbrir) }

    val temBluetooth = remember { Obd2Permissoes.temBluetooth(contexto) }
    val permissoesOk = remember(versao) { Obd2Permissoes.concedidas(contexto) }
    val ligado = remember(versao) { Obd2Permissoes.bluetoothLigado(contexto) }

    fun faltandoObrigatorias(): List<String> = Obd2Permissoes.aPedir().filter {
        it != android.Manifest.permission.POST_NOTIFICATIONS &&
            ContextCompat.checkSelfPermission(contexto, it) != PackageManager.PERMISSION_GRANTED
    }

    fun soNosAjustes(): Boolean {
        val atividade = contexto.acharActivity() ?: return false
        if (!Obd2Permissoes.jaPediu(contexto)) return false
        val faltando = faltandoObrigatorias()
        return faltando.isNotEmpty() &&
            faltando.none { ActivityCompat.shouldShowRequestPermissionRationale(atividade, it) }
    }
    val soAjustes = remember(versao) { soNosAjustes() }

    fun iniciarSePossivel() {
        if (Obd2Permissoes.concedidas(contexto) && Obd2Permissoes.bluetoothLigado(contexto)) {
            Obd2Servico.iniciar(contexto)
        }
    }

    val pedirPermissoes = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions(),
    ) {
        versao++
        iniciarSePossivel()
    }
    val ligarBluetooth = rememberLauncherForActivityResult(
        ActivityResultContracts.StartActivityForResult(),
    ) {
        versao++
        iniciarSePossivel()
    }

    fun pedirPermissaoOuAbrirAjustes() {
        if (soNosAjustes()) {
            contexto.startActivity(
                Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", contexto.packageName, null))
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
            )
        } else {
            Obd2Permissoes.marcarPedido(contexto)
            pedirPermissoes.launch(Obd2Permissoes.aPedir())
        }
    }

    fun conectar() {
        when {
            !temBluetooth -> Unit
            !Obd2Permissoes.concedidas(contexto) -> pedirPermissaoOuAbrirAjustes()
            !Obd2Permissoes.bluetoothLigado(contexto) ->
                ligarBluetooth.launch(Intent(BluetoothAdapter.ACTION_REQUEST_ENABLE))
            else -> Obd2Servico.iniciar(contexto)
        }
    }

    // Ao abrir o app: se ainda não tentou nesta abertura, procura o adaptador (por no máximo 2 minutos).
    // Ao voltar para a tela: reexibe a notificação, reinicia a busca em andamento e retoma paradas por falha.
    LifecycleEventEffect(Lifecycle.Event.ON_START) {
        versao++
        Obd2Servico.reexibirNotificacao(contexto)
        if (buscaAutomatica && temBluetooth && Obd2Estado.estado.value is EstadoObd2.Inativo) {
            if (!Obd2Permissoes.concedidas(contexto)) {
                // Na primeira abertura pede a permissão; nas seguintes só a faixa avisa.
                if (!Obd2Permissoes.jaPediu(contexto)) conectar()
            } else if (Obd2Permissoes.bluetoothLigado(contexto)) {
                Obd2Servico.iniciar(contexto)
            }
        }
        // Parou por falha (não por ordem sua): ao voltar para o app, tenta conectar de novo se o Bluetooth estiver ligado.
        val atual = Obd2Estado.estado.value
        if (buscaAutomatica && temBluetooth && atual is EstadoObd2.Parado &&
            atual.motivo in setOf(MotivoParada.CARRO_SEM_RESPOSTA, MotivoParada.CONEXAO_PERDIDA, MotivoParada.ERRO) &&
            Obd2Permissoes.concedidas(contexto) && Obd2Permissoes.bluetoothLigado(contexto)
        ) {
            Obd2Servico.iniciar(contexto)
        }
    }

    val status = when {
        !temBluetooth -> StatusSistemaObd2.SEM_RECURSO
        !permissoesOk -> StatusSistemaObd2.SEM_PERMISSAO
        !ligado -> StatusSistemaObd2.BLUETOOTH_DESLIGADO
        else -> StatusSistemaObd2.OK
    }
    return ControleObd2(
        status = status,
        permissaoSoNosAjustes = soAjustes,
        acoes = AcoesObd2(
            conectar = { conectar() },
            cancelar = { Obd2Servico.cancelar(contexto) },
            parar = { Obd2Servico.parar(contexto) },
        ),
    )
}
