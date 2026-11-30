package com.runquest.app.ui.art

import com.runquest.app.domain.Appearance
import com.runquest.app.domain.AppearanceOptions
import com.runquest.app.domain.CharacterClass
import com.runquest.app.domain.HeroLook
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayOutputStream
import java.io.DataOutputStream
import java.io.File
import java.util.zip.CRC32
import java.util.zip.DeflaterOutputStream

/** 캐릭터 그림: 모든 조합이 32×32 로 그려지고, 외형·직업·단계·프레임이 그림을 바꾸는지 */
class CharacterArtTest {
    private fun look(cls: CharacterClass = CharacterClass.KNIGHT, tier: Int = 0, a: Appearance = Appearance()) = HeroLook(cls, tier, a)

    @Test
    fun everyCombinationRenders() {
        for (cls in CharacterClass.entries) for (tier in 0..5) for (frame in listOf(null, 0, 1, 2, 3)) {
            val px = CharacterArt.render(look(cls, tier), frame)
            assertEquals(32 * 32, px.size)
            assertTrue("$cls $tier $frame 가 비어 있음", px.count { it ushr 24 != 0 } > 150)
            assertEquals("배경은 투명", 0, px[0] ushr 24)
        }
        val options = AppearanceOptions
        for (s in options.skins.indices) for (f in options.faces.indices) for (h in options.hairStyles.indices) {
            CharacterArt.render(look(CharacterClass.MAGE, 3, Appearance(s, f, h, (s + h) % 8, f % 3)))
        }
    }

    @Test
    fun appearanceClassTierAndFrameChangeThePicture() {
        val base = CharacterArt.render(look()).toList()
        assertNotEquals(base, CharacterArt.render(look(a = Appearance(skin = 4))).toList())
        assertNotEquals(base, CharacterArt.render(look(a = Appearance(face = 2))).toList())
        assertNotEquals(base, CharacterArt.render(look(a = Appearance(hairStyle = 3))).toList())
        assertNotEquals(base, CharacterArt.render(look(a = Appearance(hairColor = 4))).toList())
        assertNotEquals(base, CharacterArt.render(look(a = Appearance(outfit = 1))).toList())
        assertNotEquals(base, CharacterArt.render(look(CharacterClass.ARCHER)).toList())
        assertNotEquals(base, CharacterArt.render(look(tier = 2)).toList())
        assertNotEquals(base, CharacterArt.render(look(), frame = 0).toList())
        // 같은 단계 안(견습·초보)은 같은 복장
        assertEquals(base, CharacterArt.render(look(tier = 1)).toList())
    }

    /** 확인용 미리보기 (build/character_art_*.png) */
    @Test
    fun writePreview() {
        val scale = 4
        fun sheet(rows: List<List<IntArray>>, name: String) {
            val cols = rows.maxOf { it.size }
            val w = cols * 34 * scale
            val h = rows.size * 34 * scale
            val img = IntArray(w * h) { 0xFFFBF8FF.toInt() }
            rows.forEachIndexed { r, row ->
                row.forEachIndexed { c, px ->
                    for (y in 0 until 32) for (x in 0 until 32) {
                        val v = px[y * 32 + x]
                        if (v ushr 24 == 0) continue
                        for (dy in 0 until scale) for (dx in 0 until scale) {
                            val i = ((r * 34 + 1 + y) * scale + dy) * w + (c * 34 + 1 + x) * scale + dx
                            img[i] = blend(img[i], v)
                        }
                    }
                }
            }
            File("build/$name").writeBytes(png(img, w, h))
        }
        sheet(
            CharacterClass.entries.map { cls ->
                listOf(0, 2, 4, 5).map { CharacterArt.render(look(cls, it)) } + (0..3).map { CharacterArt.render(look(cls, 2), it) } +
                    (0..2).map { CharacterArt.render(look(cls, 4, Appearance(outfit = it))) }
            },
            "character_art_classes.png",
        )
        sheet(
            listOf(
                AppearanceOptions.skins.indices.map { CharacterArt.render(look(CharacterClass.ARCHER, 0, Appearance(skin = it))) },
                AppearanceOptions.faces.indices.map { CharacterArt.render(look(CharacterClass.ARCHER, 0, Appearance(face = it))) },
                AppearanceOptions.hairStyles.indices.map { CharacterArt.render(look(CharacterClass.ARCHER, 0, Appearance(hairStyle = it))) },
                AppearanceOptions.hairColors.indices.map { CharacterArt.render(look(CharacterClass.ARCHER, 0, Appearance(hairColor = it))) },
                AppearanceOptions.hairStyles.indices.map { CharacterArt.render(look(CharacterClass.MAGE, 2, Appearance(hairStyle = it))) },
                AppearanceOptions.hairStyles.indices.map { CharacterArt.render(look(CharacterClass.ROGUE, 4, Appearance(hairStyle = it))) },
            ),
            "character_art_looks.png",
        )
    }

    /** 최소한의 PNG 인코더 (RGB) */
    private fun png(px: IntArray, w: Int, h: Int): ByteArray {
        val out = ByteArrayOutputStream()
        val data = DataOutputStream(out)
        data.write(byteArrayOf(-119, 80, 78, 71, 13, 10, 26, 10))
        fun chunk(type: String, body: ByteArray) {
            data.writeInt(body.size)
            val tb = type.toByteArray() + body
            data.write(tb)
            data.writeInt(CRC32().apply { update(tb) }.value.toInt())
        }
        chunk("IHDR", ByteArrayOutputStream().apply {
            DataOutputStream(this).apply { writeInt(w); writeInt(h); write(byteArrayOf(8, 2, 0, 0, 0)) }
        }.toByteArray())
        val raw = ByteArrayOutputStream()
        DeflaterOutputStream(raw).use { z ->
            for (y in 0 until h) {
                z.write(0)
                for (x in 0 until w) { val v = px[y * w + x]; z.write(v shr 16 and 255); z.write(v shr 8 and 255); z.write(v and 255) }
            }
        }
        chunk("IDAT", raw.toByteArray())
        chunk("IEND", ByteArray(0))
        return out.toByteArray()
    }

    private fun blend(bg: Int, fg: Int): Int {
        val a = (fg ushr 24) / 255.0
        fun ch(v: Int, s: Int) = (((fg shr s) and 255) * a + ((v shr s) and 255) * (1 - a)).toInt()
        return (255 shl 24) or (ch(bg, 16) shl 16) or (ch(bg, 8) shl 8) or ch(bg, 0)
    }
}
