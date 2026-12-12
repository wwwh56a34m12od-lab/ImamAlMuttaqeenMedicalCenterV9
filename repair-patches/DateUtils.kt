package com.imam.muttaqeen.v9.core.common

import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

object DateUtils {
    private val zone: ZoneId = ZoneId.systemDefault()

    fun epochMillis(): Long = System.currentTimeMillis()

    fun toLocalDate(epochMillis: Long): LocalDate =
        Instant.ofEpochMilli(epochMillis).atZone(zone).toLocalDate()

    fun fromLocalDate(date: LocalDate): Long =
        date.atStartOfDay(zone).toInstant().toEpochMilli()

    fun ageInYears(dobEpoch: Long, atEpoch: Long = System.currentTimeMillis()): Int {
        val dob = toLocalDate(dobEpoch)
        val ref = toLocalDate(atEpoch)
        return java.time.Period.between(dob, ref).years
    }

    fun ageInMonths(dobEpoch: Long, atEpoch: Long = System.currentTimeMillis()): Int {
        val dob = toLocalDate(dobEpoch)
        val ref = toLocalDate(atEpoch)
        val period = java.time.Period.between(dob, ref)
        return period.years * 12 + period.months
    }

    /**
     * Uses exact calendar-date boundaries so a patient aged two years and one
     * day is not incorrectly left in the under-two age band.
     */
    fun ageCategory(dobEpoch: Long, atEpoch: Long = System.currentTimeMillis()): String {
        val dob = toLocalDate(dobEpoch)
        val reference = toLocalDate(atEpoch)
        return when {
            !reference.isAfter(dob.plusMonths(2)) -> "0-2 أشهر"
            !reference.isAfter(dob.plusYears(2)) -> "2 أشهر-2 سنوات"
            reference.isBefore(dob.plusYears(6)) -> "2-5 سنوات"
            reference.isBefore(dob.plusYears(15)) -> "6-14 سنة"
            reference.isBefore(dob.plusYears(46)) -> "15-45 سنة"
            else -> "أكبر من 45 سنة"
        }
    }

    fun formatDate(epochMillis: Long): String {
        val fmt = DateTimeFormatter.ofPattern("yyyy/MM/dd", Locale.getDefault())
        return fmt.format(toLocalDate(epochMillis))
    }

    fun formatDateTime(epochMillis: Long): String {
        val fmt = DateTimeFormatter.ofPattern("yyyy/MM/dd HH:mm", Locale.getDefault())
        return fmt.format(Instant.ofEpochMilli(epochMillis).atZone(zone))
    }

    fun formatAge(dobEpoch: Long): String {
        val years = ageInYears(dobEpoch)
        return if (years < 1) "${ageInMonths(dobEpoch)} شهر" else "${years} سنة"
    }

    fun startOfDay(epochMillis: Long): Long = fromLocalDate(toLocalDate(epochMillis))
    fun endOfDay(epochMillis: Long): Long = fromLocalDate(toLocalDate(epochMillis).plusDays(1)) - 1
}
