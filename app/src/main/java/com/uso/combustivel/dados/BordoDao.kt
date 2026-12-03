package com.uso.combustivel.dados

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.Query
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

/** Acesso ao banco. Chamadas bloqueantes: sempre use fora da thread principal. */
@Dao
interface BordoDao {
    @Query("SELECT * FROM abastecimentos ORDER BY odometroKm, dataHora")
    fun abastecimentos(): List<AbastecimentoEntity>

    /** Versão "ao vivo": emite uma lista nova sempre que a tabela muda. */
    @Query("SELECT * FROM abastecimentos ORDER BY odometroKm, dataHora")
    fun observarAbastecimentos(): Flow<List<AbastecimentoEntity>>

    @Insert
    fun inserir(abastecimento: AbastecimentoEntity): Long

    @Update
    fun atualizar(abastecimento: AbastecimentoEntity)

    @Delete
    fun excluir(abastecimento: AbastecimentoEntity)

    @Query("DELETE FROM abastecimentos WHERE id = :id")
    fun excluirPorId(id: Long)

    @Query("DELETE FROM abastecimentos")
    fun apagarAbastecimentos()

    @Query("SELECT * FROM postos ORDER BY nome")
    fun postos(): List<PostoEntity>

    @Query("SELECT * FROM postos ORDER BY nome")
    fun observarPostos(): Flow<List<PostoEntity>>

    @Insert
    fun inserirPosto(posto: PostoEntity): Long

    @Query("UPDATE postos SET cnpj = :cnpj WHERE id = :id")
    fun definirCnpjDoPosto(id: Long, cnpj: String)

    @Query("DELETE FROM postos")
    fun apagarPostos()
}
