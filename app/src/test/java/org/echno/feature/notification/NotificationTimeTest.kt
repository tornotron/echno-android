package org.echno.feature.notification

import java.time.LocalDateTime
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.echno.core.session.SelectedOrganization
import org.echno.feature.notification.data.UnreadNotifications
import org.echno.feature.notification.ui.DayGroup
import org.echno.feature.notification.ui.TimeAgo
import org.echno.feature.notification.ui.dayGroup
import org.echno.feature.notification.ui.timeAgo
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class NotificationTimeTest {
    private val now = LocalDateTime.of(2026, 12, 14, 0, 30)

    @Test
    fun `notifications are grouped by the day they came`() {
        assertEquals(DayGroup.Today, dayGroup(now.minusMinutes(30), now))
        // The clocks differ: one from the future came today.
        assertEquals(DayGroup.Today, dayGroup(now.plusHours(3), now))
        assertEquals(DayGroup.Yesterday, dayGroup(now.minusMinutes(31), now))
        assertEquals(DayGroup.Earlier, dayGroup(now.minusDays(2), now))
        assertEquals(DayGroup.Earlier, dayGroup(null, now))
    }

    @Test
    fun `the time reads as minutes, then hours, then the day`() {
        val noon = LocalDateTime.of(2026, 12, 14, 12, 0)

        assertEquals(TimeAgo.JustNow, timeAgo(noon.minusSeconds(59), noon))
        assertEquals(TimeAgo.JustNow, timeAgo(noon.plusMinutes(10), noon))
        assertEquals(TimeAgo.Minutes(5), timeAgo(noon.minusMinutes(5), noon))
        assertEquals(TimeAgo.Hours(1), timeAgo(noon.minusMinutes(60), noon))
        assertEquals(TimeAgo.Hours(11), timeAgo(noon.minusHours(11).minusMinutes(59), noon))
        assertEquals(TimeAgo.Yesterday(noon.minusDays(1)), timeAgo(noon.minusDays(1), noon))
        assertEquals(TimeAgo.OnDate(noon.minusDays(3)), timeAgo(noon.minusDays(3), noon))
        assertNull(timeAgo(null, noon))
    }

    @Test
    fun `just after midnight, minutes ago are still minutes`() {
        assertEquals(TimeAgo.Minutes(40), timeAgo(now.minusMinutes(40), now))
        assertEquals(TimeAgo.Yesterday(now.minusHours(2)), timeAgo(now.minusHours(2), now))
    }

    @Test
    fun `an unread count belongs to the organization it was read in`() = runTest {
        val selected = SelectedOrganization().apply { select(5) }
        val unread = UnreadNotifications(selected)
        assertNull(unread.count.first())

        unread.set(4)
        unread.markedRead(1)
        assertEquals(3L, unread.count.first())
        unread.markedRead(10)
        assertEquals(0L, unread.count.first())

        selected.select(6)
        assertNull(unread.count.first())
        // Nothing known here to take from.
        unread.markedRead(1)
        assertNull(unread.count.first())
    }
}
