package com.runquest.app.data.repository

import androidx.room.withTransaction
import com.runquest.app.data.db.AchievementEntity
import com.runquest.app.data.db.AppDatabase
import com.runquest.app.data.db.CharacterEntity
import com.runquest.app.data.db.HeroEntity
import com.runquest.app.data.db.QuestCompletionEntity
import com.runquest.app.data.sync.CloudSync
import com.runquest.app.data.sync.DeletedHero
import com.runquest.app.data.sync.NoOpCloudSync
import com.runquest.app.domain.Appearance
import com.runquest.app.domain.BodyProfile
import com.runquest.app.domain.CharacterClass
import com.runquest.app.domain.HeroRules
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map

/** 지금 고른 캐릭터를 찾는다. 고른 적이 없으면 가장 최근에 달린 캐릭터. */
class ActiveHeroSource(db: AppDatabase) {
    private val characterDao = db.characterDao()
    private val heroDao = db.heroDao()

    fun observe(): Flow<HeroEntity?> = combine(characterDao.observe(), heroDao.observeAll()) { c, heroes -> pick(c, heroes) }

    fun observeId(): Flow<Long?> = observe().map { it?.id }.distinctUntilChanged()

    suspend fun get(): HeroEntity? = pick(characterDao.get(), heroDao.getAll())

    /** 지금 캐릭터의 목록(러닝·아이템 등)을 따라간다. 캐릭터가 없으면 [empty]. */
    @OptIn(ExperimentalCoroutinesApi::class)
    fun <T> follow(empty: T, block: (Long) -> Flow<T>): Flow<T> =
        observeId().flatMapLatest { id -> if (id == null) flowOf(empty) else block(id) }

    private fun pick(c: CharacterEntity?, heroes: List<HeroEntity>): HeroEntity? =
        heroes.firstOrNull { it.id == c?.activeHeroId } ?: heroes.maxByOrNull { it.lastPlayedAt }
}

class CharacterRepository(private val db: AppDatabase, private val cloudSync: CloudSync = NoOpCloudSync) {
    private val characterDao = db.characterDao()
    private val heroDao = db.heroDao()
    private val runDao = db.runDao()
    private val itemDao = db.itemDao()
    private val progressDao = db.progressDao()
    val active = ActiveHeroSource(db)

    /** 계정 공통 정보(신체 정보, 지금 캐릭터 id). 아직 없으면 기본값. */
    fun observeCharacter(): Flow<CharacterEntity> = characterDao.observe().map { it ?: CharacterEntity() }

    fun observeHeroes(): Flow<List<HeroEntity>> = heroDao.observeAll()

    fun observeActiveHero(): Flow<HeroEntity?> = active.observe()

    suspend fun activeHero(): HeroEntity? = active.get()

    suspend fun heroCount(): Int = heroDao.getAll().size

    /**
     * 새 캐릭터를 만들고 지금 캐릭터로 고른다. 처음 만드는 캐릭터는 v6 까지의 단일 캐릭터 경험치·골드·아이템·기록을 물려받는다.
     * 직업마다 캐릭터는 1명만 키울 수 있다.
     * @param profile 처음 만들 때 함께 입력한 신체 정보 (계정 공통)
     * @return 새 캐릭터 id. 같은 직업 캐릭터가 이미 있거나 캐릭터 수가 최대면 null.
     */
    suspend fun createHero(name: String, cls: CharacterClass, appearance: Appearance, profile: BodyProfile? = null): Long? {
        val id = db.withTransaction {
            val heroes = heroDao.getAll()
            if (heroes.size >= HeroRules.MAX_HEROES || heroes.any { it.cls == cls }) return@withTransaction null
            val account = characterDao.get() ?: CharacterEntity()
            val first = heroes.isEmpty()
            val now = System.currentTimeMillis()
            val a = appearance.normalized()
            val id = heroDao.insert(
                HeroEntity(
                    name = cleanName(name, fallback = account.name),
                    characterClass = cls.name,
                    skin = a.skin, face = a.face, hairStyle = a.hairStyle, hairColor = a.hairColor, outfit = a.outfit,
                    totalXp = if (first) account.totalXp else 0,
                    gold = if (first) account.gold else 0,
                    createdAt = now,
                    lastPlayedAt = now,
                ),
            )
            if (first) {
                runDao.adoptOrphans(id)
                itemDao.adoptOrphans(id)
            }
            var updated = account.copy(activeHeroId = id)
            if (first) updated = updated.copy(totalXp = 0, gold = 0)
            if (profile != null) updated = updated.withProfile(profile)
            characterDao.upsert(updated)
            id
        }
        if (id != null) {
            cloudSync.characterChanged()
            cloudSync.refreshStats() // 공개 프로필(레벨·칭호)
        }
        return id
    }

