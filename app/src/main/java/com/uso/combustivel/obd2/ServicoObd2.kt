package com.uso.combustivel.obd2

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.SystemClock
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import com.uso.combustivel.MainActivity
import com.uso.combustivel.R
import com.uso.combustivel.dominio.EstadoObd2
import com.uso.combustivel.dominio.MotivoParada
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch

/**
 * Serviço em primeiro plano: mantém a leitura do OBD2 viva quando o BORDO está minimizado (com o Uber/99 na frente).
 * Só existe enquanto estiver buscando ou gravando. Nunca é reiniciado sozinho pelo sistema (START_NOT_STICKY)
 * e para quando o app é fechado.
 */
class ServicoObd2 : Service() {

    private val escopo = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private var motor: MotorObd2? = null
    private var observador: Job? = null
    private var destruido = false

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        val gerente = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        val canal = NotificationChannel(
            CANAL,
            getString(R.string.obd2_notificacao_canal),
            NotificationManager.IMPORTANCE_LOW,
        )
        gerente.createNotificationChannel(canal)
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACAO_CANCELAR -> {
                val m = motor
                if (m != null && m.ativo) m.parar(MotivoParada.CANCELADO) else encerrar()
                return START_NOT_STICKY
            }
            ACAO_PARAR -> {
                val m = motor
                if (m != null && m.ativo) m.parar(MotivoParada.PARADO_PELO_USUARIO) else encerrar()
                return START_NOT_STICKY
            }
            ACAO_REEXIBIR -> {
                // O usuário pode ter arrastado a notificação para o lado: ao abrir o app, ela volta.
                val m = motor
                if (m != null && m.ativo) {
                    // De volta à tela: se estava procurando o adaptador, recomeça a busca agora.
                    m.reforcarBusca()
                    try {
                        val gerente = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
                        gerente.notify(ID_NOTIFICACAO, montarNotificacao(Obd2Estado.estado.value))
                    } catch (e: SecurityException) {
                        // sem permissão de notificação: segue sem ela
                    }
                } else {
                    encerrar()
                }
                return START_NOT_STICKY
            }
        }

        // ACAO_INICIAR: precisa virar "primeiro plano" logo (o Android dá poucos segundos).
        if (motor?.ativo != true) {
            Obd2Estado.estado.value = EstadoObd2.Procurando(SystemClock.elapsedRealtime())
        }
        try {
            val notificacao = montarNotificacao(Obd2Estado.estado.value)
            if (Build.VERSION.SDK_INT >= 29) {
                startForeground(ID_NOTIFICACAO, notificacao, ServiceInfo.FOREGROUND_SERVICE_TYPE_CONNECTED_DEVICE)
            } else {
                startForeground(ID_NOTIFICACAO, notificacao)
            }
        } catch (e: Exception) {
            Obd2Estado.registrar("Não consegui ligar o serviço: ${e.javaClass.simpleName}")
            Obd2Estado.estado.value = EstadoObd2.Parado(MotivoParada.ERRO, "Sem permissão para rodar em segundo plano")
            encerrar()
            return START_NOT_STICKY
        }

        if (motor?.ativo == true) return START_NOT_STICKY

        if (observador == null) {
            observador = escopo.launch(Dispatchers.Main) {
                Obd2Estado.estado.collect { estado ->
                    val gerente = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
                    try {
                        gerente.notify(ID_NOTIFICACAO, montarNotificacao(estado))
                    } catch (e: SecurityException) {
                        // sem permissão de notificação: o serviço continua mesmo assim
                    }
                }
            }
        }
        val novo = MotorObd2(applicationContext, escopo) { Handler(Looper.getMainLooper()).post { encerrar() } }
        motor = novo
        novo.iniciar()
        return START_NOT_STICKY
    }

    /** O usuário fechou o app (deslizou na lista de apps): para tudo e deixa o próximo "abrir" procurar de novo. */
    override fun onTaskRemoved(rootIntent: Intent?) {
        val m = motor
        if (m != null && m.ativo) {
            m.parar(MotivoParada.PARADO_PELO_USUARIO, reiniciarEstado = true)
        } else {
            Obd2Estado.reiniciar()
            encerrar()
        }
        super.onTaskRemoved(rootIntent)
    }

    override fun onDestroy() {
        destruido = true
        val m = motor
        if (m != null && m.ativo) m.parar(MotivoParada.PARADO_PELO_USUARIO, reiniciarEstado = true)
        observador?.cancel()
        super.onDestroy()
        // O escopo é cancelado por último para o motor terminar de fechar o Bluetooth.
        Handler(Looper.getMainLooper()).postDelayed({ escopo.cancel() }, 3_000)
    }

    private fun encerrar() {
        if (destruido) return
        observador?.cancel()
        observador = null
        stopForeground(STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    private fun montarNotificacao(estado: EstadoObd2): Notification {
        val (titulo, texto, acaoRotulo, acao) = when (estado) {
            is EstadoObd2.Procurando -> Quatro(
                getString(
                    when {
                        estado.semBluetooth -> R.string.obd2_notificacao_sem_bluetooth
                        estado.reconectando -> R.string.obd2_notificacao_reconectando
                        else -> R.string.obd2_notificacao_procurando
                    },
                ),
                getString(
                    when {
                        estado.semBluetooth -> R.string.obd2_notificacao_sem_bluetooth_texto
                        estado.reconectando -> R.string.obd2_notificacao_reconectando_texto
                        else -> R.string.obd2_notificacao_procurando_texto
                    },
                ),
                getString(R.string.obd2_cancelar),
                ACAO_CANCELAR,
            )
            is EstadoObd2.Conectando -> Quatro(
                getString(R.string.obd2_notificacao_conectando),
                getString(R.string.obd2_notificacao_procurando_texto),
                getString(R.string.obd2_cancelar),
                ACAO_CANCELAR,
            )
            is EstadoObd2.Conectado -> if (estado.carroRespondendo) {
                Quatro(
                    getString(R.string.obd2_notificacao_gravando),
                    getString(R.string.obd2_notificacao_gravando_texto),
                    getString(R.string.obd2_parar),
                    ACAO_PARAR,
                )
            } else {
                Quatro(
                    getString(R.string.obd2_notificacao_esperando_carro),
                    getString(R.string.obd2_notificacao_esperando_carro_texto),
                    getString(R.string.obd2_parar),
                    ACAO_PARAR,
                )
            }
            else -> Quatro(
                getString(R.string.obd2_notificacao_parando),
                "",
                getString(R.string.obd2_parar),
                ACAO_PARAR,
            )
        }

        val abrir = PendingIntent.getActivity(
            this,
            0,
            Intent(this, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP
            },
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        val botao = PendingIntent.getService(
            this,
            1,
            Intent(this, ServicoObd2::class.java).setAction(acao),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        val construtor = NotificationCompat.Builder(this, CANAL)
            .setSmallIcon(R.drawable.ic_notificacao_obd2)
            .setContentTitle(titulo)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setShowWhen(false)
            .setCategory(NotificationCompat.CATEGORY_SERVICE)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setForegroundServiceBehavior(NotificationCompat.FOREGROUND_SERVICE_IMMEDIATE)
            .setContentIntent(abrir)
            .addAction(0, acaoRotulo, botao)
        if (texto.isNotEmpty()) construtor.setContentText(texto)
        return construtor.build()
    }

    private data class Quatro(val a: String, val b: String, val c: String, val d: String)

    companion object {
        const val ACAO_INICIAR = "com.uso.combustivel.obd2.INICIAR"
        const val ACAO_CANCELAR = "com.uso.combustivel.obd2.CANCELAR"
        const val ACAO_PARAR = "com.uso.combustivel.obd2.PARAR"
        const val ACAO_REEXIBIR = "com.uso.combustivel.obd2.REEXIBIR"
        private const val CANAL = "bordo_obd2"
        private const val ID_NOTIFICACAO = 2001
    }
}

/** Atalhos para as telas mandarem ordens ao serviço. */
object Obd2Servico {
    /** Começa a procurar o adaptador (só se ainda não estiver procurando ou conectado). */
    fun iniciar(contexto: Context) {
        when (Obd2Estado.estado.value) {
            is EstadoObd2.Procurando, is EstadoObd2.Conectando, is EstadoObd2.Conectado -> return
            else -> Unit
        }
        ContextCompat.startForegroundService(
            contexto,
            Intent(contexto, ServicoObd2::class.java).setAction(ServicoObd2.ACAO_INICIAR),
        )
    }

    fun cancelar(contexto: Context) {
        contexto.startService(Intent(contexto, ServicoObd2::class.java).setAction(ServicoObd2.ACAO_CANCELAR))
    }

    fun parar(contexto: Context) {
        contexto.startService(Intent(contexto, ServicoObd2::class.java).setAction(ServicoObd2.ACAO_PARAR))
    }

    /** Mostra de novo a notificação (se o usuário a tiver dispensado) quando o app volta à tela e há leitura ativa. */
    fun reexibirNotificacao(contexto: Context) {
        when (Obd2Estado.estado.value) {
            is EstadoObd2.Procurando, is EstadoObd2.Conectando, is EstadoObd2.Conectado ->
                contexto.startService(
                    Intent(contexto, ServicoObd2::class.java).setAction(ServicoObd2.ACAO_REEXIBIR),
                )
            else -> Unit
        }
    }
}
