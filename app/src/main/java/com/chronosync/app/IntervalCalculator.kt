package com.chronosync.app

import java.util.Calendar

object IntervalCalculator {

    /**
     * Calculates the next epoch millisecond timestamp that matches the interval configuration.
     *
     * @param now Current epoch time in milliseconds.
     * @param intervalMinutes The recurrence interval in minutes (e.g. 5, 15, 60).
     * @param offsetSeconds The offset in seconds relative to the interval anchor (can be negative).
     * @return The next trigger timestamp in milliseconds.
     */
    fun getNextAlarmTime(now: Long, intervalMinutes: Int, offsetSeconds: Int): Long {
        val calendar = Calendar.getInstance().apply {
            timeInMillis = now
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }
        val startOfHourMs = calendar.timeInMillis
        val intervalMs = intervalMinutes * 60 * 1000L
        val offsetMs = offsetSeconds * 1000L

        // Search starting from k = -10 to ensure we capture triggers 
        // shifted into previous hours due to negative offsets.
        var k = -10
        while (true) {
            val triggerMs = startOfHourMs + (k * intervalMs) + offsetMs
            if (triggerMs > now) {
                return triggerMs
            }
            k++
        }
    }
}