    /**
     * 캐릭터 초기화: 캐릭터와 그 캐릭터의 러닝 기록(경로·구간)·아이템·펫·알을 모두 지운다 (클라우드에서도).
     * 퀘스트·업적·친구·신체 정보는 계정 공통이라 그대로 둔다. 지운 캐릭터가 지금 캐릭터였으면 가장 최근에 달린 캐릭터로 바꾼다.
     * 진행 중인(또는 복구를 기다리는) 러닝이 있으면 지우지 않는다.
     * @return 지웠으면 true
     */
    suspend fun deleteHero(id: Long): Boolean {
        val deleted = db.withTransaction {
            if (db.activeRunDao().getState() != null) return@withTransaction null
            val hero = heroDao.get(id) ?: return@withTransaction null
            val petDao = db.petDao()
            val info = DeletedHero(
                heroUuid = hero.uuid,
                characterClass = hero.characterClass,
                runUuids = runDao.uuidsByHero(id),
                itemUuids = itemDao.uuidsByHero(id),
                petUuids = petDao.uuidsByHero(id),
                eggUuids = petDao.eggUuidsByHero(id),
            )
            runDao.deletePointsByHero(id)
            runDao.deleteSplitsByHero(id)
            itemDao.deleteByHero(id) // 아이템이 러닝을 가리킬 수 있어 러닝보다 먼저
            runDao.deleteByHero(id)
            petDao.deleteByHero(id)
            petDao.deleteEggsByHero(id)
            heroDao.delete(id)
            val account = characterDao.get()
            if (account != null && account.activeHeroId == id) {
                val next = heroDao.getAll().maxByOrNull { it.lastPlayedAt }
                characterDao.upsert(account.copy(activeHeroId = next?.id))
            }
            info
        } ?: return false
        cloudSync.heroDeleted(deleted)
        return true
    }

    /** 다른 캐릭터로 바꾼다 (진행 중인 러닝이 없을 때만 화면에서 부른다) */
    suspend fun switchHero(id: Long) {
        db.withTransaction {
            val hero = heroDao.get(id) ?: return@withTransaction
            heroDao.update(hero.copy(lastPlayedAt = System.currentTimeMillis()))
            characterDao.upsert((characterDao.get() ?: CharacterEntity()).copy(activeHeroId = id))
        }
        cloudSync.characterChanged()
        cloudSync.refreshStats()
    }

    /** 지금 캐릭터의 외형을 바꾼다 (직업은 바꿀 수 없다) */
    suspend fun updateAppearance(appearance: Appearance) {
        val hero = active.get() ?: return
        heroDao.update(hero.withAppearance(appearance.normalized()))
        cloudSync.characterChanged()
    }

    suspend fun rename(name: String) {
        val hero = active.get() ?: return
        heroDao.update(hero.copy(name = cleanName(name, fallback = hero.name)))
        cloudSync.characterChanged()
    }

    fun observeProfile(): Flow<BodyProfile?> = observeCharacter().map { it.toProfile() }

    suspend fun updateProfile(profile: BodyProfile) {
        val current = characterDao.get() ?: CharacterEntity()
        characterDao.upsert(current.withProfile(profile))
        cloudSync.characterChanged()
    }

    /** 신체 정보 수집 동의를 철회하면 신체 정보를 지운다 (클라우드에서도 지워진다) */
    suspend fun clearProfile() {
        val current = characterDao.get() ?: return
        characterDao.upsert(current.copy(heightCm = null, weightKg = null, birthYear = null, sex = null))
        cloudSync.characterChanged()
    }

    fun observeQuestCompletions(): Flow<List<QuestCompletionEntity>> = progressDao.observeQuestCompletions()

    fun observeAchievements(): Flow<List<AchievementEntity>> = progressDao.observeAchievements()

    private fun cleanName(name: String, fallback: String) = name.trim().take(HeroRules.NAME_MAX).ifBlank { fallback.ifBlank { "러너" } }
}
