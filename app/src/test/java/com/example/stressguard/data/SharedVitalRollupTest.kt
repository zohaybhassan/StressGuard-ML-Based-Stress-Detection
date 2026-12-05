package com.example.stressguard.data

import org.junit.Assert.assertEquals
import org.junit.Test

class SharedVitalRollupTest {
    @Test
    fun groupsReadingsByUtcDayAndAveragesModelInputs() {
        val rollup = SharedVitalRollup()
        rollup.add(SharedVitalRow("2026-12-05T23:50:00Z", 80.0, 7.0, 100.0))
        rollup.add(SharedVitalRow("2026-12-04T23:50:00Z", 70.0, 6.0, 50.0))
        rollup.add(SharedVitalRow("2026-12-05T00:10:00Z", 100.0, 9.0, 300.0))

        val days = rollup.days()
        assertEquals(listOf("2026-12-04", "2026-12-05"), days.map { it.day })
        assertEquals(90f, days[1].averageHeartRate, 0.001f)
        assertEquals(8f, days[1].averageSleepHours, 0.001f)
        assertEquals(200f, days[1].averageActivityLevel, 0.001f)
    }
}
