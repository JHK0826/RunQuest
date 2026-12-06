package com.runquest.app.ui.character

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.runquest.app.data.db.HeroEntity
import com.runquest.app.data.repository.CharacterRepository
import com.runquest.app.data.repository.ItemRepository
import com.runquest.app.data.repository.PetRepository
import com.runquest.app.data.repository.RunRepository
import com.runquest.app.data.settings.AppSettings
import com.runquest.app.domain.BodyProfile
import com.runquest.app.domain.CharacterStats
import com.runquest.app.domain.CharacterTier
import com.runquest.app.domain.ClassGrowth
import com.runquest.app.domain.Combat
import com.runquest.app.domain.CombatStats
import com.runquest.app.domain.Equipment
import com.runquest.app.domain.EquipmentSlot
import com.runquest.app.domain.Item
import com.runquest.app.domain.LevelInfo
import com.runquest.app.domain.LevelSystem
import com.runquest.app.domain.Pet
import com.runquest.app.domain.PlayerRecords
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.time.ZoneId

data class CharacterUiState(
    val hero: HeroEntity,
    val levelInfo: LevelInfo,
    val tier: CharacterTier,
    /** 레벨·직업에 따른 기본 능력치 */
    val stats: CharacterStats,
    /** 이 캐릭터로 달린 기록 */
    val records: PlayerRecords,
    val profile: BodyProfile?,
    /** 장착 장비 능력치 합계 */
    val equipmentBonus: CharacterStats,
    val equipped: Map<EquipmentSlot, Item>,
    val heroCount: Int,
    /** 신체 정보 수집에 동의했는지 */
    val bodyConsent: Boolean = true,
    /** 동행 펫 (없으면 null) */
    val companion: Pet? = null,
    /** 캐릭터가 2명 이상인 직업 (예전 버전에서 만든 같은 직업 캐릭터. 하나만 남기도록 안내) */
    val duplicateClasses: List<String> = emptyList(),
) {
    val name: String get() = hero.name
    val totalXp: Long get() = hero.totalXp
    val gold: Long get() = hero.gold

    /** 동행 펫 능력치 */
    val petBonus: CharacterStats get() = companion?.stats ?: CharacterStats.ZERO

    /** 최종 능력치 = 기본 + 장비 + 동행 펫 */
    val totalStats: CharacterStats get() = stats + equipmentBonus + petBonus

    /** 세부 스테이터스 (패시브 포함) */
    val combat: CombatStats get() = Combat.compute(hero.cls, levelInfo.level, totalStats)
}

class CharacterViewModel(
    private val characterRepository: CharacterRepository,
    runRepository: RunRepository,
    itemRepository: ItemRepository,
    private val appSettings: AppSettings? = null,
    petRepository: PetRepository? = null,
) : ViewModel() {

    val uiState: StateFlow<CharacterUiState?> = combine(
        combine(characterRepository.observeCharacter(), characterRepository.observeHeroes(), ::Pair),
        characterRepository.observeActiveHero().filterNotNull(),
        runRepository.observeRuns(),
        combine(itemRepository.observeItems(), appSettings?.settings ?: flowOf(null), ::Pair),
        petRepository?.observeCompanion() ?: flowOf(null),
    ) { (account, heroes), hero, runs, (items, settings), companion ->
        val level = LevelSystem.levelInfo(hero.totalXp)
        CharacterUiState(
            hero = hero,
            levelInfo = level,
            tier = LevelSystem.tierFor(level.level),
            stats = ClassGrowth.baseStats(hero.cls, level.level),
            records = PlayerRecords.from(runs.map { it.toSummary() }, level.level, ZoneId.systemDefault()),
            profile = account.toProfile(),
            equipmentBonus = Equipment.totalBonus(items),
            equipped = Equipment.bySlot(items),
            heroCount = heroes.size,
            bodyConsent = settings?.consent?.bodyInfo ?: true,
            companion = companion,
            duplicateClasses = heroes.groupBy { it.cls }.filterValues { it.size > 1 }.keys.sortedBy { it.ordinal }.map { it.label },
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    fun rename(name: String) {
        viewModelScope.launch { characterRepository.rename(name) }
    }

    /** 캐릭터 화면에서 신체 정보 수집에 동의한다 (설정 > 개인정보에서 철회) */
    fun consentBodyInfo() {
        appSettings?.update { it.copy(consent = it.consent.copy(bodyInfo = true)) }
    }

    fun updateProfile(profile: BodyProfile) {
        viewModelScope.launch { characterRepository.updateProfile(profile) }
    }
}
