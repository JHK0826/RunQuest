package com.runquest.app.ui.art

/**
 * 던전 관문 아이콘 (16×16 픽셀 아트). 돌파한 관문은 따뜻한 돌색·열린 문·금색 깃발,
 * 아직 돌파하지 않은 관문은 회색 돌·닫힌 쇠창살 문.
 */
object GateArt {
    const val SIZE = 16

    private val MAP = listOf(
        "......|FF.......", // 0  깃발 (돌파한 관문만)
        "......|F........", // 1
        "##.##.####.##.##", // 2  성가퀴
        "################", // 3
        "#HHHHHHHHHHHHHH#", // 4  윗돌 (밝은 줄)
        "#SSSSS####SSSSS#", // 5  아치 위
        "#SSSS#DDDD#SSSS#", // 6
        "#SSS#DDDDDD#SSS#", // 7
        "#SSS#DDDDDD#SSS#", // 8
        "#SSS#DDDDDD#SSS#", // 9
        "#SSS#DDDDDD#SSS#", // 10
        "#SSS#DDDDDD#SSS#", // 11
        "#SSS#DDDDDD#SSS#", // 12
        "#SSS#DDDDDD#SSS#", // 13
        "#SSS#DDDDDD#SSS#", // 14
        "################", // 15
    )

    private class Colors(val outline: Int, val stone: Int, val highlight: Int, val door: Int, val bar: Int, val floor: Int)

    private val open = Colors(
        outline = rgb(62, 44, 32),
        stone = rgb(196, 168, 120),
        highlight = rgb(226, 204, 158),
        door = rgb(40, 30, 28),
        bar = rgb(40, 30, 28),
        floor = rgb(120, 92, 60),
    )
    private val closed = Colors(
        outline = rgb(60, 60, 70),
        stone = rgb(150, 150, 160),
        highlight = rgb(184, 184, 194),
        door = rgb(52, 52, 60),
        bar = rgb(110, 110, 122),
        floor = rgb(52, 52, 60),
    )
    private val POLE = rgb(90, 70, 50)
    private val FLAG = rgb(242, 188, 58)

    /** @param cleared 돌파한 관문이면 true */
    fun render(cleared: Boolean): IntArray {
        val c = if (cleared) open else closed
        val px = IntArray(SIZE * SIZE)
        MAP.forEachIndexed { y, row ->
            row.forEachIndexed { x, ch ->
                px[y * SIZE + x] = when (ch) {
                    '#' -> c.outline
                    'S' -> c.stone
                    'H' -> c.highlight
                    'D' -> when {
                        cleared -> if (y == 14) c.floor else c.door // 열린 문: 어두운 안쪽과 바닥
                        x % 2 == 0 || y == 8 || y == 11 -> c.bar // 닫힌 문: 쇠창살
                        else -> c.door
                    }
                    '|' -> if (cleared) POLE else 0
                    'F' -> if (cleared) FLAG else 0
                    else -> 0
                }
            }
        }
        return px
    }
}
