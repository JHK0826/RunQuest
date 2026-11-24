package com.runquest.app.domain.sync

/** 기기 또는 클라우드에 있는 데이터의 요약 (첫 로그인 때 비교·표시용) */
data class DataSummary(
    val totalXp: Long = 0,
    val level: Int = 1,
    val runCount: Int = 0,
    val totalDistanceMeters: Double = 0.0,
    val itemCount: Int = 0,
) {
    val isEmpty: Boolean get() = runCount == 0 && itemCount == 0 && totalXp == 0L
}

enum class SyncAction {
    /** 양쪽 모두 비어 있음 */
    NOTHING,

    /** 클라우드가 비어 있음 → 기기 데이터를 올린다 */
    UPLOAD_LOCAL,

    /** 기기가 비어 있음 → 클라우드 데이터를 내려받는다 */
    DOWNLOAD_CLOUD,

    /** 양쪽 모두 데이터가 있음 → 사용자에게 고르게 한다 */
    ASK_USER,
}

object SyncDecision {
    /** 이 기기에서 이 계정으로 처음 로그인했을 때 무엇을 할지 정한다. [cloud] 가 null 이면 클라우드에 데이터가 없는 것. */
    fun decide(local: DataSummary, cloud: DataSummary?): SyncAction {
        val cloudEmpty = cloud == null || cloud.isEmpty
        return when {
            cloudEmpty && local.isEmpty -> SyncAction.NOTHING
            cloudEmpty -> SyncAction.UPLOAD_LOCAL
            local.isEmpty -> SyncAction.DOWNLOAD_CLOUD
            else -> SyncAction.ASK_USER
        }
    }
}
