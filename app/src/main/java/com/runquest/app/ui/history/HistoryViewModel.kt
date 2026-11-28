package com.runquest.app.ui.history

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.runquest.app.data.db.RunEntity
import com.runquest.app.data.repository.ItemRepository
import com.runquest.app.data.repository.RunRepository
import com.runquest.app.domain.Item
import com.runquest.app.domain.PeriodStats
import com.runquest.app.domain.PeriodTotal
import com.runquest.app.domain.PersonalBests
import com.runquest.app.domain.PersonalRecord
import com.runquest.app.domain.RecordKind
import com.runquest.app.domain.Split
import com.runquest.app.domain.StatsPeriod
import com.runquest.app.domain.model.LatLng
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.time.Instant
import java.time.ZoneId

/** 기록 탭 위쪽의 기간별 거리 그래프와 최고 기록 */
data class HistoryStats(
    val period: StatsPeriod,
    val totals: List<PeriodTotal>,
    val bests: Map<RecordKind, PersonalRecord>,
)

class HistoryViewModel(
    private val repository: RunRepository,
    private val itemRepository: ItemRepository,
    private val now: () -> Instant = Instant::now,
    private val zone: () -> ZoneId = ZoneId::systemDefault,
) : ViewModel() {

    private val period = MutableStateFlow(StatsPeriod.WEEK)

    val stats: StateFlow<HistoryStats?> = combine(repository.observeRecordInputs(), period) { runs, p ->
        HistoryStats(p, PeriodStats.totals(runs, p, now(), zone()), PersonalBests.compute(runs))
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    fun selectPeriod(p: StatsPeriod) { period.value = p }

    val runs: StateFlow<List<RunEntity>?> = repository.observeRuns()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    fun observeRun(id: Long): Flow<RunEntity?> = repository.observeRun(id)

    /** 그 러닝에서 얻은 아이템 중 아직 보유 중인 것 */
    fun itemsFromRun(id: Long): Flow<List<Item>> = itemRepository.observeItemsFromRun(id)

    suspend fun splits(id: Long): List<Split> = repository.getSplits(id)

    suspend fun route(id: Long): List<List<LatLng>> = repository.getRoute(id)

    /** 기록을 삭제한다. 이미 받은 경험치는 회수하지 않는다. */
    fun delete(id: Long) {
        viewModelScope.launch { repository.deleteRun(id) }
    }
}
