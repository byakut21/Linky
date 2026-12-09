package app.kurgu.chat.db

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import app.kurgu.chat.data.CharacterEntity
import app.kurgu.chat.data.ChatEntity
import app.kurgu.chat.data.MessageEntity

@Database(
    entities = [CharacterEntity::class, ChatEntity::class, MessageEntity::class],
    version = 1,
    exportSchema = false
)
abstract class KurguDatabase : RoomDatabase() {
    abstract fun characterDao(): CharacterDao
    abstract fun chatDao(): ChatDao
    abstract fun messageDao(): MessageDao

    companion object {
        @Volatile
        private var instance: KurguDatabase? = null

        fun get(context: Context): KurguDatabase {
            return instance ?: synchronized(this) {
                instance ?: Room.databaseBuilder(
                    context.applicationContext,
                    KurguDatabase::class.java,
                    "kurgu.db"
                ).build().also { instance = it }
            }
        }
    }
}
