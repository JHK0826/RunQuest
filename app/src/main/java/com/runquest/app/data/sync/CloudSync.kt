package com.runquest.app.data.sync

/**
 * 로컬 DB 가 바뀔 때 클라우드에 반영하는 통로.
 * 저장소(Run/Item/CharacterRepository)는 로컬 작업을 마친 뒤 이 메서드를 부른다.
 * 실제 전송은 백그라운드에서 하고, 오프라인이면 Firestore 가 모아 두었다가 연결되면 보낸다.
 * Firebase 가 설정되지 않은 빌드에서는 [NoOpCloudSync] 가 쓰인다.
 */
interface CloudSync {
    fun runSaved(runId: Long)
    fun runDeleted(runUuid: String)
    fun itemsChanged(itemIds: List<Long>)
    fun itemDeleted(itemUuid: String)

    /** 여러 아이템을 한꺼번에 지움 (일괄 판매) */
    fun itemsDeleted(itemUuids: List<String>) = itemUuids.forEach(::itemDeleted)
    fun characterChanged()

    /** 퀘스트 완료 기록이 생김 (러닝 밖에서: 월드보스 보상 받기) */
    fun questCompleted(questId: String, periodKey: String) = Unit

    /** 펫이 바뀜 (동행·강화·합성). 펫과 가진 캐릭터(강화 골드)를 올린다. 러닝 저장 때의 알 적립·부화는 [runSaved] 가 올린다. */
    fun petsChanged(petIds: List<Long>) = Unit

    /** 펫을 지움 (합성 재료) */
    fun petsDeleted(petUuids: List<String>) = Unit

    /** 알을 지움 (부화) */
    fun eggsDeleted(eggUuids: List<String>) = Unit

    /** 캐릭터 초기화: 캐릭터와 그 러닝·아이템·펫·알을 클라우드에서도 지우고, 그 직업 랭킹 항목을 지운 뒤 랭킹을 다시 계산한다. */
    fun heroDeleted(deleted: DeletedHero) = Unit

    /** 이번 주 랭킹 항목과 공개 프로필(레벨)을 다시 계산해 올린다. */
    fun refreshStats()

    /** 개인정보 설정이 바뀜: 설정을 계정에 저장하고 캐릭터(신체 정보)·랭킹에 반영한다. */
    fun privacyChanged()
}

/** 초기화로 지운 캐릭터와 그 데이터의 uuid (클라우드 문서 id) */
data class DeletedHero(
    val heroUuid: String,
    /** 지운 캐릭터의 직업 ([com.runquest.app.domain.CharacterClass] 이름). 그 직업 랭킹 보드의 내 항목을 지우는 데 쓴다. */
    val characterClass: String,
    val runUuids: List<String>,
    val itemUuids: List<String>,
    val petUuids: List<String>,
    val eggUuids: List<String>,
)

object NoOpCloudSync : CloudSync {
    override fun runSaved(runId: Long) = Unit
    override fun runDeleted(runUuid: String) = Unit
    override fun itemsChanged(itemIds: List<Long>) = Unit
    override fun itemDeleted(itemUuid: String) = Unit
    override fun characterChanged() = Unit
    override fun refreshStats() = Unit
    override fun privacyChanged() = Unit
}
