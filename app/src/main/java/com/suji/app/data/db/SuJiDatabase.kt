package com.suji.app.data.db

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase

@Database(
    entities = [CategoryEntity::class, TransactionEntity::class],
    version = 1,
    exportSchema = false
)
abstract class SuJiDatabase : RoomDatabase() {

    abstract fun suJiDao(): SuJiDao

    companion object {
        @Volatile
        private var INSTANCE: SuJiDatabase? = null

        fun getInstance(context: Context): SuJiDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    SuJiDatabase::class.java,
                    "suji_ledger.db"
                ).build().also { INSTANCE = it }
            }
        }
    }
}
