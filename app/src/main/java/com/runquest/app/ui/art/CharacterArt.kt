package com.runquest.app.ui.art

import com.runquest.app.domain.Appearance
import com.runquest.app.domain.CharacterClass
import com.runquest.app.domain.HeroLook

/**
 * 캐릭터 픽셀 아트 (32×32, 정면 2등신)를 코드로 그린다. 안드로이드에 의존하지 않아 JVM 테스트로 확인할 수 있다.
 * - 외형: 피부 6 · 얼굴 4 · 머리 모양 6 · 머리 색 8 ([com.runquest.app.domain.AppearanceOptions])
 * - 직업 6종 × 복장 3단계(칭호 견습·초보 / 숙련·베테랑 / 영웅·전설) × 복장 색 3, 전설은 빛 테두리
 * - 달리기 4프레임: 왼발 → 착지(몸 1px 위) → 오른발 → 착지
 * 결과는 ARGB 픽셀 배열(행 우선)이다.
 */
object CharacterArt {
    const val SIZE = 32
    const val RUN_FRAMES = 4

    fun render(look: HeroLook, frame: Int? = null): IntArray = Painter(look, frame).paint().px

    /** 복장 단계: 0 = 견습·초보, 1 = 숙련·베테랑, 2 = 영웅·전설 */
    fun stage(tier: Int): Int = when {
        tier <= 1 -> 0
        tier <= 3 -> 1
        else -> 2
    }
}

// ── 색 ──
internal fun rgb(r: Int, g: Int, b: Int, a: Int = 255): Int = (a shl 24) or (r shl 16) or (g shl 8) or b

internal data class Ramp(val base: Int, val shade: Int, val hi: Int)

private fun ramp(b: IntArray, s: IntArray, h: IntArray) = Ramp(rgb(b[0], b[1], b[2]), rgb(s[0], s[1], s[2]), rgb(h[0], h[1], h[2]))
private fun c(vararg v: Int) = v

internal object Palette {
    const val CLEAR = 0
    val OUTLINE = rgb(38, 26, 44)
    val SHADOW = rgb(38, 26, 44, 70)
    val EYE = rgb(38, 26, 44)
    val WHITE = rgb(255, 255, 255)
    val AURA = rgb(255, 226, 110, 120)
    val SPARKLE = rgb(255, 236, 150, 200)
    val PANTS = ramp(c(205, 176, 126), c(165, 136, 94), c(226, 200, 156))
    val SHOE = ramp(c(104, 64, 38), c(76, 46, 28), c(140, 92, 56))
    val LEATHER = ramp(c(150, 96, 54), c(106, 64, 36), c(186, 128, 78))
    val STEEL = ramp(c(176, 186, 204), c(116, 126, 150), c(228, 234, 244))
    val GOLD = ramp(c(242, 188, 58), c(186, 132, 28), c(255, 232, 140))
    val WOOD = ramp(c(156, 98, 52), c(110, 66, 34), c(196, 134, 80))
    val IRON = ramp(c(124, 130, 146), c(84, 88, 104), c(188, 194, 208))
    val FUR = ramp(c(214, 190, 150), c(170, 144, 106), c(236, 220, 190))
    val SCARF = ramp(c(186, 44, 56), c(132, 28, 40), c(226, 92, 100))
    val GEM_BLUE = ramp(c(70, 130, 220), c(40, 84, 160), c(170, 210, 255))
    val GEM_RED = ramp(c(226, 46, 66), c(160, 26, 44), c(255, 162, 172))
    val FEATHER = ramp(c(236, 236, 240), c(200, 64, 64), c(255, 255, 255))

    /** 피부: base, shade, hi 자리에 볼 터치 */
    val skins = listOf(
        ramp(c(255, 226, 200), c(236, 190, 158), c(248, 170, 162)),
        ramp(c(247, 204, 165), c(224, 164, 124), c(240, 150, 140)),
        ramp(c(236, 196, 146), c(208, 160, 110), c(232, 142, 118)),
        ramp(c(208, 150, 104), c(176, 116, 76), c(214, 118, 98)),
        ramp(c(160, 106, 70), c(126, 80, 52), c(178, 96, 80)),
        ramp(c(108, 72, 50), c(82, 54, 38), c(134, 76, 64)),
    )

