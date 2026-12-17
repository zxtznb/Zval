package com.zval.lineups.data.db

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase

@Database(
    entities = [
        AgentEntity::class,
        AbilityEntity::class,
        MapEntity::class,
        LineupEntity::class,
        CustomTagEntity::class,
    ],
    version = 1,
    exportSchema = true,
)
abstract class ZvalDatabase : RoomDatabase() {
    abstract fun agentDao(): AgentDao
    abstract fun abilityDao(): AbilityDao
    abstract fun mapDao(): MapDao
    abstract fun lineupDao(): LineupDao
    abstract fun customTagDao(): CustomTagDao

    companion object {
        const val DB_NAME = "zval_lineups.db"

        fun create(context: Context): ZvalDatabase {
            // Strictly NO fallbackToDestructiveMigration() — local user lineups are irreplaceable.
            return Room.databaseBuilder(
                context.applicationContext,
                ZvalDatabase::class.java,
                DB_NAME,
            ).build()
        }
    }
}
