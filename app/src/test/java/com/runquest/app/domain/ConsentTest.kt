package com.runquest.app.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ConsentTest {

    @Test
    fun `필수 항목은 처리방침·위치정보·만 14세, 신체 정보는 선택`() {
        assertEquals(setOf(ConsentItem.PRIVACY_POLICY, ConsentItem.LOCATION, ConsentItem.AGE_14), ConsentPolicy.required.toSet())
        assertFalse(ConsentItem.BODY_INFO.required)
        assertTrue(ConsentItem.entries.all { it.summary.isNotBlank() })
    }

    @Test
    fun `필수 항목이 하나라도 빠지면 시작할 수 없다`() {
        assertFalse(ConsentPolicy.canProceed(emptySet()))
        assertFalse(ConsentPolicy.canProceed(setOf(ConsentItem.PRIVACY_POLICY, ConsentItem.LOCATION, ConsentItem.BODY_INFO)))
        assertNull(ConsentPolicy.agree(setOf(ConsentItem.PRIVACY_POLICY, ConsentItem.AGE_14), now = 1L))
        assertTrue(ConsentPolicy.canProceed(ConsentPolicy.required.toSet()))
    }

    @Test
    fun `동의 기록에는 버전·시각·선택 항목이 남는다`() {
        val withoutBody = ConsentPolicy.agree(ConsentPolicy.required.toSet(), now = 42L)
        assertEquals(ConsentRecord(ConsentPolicy.VERSION, 42L, bodyInfo = false), withoutBody)
        val all = ConsentPolicy.agree(ConsentItem.entries.toSet(), now = 43L)!!
        assertTrue(all.bodyInfo)
    }

    @Test
    fun `처음이거나 동의 내용 버전이 오르면 동의 화면을 다시 띄운다`() {
        assertTrue(ConsentPolicy.needsConsent(ConsentRecord()))
        assertTrue(ConsentPolicy.needsConsent(ConsentRecord(version = ConsentPolicy.VERSION - 1, agreedAt = 1L)))
        assertFalse(ConsentPolicy.needsConsent(ConsentRecord(version = ConsentPolicy.VERSION, agreedAt = 1L)))
    }

    @Test
    fun `출생 연도도 만 14세 이상만 받는다`() {
        assertEquals(ConsentPolicy.MIN_AGE, BodyProfileValidator.AGE_RANGE.first)
    }
}
