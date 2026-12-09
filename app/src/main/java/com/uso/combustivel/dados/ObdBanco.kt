package com.uso.combustivel.dados

import android.content.Context
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Entity
import androidx.room.Index
import androidx.room.Insert
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Room
import androidx.room.RoomDatabase

/**
 * Gravações do OBD2. Ficam num banco SEPARADO (bordo_obd.db) para nunca mexer nos abastecimentos
 * (bordo.db). Cada conexão com o carro vira uma sessão, e cada leitura vira uma amostra.
 */
@Entity(tableName = "sessoes_obd")
data class SessaoObdEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val inicioMs: Long,
    val fimMs: Long?,
    val adaptador: String?,
    val protocolo: String?,
    val pidsSuportados: String,
    val amostras: Int,
)

@Entity(tableName = "amostras_obd", indices = [Index("sessaoId"), Index("instanteMs")])
data class AmostraObdEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val sessaoId: Long,
    val instanteMs: Long,
    val rpm: Double?,
    val velocidadeKmh: Double?,
    val tempAguaC: Double?,
    val cargaPct: Double?,
    val aceleradorPct: Double?,
    val tempArC: Double?,
    val mapKpa: Double?,
    val mafGs: Double?,
    val nivelCombustivelPct: Double?,
    val tensaoModuloV: Double?,
    val tensaoBateriaV: Double?,
    val consumoLh: Double?,
)

/** Acesso ao banco do OBD2. Chamadas bloqueantes: use fora da thread principal. */
@Dao
interface ObdDao {
    @Insert
    fun inserirSessao(sessao: SessaoObdEntity): Long

    @Query("UPDATE sessoes_obd SET fimMs = :fimMs, amostras = :amostras WHERE id = :id")
    fun fecharSessao(id: Long, fimMs: Long, amostras: Int)

    @Insert
    fun inserirAmostra(amostra: AmostraObdEntity): Long

    /** Detalhe das gravações guarda só os últimos 30 dias (o resumo de cada dia virá na Etapa 2). */
    @Query("DELETE FROM amostras_obd WHERE instanteMs < :limiteMs")
    fun apagarAmostrasAntigas(limiteMs: Long)

    @Query("DELETE FROM sessoes_obd WHERE fimMs IS NOT NULL AND fimMs < :limiteMs AND amostras = 0")
    fun apagarSessoesVazias(limiteMs: Long)
}

@Database(
    entities = [SessaoObdEntity::class, AmostraObdEntity::class],
    version = 1,
    exportSchema = true,
)
abstract class ObdBanco : RoomDatabase() {
    abstract fun dao(): ObdDao

    companion object {
        @Volatile
        private var instancia: ObdBanco? = null

        fun obter(contexto: Context): ObdBanco =
            instancia ?: synchronized(this) {
                instancia ?: Room.databaseBuilder(
                    contexto.applicationContext,
                    ObdBanco::class.java,
                    "bordo_obd.db",
                ).build().also { instancia = it }
            }
    }
}
