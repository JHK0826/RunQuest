package com.runquest.app.data.db

import androidx.room.Room
import androidx.room.testing.MigrationTestHelper
import androidx.sqlite.db.framework.FrameworkSQLiteOpenHelperFactory
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.runquest.app.data.TestData
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * 실제 SQLite(Robolectric)에서 v1 DB 를 만들고 최신 버전까지 올려 데이터가 보존되는지 확인한다.
 * Room 은 열 때 스키마를 검증하므로, 마이그레이션 SQL 이 엔티티 정의와 다르면 실패한다.
 */
@RunWith(AndroidJUnit4::class)
class MigrationTest {
    private val dbName = "migration-test.db"

    @get:Rule
    val helper = MigrationTestHelper(
        InstrumentationRegistry.getInstrumentation(),
        AppDatabase::class.java,
        emptyList(),
        FrameworkSQLiteOpenHelperFactory(),
    )

    @After
    fun tearDown() {
        TestData.context.deleteDatabase(dbName)
    }

    @Test
    fun migrateFromV1ToLatest() {
        helper.createDatabase(dbName, 1).apply {
            execSQL(
                "INSERT INTO runs (id, startedAt, endedAt, distanceMeters, activeMillis, xpEarned, paceMultiplier, rejectedPoints, flaggedDistanceMeters) " +
                    "VALUES (1, 1000, 2000, 3000.0, 1200000, 390, 1.3, 2, 0.0)",
            )
            execSQL("INSERT INTO run_points (runId, segment, seq, latitude, longitude) VALUES (1, 0, 0, 37.5, 127.0)")
            execSQL("INSERT INTO run_points (runId, segment, seq, latitude, longitude) VALUES (1, 0, 1, 37.51, 127.01)")
            execSQL("INSERT INTO character (id, name, totalXp, createdAt) VALUES (1, '테스터', 500, 10)")
            execSQL("INSERT INTO quest_completions (questId, periodKey, completedAt, rewardXp) VALUES ('daily_warmup', 'D2026-11-23', 2000, 30)")
            execSQL("INSERT INTO achievements (id, unlockedAt) VALUES ('first_run', 2000)")
            close()
        }
        // v2 → v3 의 items 테이블에 데이터를 넣고 나머지를 이어서 올린다
        helper.runMigrationsAndValidate(dbName, 3, true).apply {
            execSQL(
                "INSERT INTO items (templateId, rarity, level, strength, endurance, agility, willpower, enhanceLevel, equipped, acquiredAt, sourceRunId) " +
                    "VALUES ('gloves', 'RARE', 2, 4, 0, 4, 0, 1, 1, 2000, 1)",
            )
            close()
        }
        helper.runMigrationsAndValidate(dbName, LATEST, true, *AppDatabase.MANUAL_MIGRATIONS).close()

        // 실제 앱과 같은 설정으로 열어서 DAO 로 읽는다
        val db = Room.databaseBuilder(TestData.context, AppDatabase::class.java, dbName)
            .addMigrations(*AppDatabase.MANUAL_MIGRATIONS)
            .allowMainThreadQueries()
            .build()
        runBlocking {
            val run = db.runDao().getAll().single()
            assertEquals(3000.0, run.distanceMeters, 0.0)
            assertNull(run.caloriesKcal) // v2 컬럼: 기존 기록은 null
            assertEquals(0, run.goldEarned) // v3 컬럼: 기본값 0
            assertEquals(32, run.uuid.length) // v4: 랜덤 uuid 채움
            assertNull(run.steps) // v5 컬럼: 기존 기록은 null
            assertTrue(db.runDao().getSplits(1).isEmpty()) // v5: 구간 테이블
            assertNull(db.activeRunDao().getState()) // v5: 진행 중 러닝 없음
            assertEquals(2, db.runDao().getPoints(1).size)

            val character = db.characterDao().get()!!
            assertEquals("테스터", character.name)
            assertEquals(0L, character.gold)
            assertNull(character.weightKg)

            val item = db.itemDao().getAll().single()
            assertEquals(1L, item.sourceRunId)
            assertEquals(run.uuid, item.sourceRunUuid) // v4: 러닝 uuid 로 연결
            assertTrue(item.uuid.isNotBlank())
            assertEquals(1, item.enhanceLevel)

            assertEquals(1, db.progressDao().getQuestCompletions().size)
            assertNotNull(db.progressDao().getAchievements().singleOrNull { it.id == "first_run" })
        }
        db.close()
    }