    val hairs = listOf(
        ramp(c(44, 38, 50), c(26, 22, 32), c(84, 78, 98)),
        ramp(c(122, 74, 40), c(88, 52, 30), c(165, 108, 62)),
        ramp(c(150, 70, 46), c(104, 46, 30), c(196, 110, 74)),
        ramp(c(230, 190, 90), c(186, 140, 52), c(252, 226, 150)),
        ramp(c(196, 60, 46), c(140, 36, 30), c(236, 108, 80)),
        ramp(c(198, 202, 216), c(140, 146, 166), c(240, 242, 250)),
        ramp(c(64, 96, 190), c(40, 60, 130), c(110, 146, 230)),
        ramp(c(232, 126, 170), c(180, 80, 126), c(250, 182, 212)),
    )

    private val RED = ramp(c(190, 50, 50), c(134, 30, 36), c(232, 96, 90))
    private val BLUE = ramp(c(64, 96, 178), c(42, 64, 126), c(104, 140, 214))
    private val BROWN = ramp(c(150, 96, 54), c(106, 64, 36), c(186, 128, 78))
    private val GREEN = ramp(c(84, 150, 76), c(56, 108, 54), c(122, 186, 104))

    fun outfit(cls: CharacterClass, index: Int): Ramp = when (cls) {
        CharacterClass.KNIGHT -> listOf(BLUE, RED, ramp(c(62, 62, 74), c(38, 38, 48), c(104, 104, 120)))
        CharacterClass.WARRIOR -> listOf(RED, BROWN, ramp(c(70, 120, 64), c(46, 84, 44), c(110, 160, 96)))
        CharacterClass.ARCHER -> listOf(GREEN, BROWN, ramp(c(40, 140, 140), c(24, 98, 100), c(80, 184, 180)))
        CharacterClass.MAGE -> listOf(
            ramp(c(56, 82, 180), c(36, 54, 128), c(96, 126, 224)),
            ramp(c(124, 62, 176), c(82, 40, 124), c(166, 108, 214)),
            RED,
        )
        CharacterClass.ROGUE -> listOf(
            ramp(c(56, 54, 66), c(34, 32, 42), c(92, 90, 108)),
            ramp(c(86, 52, 110), c(58, 32, 78), c(124, 86, 152)),
            ramp(c(40, 54, 96), c(26, 34, 64), c(70, 90, 140)),
        )
        CharacterClass.PRIEST -> listOf(
            ramp(c(234, 234, 242), c(184, 186, 206), c(255, 255, 255)),
            ramp(c(150, 196, 236), c(104, 150, 196), c(204, 230, 250)),
            ramp(c(232, 196, 96), c(186, 146, 52), c(252, 228, 150)),
        )
    }[index.coerceIn(0, 2)]
}

/** 32×32 픽셀 판 */
internal class PixelCanvas(val w: Int = CharacterArt.SIZE, val h: Int = CharacterArt.SIZE) {
    val px = IntArray(w * h)

    fun inside(x: Int, y: Int) = x in 0 until w && y in 0 until h
    operator fun get(x: Int, y: Int): Int = if (inside(x, y)) px[y * w + x] else 0
    fun filled(x: Int, y: Int) = (this[x, y] ushr 24) != 0

    fun put(x: Int, y: Int, c: Int) {
        if (inside(x, y)) px[y * w + x] = c
    }

    fun rect(x0: Int, y0: Int, x1: Int, y1: Int, c: Int) {
        for (y in y0..y1) for (x in x0..x1) put(x, y, c)
    }

    /** (x, y) 쌍을 이어서 넘긴다 */
    fun pts(c: Int, vararg xy: Int) {
        var i = 0
        while (i + 1 < xy.size) {
            put(xy[i], xy[i + 1], c); i += 2
        }
    }

    fun clear(vararg xy: Int) = pts(Palette.CLEAR, *xy)

    fun shifted(dx: Int, dy: Int): PixelCanvas {
        val out = PixelCanvas(w, h)
        for (y in 0 until h) for (x in 0 until w) if (filled(x, y)) out.put(x + dx, y + dy, this[x, y])
        return out
    }

    fun paste(o: PixelCanvas) {
        for (i in px.indices) if ((o.px[i] ushr 24) != 0) px[i] = o.px[i]
    }

    private fun neighbors(x: Int, y: Int, test: (Int) -> Boolean) =
        test(this[x + 1, y]) && inside(x + 1, y) || test(this[x - 1, y]) && inside(x - 1, y) ||
            test(this[x, y + 1]) && inside(x, y + 1) || test(this[x, y - 1]) && inside(x, y - 1)

    /** 실루엣 바깥 1px 외곽선 */
    fun outline(color: Int = Palette.OUTLINE) {
        val add = ArrayList<Int>()
        for (y in 0 until h) for (x in 0 until w) {
            if (!filled(x, y) && neighbors(x, y) { (it ushr 24) != 0 && it != color }) add += y * w + x
        }
        add.forEach { px[it] = color }
    }

