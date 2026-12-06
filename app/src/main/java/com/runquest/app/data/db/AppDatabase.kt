package com.runquest.app.data.db

import android.content.Context
import androidx.room.AutoMigration
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

/** 현재 DB 스키마 버전. 올릴 때는 마이그레이션(자동 또는 MANUAL_MIGRATIONS)을 함께 추가한다. */
const val DB_VERSION = 9

@Database(
    entities = [
        RunEntity::class,
        RunPointEntity::class,
        CharacterEntity::class,
        QuestCompletionEntity::class,
        AchievementEntity::class,
        ItemEntity::class,
        RunSplitEntity::class,
        ActiveRunEntity::class,
        ActiveRunPointEntity::class,
        HeroEntity::class,
        PetEntity::class,
        EggEntity::class,
        StopVisitEntity::class,
    ],
    version = DB_VERSION,
    exportSchema = true,
    autoMigrations = [
        // v2: runs.caloriesKcal, character 신체 정보(키·몸무게·출생 연도·성별) 컬럼 추가 (모두 nullable)
        AutoMigration(from = 1, to = 2),
        // v3: items 테이블, character.gold, runs.goldEarned·itemsFound 추가
        AutoMigration(from = 2, to = 3),
        // v5: run_splits(1km 구간), runs.steps, 진행 중 러닝 체크포인트(active_run, active_run_points)
        AutoMigration(from = 4, to = 5),
        // v6: 진행 중 러닝의 목표(active_run.goal)
        AutoMigration(from = 5, to = 6),
        // v7: 여러 캐릭터(heroes), runs·items 의 heroId, items.intelligence(지력), character.activeHeroId
        AutoMigration(from = 6, to = 7),
        // v8: 아이템 수식어(items.affix, nullable)와 잠금(items.locked, 기본 0)
        AutoMigration(from = 7, to = 8),
        // v9: 펫(pets), 펫 알(eggs), 거점 방문 기록(stop_visits) 테이블
        AutoMigration(from = 8, to = 9),
    ],
)
abstract class AppDatabase : RoomDatabase() {
    abstract fun runDao(): RunDao
    abstract fun characterDao(): CharacterDao
    abstract fun progressDao(): ProgressDao
    abstract fun itemDao(): ItemDao
    abstract fun activeRunDao(): ActiveRunDao
    abstract fun heroDao(): HeroDao
    abstract fun petDao(): PetDao
    abstract fun stopVisitDao(): StopVisitDao

    companion object {
        const val VERSION = DB_VERSION

        fun create(context: Context): AppDatabase =
            Room.databaseBuilder(context.applicationContext, AppDatabase::class.java, "runquest.db")
                .addMigrations(*MANUAL_MIGRATIONS)
                .build()

        /**
         * v4: 기기 간 동기화를 위해 runs·items 에 uuid, items 에 sourceRunUuid 추가.
         * 기존 행에 랜덤 uuid 를 채워야 하므로 자동 마이그레이션 대신 직접 작성한다.
         */
        val MIGRATION_3_4 = object : Migration(3, 4) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE `runs` ADD COLUMN `uuid` TEXT NOT NULL DEFAULT ''")
                db.execSQL("UPDATE `runs` SET `uuid` = lower(hex(randomblob(16))) WHERE `uuid` = ''")
                db.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS `index_runs_uuid` ON `runs` (`uuid`)")

                db.execSQL("ALTER TABLE `items` ADD COLUMN `uuid` TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE `items` ADD COLUMN `sourceRunUuid` TEXT")
                db.execSQL("UPDATE `items` SET `uuid` = lower(hex(randomblob(16))) WHERE `uuid` = ''")
                db.execSQL(
                    "UPDATE `items` SET `sourceRunUuid` = (SELECT `uuid` FROM `runs` WHERE `runs`.`id` = `items`.`sourceRunId`) " +
                        "WHERE `sourceRunId` IS NOT NULL",
                )
                db.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS `index_items_uuid` ON `items` (`uuid`)")
            }
        }

        /** 자동 마이그레이션이 아닌, 직접 작성한 마이그레이션 목록 */
        val MANUAL_MIGRATIONS: Array<Migration> get() = arrayOf(MIGRATION_3_4)
    }
}
