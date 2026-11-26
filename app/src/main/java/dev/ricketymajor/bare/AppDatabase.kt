package dev.ricketymajor.bare

import androidx.room.Database
import androidx.room.RoomDatabase
import dev.ricketymajor.bare.notes.Note
import dev.ricketymajor.bare.notes.NoteDao
import dev.ricketymajor.bare.search.Launch
import dev.ricketymajor.bare.search.LaunchDao

@Database(entities = [Note::class, Launch::class], version = 1)
abstract class AppDatabase : RoomDatabase() {
    abstract fun notes(): NoteDao
    abstract fun launches(): LaunchDao
}