    /** 외곽선 바깥의 반투명 빛 */
    fun aura(color: Int) {
        val add = ArrayList<Int>()
        for (y in 0 until h) for (x in 0 until w) {
            if (!filled(x, y) && neighbors(x, y) { it == Palette.OUTLINE }) add += y * w + x
        }
        add.forEach { px[it] = color }
    }

    /** 빈 칸에만 칠한다 (그림자) */
    fun under(c: Int, xs: IntRange, y: Int) {
        for (x in xs) if (inside(x, y) && !filled(x, y)) put(x, y, c)
    }
}

private class Painter(private val look: HeroLook, frame: Int?) {
    private val a: Appearance = look.appearance.normalized()
    private val skin = Palette.skins[a.skin]
    private val hair = Palette.hairs[a.hairColor]
    private val cloth = Palette.outfit(look.cls, a.outfit)
    private val stage = CharacterArt.stage(look.tier)
    private val lift: Char? = frame?.let { charArrayOf('L', ' ', 'R', ' ')[it.mod(4)] }?.takeIf { it != ' ' }
    private val swing = frame?.let { intArrayOf(-1, 0, 1, 0)[it.mod(4)] } ?: 0
    private val bob = if (frame != null && frame.mod(2) == 1) -1 else 0

    private val back = PixelCanvas()   // 망토·긴 머리 뒷부분·화살통 (다리 뒤)
    private val legs = PixelCanvas()
    private val body = PixelCanvas()   // 몸통·팔·머리·얼굴·머리카락·모자·무기

    fun paint(): PixelCanvas {
        drawClass()
        val out = PixelCanvas()
        out.paste(back.shifted(0, bob))
        out.paste(legs)
        out.paste(body.shifted(0, bob))
        out.outline()
        if (look.tier >= 5) {
            out.aura(Palette.AURA)
            intArrayOf(3, 6, 28, 4, 2, 22, 29, 19).toList().chunked(2).forEach { (x, y) ->
                out.pts(Palette.SPARKLE, x, y, x - 1, y, x + 1, y, x, y - 1, x, y + 1)
            }
        }
        out.under(Palette.SHADOW, 9..22, 30) // 발밑 그림자 (몸이 움직여도 제자리)
        out.under(Palette.SHADOW, 11..20, 31)
        return out
    }

    // ── 공통 부품 ──
    private fun legs(pants: Ramp, shoe: Ramp, boots: Boolean) {
        for ((side, x0) in listOf('L' to 12, 'R' to 17)) {
            val up = if (lift == side) 2 else 0
            legs.rect(x0, 24, x0 + 2, 27 - up, pants.base)
            legs.rect(x0 + 2, 24, x0 + 2, 27 - up, pants.shade)
            val top = if (boots) 26 else 28
            legs.rect(x0 - if (side == 'L') 1 else 0, top - up, x0 + 2 + if (side == 'R') 1 else 0, 29 - up, shoe.base)
            legs.put(if (side == 'L') x0 else x0 + 1, top - up, shoe.hi)
        }
    }

    /** 로브 차림: 치마가 다리를 덮고 신발만 보인다. 달릴 때 밑단이 흔들린다. */
    private fun robeLegs(robe: Ramp, trim: Int?) {
        for ((side, x0) in listOf('L' to 11, 'R' to 17)) {
            val up = if (lift == side) 1 else 0
            legs.rect(x0, 28 - up, x0 + 3, 29 - up, Palette.SHOE.base)
            legs.put(x0 + 1, 28 - up, Palette.SHOE.hi)
        }
        val sway = when (lift) { 'L' -> -1; 'R' -> 1; else -> 0 }
        for (y in 24..27) {
            val grow = (y - 24) / 2
            val x0 = 10 - grow + if (y == 27) sway else 0
            val x1 = 21 + grow + if (y == 27) sway else 0
            body.rect(x0, y, x1, y, robe.base)
            body.rect(x1 - 1, y, x1, y, robe.shade)
        }
        trim?.let { t -> body.rect(9 + sway, 27, 22 + sway, 27, t) }
    }

    private fun torso(r: Ramp) {
        body.rect(11, 17, 20, 23, r.base)
        body.rect(19, 17, 20, 23, r.shade)
        body.rect(12, 17, 12, 21, r.hi)
    }

    private fun belt(c: Int, buckle: Int) {
        body.rect(11, 22, 20, 22, c)
        body.pts(buckle, 15, 22, 16, 22)
    }

