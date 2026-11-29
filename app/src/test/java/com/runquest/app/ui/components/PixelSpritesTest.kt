package com.runquest.app.ui.components

import android.graphics.BitmapFactory
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.runquest.app.domain.LevelSystem
import com.runquest.app.ui.character.withRo
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** 직접 그린 픽셀 아트 리소스와 캐릭터 화면 문구 */
@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "xxhdpi")
class PixelSpritesTest {
    private val res get() = ApplicationProvider.getApplicationContext<android.content.Context>().resources

    /** drawable-nodpi 라서 고밀도 기기에서도 원본 크기로 읽힌다 (앱이 정수 배로 직접 키움) */
    private fun assertSprite(id: Int, size: Int) {
        val bitmap = BitmapFactory.decodeResource(res, id)
        assertEquals(res.getResourceEntryName(id), size, bitmap.width)
        assertEquals(res.getResourceEntryName(id), size, bitmap.height)
        assertTrue("배경이 투명해야 함: ${res.getResourceEntryName(id)}", bitmap.hasAlpha() && bitmap.getPixel(0, 0) ushr 24 == 0)
    }

    @Test
    fun everyTierHasStandingAndFourRunFrames() {
        assertEquals(LevelSystem.tiers.size, PixelSprites.tierSprites.size)
        assertEquals(LevelSystem.tiers.size, PixelSprites.runSprites.size)
        PixelSprites.tierSprites.forEach { assertSprite(it, 32) }
        PixelSprites.runSprites.forEach { frames ->
            assertEquals(4, frames.size)
            frames.forEach { assertSprite(it, 32) }
        }
        assertSprite(PixelSprites.chest, 16)
        assertSprite(PixelSprites.coin, 16)
        // 레벨 → 칭호 단계 그림
        assertEquals(PixelSprites.tierSprites[0], PixelSprites.character(1))
        assertEquals(PixelSprites.tierSprites[4], PixelSprites.character(35))
        assertEquals(PixelSprites.runSprites[5], PixelSprites.runFrames(99))
    }

    @Test
    fun runAnimationFollowsCadence() {
        assertEquals(176L, runFrameMillis(null)) // 170걸음/분: 한 걸음 353ms = 2프레임
        assertEquals(167L, runFrameMillis(180.0))
        assertEquals(250L, runFrameMillis(60.0)) // 걷기 수준 이하는 120걸음/분으로
        assertEquals(136L, runFrameMillis(400.0)) // 센서 튐은 220걸음/분으로
    }

    @Test
    fun nextTierHintUsesRightParticle() {
        val particles = LevelSystem.tiers.associate { it.title to withRo(it.title) }
        assertEquals("으로", particles["영웅"])
        assertEquals(listOf("로"), (particles - "영웅").values.distinct())
        assertEquals("로", withRo("서울")) // ㄹ 받침
        assertEquals("로", withRo("Lv.5"))
    }
}
