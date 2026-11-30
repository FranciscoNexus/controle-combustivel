package com.uso.combustivel.dados

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase

@Database(
    entities = [PostoEntity::class, AbastecimentoEntity::class],
    version = 1,
    exportSchema = false,
)
abstract class BancoBordo : RoomDatabase() {
    abstract fun dao(): BordoDao

    companion object {
        @Volatile
        private var instancia: BancoBordo? = null

        fun obter(contexto: Context): BancoBordo =
            instancia ?: synchronized(this) {
                instancia ?: Room.databaseBuilder(
                    contexto.applicationContext,
                    BancoBordo::class.java,
                    "bordo.db",
                ).build().also { instancia = it }
            }
    }
}
