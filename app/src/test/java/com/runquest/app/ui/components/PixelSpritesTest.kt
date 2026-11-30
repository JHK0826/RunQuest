package com.runquest.app.ui.components

import android.graphics.BitmapFactory
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.runquest.app.domain.Appearance
import com.runquest.app.domain.CharacterClass
import com.runquest.app.domain.HeroLook
import com.runquest.app.domain.EquipmentSlot
import com.runquest.app.domain.ItemCatalog
import com.runquest.app.domain.ItemTiers
import com.runquest.app.domain.LevelSystem
import com.runquest.app.ui.character.withRo
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** 직접 그린 픽셀 아트 리소스(캐릭터·상자·코인·아이템)와 캐릭터 화면 문구 */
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
    fun allPixelArtDecodesAtNativeSize() {
        assertSprite(PixelSprites.chest, 16)
        assertSprite(PixelSprites.coin, 16)
        // 캐릭터는 코드로 그린 32×32 비트맵 (같은 그림은 캐시에서 다시 쓴다)
        val look = HeroLook(CharacterClass.MAGE, 4, Appearance(skin = 3, hairStyle = 3))
        val bitmap = HeroBitmaps.get(look, 2)
        assertEquals(32, bitmap.width)
        assertEquals(32, bitmap.height)
        assertTrue(bitmap === HeroBitmaps.get(look, 2))

        // 아이템: 템플릿 22종 × 착용 레벨 구간 5단계. 같은 아이템도 구간(재질)마다 그림이 다르다
        ItemCatalog.all.forEach { template ->
            val icons = ItemTiers.minLevels.map { ItemIcons.res(template, it) }
            assertEquals(template.id, ItemTiers.minLevels.size, icons.distinct().size)
            icons.forEach { assertSprite(it, 16) }
            // 구간 안에서는 같은 그림 (Lv.10~19)
            assertEquals(ItemIcons.res(template, 10), ItemIcons.res(template, 19))
        }
        EquipmentSlot.entries.forEach { assertSprite(ItemIcons.forSlot(it), 16) }
        assertEquals(PixelSprites.chest, ItemIcons.res(null, 12)) // 도감에 없는 아이템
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
        val particles = CharacterClass.entries.associate { it to withRo(LevelSystem.tiers[2].title(it)) }
        assertEquals("으로", particles[CharacterClass.ROGUE]) // 숙련 도적으로
        assertEquals(listOf("로"), (particles - CharacterClass.ROGUE).values.distinct())
        assertEquals("로", withRo("서울")) // ㄹ 받침
        assertEquals("로", withRo("Lv.5"))
    }
}
