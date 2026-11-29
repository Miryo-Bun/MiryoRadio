package org.miryolove.radio.data

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase

@Database(entities = [RadioStation::class], version = 1)
abstract class RadioDatabase : RoomDatabase() {
    abstract fun radioDao(): RadioDao

    companion object {
        @Volatile private var instance: RadioDatabase? = null

        fun get(context: Context): RadioDatabase = instance ?: synchronized(this) {
            instance ?: Room.databaseBuilder(
                context.applicationContext, RadioDatabase::class.java, "miryolove-radio.db",
            ).build().also { instance = it }
        }
    }
}
