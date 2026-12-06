package com.runquest.app.ui.components

import android.content.Context
import android.graphics.Bitmap
import android.provider.Settings
import android.util.LruCache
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
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.imageResource
import androidx.compose.ui.unit.Dp
import com.runquest.app.R
import com.runquest.app.domain.Boss
import com.runquest.app.domain.HeroLook
import com.runquest.app.domain.PetSpecies
import com.runquest.app.domain.Rarity
import com.runquest.app.domain.StopKind
import com.runquest.app.ui.art.CharacterArt
import com.runquest.app.ui.art.GateArt
import kotlinx.coroutines.delay
import kotlin.math.roundToInt
import kotlin.math.roundToLong

/**
 * 직접 그린 픽셀 아트.
 * - 캐릭터: [CharacterArt] 가 직업·칭호 단계·외형에 맞춰 코드로 그린다 (32×32, 달리기 4프레임)
 * - 아이콘: 상자·코인 16×16 (`tools/pixel_sprites.py` 로 생성한 `res/drawable-nodpi`), 아이템 아이콘은 [ItemIcons]
 * - 보스: 던전 관문·월드보스 6종 48×48 (`tools/pixel_bosses.py`)
 * - 펫 6종 24×24 (서 있기·깡충 2장), 알 5종·거점 7종 16×16 (`tools/pixel_pets.py`)
 */
object PixelSprites {
    @DrawableRes val chest: Int = R.drawable.pixel_chest

    @DrawableRes val coin: Int = R.drawable.pixel_coin

    /** 보스 그림 (48×48). 모르는 id 면 고블린 족장 */
    @DrawableRes
    fun boss(id: String): Int = when (id) {
        "frost_wolf" -> R.drawable.pixel_boss_frost_wolf
        "skeleton_knight" -> R.drawable.pixel_boss_skeleton_knight
        "spider_queen" -> R.drawable.pixel_boss_spider_queen
        "ogre_lord" -> R.drawable.pixel_boss_ogre_lord
        "fire_dragon" -> R.drawable.pixel_boss_fire_dragon
        else -> R.drawable.pixel_boss_goblin_chief
    }

    /** 펫 그림 (24×24). [hop] 이면 깡충 뛴 그림(1px 위) */
    @DrawableRes
    fun pet(species: PetSpecies, hop: Boolean = false): Int = when (species) {
        PetSpecies.ROCK_BEAR -> if (hop) R.drawable.pixel_pet_rock_bear_hop else R.drawable.pixel_pet_rock_bear
        PetSpecies.MOSS_TURTLE -> if (hop) R.drawable.pixel_pet_moss_turtle_hop else R.drawable.pixel_pet_moss_turtle
        PetSpecies.WIND_FOX -> if (hop) R.drawable.pixel_pet_wind_fox_hop else R.drawable.pixel_pet_wind_fox
        PetSpecies.EMBER_SPARROW -> if (hop) R.drawable.pixel_pet_ember_sparrow_hop else R.drawable.pixel_pet_ember_sparrow
        PetSpecies.STAR_OWL -> if (hop) R.drawable.pixel_pet_star_owl_hop else R.drawable.pixel_pet_star_owl
        PetSpecies.CLOUD_RABBIT -> if (hop) R.drawable.pixel_pet_cloud_rabbit_hop else R.drawable.pixel_pet_cloud_rabbit
    }

    /** 알 그림 (16×16, 등급 색 무늬) */
    @DrawableRes
    fun egg(rarity: Rarity): Int = when (rarity) {
        Rarity.COMMON -> R.drawable.pixel_egg_common
        Rarity.UNCOMMON -> R.drawable.pixel_egg_uncommon
        Rarity.RARE -> R.drawable.pixel_egg_rare
        Rarity.EPIC -> R.drawable.pixel_egg_epic
        Rarity.LEGENDARY -> R.drawable.pixel_egg_legendary
    }

    /** 거점 아이콘 (16×16, 종류 색 원판 위 흰 기호). 종류를 모르면(복원 직후) 공원 */
    @DrawableRes
    fun stop(kind: StopKind?): Int = when (kind) {
        StopKind.MONUMENT -> R.drawable.pixel_stop_monument
        StopKind.ARTWORK -> R.drawable.pixel_stop_artwork
        StopKind.LIBRARY -> R.drawable.pixel_stop_library
        StopKind.VIEWPOINT -> R.drawable.pixel_stop_viewpoint
        StopKind.MUSEUM -> R.drawable.pixel_stop_museum
        StopKind.FOUNTAIN -> R.drawable.pixel_stop_fountain
        StopKind.PARK, null -> R.drawable.pixel_stop_park
    }
}

/** 캐릭터 그림 캐시. 그림 한 장은 32×32 라 작지만, 달리기 애니메이션이 같은 그림을 반복해서 쓰므로 모아 둔다. */
object HeroBitmaps {
    private val cache = LruCache<Pair<HeroLook, Int?>, ImageBitmap>(96)

    fun get(look: HeroLook, frame: Int? = null): ImageBitmap {
        val key = look to frame
        return cache.get(key) ?: Bitmap.createBitmap(
            CharacterArt.render(look, frame), CharacterArt.SIZE, CharacterArt.SIZE, Bitmap.Config.ARGB_8888,
        ).asImageBitmap().also { cache.put(key, it) }
    }
}

/** 던전 관문 아이콘 (돌파 / 아직) */
object GateBitmaps {
    private val cache = HashMap<Boolean, ImageBitmap>()

