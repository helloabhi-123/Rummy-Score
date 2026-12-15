package com.rummyscore.app

import android.app.Application
import androidx.room.Room
import com.rummyscore.data.*

class RummyScoreApplication : Application() {
    private val database by lazy { Room.databaseBuilder(this, RummyScoreDatabase::class.java, "rummyscore.db").addMigrations(MIGRATION_1_2, MIGRATION_2_3).build() }
    val games by lazy { RoomGameRepository(database) }
    val settings by lazy { DataStoreSettingsRepository(this) }
}
