package dev.ricketymajor.bare

import androidx.room.AutoMigration
import androidx.room.Database
import androidx.room.RoomDatabase
import dev.ricketymajor.bare.avisos.Aviso
import dev.ricketymajor.bare.avisos.AvisoDao
import dev.ricketymajor.bare.notes.Note
import dev.ricketymajor.bare.notes.NoteDao
import dev.ricketymajor.bare.search.Launch
import dev.ricketymajor.bare.search.LaunchDao

@Database(
    entities = [Note::class, Launch::class, Aviso::class],
    version = 3,
    autoMigrations = [
        AutoMigration(from = 1, to = 2), // v2 only adds `aviso`
        AutoMigration(from = 2, to = 3), // v3 adds launch.withAlerts/motive/opened (F3)
    ],
)
abstract class AppDatabase : RoomDatabase() {
    abstract fun notes(): NoteDao
    abstract fun launches(): LaunchDao
    abstract fun avisos(): AvisoDao
}
