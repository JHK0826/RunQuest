package com.runquest.app.data.db

import android.content.Context
import androidx.room.AutoMigration
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase

@Database(
    entities = [
        RunEntity::class,
        RunPointEntity::class,
        CharacterEntity::class,
        QuestCompletionEntity::class,
        AchievementEntity::class,
        ItemEntity::class,
    ],
    version = 3,
    exportSchema = true,
    autoMigrations = [
        // v2: runs.caloriesKcal, character 신체 정보(키·몸무게·출생 연도·성별) 컬럼 추가 (모두 nullable)
        AutoMigration(from = 1, to = 2),
        // v3: items 테이블, character.gold, runs.goldEarned·itemsFound 추가
        AutoMigration(from = 2, to = 3),
    ],
)
abstract class AppDatabase : RoomDatabase() {
    abstract fun runDao(): RunDao
    abstract fun characterDao(): CharacterDao
    abstract fun progressDao(): ProgressDao
    abstract fun itemDao(): ItemDao

    companion object {
        fun create(context: Context): AppDatabase =
            Room.databaseBuilder(context.applicationContext, AppDatabase::class.java, "runquest.db").build()
    }
}
