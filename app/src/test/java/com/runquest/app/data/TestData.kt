package com.runquest.app.data

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.runquest.app.data.db.AppDatabase
import com.runquest.app.data.sync.CloudSync
import kotlin.random.Random

/** Robolectric 테스트 공용 도우미 */
object TestData {
    val context: Context get() = ApplicationProvider.getApplicationContext()

    fun inMemoryDb(): AppDatabase =
        Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java).allowMainThreadQueries().build()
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
}

/** nextDouble() 이 항상 [value] 인 Random */
class FixedRandom(private val value: Double) : Random() {
    override fun nextBits(bitCount: Int): Int = 0
    override fun nextDouble(): Double = value
}
