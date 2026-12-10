package app.kurgu.chat.db

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import app.kurgu.chat.data.CharacterEntity
import app.kurgu.chat.data.ChatEntity
import app.kurgu.chat.data.MessageEntity

@Database(
    entities = [CharacterEntity::class, ChatEntity::class, MessageEntity::class],
    version = 2,
    exportSchema = false
)
abstract class KurguDatabase : RoomDatabase() {
    abstract fun characterDao(): CharacterDao
    abstract fun chatDao(): ChatDao
    abstract fun messageDao(): MessageDao

    companion object {
        /** v2: karakterlere portre ve görünüm tarifi alanları eklendi. */
        val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE characters ADD COLUMN avatarPath TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE characters ADD COLUMN appearancePrompt TEXT NOT NULL DEFAULT ''")
            }
        }

        @Volatile
        private var instance: KurguDatabase? = null

        fun get(context: Context): KurguDatabase {
            return instance ?: synchronized(this) {
                instance ?: Room.databaseBuilder(
                    context.applicationContext,
                    KurguDatabase::class.java,
                    "kurgu.db"
                ).addMigrations(MIGRATION_1_2)
                    .build().also { instance = it }
            }
        }
    }
}
