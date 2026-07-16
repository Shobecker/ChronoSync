package com.chronosync.app

import org.junit.Assert.assertEquals
import org.junit.Test
import java.util.Calendar

class IntervalCalculatorTest {

    private fun createTime(hour: Int, minute: Int, second: Int = 0): Long {
        return Calendar.getInstance().apply {
            set(Calendar.HOUR_OF_DAY, hour)
            set(Calendar.MINUTE, minute)
            set(Calendar.SECOND, second)
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis
    }

    @Test
    fun testHourlyIntervalWithPositiveSecondsOffset() {
        // Current time: 10:15:00
        // Interval: 60 mins (hourly), Offset: +5m 30s = 330s (fires at 11:05:30)
        val now = createTime(10, 15, 0)
        val next = IntervalCalculator.getNextAlarmTime(now, 60, 330)
        
        val expected = createTime(11, 5, 30)
        assertEquals(expected, next)
    }

    @Test
    fun testHourlyIntervalWithPositiveSecondsOffsetFuture() {
        // Current time: 10:02:00
        // Interval: 60 mins (hourly), Offset: +5m 30s = 330s (fires at 10:05:30)
        val now = createTime(10, 2, 0)
        val next = IntervalCalculator.getNextAlarmTime(now, 60, 330)
        
        val expected = createTime(10, 5, 30)
        assertEquals(expected, next)
    }

    @Test
    fun testHourlyIntervalWithNegativeSecondsOffset() {
        // Current time: 10:15:00
        // Interval: 60 mins, Offset: -10m 15s = -615s (fires at 10:49:45)
        val now = createTime(10, 15, 0)
        val next = IntervalCalculator.getNextAlarmTime(now, 60, -615)
        
        val expected = createTime(10, 49, 45)
        assertEquals(expected, next)
    }

    @Test
    fun testShortIntervalWithSecondsOffset() {
        // Current time: 10:14:00
        // Interval: 15 mins, Offset: +2m 45s = 165s
        // Next triggers at 10:17:45
        val now = createTime(10, 14, 0)
        val next = IntervalCalculator.getNextAlarmTime(now, 15, 165)
        
        val expected = createTime(10, 17, 45)
        assertEquals(expected, next)
    }

    @Test
    fun testExactMomentAlignment() {
        // Current time: 10:15:30
        // Interval: 15 mins, Offset: +30s = 30s
        // Next should be 10:30:30
        val now = createTime(10, 15, 30)
        val next = IntervalCalculator.getNextAlarmTime(now, 15, 30)
        
        val expected = createTime(10, 30, 30)
        assertEquals(expected, next)
    }
}
