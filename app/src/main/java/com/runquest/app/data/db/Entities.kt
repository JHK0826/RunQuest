package com.runquest.app.data.db

import com.runquest.app.domain.StatType
import com.runquest.app.domain.ItemOption
import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import com.runquest.app.domain.Appearance
import com.runquest.app.domain.BodyProfile
import com.runquest.app.domain.CharacterClass
import com.runquest.app.domain.CharacterStats
import com.runquest.app.domain.Egg
import com.runquest.app.domain.HeroLook
import com.runquest.app.domain.Item
import com.runquest.app.domain.ItemAffix
import com.runquest.app.domain.LevelSystem
import com.runquest.app.domain.Pet
import com.runquest.app.domain.PetSpecies
import com.runquest.app.domain.RaidRunInput
import com.runquest.app.domain.Rarity
import com.runquest.app.domain.Sex
import com.runquest.app.domain.model.LatLng
import com.runquest.app.domain.model.RunSummary
import java.util.UUID

@Entity(tableName = "runs", indices = [Index(value = ["uuid"], unique = true)])
data class RunEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    /** 기기 간 고유 ID (DB v4). 클라우드 문서 ID 로 쓴다. */
    @ColumnInfo(defaultValue = "") val uuid: String = UUID.randomUUID().toString(),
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
    /** 이 러닝에서 주운 골드 (DB v3) */
    @ColumnInfo(defaultValue = "0") val goldEarned: Int = 0,
    /** 이 러닝에서 주운 아이템 수 (DB v3) */
    @ColumnInfo(defaultValue = "0") val itemsFound: Int = 0,
    /** 걸음 수 (DB v5). 걸음 센서가 없거나 v5 이전 기록은 null. */
    val steps: Int? = null,
    /** 달린 캐릭터 (DB v7). v6 이전 기록은 첫 캐릭터를 만들 때 그 캐릭터로 옮긴다. */
    val heroId: Long? = null,
    /** v0.5 의 일일 던전 피해 (DB v8). v0.6 부터는 던전 탭에서 입장할 때 계산하므로 더 쓰지 않는다 */
    @ColumnInfo(defaultValue = "0") val dungeonDamage: Int = 0,
    /** 오늘 던전 관문 체력의 기준 전투력 (DB v8, 그날 첫 러닝 때 정해짐) */
    @ColumnInfo(defaultValue = "0") val dungeonRefPower: Int = 0,
    /** 이 러닝까지 오늘 돌파한 관문 수 (DB v8) */
    @ColumnInfo(defaultValue = "0") val dungeonGates: Int = 0,
) {
    fun toSummary() = RunSummary(id, startedAt, endedAt, distanceMeters, activeMillis, xpEarned, caloriesKcal ?: 0.0)

    fun toRaidInput() = RaidRunInput(endedAt, distanceMeters)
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

/**
 * 계정 공통 정보 (1행, id = 1): 신체 정보와 지금 고른 캐릭터.
 * name·totalXp·gold 는 v6 까지 쓰던 단일 캐릭터 값으로, 첫 캐릭터([HeroEntity])를 만들 때 옮기고 0 으로 비운다.
 */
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
    /** 보유 골드 (DB v3) */
    @ColumnInfo(defaultValue = "0") val gold: Long = 0,
    /** 지금 고른 캐릭터 (DB v7) */
    val activeHeroId: Long? = null,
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

/** 보유 아이템 (DB v3). 기록을 지워도 아이템은 남도록 runs 와 외래키를 걸지 않는다. */
@Entity(tableName = "items", indices = [Index("equipped"), Index(value = ["uuid"], unique = true)])
data class ItemEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    /** 기기 간 고유 ID (DB v4). 클라우드 문서 ID 로 쓴다. */
    @ColumnInfo(defaultValue = "") val uuid: String = UUID.randomUUID().toString(),
    val templateId: String,
    /** [Rarity] 의 이름 */
    val rarity: String,
    val level: Int,
    val strength: Int,
    val endurance: Int,
    val agility: Int,
    val willpower: Int,
    val enhanceLevel: Int = 0,
    val equipped: Boolean = false,
    val acquiredAt: Long,
    val sourceRunId: Long? = null,
    /** 얻은 러닝의 uuid (DB v4). 클라우드에서 내려받을 때 sourceRunId 를 다시 연결하는 데 쓴다. */
    val sourceRunUuid: String? = null,
    /** 가진 캐릭터 (DB v7) */
    val heroId: Long? = null,
    /** 지력 (DB v7) */
    @ColumnInfo(defaultValue = "0") val intelligence: Int = 0,
    /** 수식어 ID ([ItemAffix.id], DB v8). 무기와 v0.4 이하 아이템은 null */
    val affix: String? = null,
    /** 잠금 (DB v8) */
    @ColumnInfo(defaultValue = "0") val locked: Boolean = false,
    /** 추가 옵션 능력치 ([StatType] 이름, DB v8). 없으면 null */
    val extraStat: String? = null,
    /** 추가 옵션 수치 (DB v8) */
    @ColumnInfo(defaultValue = "0") val extraValue: Int = 0,
) {
    fun toItem() = Item(
        id = id,
        templateId = templateId,
        rarity = runCatching { Rarity.valueOf(rarity) }.getOrDefault(Rarity.COMMON),
        level = level,
        rolledStats = CharacterStats(strength, endurance, agility, willpower, intelligence),
        enhanceLevel = enhanceLevel,
        equipped = equipped,
        acquiredAt = acquiredAt,
        sourceRunId = sourceRunId,
        affix = ItemAffix.fromId(affix),
        locked = locked,
        option = extraStat?.let { s -> StatType.entries.firstOrNull { it.name == s } }?.let { ItemOption(it, extraValue) },
    )

    fun withOption(o: ItemOption?) = copy(extraStat = o?.stat?.name, extraValue = o?.value ?: 0)
}