    fun get(cleared: Boolean): ImageBitmap = cache.getOrPut(cleared) {
        Bitmap.createBitmap(GateArt.render(cleared), GateArt.SIZE, GateArt.SIZE, Bitmap.Config.ARGB_8888).asImageBitmap()
    }
}

/**
 * 픽셀 아트를 흐리지 않게 그린다: 최근접 보간, 원본 픽셀의 정수 배 크기(요청한 크기에 가장 가까운 배율).
 * 배율이 정수가 아니면 픽셀마다 굵기가 달라 보이므로 실제 크기는 [size] 와 조금 다를 수 있다.
 */
@Composable
fun PixelBitmap(
    bitmap: ImageBitmap,
    contentDescription: String?,
    size: Dp,
    modifier: Modifier = Modifier,
    alpha: Float = 1f,
    colorFilter: ColorFilter? = null,
) {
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

/** 리소스 픽셀 아트 ([PixelBitmap] 참고) */
@Composable
fun PixelImage(
    @DrawableRes id: Int,
    contentDescription: String?,
    size: Dp,
    modifier: Modifier = Modifier,
    alpha: Float = 1f,
    colorFilter: ColorFilter? = null,
) = PixelBitmap(ImageBitmap.imageResource(id), contentDescription, size, modifier, alpha, colorFilter)

/** 보스 (던전 관문·월드보스) */
@Composable
fun BossSprite(
    boss: Boss,
    size: Dp,
    modifier: Modifier = Modifier,
    alpha: Float = 1f,
    colorFilter: ColorFilter? = null,
    contentDescription: String? = boss.name,
) = PixelImage(PixelSprites.boss(boss.id), contentDescription, size, modifier, alpha, colorFilter)

/** 캐릭터 (서 있는 모습) */
@Composable
fun HeroSprite(look: HeroLook, size: Dp, modifier: Modifier = Modifier, contentDescription: String? = null) {
    PixelBitmap(remember(look) { HeroBitmaps.get(look) }, contentDescription, size, modifier)
}

/**
 * 러닝 화면의 캐릭터. [running] 이면 달리기 4프레임을 걸음 속도(케이던스)에 맞춰 돌리고, 아니면 서 있는다.
 * 기기 설정에서 애니메이션을 끈 사용자(애니메이터 배율 0)에게는 움직이지 않는 달리기 자세를 보여 준다.
 */
@Composable
fun RunningHero(
    look: HeroLook,
    running: Boolean,
    size: Dp,
    modifier: Modifier = Modifier,
    stepsPerMinute: Double? = null,
    contentDescription: String? = null,
) {
    val context = LocalContext.current
    val motionAllowed = remember(context) { animationsEnabled(context) }
    var frame by remember { mutableIntStateOf(0) }
    val frameMillis by rememberUpdatedState(runFrameMillis(stepsPerMinute))
    if (running && motionAllowed) {
        LaunchedEffect(look) {
            while (true) {
                delay(frameMillis)
                // 화면 프레임에 맞춰 바꾼다. UI 테스트(시계 자동 진행)에서는 무한 애니메이션이 꺼져 첫 프레임에 멈춘다.
                withInfiniteAnimationFrameMillis { frame = (frame + 1) % CharacterArt.RUN_FRAMES }
            }
        }
    }
    val bitmap = HeroBitmaps.get(look, if (running) frame else null)
    PixelBitmap(bitmap, contentDescription, size, modifier)
}

/** 펫 (서 있는 모습, 24×24) */
@Composable
fun PetSprite(species: PetSpecies, size: Dp, modifier: Modifier = Modifier, contentDescription: String? = species.label) {
    PixelImage(PixelSprites.pet(species), contentDescription, size, modifier)
}

/**
 * 러닝 화면의 동행 펫. [running] 이면 캐릭터 걸음에 맞춰 한 걸음에 한 번 깡충 뛰고, 아니면 서 있는다.
 * 캐릭터(32×32)와 같은 픽셀 배율로 보이려면 캐릭터 크기의 3/4 로 그린다.
 */
@Composable
fun RunningPet(
    species: PetSpecies,
    running: Boolean,
    size: Dp,
    modifier: Modifier = Modifier,
    stepsPerMinute: Double? = null,
    contentDescription: String? = null,
) {
    val context = LocalContext.current
    val motionAllowed = remember(context) { animationsEnabled(context) }
    var hop by remember { mutableIntStateOf(0) }
    val stepMillis by rememberUpdatedState(runFrameMillis(stepsPerMinute) * 2)
    if (running && motionAllowed) {
        LaunchedEffect(species) {
            while (true) {
                delay(stepMillis)
                withInfiniteAnimationFrameMillis { hop = 1 - hop }
            }
        }
    }
    PixelImage(PixelSprites.pet(species, hop = running && hop == 1), contentDescription, size, modifier)
}

/** 한 프레임의 길이(ms). 한 걸음 = 2프레임(발 들기 → 착지). 케이던스를 모르면 170걸음/분, 120~220 으로 제한 */
fun runFrameMillis(stepsPerMinute: Double?): Long =
    (60_000.0 / (stepsPerMinute ?: DEFAULT_CADENCE).coerceIn(120.0, 220.0) / 2).roundToLong()

private const val DEFAULT_CADENCE = 170.0

private fun animationsEnabled(context: Context): Boolean =
    Settings.Global.getFloat(context.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f) > 0f
