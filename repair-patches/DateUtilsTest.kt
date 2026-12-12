package com.imam.muttaqeen.v9.core.common

import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Test

class DateUtilsTest {

    private val referenceDate = LocalDate.of(2026, 12, 12)
    private val referenceEpoch = DateUtils.fromLocalDate(referenceDate)

    private fun category(birthDate: LocalDate): String =
        DateUtils.ageCategory(DateUtils.fromLocalDate(birthDate), referenceEpoch)

    @Test
    fun ageBuckets_coverAllRequiredBoundaries() {
        assertEquals("0-2 أشهر", category(LocalDate.of(2026, 12, 12)))
        assertEquals("0-2 أشهر", category(LocalDate.of(2026, 10, 12)))
        assertEquals("2 أشهر-2 سنوات", category(LocalDate.of(2026, 10, 11)))
        assertEquals("2 أشهر-2 سنوات", category(LocalDate.of(2024, 12, 12)))
        assertEquals("2-5 سنوات", category(LocalDate.of(2024, 12, 11)))
        assertEquals("2-5 سنوات", category(LocalDate.of(2021, 1, 12)))
        assertEquals("6-14 سنة", category(LocalDate.of(2020, 12, 12)))
        assertEquals("6-14 سنة", category(LocalDate.of(2011, 1, 12)))
        assertEquals("15-45 سنة", category(LocalDate.of(2011, 12, 12)))
        assertEquals("15-45 سنة", category(LocalDate.of(1981, 12, 12)))
        assertEquals("أكبر من 45 سنة", category(LocalDate.of(1980, 12, 12)))
    }

    @Test
    fun ageInYears_usesCompletedYears() {
        assertEquals(5, DateUtils.ageInYears(
            DateUtils.fromLocalDate(LocalDate.of(2021, 12, 13)),
            referenceEpoch
        ))
        assertEquals(6, DateUtils.ageInYears(
            DateUtils.fromLocalDate(LocalDate.of(2020, 12, 12)),
            referenceEpoch
        ))
    }

    @Test
    fun ageInMonths_usesCompletedMonths() {
        assertEquals(2, DateUtils.ageInMonths(
            DateUtils.fromLocalDate(LocalDate.of(2026, 10, 12)),
            referenceEpoch
        ))
        assertEquals(3, DateUtils.ageInMonths(
            DateUtils.fromLocalDate(LocalDate.of(2026, 9, 12)),
            referenceEpoch
        ))
    }
}
