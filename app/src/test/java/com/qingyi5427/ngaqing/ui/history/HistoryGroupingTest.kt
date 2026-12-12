package com.qingyi5427.ngaqing.ui.history

import com.qingyi5427.ngaqing.data.local.HistoryEntity
import java.util.Calendar
import java.util.GregorianCalendar
import java.util.TimeZone
import org.junit.Assert.assertEquals
import org.junit.Test

class HistoryGroupingTest {
    @Test fun usesCalendarDaysAcrossMidnightAndYearBoundaries() {
        val now = GregorianCalendar(TimeZone.getTimeZone("Asia/Hong_Kong")).apply {
            clear()
            set(2026, Calendar.JANUARY, 1, 0, 5)
        }
        val rows = listOf(0, 10, 1450).map { minutesAgo ->
            HistoryEntity(minutesAgo.toString(), "", "", "", now.timeInMillis - minutesAgo * 60_000L)
        }
        assertEquals(listOf("今天", "昨天", "2025年12月"), groupHistory(rows, now).keys.toList())
        assertEquals(5, now.get(Calendar.MINUTE))
    }
}