/**
 * 캐릭터 (DB v7). 한 사람이 여러 캐릭터를 키울 수 있고, 캐릭터마다 직업·외형·레벨(경험치)·골드가 따로다.
 * 아이템과 러닝 기록은 heroId 로 캐릭터에 속한다.
 */
@Entity(tableName = "heroes", indices = [Index(value = ["uuid"], unique = true)])
data class HeroEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    /** 기기 간 고유 ID. 클라우드 문서 ID 로 쓴다. */
    val uuid: String = UUID.randomUUID().toString(),
    val name: String,
    /** [CharacterClass] 의 이름 */
    val characterClass: String,
    val skin: Int = 1,
    val face: Int = 0,
    val hairStyle: Int = 0,
    val hairColor: Int = 1,
    val outfit: Int = 0,
    val totalXp: Long = 0,
    val gold: Long = 0,
    val createdAt: Long = System.currentTimeMillis(),
    val lastPlayedAt: Long = System.currentTimeMillis(),
    /** 옵션 부여석 (DB v8, 일일 던전 보상) */
    @ColumnInfo(defaultValue = "0") val stones: Int = 0,
) {
    val cls: CharacterClass get() = CharacterClass.fromName(characterClass) ?: CharacterClass.WARRIOR
    val appearance: Appearance get() = Appearance(skin, face, hairStyle, hairColor, outfit).normalized()
    val level: Int get() = LevelSystem.levelInfo(totalXp).level
    val look: HeroLook get() = HeroLook(cls, LevelSystem.tierIndex(level), appearance)
    val title: String get() = LevelSystem.tierFor(level).title(cls)

    fun withAppearance(a: Appearance) = copy(skin = a.skin, face = a.face, hairStyle = a.hairStyle, hairColor = a.hairColor, outfit = a.outfit)
}

/** 저장된 경로 좌표를 구간별 목록으로 묶는다 (segment, seq 순). */
fun List<RunPointEntity>.toSegments(): List<List<LatLng>> =
    groupBy { it.segment }
        .toSortedMap()
        .values
        .map { points -> points.sortedBy { it.seq }.map { LatLng(it.latitude, it.longitude) } }

/** 구간별 경로를 저장용 좌표 행으로 펼친다. */
fun List<List<LatLng>>.toPointEntities(runId: Long): List<RunPointEntity> =
    flatMapIndexed { segIndex, segment ->
        segment.mapIndexed { i, p ->
            RunPointEntity(runId = runId, segment = segIndex, seq = i, latitude = p.latitude, longitude = p.longitude)
        }
    }

/** 1km 구간 기록 (DB v5). 마지막 구간은 1km 보다 짧을 수 있다. */
@Entity(
    tableName = "run_splits",
    primaryKeys = ["runId", "idx"],
    foreignKeys = [
        ForeignKey(entity = RunEntity::class, parentColumns = ["id"], childColumns = ["runId"], onDelete = ForeignKey.CASCADE),
    ],
    indices = [Index("runId")],
)
data class RunSplitEntity(
    val runId: Long,
    val idx: Int,
    val distanceMeters: Double,
    val durationMillis: Long,
) {
    fun toSplit() = com.runquest.app.domain.Split(idx, distanceMeters, durationMillis)
}

fun List<com.runquest.app.domain.Split>.toSplitEntities(runId: Long) =
    map { RunSplitEntity(runId, it.index, it.distanceMeters, it.durationMillis) }

