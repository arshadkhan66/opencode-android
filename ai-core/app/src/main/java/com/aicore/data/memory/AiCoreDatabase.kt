package com.aicore.data.memory

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase

@Database(
    entities = [ChatMessageEntity::class],
    version = 1,
    exportSchema = false
)
abstract class AiCoreDatabase : RoomDatabase() {
    abstract fun chatMessageDao(): ChatMessageDao

    companion object {
        fun create(context: Context): AiCoreDatabase {
            return Room.databaseBuilder(
                context.applicationContext,
                AiCoreDatabase::class.java,
                "aicore.db"
            ).build()
        }
    }
}
