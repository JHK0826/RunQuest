package com.runquest.app.data

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.runquest.app.data.db.AppDatabase
import com.runquest.app.data.db.CharacterEntity
import com.runquest.app.data.db.HeroEntity
import com.runquest.app.domain.CharacterClass
import com.runquest.app.data.sync.CloudSync
import kotlin.random.Random

/** Robolectric 테스트 공용 도우미 */
object TestData {
    val context: Context get() = ApplicationProvider.getApplicationContext()

    fun inMemoryDb(): AppDatabase =
        Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java).allowMainThreadQueries().build()
}

/** 캐릭터를 하나 만들고 지금 캐릭터로 고른다 (러닝·아이템은 캐릭터에 속한다) */
suspend fun AppDatabase.addHero(cls: CharacterClass = CharacterClass.KNIGHT, name: String = "테스터"): Long {
    val id = heroDao().insert(HeroEntity(name = name, characterClass = cls.name))
    characterDao().upsert((characterDao().get() ?: CharacterEntity()).copy(activeHeroId = id))
    return id
}

/** 호출 내역을 기록하는 가짜 CloudSync */
class RecordingCloudSync : CloudSync {
    val calls = mutableListOf<String>()
    override fun runSaved(runId: Long) { calls += "runSaved:$runId" }
    override fun runDeleted(runUuid: String) { calls += "runDeleted:$runUuid" }
    override fun itemsChanged(itemIds: List<Long>) { calls += "itemsChanged:${itemIds.sorted()}" }
    override fun itemDeleted(itemUuid: String) { calls += "itemDeleted:$itemUuid" }
    override fun characterChanged() { calls += "characterChanged" }
    override fun refreshStats() { calls += "refreshStats" }
    override fun privacyChanged() { calls += "privacyChanged" }
    override fun petsChanged(petIds: List<Long>) { calls += "petsChanged:${petIds.sorted()}" }
    override fun petsDeleted(petUuids: List<String>) { calls += "petsDeleted:${petUuids.size}" }
    override fun eggsDeleted(eggUuids: List<String>) { calls += "eggsDeleted:${eggUuids.size}" }
    override fun heroDeleted(deleted: com.runquest.app.data.sync.DeletedHero) {
        calls += "heroDeleted:${deleted.heroUuid}:runs=${deleted.runUuids.size}:items=${deleted.itemUuids.size}:pets=${deleted.petUuids.size}:eggs=${deleted.eggUuids.size}"
    }
}

/** nextDouble() 이 항상 [value] 인 Random */
class FixedRandom(private val value: Double) : Random() {
    override fun nextBits(bitCount: Int): Int = 0
    override fun nextDouble(): Double = value
}