/**
 * 진행 중인 러닝의 체크포인트 (DB v5, 1행). 앱이 강제 종료되어도 다시 열면 이어서 달릴 수 있게 한다.
 * 구간·전리품은 [com.runquest.app.domain.CheckpointCodec] 문자열로 저장한다.
 */
@Entity(tableName = "active_run")
data class ActiveRunEntity(
    @PrimaryKey val id: Int = 1,
    val startedAtWallClock: Long,
    val activeMillis: Long,
    val distanceMeters: Double,
    val rejectedPoints: Int,
    val flaggedDistanceMeters: Double,
    val noStepFlaggedMeters: Double,
    val playerLevel: Int,
    val steps: Int?,
    val splits: String,
    val loot: String,
    val updatedAt: Long,
    /** 러닝 목표 (RunGoal.encode, v6). 없으면 null. */
    val goal: String? = null,
)

/** 진행 중인 러닝의 경로 좌표 (DB v5). 좌표가 들어올 때마다 뒤에 추가만 한다. */
@Entity(tableName = "active_run_points")
data class ActiveRunPointEntity(
    @PrimaryKey(autoGenerate = true) val seq: Long = 0,
    val segment: Int,
    val latitude: Double,
    val longitude: Double,
)

/** [Rarity] 이름을 읽는다 (알 수 없는 값은 일반) */
private fun rarityOf(name: String): Rarity = runCatching { Rarity.valueOf(name) }.getOrDefault(Rarity.COMMON)

/** 펫 (DB v9). 거점에서 얻은 알을 부화시키거나 합성해 얻는다. 캐릭터마다 1마리가 동행한다([companion]). */
@Entity(tableName = "pets", indices = [Index(value = ["uuid"], unique = true), Index("heroId")])
data class PetEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    /** 기기 간 고유 ID. 클라우드 문서 ID 로 쓴다. */
    val uuid: String = UUID.randomUUID().toString(),
    /** 가진 캐릭터 */
    val heroId: Long? = null,
    /** [PetSpecies] 의 이름 */
    val species: String,
    /** [Rarity] 의 이름 */
    val rarity: String,
    /** 부화(합성)할 때의 캐릭터 레벨 */
    val level: Int,
    val enhanceLevel: Int = 0,
    /** 지금 동행 중 (캐릭터마다 1마리) */
    val companion: Boolean = false,
    val acquiredAt: Long,
) {
    fun toPet() = Pet(
        id = id,
        species = PetSpecies.fromName(species) ?: PetSpecies.CLOUD_RABBIT,
        rarity = rarityOf(rarity),
        level = level,
        enhanceLevel = enhanceLevel,
        companion = companion,
        acquiredAt = acquiredAt,
    )

    companion object {
        fun from(pet: Pet, heroId: Long?) = PetEntity(
            heroId = heroId, species = pet.species.name, rarity = pet.rarity.name, level = pet.level,
            enhanceLevel = pet.enhanceLevel, companion = pet.companion, acquiredAt = pet.acquiredAt,
        )
    }
}

/** 펫 알 (DB v9). 가진 알에는 달린 거리가 함께 쌓이고, 등급별 거리를 채우면 러닝을 저장할 때 부화한다. */
@Entity(tableName = "eggs", indices = [Index(value = ["uuid"], unique = true), Index("heroId")])
data class EggEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    /** 기기 간 고유 ID. 클라우드 문서 ID 로 쓴다. */
    val uuid: String = UUID.randomUUID().toString(),
    /** 가진 캐릭터 */
    val heroId: Long? = null,
    /** [Rarity] 의 이름 */
    val rarity: String,
    /** 지금까지 쌓인 거리 (m) */
    val progressMeters: Double = 0.0,
    val acquiredAt: Long,
) {
    fun toEgg() = Egg(id = id, rarity = rarityOf(rarity), progressMeters = progressMeters, acquiredAt = acquiredAt)
}

/**
 * 거점 방문 기록 (DB v9): 거점마다 하루 한 번만 보상을 주는 데 쓴다.
 * 어느 장소에 갔는지가 드러나므로 기기에만 두고 클라우드에 올리지 않으며, 최근 2일 것만 남긴다.
 */
@Entity(tableName = "stop_visits", primaryKeys = ["stopId", "dayKey"])
data class StopVisitEntity(
    /** OpenStreetMap 요소 ID ("node/123") */
    val stopId: String,
    /** 현지 날짜 (yyyy-MM-dd, [com.runquest.app.domain.StopDay.key]) */
    val dayKey: String,
    val visitedAt: Long,
)