    private fun arms(sleeve: Ramp, hand: Int = skin.base) {
        for ((side, x0) in listOf('L' to 9, 'R' to 21)) {
            val up = if ((swing == 1 && side == 'L') || (swing == -1 && side == 'R')) 1 else 0
            body.rect(x0, 17 - up, x0 + 1, 21 - up, sleeve.base)
            body.put(x0 + if (side == 'L') 0 else 1, 21 - up, sleeve.shade)
            body.rect(x0, 22 - up, x0 + 1, 22 - up, hand)
        }
    }

    private fun head() {
        body.rect(10, 6, 21, 16, skin.base)
        body.clear(10, 6, 21, 6, 10, 16, 21, 16)
        body.rect(20, 9, 21, 15, skin.shade)
    }

    private fun face() {
        val blush = skin.hi
        when (a.face) {
            1 -> { // 웃는 눈 ^ ^
                body.pts(Palette.EYE, 12, 12, 13, 11, 14, 12, 17, 12, 18, 11, 19, 12)
                body.pts(blush, 12, 13, 19, 13)
                body.pts(Palette.EYE, 15, 14, 16, 14)
            }
            2 -> { // 또렷한 눈 + 눈썹
                body.rect(12, 11, 13, 12, Palette.EYE); body.rect(18, 11, 19, 12, Palette.EYE)
                body.pts(Palette.WHITE, 12, 11, 18, 11)
                body.pts(hair.shade, 12, 10, 13, 10, 18, 10, 19, 10)
                body.pts(blush, 11, 13, 20, 13)
                body.pts(skin.shade, 15, 14, 16, 14)
            }
            3 -> { // 진지한 눈
                body.pts(Palette.EYE, 12, 12, 13, 12, 18, 12, 19, 12)
                body.pts(hair.shade, 12, 10, 13, 11, 18, 11, 19, 10)
                body.pts(skin.shade, 14, 14, 15, 14, 16, 14, 17, 14)
            }
            else -> { // 동그란 눈
                body.pts(Palette.EYE, 13, 11, 13, 12, 18, 11, 18, 12)
                body.pts(blush, 12, 13, 19, 13)
                body.pts(skin.shade, 15, 14, 16, 14)
            }
        }
    }

    private fun hairFront() {
        val h = hair
        fun top() {
            body.rect(10, 4, 21, 8, h.base)
            body.clear(10, 4, 11, 4, 20, 4, 21, 4)
            body.rect(12, 3, 19, 3, h.base)
            body.pts(h.hi, 13, 4, 14, 4, 15, 4, 12, 5, 13, 5)
            body.pts(h.shade, 19, 7, 20, 7, 21, 8, 20, 8)
        }
        when (a.hairStyle) {
            1 -> { // 뻗친 머리
                top()
                body.pts(h.base, 11, 2, 12, 1, 13, 2, 15, 1, 16, 0, 17, 1, 19, 2, 20, 1, 21, 2, 10, 3, 21, 3, 22, 4, 9, 5)
                body.pts(h.base, 10, 9, 11, 9, 13, 9, 16, 9, 18, 9, 20, 9, 21, 9, 21, 10)
            }
            2 -> { // 단발: 옆머리가 턱까지
                top()
                body.rect(9, 6, 10, 14, h.base); body.rect(21, 6, 22, 14, h.shade)
                body.rect(11, 8, 20, 9, h.base)
                body.clear(14, 9, 17, 9)
            }
            3 -> { // 긴 머리: 옆머리 + 등 뒤로 내려온 머리
                top()
                body.rect(9, 6, 10, 15, h.base); body.rect(21, 6, 22, 15, h.shade)
                body.pts(h.base, 11, 9, 14, 9, 17, 9, 20, 9)
                back.rect(8, 9, 23, 25, h.base)
                back.rect(21, 9, 23, 25, h.shade)
            }
            4 -> { // 양갈래
                top()
                body.pts(h.base, 10, 9, 10, 10, 11, 9, 21, 9, 21, 10, 20, 9, 14, 9, 17, 9)
                for ((x0, s) in listOf(6 to h.base, 23 to h.shade)) {
                    body.rect(x0, 8, x0 + 2, 9, s)
                    body.rect(x0, 10, x0 + 1, 19, s)
                    body.put(x0 + if (x0 < 16) 1 else 0, 20, s)
                }
                body.pts(Palette.SCARF.base, 8, 8, 23, 8) // 머리끈
            }
            5 -> { // 까까머리
                body.rect(11, 4, 20, 6, h.shade)
                body.rect(12, 3, 19, 3, h.shade)
                body.pts(h.base, 13, 4, 15, 4, 17, 4, 12, 5, 14, 5, 16, 5, 18, 5)
            }
            else -> { // 짧은 머리
                top()
                body.pts(h.base, 10, 9, 10, 10, 11, 9, 21, 9, 21, 10, 20, 9, 14, 9, 17, 9)
            }
        }
    }

