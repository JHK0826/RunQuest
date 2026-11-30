package com.runquest.app.ui.components

import android.content.Context
import android.provider.Settings
import androidx.annotation.DrawableRes
import androidx.compose.animation.core.withInfiniteAnimationFrameMillis
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.imageResource
import androidx.compose.ui.unit.Dp
import com.runquest.app.R
import com.runquest.app.domain.LevelSystem
import kotlinx.coroutines.delay
import kotlin.math.roundToInt
import kotlin.math.roundToLong

/**
 * 프로젝트에서 직접 그린 픽셀 아트 (`tools/pixel_sprites.py` 로 생성, `res/drawable-nodpi`).
 * - 캐릭터: 칭호 6단계마다 서 있는 모습 1장 + 달리기 4프레임, 32×32
 * - 아이콘: 상자·코인, 16×16 (아이템 아이콘은 [ItemIcons])
 */
object PixelSprites {
    val tierSprites: List<Int> = listOf(
        R.drawable.pixel_tier0, R.drawable.pixel_tier1, R.drawable.pixel_tier2,
        R.drawable.pixel_tier3, R.drawable.pixel_tier4, R.drawable.pixel_tier5,
    )

    /** 단계별 달리기: 왼발 → 착지 → 오른발 → 착지 */
    val runSprites: List<List<Int>> = listOf(
        listOf(R.drawable.pixel_run_t0_f0, R.drawable.pixel_run_t0_f1, R.drawable.pixel_run_t0_f2, R.drawable.pixel_run_t0_f3),
        listOf(R.drawable.pixel_run_t1_f0, R.drawable.pixel_run_t1_f1, R.drawable.pixel_run_t1_f2, R.drawable.pixel_run_t1_f3),
        listOf(R.drawable.pixel_run_t2_f0, R.drawable.pixel_run_t2_f1, R.drawable.pixel_run_t2_f2, R.drawable.pixel_run_t2_f3),
        listOf(R.drawable.pixel_run_t3_f0, R.drawable.pixel_run_t3_f1, R.drawable.pixel_run_t3_f2, R.drawable.pixel_run_t3_f3),
        listOf(R.drawable.pixel_run_t4_f0, R.drawable.pixel_run_t4_f1, R.drawable.pixel_run_t4_f2, R.drawable.pixel_run_t4_f3),
        listOf(R.drawable.pixel_run_t5_f0, R.drawable.pixel_run_t5_f1, R.drawable.pixel_run_t5_f2, R.drawable.pixel_run_t5_f3),
    )

    @DrawableRes val chest: Int = R.drawable.pixel_chest

    @DrawableRes val coin: Int = R.drawable.pixel_coin

    private fun index(level: Int) = LevelSystem.tierIndex(level).coerceAtMost(tierSprites.lastIndex)

    /** 레벨의 칭호 단계에 맞는 서 있는 모습 */
    @DrawableRes
    fun character(level: Int): Int = tierSprites[index(level)]

    fun runFrames(level: Int): List<Int> = runSprites[index(level)]
}

/**
 * 픽셀 아트를 흐리지 않게 그린다: 최근접 보간, 원본 픽셀의 정수 배 크기(요청한 크기에 가장 가까운 배율).
 * 배율이 정수가 아니면 픽셀마다 굵기가 달라 보이므로 실제 크기는 [size] 와 조금 다를 수 있다.
 */
@Composable
fun PixelImage(
    @DrawableRes id: Int,
    contentDescription: String?,
    size: Dp,
    modifier: Modifier = Modifier,
    alpha: Float = 1f,
    colorFilter: ColorFilter? = null,
) {
    val bitmap = ImageBitmap.imageResource(id)
    val density = LocalDensity.current
    val scale = (with(density) { size.toPx() } / bitmap.width).roundToInt().coerceAtLeast(1)
    Image(
        bitmap = bitmap,
        contentDescription = contentDescription,
        modifier = modifier.size(with(density) { (bitmap.width * scale).toDp() }),
        contentScale = ContentScale.FillBounds,
        alpha = alpha,
        colorFilter = colorFilter,
        filterQuality = FilterQuality.None,
    )
}

/** 레벨에 맞는 칭호 단계의 캐릭터 (서 있는 모습) */
@Composable
fun CharacterSprite(level: Int, size: Dp, modifier: Modifier = Modifier, contentDescription: String? = null) {
    PixelImage(PixelSprites.character(level), contentDescription, size, modifier)
}

/**
 * 러닝 화면의 캐릭터. [running] 이면 달리기 4프레임을 걸음 속도(케이던스)에 맞춰 돌리고, 아니면 서 있는다.
 * 기기 설정에서 애니메이션을 끈 사용자(애니메이터 배율 0)에게는 움직이지 않는 달리기 자세를 보여 준다.
 */
@Composable
fun RunningCharacter(
    level: Int,
    running: Boolean,
    size: Dp,
    modifier: Modifier = Modifier,
    stepsPerMinute: Double? = null,
) {
    val frames = PixelSprites.runFrames(level)
    val context = LocalContext.current
    val motionAllowed = remember(context) { animationsEnabled(context) }
    var frame by remember { mutableIntStateOf(0) }
    val frameMillis by rememberUpdatedState(runFrameMillis(stepsPerMinute))
    if (running && motionAllowed) {
        LaunchedEffect(frames) {
            while (true) {
                delay(frameMillis)
                // 화면 프레임에 맞춰 바꾼다. UI 테스트(시계 자동 진행)에서는 무한 애니메이션이 꺼져 첫 프레임에 멈춘다.
                withInfiniteAnimationFrameMillis { frame = (frame + 1) % frames.size }
            }
        }
    }
    val title = LevelSystem.tierFor(level).title
    PixelImage(
        id = if (running) frames[frame % frames.size] else PixelSprites.character(level),
        contentDescription = if (running) "달리는 $title" else title,
        size = size,
        modifier = modifier,
    )
}

/** 한 프레임의 길이(ms). 한 걸음 = 2프레임(발 들기 → 착지). 케이던스를 모르면 170걸음/분, 120~220 으로 제한 */
fun runFrameMillis(stepsPerMinute: Double?): Long =
    (60_000.0 / (stepsPerMinute ?: DEFAULT_CADENCE).coerceIn(120.0, 220.0) / 2).roundToLong()

private const val DEFAULT_CADENCE = 170.0

private fun animationsEnabled(context: Context): Boolean =
    Settings.Global.getFloat(context.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f) > 0f
