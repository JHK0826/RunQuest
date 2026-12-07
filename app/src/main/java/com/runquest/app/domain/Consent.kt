package com.runquest.app.domain

/**
 * 처음 시작할 때 받는 동의 항목.
 * 처리방침이나 동의 내용을 바꾸면 [ConsentPolicy.VERSION] 을 올린다. 그러면 다음 실행 때 동의 화면을 다시 띄운다.
 */
enum class ConsentItem(
    val title: String,
    val required: Boolean,
    /** 동의 화면에서 "보기"를 누르면 펼쳐지는 요약 */
    val summary: String,
) {
    PRIVACY_POLICY(
        "개인정보 처리방침",
        required = true,
        "러닝 기록·캐릭터·아이템·퀘스트, 로그인한 경우 Google 계정 정보(고유 ID·이메일·이름)를 게임 진행과 클라우드 저장에 씁니다. " +
            "정보를 판매하거나 광고에 쓰지 않으며, 로그아웃하면 기기의 기록을, 계정 삭제로 클라우드의 기록을 지울 수 있습니다.",
    ),
    LOCATION(
        "위치정보 수집·이용",
        required = true,
        "러닝 중과 대기 화면에서만 GPS 좌표를 받아 거리·속도·경로 계산, 부정 사용 방지, 주변 거점 찾기에 씁니다. " +
            "주변 거점은 앱에 든 지도 데이터에서 기기 안에서만 찾으며 위치를 밖으로 보내지 않습니다. " +
            "경로는 기기에 저장하고, 로그인한 경우 설정에서 켜 두면 클라우드에도 저장합니다(설정 > 개인정보에서 끄기·지우기). " +
            "경로는 다른 사용자에게 보이지 않습니다.",
    ),
    AGE_14(
        "만 14세 이상입니다",
        required = true,
        "만 14세 미만은 법정대리인의 동의가 필요해 이 앱을 쓸 수 없습니다.",
    ),
    BODY_INFO(
        "신체 정보 수집·이용",
        required = false,
        "키·몸무게·출생 연도·성별로 소모 칼로리, BMI, 기초대사량을 계산합니다. " +
            "동의하지 않아도 앱을 쓸 수 있고 칼로리 기능만 빠집니다. 설정 > 개인정보에서 언제든 철회할 수 있으며, 철회하면 입력한 신체 정보를 지웁니다.",
    ),
}

/** 기기에 저장하는 동의 기록 */
data class ConsentRecord(
    /** 동의한 동의 내용 버전. 0 이면 아직 동의하지 않음 */
    val version: Int = 0,
    /** 동의한 시각(epoch ms) */
    val agreedAt: Long = 0,
    /** 선택 항목: 신체 정보 수집·이용 */
    val bodyInfo: Boolean = false,
)

object ConsentPolicy {
    /**
     * 동의 내용 버전. 처리방침·동의 항목을 바꾸면 올린다.
     * (3: 주변 거점 찾기 — 위치 주변 영역을 Overpass API 로 전송, 4: 거점을 앱에 든 데이터에서 찾아 위치를 보내지 않음)
     */
    const val VERSION = 4

    /** 최소 나이(만). 출생 연도 검사에도 쓴다. */
    const val MIN_AGE = 14

    val required: List<ConsentItem> = ConsentItem.entries.filter { it.required }

    /** 동의 화면을 띄워야 하는지 (처음이거나 동의 내용이 바뀜) */
    fun needsConsent(record: ConsentRecord): Boolean = record.version < VERSION

    /** 필수 항목을 모두 골랐는지 */
    fun canProceed(checked: Set<ConsentItem>): Boolean = checked.containsAll(required)

    /** 동의 화면에서 고른 항목으로 기록을 만든다. 필수 항목이 빠지면 null. */
    fun agree(checked: Set<ConsentItem>, now: Long): ConsentRecord? =
        if (!canProceed(checked)) null else ConsentRecord(VERSION, now, bodyInfo = ConsentItem.BODY_INFO in checked)
}
