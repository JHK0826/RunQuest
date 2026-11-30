package com.runquest.app.domain

import java.time.LocalDate

enum class Sex(val label: String) { MALE("남성"), FEMALE("여성") }

/** 대한비만학회(2022) 기준 BMI 분류 */
enum class BmiCategory(val label: String, val upperExclusive: Double) {
    UNDERWEIGHT("저체중", 18.5),
    NORMAL("정상", 23.0),
    PRE_OBESE("비만 전단계", 25.0),
    OBESE_1("1단계 비만", 30.0),
    OBESE_2("2단계 비만", 35.0),
    OBESE_3("3단계 비만", Double.POSITIVE_INFINITY);

    companion object {
        fun of(bmi: Double): BmiCategory = entries.first { bmi < it.upperExclusive }
    }
}

/** 사용자 신체 정보. 칼로리·BMI·기초대사량 계산에 사용한다. */
data class BodyProfile(
    val heightCm: Double,
    val weightKg: Double,
    val birthYear: Int,
    val sex: Sex,
) {
    /** 만 나이가 아닌 "올해 연도 − 출생 연도" 로 단순 계산한다. */
    fun age(today: LocalDate): Int = today.year - birthYear

    val bmi: Double get() = weightKg / ((heightCm / 100.0) * (heightCm / 100.0))

    val bmiCategory: BmiCategory get() = BmiCategory.of(bmi)

    /** Mifflin-St Jeor 공식으로 계산한 기초대사량(kcal/일). */
    fun bmrKcalPerDay(today: LocalDate): Double {
        val base = 10.0 * weightKg + 6.25 * heightCm - 5.0 * age(today)
        return when (sex) {
            Sex.MALE -> base + 5.0
            Sex.FEMALE -> base - 161.0
        }
    }
}

/** 신체 정보 입력값 검증. 오류가 없으면 각 항목이 null 이다. */
data class ProfileErrors(
    val height: String? = null,
    val weight: String? = null,
    val birthYear: String? = null,
    val sex: String? = null,
) {
    val isValid: Boolean get() = height == null && weight == null && birthYear == null && sex == null
}

object BodyProfileValidator {
    val HEIGHT_RANGE = 100.0..250.0
    val WEIGHT_RANGE = 20.0..300.0
    val AGE_RANGE = ConsentPolicy.MIN_AGE..100

    /** 문자열 입력을 검증하고, 모두 올바르면 [BodyProfile] 을, 아니면 오류를 반환한다. */
    fun validate(
        height: String,
        weight: String,
        birthYear: String,
        sex: Sex?,
        today: LocalDate,
    ): Pair<BodyProfile?, ProfileErrors> {
        val h = height.trim().toDoubleOrNull()
        val w = weight.trim().toDoubleOrNull()
        val y = birthYear.trim().toIntOrNull()
        val errors = ProfileErrors(
            height = if (h == null || h !in HEIGHT_RANGE) "키는 100~250cm 사이로 입력하세요" else null,
            weight = if (w == null || w !in WEIGHT_RANGE) "몸무게는 20~300kg 사이로 입력하세요" else null,
            birthYear = if (y == null || (today.year - y) !in AGE_RANGE) "나이가 ${AGE_RANGE.first}~${AGE_RANGE.last}세가 되도록 출생 연도를 입력하세요 (만 14세 미만은 쓸 수 없어요)" else null,
            sex = if (sex == null) "성별을 선택하세요" else null,
        )
        if (!errors.isValid) return null to errors
        return BodyProfile(h!!, w!!, y!!, sex!!) to errors
    }
}

/**
 * 운동 칼로리 = MET × 몸무게(kg) × 운동 시간(h).
 *
 * MET 은 Compendium of Physical Activities(2011)의 걷기·달리기 속도별 값을 기준점으로 삼아
 * 그 사이를 선형 보간한다. 러닝의 에너지 소모는 체중에 비례하므로 칼로리에는 몸무게만 쓴다.
 */
object CalorieCalculator {

    /** (속도 km/h, MET) 기준점. 속도 오름차순. */
    val metPoints: List<Pair<Double, Double>> = listOf(
        0.0 to 1.3,   // 서 있기
        3.2 to 2.8,   // 걷기 2.0 mph
        4.8 to 3.5,   // 걷기 3.0 mph
        6.4 to 5.0,   // 빠르게 걷기 4.0 mph
        8.0 to 8.3,   // 달리기 5.0 mph
        9.7 to 9.8,   // 6.0 mph
        10.8 to 10.5, // 6.7 mph
        12.1 to 11.5, // 7.5 mph
        13.8 to 12.3, // 8.6 mph
        16.1 to 14.5, // 10 mph
        19.3 to 19.0, // 12 mph
        22.5 to 23.0, // 14 mph
    )

    fun met(speedKmh: Double): Double {
        if (speedKmh <= metPoints.first().first) return metPoints.first().second
        if (speedKmh >= metPoints.last().first) return metPoints.last().second
        val upper = metPoints.indexOfFirst { it.first >= speedKmh }
        val (x0, y0) = metPoints[upper - 1]
        val (x1, y1) = metPoints[upper]
        return y0 + (y1 - y0) * (speedKmh - x0) / (x1 - x0)
    }

    fun kcal(weightKg: Double, distanceMeters: Double, activeMillis: Long): Double {
        if (activeMillis <= 0L || distanceMeters <= 0.0) return 0.0
        val hours = activeMillis / 3_600_000.0
        val speedKmh = (distanceMeters / 1000.0) / hours
        return met(speedKmh) * weightKg * hours
    }
}
