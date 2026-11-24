package com.runquest.app.data.repository

import com.runquest.app.data.db.AchievementEntity
import com.runquest.app.data.db.AppDatabase
import com.runquest.app.data.db.CharacterEntity
import com.runquest.app.data.db.QuestCompletionEntity
import com.runquest.app.data.sync.CloudSync
import com.runquest.app.data.sync.NoOpCloudSync
import com.runquest.app.domain.BodyProfile
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

class CharacterRepository(db: AppDatabase, private val cloudSync: CloudSync = NoOpCloudSync) {
    private val characterDao = db.characterDao()
    private val progressDao = db.progressDao()

    /** 캐릭터가 아직 없으면 기본 캐릭터를 내보낸다. */
    fun observeCharacter(): Flow<CharacterEntity> = characterDao.observe().map { it ?: CharacterEntity() }

    suspend fun rename(name: String) {
        val current = characterDao.get() ?: CharacterEntity()
        characterDao.upsert(current.copy(name = name.trim().take(12).ifBlank { current.name }))
        cloudSync.characterChanged()
    }

    fun observeProfile(): Flow<BodyProfile?> = observeCharacter().map { it.toProfile() }

    suspend fun updateProfile(profile: BodyProfile) {
        val current = characterDao.get() ?: CharacterEntity()
        characterDao.upsert(current.withProfile(profile))
        cloudSync.characterChanged()
    }

    fun observeQuestCompletions(): Flow<List<QuestCompletionEntity>> = progressDao.observeQuestCompletions()

    fun observeAchievements(): Flow<List<AchievementEntity>> = progressDao.observeAchievements()
}