    /** 모자·두건을 씌우기 전에 머리 윗부분을 지운다 */
    private fun clearHairAbove(y: Int) {
        for (yy in 0..y) for (x in 0 until 32) {
            if (x !in 10..21 || yy < 6) body.put(x, yy, Palette.CLEAR)
        }
    }

    private fun cape(r: Ramp, x0: Int = 7, x1: Int = 24, y1: Int = 27) {
        back.rect(x0, 17, x1, y1, r.base)
        back.rect(x1 - 1, 17, x1, y1, r.shade)
    }

    private fun chestPlate(m: Ramp, trim: Int?) {
        body.rect(11, 17, 20, 23, m.base)
        body.rect(19, 17, 20, 23, m.shade)
        body.rect(12, 18, 13, 21, m.hi)
        body.rect(15, 18, 16, 21, m.shade)
        trim?.let { body.rect(11, 17, 20, 17, it); body.rect(11, 23, 20, 23, it) }
        body.rect(8, 16, 10, 18, m.base)
        body.rect(21, 16, 23, 18, m.shade)
        body.pts(m.hi, 8, 16, 9, 16)
    }

    private fun sword(top: Int, blade: Ramp, guard: Ramp, x: Int = 24) {
        body.rect(x, top, x, 20, blade.base)
        body.rect(x - 1, top + 1, x - 1, 20, blade.hi)
        body.put(x - 1, top, Palette.CLEAR)
        body.rect(x - 2, 21, x + 1, 21, guard.base)
        body.rect(x - 1, 22, x, 23, Palette.LEATHER.shade)
        body.rect(x - 1, 24, x, 24, guard.base)
    }

    private fun shield(face: Ramp, rim: Ramp, emblem: Int) {
        body.rect(4, 17, 9, 24, face.base)
        body.rect(8, 18, 9, 24, face.shade)
        body.rect(5, 25, 8, 25, face.base)
        body.rect(6, 26, 7, 26, face.base)
        for (y in 17..24) { body.put(4, y, rim.base); body.put(9, y, rim.shade) }
        body.rect(4, 17, 9, 17, rim.base)
        body.pts(rim.shade, 5, 25, 8, 25, 6, 26, 7, 26)
        body.rect(6, 19, 7, 24, emblem)
        body.rect(5, 20, 8, 21, emblem)
    }

    private fun axe(head: Ramp, haft: Ramp, big: Boolean) {
        val top = if (big) 6 else 10
        body.rect(24, top, 24, 25, haft.base)
        body.rect(25, top, 25, 25, haft.shade)
        val h0 = top + 1
        body.rect(26, h0, 27, h0 + if (big) 6 else 4, head.base)
        body.rect(28, h0 + 1, 28, h0 + if (big) 5 else 3, head.hi)
        body.rect(26, h0, 26, h0 + if (big) 6 else 4, head.shade)
        if (big) { // 양날
            body.rect(22, h0 + 1, 23, h0 + 5, head.base)
            body.rect(21, h0 + 2, 21, h0 + 4, head.hi)
        }
    }

    private fun bow(limb: Ramp, string: Int) {
        val xs = intArrayOf(7, 6, 6, 5, 5, 5, 4, 4, 4, 4, 4, 5, 5, 5, 6, 6, 7) // y = 10..26
        xs.forEachIndexed { i, x -> body.put(x, 10 + i, if (i in 6..10) limb.base else limb.hi); body.put(x - 1, 10 + i, limb.shade) }
        body.rect(4, 17, 4, 19, Palette.LEATHER.base) // 손잡이
        body.rect(8, 10, 8, 26, string)
    }

    private fun staff(shaft: Ramp, gem: Ramp, ornament: Ramp, top: Int) {
        body.rect(24, top + 3, 24, 27, shaft.base)
        body.rect(25, top + 3, 25, 27, shaft.shade)
        body.rect(23, top, 26, top + 2, ornament.base)
        body.rect(24, top, 25, top + 1, gem.base)
        body.put(24, top, gem.hi)
        body.put(26, top + 2, ornament.shade)
    }

