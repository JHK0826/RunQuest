package com.runquest.app.domain.social

import kotlin.random.Random

/** 친구 추가용 6자리 코드. 헷갈리기 쉬운 문자(I, O, 0, 1)는 쓰지 않는다. */
object FriendCode {
    const val LENGTH = 6
    const val ALPHABET = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789"

    fun generate(random: Random = Random.Default): String =
        buildString { repeat(LENGTH) { append(ALPHABET[random.nextInt(ALPHABET.length)]) } }

    /** 사용자가 입력한 문자열을 대문자로 바꾸고 공백·하이픈을 지운다. */
    fun normalize(input: String): String = input.uppercase().filter { !it.isWhitespace() && it != '-' }

    fun isValid(code: String): Boolean = code.length == LENGTH && code.all { it in ALPHABET }
}
