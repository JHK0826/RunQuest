package com.runquest.app.data.tracking

import androidx.room.withTransaction
import com.runquest.app.data.db.ActiveRunEntity
import com.runquest.app.data.db.ActiveRunPointEntity
import com.runquest.app.data.db.AppDatabase
import com.runquest.app.domain.CheckpointCodec
import com.runquest.app.domain.RunGoal
import com.runquest.app.domain.SessionCheckpoint
import com.runquest.app.domain.model.LatLng

/** 진행 중 러닝 체크포인트 저장소 (테스트에서 가짜로 바꿀 수 있게 인터페이스로 둔다) */
interface CheckpointStore {
    /**
     * 체크포인트를 저장한다. 경로 좌표는 [alreadySavedPoints] 개 이후의 새 좌표만 추가한다.
     * @return 저장 후 전체 좌표 수
     */
    suspend fun save(checkpoint: SessionCheckpoint, alreadySavedPoints: Int): Int

    suspend fun load(): SessionCheckpoint?

    suspend fun clear()
}

/** Room 에 저장하는 구현. 상태는 1행을 덮어쓰고, 좌표는 뒤에 추가만 한다. */
class ActiveRunStore(private val db: AppDatabase) : CheckpointStore {
    private val dao = db.activeRunDao()

    override suspend fun save(checkpoint: SessionCheckpoint, alreadySavedPoints: Int): Int = db.withTransaction {
        // 러닝 중에는 거의 매초 저장하므로, 전체 경로를 복사하지 않고 새 좌표만 골라낸다.
        val total = checkpoint.segments.sumOf { it.size }
        val fresh = ArrayList<ActiveRunPointEntity>()
        var index = 0
        checkpoint.segments.forEachIndexed { seg, points ->
            val end = index + points.size
            if (end > alreadySavedPoints) {
                for (k in (alreadySavedPoints - index).coerceAtLeast(0) until points.size) {
                    fresh += ActiveRunPointEntity(segment = seg, latitude = points[k].latitude, longitude = points[k].longitude)
                }
            }
            index = end
        }
        if (fresh.isNotEmpty()) dao.insertPoints(fresh)
        dao.upsertState(
            ActiveRunEntity(
                startedAtWallClock = checkpoint.startedAtWallClock,
                activeMillis = checkpoint.activeMillis,
                distanceMeters = checkpoint.distanceMeters,
                rejectedPoints = checkpoint.rejectedPoints,
                flaggedDistanceMeters = checkpoint.flaggedDistanceMeters,
                noStepFlaggedMeters = checkpoint.noStepFlaggedMeters,
                playerLevel = checkpoint.playerLevel,
                steps = checkpoint.steps,
                splits = CheckpointCodec.encodeSplits(checkpoint.splits),
                loot = CheckpointCodec.encodeLoot(checkpoint.loot),
                updatedAt = System.currentTimeMillis(),
                goal = RunGoal.encode(checkpoint.goal),
            ),
        )
        maxOf(total, alreadySavedPoints)
    }

    override suspend fun load(): SessionCheckpoint? = db.withTransaction {
        val s = dao.getState() ?: return@withTransaction null
        val segments = dao.getPoints()
            .groupBy { it.segment }
            .toSortedMap()
            .values
            .map { pts -> pts.map { LatLng(it.latitude, it.longitude) } }
        SessionCheckpoint(
            startedAtWallClock = s.startedAtWallClock,
            activeMillis = s.activeMillis,
            distanceMeters = s.distanceMeters,
            segments = segments,
            rejectedPoints = s.rejectedPoints,
            flaggedDistanceMeters = s.flaggedDistanceMeters,
            noStepFlaggedMeters = s.noStepFlaggedMeters,
            loot = CheckpointCodec.decodeLoot(s.loot),
            splits = CheckpointCodec.decodeSplits(s.splits),
            playerLevel = s.playerLevel,
            steps = s.steps,
            goal = RunGoal.decode(s.goal),
        )
    }

    override suspend fun clear() = db.withTransaction {
        dao.deleteState()
        dao.deletePoints()
    }
}