    /**
     * 사제의 짧은 메이스 (오른손). 머리는 얼굴과 붙지 않도록 x=23 부터 그린다.
     * @param level 0 나무 자루·쇠 머리, 1 강철 머리·금 띠·날, 2 금 메이스·보석·작은 십자
     */
    private fun holyMace(level: Int) {
        val shaft = if (level >= 2) Palette.GOLD else Palette.WOOD
        val head = when (level) { 0 -> Palette.IRON; 1 -> Palette.STEEL; else -> Palette.GOLD }
        // 자루와 손잡이 (손 x=21~22, y=22 에 맞닿게 가죽 감개)
        body.rect(24, 17, 24, 24, shaft.base)
        body.rect(25, 17, 25, 24, shaft.shade)
        body.rect(23, 21, 25, 23, Palette.LEATHER.base)
        body.rect(25, 21, 25, 23, Palette.LEATHER.shade)
        body.rect(24, 25, 25, 25, head.shade) // 끝 마개
        // 둥근 머리 (y=12~16)
        body.rect(24, 12, 26, 12, head.base)
        body.rect(23, 13, 27, 15, head.base)
        body.rect(24, 16, 26, 16, head.base)
        body.rect(26, 13, 27, 15, head.shade)
        body.put(26, 16, head.shade)
        body.pts(head.hi, 24, 13, 23, 14, 24, 12)
        when (level) {
            0 -> Unit
            1 -> {
                body.rect(24, 16, 26, 16, Palette.GOLD.base) // 금 띠
                body.rect(28, 13, 28, 15, head.shade)        // 옆 날
                body.rect(24, 11, 26, 11, head.base)         // 윗날
                body.put(24, 11, head.hi)
            }
            else -> {
                body.rect(25, 13, 25, 14, Palette.WHITE)     // 빛나는 보석
                body.put(24, 14, Palette.GEM_BLUE.hi)
                body.rect(25, 8, 25, 11, Palette.GOLD.hi)    // 작은 십자
                body.rect(24, 9, 26, 9, Palette.GOLD.hi)
                body.rect(24, 16, 26, 16, Palette.GOLD.shade)
            }
        }
    }

    private fun dagger(x: Int, blade: Ramp, guard: Ramp, flip: Boolean) {
        val d = if (flip) -1 else 1
        body.rect(x, 17, x, 20, blade.base)
        body.put(x + d, 18, blade.hi); body.put(x + d, 19, blade.hi)
        body.rect(minOf(x - d, x + d), 21, maxOf(x - d, x + d), 21, guard.base)
        body.put(x, 22, Palette.LEATHER.shade)
    }

    private fun headband(c: Int) {
        body.rect(10, 8, 21, 8, c)
        body.put(22, 9, c); body.put(23, 10, c)
    }

    private fun pointyHat(r: Ramp, band: Int, star: Boolean) {
        clearHairAbove(7)
        body.rect(7, 7, 24, 8, r.base)
        body.rect(22, 7, 24, 8, r.shade)
        val rows = listOf(6 to (10..21), 5 to (11..20), 4 to (12..19), 3 to (13..18), 2 to (14..17), 1 to (16..18), 0 to (18..19))
        rows.forEach { (y, xs) -> body.rect(xs.first, y, xs.last, y, r.base); body.put(xs.last, y, r.shade) }
        body.rect(10, 6, 21, 6, band)
        if (star) body.pts(Palette.GOLD.hi, 15, 3, 14, 4, 15, 4, 16, 4, 15, 5)
    }

    private fun hood(r: Ramp) {
        clearHairAbove(6)
        body.rect(10, 3, 21, 6, r.base)
        body.clear(10, 3, 21, 3)
        body.rect(12, 2, 19, 2, r.base)
        body.rect(9, 5, 10, 17, r.base)
        body.rect(21, 5, 22, 17, r.shade)
        body.pts(r.hi, 13, 3, 14, 3, 11, 4)
    }

    private fun halo() {
        body.rect(12, 0, 19, 0, Palette.GOLD.hi)
        body.pts(Palette.GOLD.base, 11, 1, 20, 1)
    }

    // ── 직업별 복장 ──
    private fun drawClass() {
        when (look.cls) {
            CharacterClass.KNIGHT -> knight()
            CharacterClass.WARRIOR -> warrior()
            CharacterClass.ARCHER -> archer()
            CharacterClass.MAGE -> mage()
            CharacterClass.ROGUE -> rogue()
            CharacterClass.PRIEST -> priest()
        }
    }

