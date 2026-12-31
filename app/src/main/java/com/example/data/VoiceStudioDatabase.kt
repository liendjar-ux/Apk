package com.example.data

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase

@Database(entities = [TtsClipEntity::class], version = 1, exportSchema = false)
abstract class VoiceStudioDatabase : RoomDatabase() {
    abstract fun ttsClipDao(): TtsClipDao

    companion object {
        @Volatile
        private var INSTANCE: VoiceStudioDatabase? = null

        fun getInstance(context: Context): VoiceStudioDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    VoiceStudioDatabase::class.java,
                    "voicestudio_lite.db"
                ).build().also { INSTANCE = it }
            }
        }
    }
}
