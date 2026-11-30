package com.runquest.app.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class CaloriesTest {
    private val today = LocalDate.of(2026, 11, 23)

    @Test
    fun `MET 기준점과 보간`() {
        assertEquals(8.3, CalorieCalculator.met(8.0), 1e-9)
        assertEquals(9.8, CalorieCalculator.met(9.7), 1e-9)
        // 9.7→9.8 와 10.8→10.5 사이: 10 km/h ≈ 9.99
        assertEquals(9.8 + 0.7 * 0.3 / 1.1, CalorieCalculator.met(10.0), 1e-9)
    }

    @Test
    fun `MET 범위 밖은 끝값으로 고정`() {
        assertEquals(1.3, CalorieCalculator.met(-1.0), 1e-9)
        assertEquals(1.3, CalorieCalculator.met(0.0), 1e-9)
        assertEquals(23.0, CalorieCalculator.met(30.0), 1e-9)
    }

    @Test
    fun `MET 은 속도가 빠를수록 커진다`() {
        val speeds = (0..25).map { it.toDouble() }
        speeds.zipWithNext().forEach { (a, b) -> assertTrue(CalorieCalculator.met(b) >= CalorieCalculator.met(a)) }
    }

    @Test
    fun `65kg 이 10km 를 1시간에 달리면 약 649kcal`() {
        val kcal = CalorieCalculator.kcal(65.0, 10_000.0, 3_600_000L)
        assertEquals(CalorieCalculator.met(10.0) * 65.0, kcal, 1e-6)
        assertEquals(649.4, kcal, 0.1)
    }

    @Test
    fun `몸무게에 비례`() {
        val a = CalorieCalculator.kcal(50.0, 5_000.0, 30 * 60_000L)
        val b = CalorieCalculator.kcal(100.0, 5_000.0, 30 * 60_000L)
        assertEquals(a * 2, b, 1e-9)
    }

    @Test
    fun `거리나 시간이 0 이면 0kcal`() {
        assertEquals(0.0, CalorieCalculator.kcal(65.0, 0.0, 60_000L), 0.0)
        assertEquals(0.0, CalorieCalculator.kcal(65.0, 1_000.0, 0L), 0.0)
    }

    @Test
    fun `BMI 와 분류`() {
        val p = BodyProfile(175.0, 70.0, 1996, Sex.MALE)
        assertEquals(22.857, p.bmi, 0.001)
        assertEquals(BmiCategory.NORMAL, p.bmiCategory)
        assertEquals(BmiCategory.UNDERWEIGHT, BmiCategory.of(18.4))
        assertEquals(BmiCategory.NORMAL, BmiCategory.of(18.5))
        assertEquals(BmiCategory.PRE_OBESE, BmiCategory.of(23.0))
        assertEquals(BmiCategory.OBESE_1, BmiCategory.of(25.0))
        assertEquals(BmiCategory.OBESE_2, BmiCategory.of(30.0))
        assertEquals(BmiCategory.OBESE_3, BmiCategory.of(35.0))
    }

    @Test
    fun `기초대사량 Mifflin-St Jeor`() {
        val male = BodyProfile(175.0, 70.0, 1996, Sex.MALE) // 30세
        assertEquals(30, male.age(today))
        assertEquals(1648.75, male.bmrKcalPerDay(today), 1e-9)
        val female = male.copy(sex = Sex.FEMALE)
        assertEquals(1648.75 - 166.0, female.bmrKcalPerDay(today), 1e-9)
    }

    @Test
    fun `입력 검증 - 정상`() {
        val (profile, errors) = BodyProfileValidator.validate("172.5", "64", "2001", Sex.FEMALE, today)
        assertTrue(errors.isValid)
        assertEquals(BodyProfile(172.5, 64.0, 2001, Sex.FEMALE), profile)
    }

    @Test
    fun `입력 검증 - 항목별 오류`() {
        val (profile, errors) = BodyProfileValidator.validate("abc", "10", "2020", null, today)
        assertNull(profile)
        assertFalse(errors.isValid)
        assertNotNull(errors.height)
        assertNotNull(errors.weight)
        assertNotNull(errors.birthYear) // 6세
        assertNotNull(errors.sex)
    }

    @Test
    fun `입력 검증 - 경계값`() {
        assertTrue(BodyProfileValidator.validate("100", "20", "${2026 - 100}", Sex.MALE, today).second.isValid)
        assertTrue(BodyProfileValidator.validate("250", "300", "${2026 - 14}", Sex.MALE, today).second.isValid)
        assertNotNull(BodyProfileValidator.validate("170", "60", "${2026 - 13}", Sex.MALE, today).second.birthYear) // 만 14세 미만
        assertNotNull(BodyProfileValidator.validate("99.9", "60", "2000", Sex.MALE, today).second.height)
    }

    @Test
    fun `칼로리 표시 형식`() {
        assertEquals("—", Formatters.kcal(null))
        assertEquals("650", Formatters.kcal(649.6))
        assertEquals("12,346", Formatters.kcal(12_345.6))
    }
}