    private fun knight() {
        when (stage) {
            0 -> {
                legs(Palette.PANTS, Palette.SHOE, boots = true)
                torso(cloth); belt(Palette.LEATHER.shade, Palette.GOLD.base); arms(cloth)
                head(); face(); hairFront()
                sword(11, Palette.IRON, Palette.IRON)
                shield(Palette.WOOD, Palette.IRON, cloth.base)
            }
            1 -> {
                legs(Palette.STEEL, Palette.IRON, boots = true)
                arms(Palette.STEEL, Palette.STEEL.shade)
                chestPlate(Palette.STEEL, cloth.base); belt(Palette.LEATHER.shade, Palette.GOLD.base)
                head(); face(); hairFront()
                sword(8, Palette.STEEL, Palette.GOLD)
                shield(cloth, Palette.GOLD, Palette.GOLD.hi)
            }
            else -> {
                cape(cloth)
                legs(Palette.STEEL, Palette.IRON, boots = true)
                arms(Palette.STEEL, Palette.STEEL.shade)
                chestPlate(Palette.STEEL, Palette.GOLD.base); belt(Palette.GOLD.shade, Palette.GOLD.hi)
                head(); face(); hairFront()
                body.rect(11, 5, 20, 5, Palette.GOLD.base) // 금 머리띠
                sword(4, Ramp(Palette.STEEL.base, Palette.STEEL.shade, Palette.WHITE), Palette.GOLD)
                shield(cloth, Palette.GOLD, Palette.GOLD.hi)
            }
        }
    }

    private fun warrior() {
        val bare = Ramp(skin.base, skin.shade, skin.base)
        when (stage) {
            0 -> {
                legs(Palette.PANTS, Palette.SHOE, boots = false)
                torso(cloth); belt(Palette.LEATHER.shade, Palette.IRON.base); arms(bare)
                head(); face(); hairFront(); headband(cloth.base)
                axe(Palette.IRON, Palette.WOOD, big = false)
            }
            1 -> {
                legs(Palette.PANTS, Palette.LEATHER, boots = true)
                torso(Palette.LEATHER)
                body.pts(cloth.base, 12, 17, 13, 18, 14, 19, 15, 20, 16, 21) // 띠
                belt(cloth.shade, Palette.IRON.hi); arms(bare)
                body.rect(20, 15, 23, 18, Palette.STEEL.base); body.rect(22, 15, 23, 18, Palette.STEEL.shade) // 어깨 갑옷
                head(); face(); hairFront(); headband(cloth.base)
                axe(Palette.STEEL, Palette.WOOD, big = true)
            }
            else -> {
                cape(cloth)
                legs(Palette.IRON, Palette.LEATHER, boots = true)
                arms(bare)
                chestPlate(Palette.IRON, Palette.GOLD.base); belt(cloth.shade, Palette.GOLD.hi)
                body.rect(10, 16, 21, 17, Palette.FUR.base); body.rect(19, 16, 21, 17, Palette.FUR.shade) // 털 깃
                head(); face(); hairFront(); headband(Palette.GOLD.base)
                axe(Ramp(Palette.GOLD.base, Palette.GOLD.shade, Palette.GOLD.hi), Palette.LEATHER, big = true)
            }
        }
    }

    private fun archer() {
        when (stage) {
            0 -> {
                legs(Palette.PANTS, Palette.SHOE, boots = true)
                torso(cloth); belt(Palette.LEATHER.shade, Palette.GOLD.base); arms(cloth)
                head(); face(); hairFront()
                bow(Palette.WOOD, Palette.FEATHER.base)
            }
            1 -> {
                quiver()
                legs(Palette.PANTS, Palette.LEATHER, boots = true)
                torso(cloth)
                body.rect(12, 17, 14, 21, Palette.LEATHER.base); body.rect(17, 17, 19, 21, Palette.LEATHER.shade) // 가죽 조끼
                belt(Palette.LEATHER.shade, Palette.GOLD.base); arms(cloth)
                head(); face(); hairFront()
                body.rect(10, 16, 21, 16, cloth.shade) // 내린 두건(깃)
                bow(Palette.WOOD, Palette.FEATHER.base)
            }
            else -> {
                cape(cloth)
                quiver()
                legs(cloth, Palette.LEATHER, boots = true)
                torso(Palette.LEATHER)
                body.rect(11, 17, 20, 17, Palette.GOLD.base)
                belt(Palette.GOLD.shade, Palette.GOLD.hi); arms(cloth)
                head(); face(); hairFront()
                body.rect(10, 16, 21, 16, cloth.shade)
                bow(Palette.GOLD, Palette.WHITE)
            }
        }
    }