    @Test
    fun activeRunSurvivesV5ToV6() {
        // v5 에서 러닝 중이던 체크포인트가 v6(목표 컬럼 추가) 이후에도 그대로 복원되어야 한다
        helper.createDatabase(dbName, 5).apply {
            execSQL(
                "INSERT INTO active_run (id, startedAtWallClock, activeMillis, distanceMeters, rejectedPoints, flaggedDistanceMeters, " +
                    "noStepFlaggedMeters, playerLevel, steps, splits, loot, updatedAt) VALUES (1, 1000, 60000, 250.0, 0, 0.0, 0.0, 3, NULL, '', '', 2000)",
            )
            execSQL("INSERT INTO active_run_points (segment, latitude, longitude) VALUES (0, 37.5, 127.0)")
            close()
        }
        helper.runMigrationsAndValidate(dbName, 6, true, *AppDatabase.MANUAL_MIGRATIONS).close()
        val db = Room.databaseBuilder(TestData.context, AppDatabase::class.java, dbName)
            .addMigrations(*AppDatabase.MANUAL_MIGRATIONS)
            .allowMainThreadQueries()
            .build()
        runBlocking {
            val cp = com.runquest.app.data.tracking.ActiveRunStore(db).load()!!
            assertEquals(250.0, cp.distanceMeters, 0.0)
            assertEquals(1, cp.segments.single().size)
            assertNull(cp.goal) // v6 컬럼: 기존 체크포인트는 목표 없음
        }
        db.close()
    }

    @Test
    fun v8ToV9KeepsDataAndAddsPetTables() {
        // v9: 펫·알·거점 방문 기록 테이블이 새로 생기고 기존 캐릭터·아이템은 그대로
        helper.createDatabase(dbName, 8).apply {
            execSQL(
                "INSERT INTO heroes (id, uuid, name, characterClass, skin, face, hairStyle, hairColor, outfit, totalXp, gold, createdAt, lastPlayedAt, stones) " +
                    "VALUES (1, 'hero-1', '테스터', 'KNIGHT', 0, 0, 0, 0, 0, 900, 120, 10, 20, 2)",
            )
            execSQL(
                "INSERT INTO items (uuid, templateId, rarity, level, strength, endurance, agility, willpower, enhanceLevel, equipped, acquiredAt, heroId) " +
                    "VALUES ('item-1', 'gloves', 'RARE', 2, 4, 0, 4, 0, 1, 1, 2000, 1)",
            )
            close()
        }
        helper.runMigrationsAndValidate(dbName, 9, true, *AppDatabase.MANUAL_MIGRATIONS).close()
        val db = Room.databaseBuilder(TestData.context, AppDatabase::class.java, dbName)
            .addMigrations(*AppDatabase.MANUAL_MIGRATIONS)
            .allowMainThreadQueries()
            .build()
        runBlocking {
            assertEquals(120L, db.heroDao().get(1)!!.gold)
            assertEquals("item-1", db.itemDao().getAll().single().uuid)
            assertTrue(db.petDao().getAll().isEmpty())
            assertTrue(db.petDao().getAllEggs().isEmpty())
            db.petDao().insert(PetEntity(heroId = 1, species = "WIND_FOX", rarity = "RARE", level = 3, acquiredAt = 1))
            db.petDao().insertEggs(listOf(EggEntity(heroId = 1, rarity = "EPIC", acquiredAt = 2)))
            db.stopVisitDao().insertAll(listOf(StopVisitEntity("node/1", "2026-12-06", 3)))
            assertEquals("WIND_FOX", db.petDao().getByHero(1).single().species)
            assertEquals(0.0, db.petDao().getEggsByHero(1).single().progressMeters, 0.0)
            assertEquals(listOf("node/1"), db.stopVisitDao().stopIdsOn("2026-12-06"))
        }
        db.close()
    }

    private companion object {
        const val LATEST = AppDatabase.VERSION
    }
}
