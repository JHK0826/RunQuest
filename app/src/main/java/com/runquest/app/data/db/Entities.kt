package com.runquest.app.data.db

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import com.runquest.app.domain.BodyProfile
import com.runquest.app.domain.Sex
import com.runquest.app.domain.model.RunSummary

@Entity(tableName = "runs")
data class RunEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val startedAt: Long,
    val endedAt: Long,
    val distanceMeters: Double,
    val activeMillis: Long,
    val xpEarned: Int,
    val paceMultiplier: Double,
    val rejectedPoints: Int,
    val flaggedDistanceMeters: Double,
    /** 소모 칼로리. 신체 정보 입력 전(DB v1)에 저장된 기록은 null. */
    val caloriesKcal: Double? = null,
) {
    fun toSummary() = RunSummary(id, startedAt, endedAt, distanceMeters, activeMillis, xpEarned, caloriesKcal ?: 0.0)
}

@Entity(
    tableName = "run_points",
    foreignKeys = [
        ForeignKey(
            entity = RunEntity::class,
            parentColumns = ["id"],
            childColumns = ["runId"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
    indices = [Index("runId")],
)
data class RunPointEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val runId: Long,
    /** 경로 구간 번호 (일시정지·비정상 구간마다 증가) */
    val segment: Int,
    /** 구간 내 순서 */
    val seq: Int,
    val latitude: Double,
    val longitude: Double,
)

/** 캐릭터는 1명만 존재한다 (id = 1). 레벨·능력치는 경험치와 기록에서 계산한다. */
@Entity(tableName = "character")
data class CharacterEntity(
    @PrimaryKey val id: Int = SINGLETON_ID,
    val name: String = "러너",
    val totalXp: Long = 0,
    val createdAt: Long = System.currentTimeMillis(),
    // 신체 정보 (DB v2 에서 추가). 모두 입력되어야 프로필로 인정한다.
    val heightCm: Double? = null,
    val weightKg: Double? = null,
    val birthYear: Int? = null,
    /** [Sex] 의 이름 ("MALE" / "FEMALE") */
    val sex: String? = null,
) {
    fun toProfile(): BodyProfile? {
        val s = sex?.let { runCatching { Sex.valueOf(it) }.getOrNull() }
        if (heightCm == null || weightKg == null || birthYear == null || s == null) return null
        return BodyProfile(heightCm, weightKg, birthYear, s)
    }

    fun withProfile(profile: BodyProfile) = copy(
        heightCm = profile.heightCm,
        weightKg = profile.weightKg,
        birthYear = profile.birthYear,
        sex = profile.sex.name,
    )

    companion object { const val SINGLETON_ID = 1 }
}

/** 퀘스트 보상 수령 기록. 같은 기간(periodKey)에 중복 지급하지 않기 위해 사용한다. */
@Entity(tableName = "quest_completions", primaryKeys = ["questId", "periodKey"])
data class QuestCompletionEntity(
    val questId: String,
    val periodKey: String,
    val completedAt: Long,
    val rewardXp: Int,
)

@Entity(tableName = "achievements")
data class AchievementEntity(
    @PrimaryKey val id: String,
    val unlockedAt: Long,
)