    private fun quiver() {
        back.rect(22, 11, 24, 21, Palette.LEATHER.base)
        back.rect(24, 11, 24, 21, Palette.LEATHER.shade)
        back.pts(Palette.FEATHER.base, 22, 9, 23, 9, 23, 8, 24, 9)
        back.pts(Palette.FEATHER.shade, 22, 10, 24, 10)
    }

    private fun mage() {
        when (stage) {
            0 -> {
                torso(cloth); belt(Palette.LEATHER.base, Palette.GOLD.base); arms(cloth)
                robeLegs(cloth, null)
                head(); face(); hairFront()
                staff(Palette.WOOD, Palette.GEM_BLUE, Palette.WOOD, top = 7)
            }
            1 -> {
                torso(cloth); belt(Palette.GOLD.shade, Palette.GOLD.base); arms(cloth)
                robeLegs(cloth, null)
                head(); face(); hairFront(); pointyHat(cloth, Palette.GOLD.shade, star = false)
                staff(Palette.WOOD, Palette.GEM_BLUE, Palette.GOLD, top = 6)
            }
            else -> {
                cape(Ramp(cloth.shade, cloth.shade, cloth.base))
                torso(cloth)
                body.rect(15, 17, 16, 23, Palette.GOLD.base) // 앞섶 금장식
                belt(Palette.GOLD.shade, Palette.GOLD.hi); arms(cloth)
                robeLegs(cloth, Palette.GOLD.base)
                head(); face(); hairFront(); pointyHat(cloth, Palette.GOLD.base, star = true)
                staff(Palette.GOLD, Palette.GEM_RED, Palette.GOLD, top = 4)
            }
        }
    }

    private fun rogue() {
        when (stage) {
            0 -> {
                legs(cloth, Palette.SHOE, boots = true)
                torso(cloth); belt(Palette.LEATHER.base, Palette.IRON.base); arms(cloth)
                body.rect(17, 22, 18, 23, Palette.LEATHER.base) // 주머니
                head(); face(); hairFront()
                dagger(23, Palette.IRON, Palette.IRON, flip = false)
            }
            1 -> {
                legs(cloth, Palette.LEATHER, boots = true)
                torso(Palette.LEATHER); belt(cloth.shade, Palette.IRON.hi); arms(cloth)
                head(); face(); hairFront()
                body.rect(11, 16, 20, 17, Palette.SCARF.base); body.rect(18, 16, 20, 17, Palette.SCARF.shade)
                body.pts(Palette.SCARF.base, 12, 18, 12, 19) // 목도리 끝
                dagger(23, Palette.STEEL, Palette.IRON, flip = false)
                dagger(8, Palette.STEEL, Palette.IRON, flip = true)
            }
            else -> {
                cape(cloth, x0 = 8, x1 = 23, y1 = 25)
                legs(cloth, Palette.LEATHER, boots = true)
                torso(Palette.LEATHER); belt(Palette.GOLD.shade, Palette.GOLD.hi); arms(cloth)
                head(); face(); hairFront(); hood(cloth)
                body.rect(11, 17, 20, 17, Palette.SCARF.base)
                dagger(23, Ramp(Palette.STEEL.base, Palette.STEEL.shade, Palette.WHITE), Palette.GOLD, flip = false)
                dagger(8, Ramp(Palette.STEEL.base, Palette.STEEL.shade, Palette.WHITE), Palette.GOLD, flip = true)
            }
        }
    }

    private fun priest() {
        when (stage) {
            0 -> {
                torso(cloth); belt(Palette.FUR.shade, Palette.FUR.base); arms(cloth)
                robeLegs(cloth, null)
                head(); face(); hairFront()
                holyMace(0)
            }
            1 -> {
                torso(cloth); belt(Palette.GOLD.shade, Palette.GOLD.base); arms(cloth)
                body.rect(15, 18, 16, 21, Palette.GOLD.base); body.rect(14, 19, 17, 19, Palette.GOLD.base) // 성표
                robeLegs(cloth, Palette.GOLD.base)
                head(); face(); hairFront()
                holyMace(1)
            }
            else -> {
                cape(Palette.GOLD)
                torso(cloth); belt(Palette.GOLD.shade, Palette.GOLD.hi); arms(cloth)
                body.rect(15, 18, 16, 21, Palette.GOLD.hi); body.rect(14, 19, 17, 19, Palette.GOLD.hi)
                body.rect(11, 17, 20, 17, Palette.GOLD.base)
                robeLegs(cloth, Palette.GOLD.base)
                head(); face(); hairFront(); halo()
                holyMace(2)
            }
        }
    }
}

