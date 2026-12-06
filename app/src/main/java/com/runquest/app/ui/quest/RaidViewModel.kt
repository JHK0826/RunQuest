package com.runquest.app.ui.quest

import kotlinx.coroutines.flow.flowOf
import com.runquest.app.data.repository.PetRepository
import com.runquest.app.domain.Loadout
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.runquest.app.data.repository.CharacterRepository
import com.runquest.app.data.repository.ItemRepository
import com.runquest.app.data.repository.RaidRewardRepository
import com.runquest.app.data.repository.RunRepository
import com.runquest.app.domain.Boss
import com.runquest.app.domain.ClassGrowth
import com.runquest.app.domain.Combat
import com.runquest.app.domain.Equipment
import com.runquest.app.domain.Raid
import com.runquest.app.domain.RaidReward
import com.runquest.app.domain.RaidTier
import com.runquest.app.domain.WorldBossEntry
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.time.Instant
import java.time.ZoneId

/** 월드보스 랭킹을 읽는 곳 (로그인한 Firebase 빌드에서만 있음). 테스트에서는 가짜로 바꾼다. */
interface WorldBossSource {
    suspend fun top(weekKey: String): List<WorldBossEntry>
    suspend fun me(weekKey: String): Pair<WorldBossEntry, Int>?
    /** (참여자 수, 모두가 준 피해 합계) */
    suspend fun totals(weekKey: String): Pair<Int, Long>
}

/** 클라우드에서 읽은 한 주의 랭킹 */
data class BossBoard(
    val top: List<WorldBossEntry> = emptyList(),
    val me: Pair<WorldBossEntry, Int>? = null,
    val participants: Int = 0,
    val totalDamage: Long = 0,
)

data class RaidUiState(
    val boss: Boss,
    val weekKey: String,
    val endsAt: Instant,
    /** 이번 주 내 피해 = 이번 주 총 거리 × 지금 전투력 */
    val myDamage: Long,
    /** 이번 주 총 러닝 거리 (모든 캐릭터) */
    val weekDistanceMeters: Double,
    val myRuns: Int,
    /** 지금 전투력 = 1km 달릴 때 주는 피해 */
    val combatPower: Int,
    val level: Int,
    /** 로그인해서 월드보스 랭킹에 참여할 수 있는지 */
    val online: Boolean,
    val optedOut: Boolean = false,
    val loading: Boolean = false,
    val error: String? = null,
    val board: BossBoard = BossBoard(),
    val lastWeek: LastWeek? = null,
) {
    val myRank: Int? get() = board.me?.second
    /** 지금 순위대로 끝나면 받을 보상 */
    val expectedTier: RaidTier? get() = myRank?.let { Raid.tier(it, board.participants, myDamage) }
}

/** 지난주 결과와 보상 */
data class LastWeek(
    val weekKey: String,
    val boss: Boss,
    val rank: Int?,
    val participants: Int,
    val damage: Long,
    val tier: RaidTier?,
    val claimed: Boolean,
)

class RaidViewModel(
    characterRepository: CharacterRepository,
    runRepository: RunRepository,
    itemRepository: ItemRepository,
    private val rewards: RaidRewardRepository,
    private val source: WorldBossSource?,
    private val optedOut: () -> Boolean = { false },
    private val clock: () -> Instant = { Instant.now() },
    private val zone: () -> ZoneId = { ZoneId.systemDefault() },
    petRepository: PetRepository? = null,
) : ViewModel() {

    private val remote = MutableStateFlow(Remote())
    private data class Remote(val loading: Boolean = false, val error: String? = null, val board: BossBoard = BossBoard(), val lastWeek: LastWeek? = null)

    private val _reward = MutableStateFlow<RaidReward?>(null)
    /** 방금 받은 보상 (결과 창) */
    val reward: StateFlow<RaidReward?> = _reward.asStateFlow()
    fun dismissReward() { _reward.value = null }

    /** 아직 캐릭터·기록을 읽기 전이면 null */
    val uiState: StateFlow<RaidUiState?> = combine(
        characterRepository.observeActiveHero(),
        runRepository.observeAllRuns(), // 이번 주 내 피해는 모든 캐릭터 합계
        itemRepository.observeItems(),
        remote,
        petRepository?.observeCompanion() ?: flowOf(null),
    ) { hero, runs, items, r, companion ->
        hero ?: return@combine null
        val now = clock()
        val week = Raid.weekKey(now, zone())
        val level = hero.level
        val power = Loadout.combatPower(hero.cls, level, items, companion)
        val raidRuns = runs.map { it.toRaidInput() }
        RaidUiState(
            boss = Raid.bossFor(week),
            weekKey = week,
            endsAt = Raid.weekEnd(now, zone()),
            myDamage = Raid.weekDamage(raidRuns, power, now, zone()),
            weekDistanceMeters = Raid.weekDistance(raidRuns, now, zone()),
            myRuns = Raid.weekRunCount(raidRuns, now, zone()),
            combatPower = power,
            level = level,
            online = source != null,
            optedOut = optedOut(),
            loading = r.loading,
            error = r.error,
            board = r.board,
            lastWeek = r.lastWeek,
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    init {
        refresh()
    }

    /** 이번 주·지난주 랭킹을 다시 읽는다 */
    fun refresh() {
        val src = source ?: return
        viewModelScope.launch {
            remote.update { it.copy(loading = true, error = null) }
            runCatching {
                val now = clock()
                val week = Raid.weekKey(now, zone())
                val last = Raid.lastWeekKey(now, zone())
                val (count, total) = src.totals(week)
                val board = BossBoard(src.top(week), src.me(week), count, total)
                val lastMe = src.me(last)
                val (lastCount, _) = src.totals(last)
                val lastDamage = lastMe?.first?.damage ?: 0L
                val lastWeek = LastWeek(
                    weekKey = last,
                    boss = Raid.bossFor(last),
                    rank = lastMe?.second,
                    participants = lastCount,
                    damage = lastDamage,
                    tier = lastMe?.let { Raid.tier(it.second, lastCount, lastDamage) },
                    claimed = rewards.claimed(last),
                )
                board to lastWeek
            }.onSuccess { (board, lastWeek) -> remote.update { it.copy(loading = false, board = board, lastWeek = lastWeek) } }
                .onFailure { e -> remote.update { it.copy(loading = false, error = e.message ?: "월드보스 정보를 불러오지 못했습니다.") } }
        }
    }

    /** 지난주 순위 보상을 받는다 */
    fun claimLastWeek() {
        val last = remote.value.lastWeek ?: return
        val tier = last.tier ?: return
        if (last.claimed) return
        viewModelScope.launch {
            val got = rewards.claim(last.weekKey, tier)
            remote.update { it.copy(lastWeek = last.copy(claimed = true)) }
            _reward.value = got
        }
    }
}
