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
import com.uso.combustivel.dominio.AmostraConsumo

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

/**
 * Números agregados das amostras de uma sessão (usado no resumo do relatório de conexão).
 * Ignora velocidade acima de 200 km/h e rpm acima de 8.000 (leituras inválidas, como o 255 km/h da sessão 2).
 */
data class ResumoAmostras(
    val total: Int,
    val movendo: Int?,
    val velMedia: Double?,
    val velMediaMovendo: Double?,
    val velMax: Double?,
    val rpmMax: Double?,
    val pedalMin: Double?,
    val pedalMax: Double?,
    val cargaMax: Double?,
    val mafMedio: Double?,
    val mafMax: Double?,
)

/** Acesso ao banco do OBD2. Chamadas bloqueantes: use fora da thread principal. */
@Dao
interface ObdDao {
    @Insert
    fun inserirSessao(sessao: SessaoObdEntity): Long

    @Query("UPDATE sessoes_obd SET fimMs = :fimMs, amostras = :amostras WHERE id = :id")
    fun fecharSessao(id: Long, fimMs: Long, amostras: Int)

    @Query("SELECT * FROM sessoes_obd ORDER BY inicioMs DESC LIMIT :limite")
    fun ultimasSessoes(limite: Int): List<SessaoObdEntity>

    @Query(
        "SELECT COUNT(*) AS total, " +
            "SUM(CASE WHEN velocidadeKmh > 0 AND velocidadeKmh <= 200 THEN 1 ELSE 0 END) AS movendo, " +
            "AVG(CASE WHEN velocidadeKmh <= 200 THEN velocidadeKmh END) AS velMedia, " +
            "AVG(CASE WHEN velocidadeKmh > 0 AND velocidadeKmh <= 200 THEN velocidadeKmh END) AS velMediaMovendo, " +
            "MAX(CASE WHEN velocidadeKmh <= 200 THEN velocidadeKmh END) AS velMax, " +
            "MAX(CASE WHEN rpm <= 8000 THEN rpm END) AS rpmMax, " +
            "MIN(aceleradorPct) AS pedalMin, MAX(aceleradorPct) AS pedalMax, " +
            "MAX(cargaPct) AS cargaMax, AVG(mafGs) AS mafMedio, MAX(mafGs) AS mafMax " +
            "FROM amostras_obd WHERE sessaoId = :id",
    )
    fun resumoDaSessao(id: Long): ResumoAmostras

    /** Leituras entre dois instantes (exclusive o início), só as colunas da conta de consumo. */
    @Query(
        "SELECT instanteMs, velocidadeKmh, mafGs FROM amostras_obd " +
            "WHERE instanteMs > :deMs AND instanteMs <= :ateMs ORDER BY instanteMs",
    )
    fun amostrasConsumo(deMs: Long, ateMs: Long): List<AmostraConsumo>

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
