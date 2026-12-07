package org.onekash.kashcal.ui.screens

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.persistentListOf
import kotlinx.collections.immutable.persistentMapOf
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.onekash.kashcal.data.db.entity.Calendar
import org.onekash.kashcal.data.db.entity.Event
import org.onekash.kashcal.data.db.entity.Occurrence
import org.onekash.kashcal.domain.model.DisplayEvent
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZoneOffset
import java.util.Calendar as JavaCalendar

/**
 * Checks the full month view's optional second line: a timed event shows its start time when the
 * setting is on, shows no line when it is off, and an all-day event never shows a time.
 */
@RunWith(RobolectricTestRunner::class)
@Config(manifest = Config.NONE, sdk = [34], qualifiers = "w360dp-h720dp-mdpi")
class MonthFullEventTimesTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    private val cal = Calendar(
        id = 10L,
        accountId = 1L,
        caldavUrl = "https://example.com/cal/",
        displayName = "Cal",
        color = 0xFF2196F3.toInt(),
        isReadOnly = false,
    )

    private fun dayEpoch(dayCode: Int): Long =
        LocalDate.of(dayCode / 10000, dayCode / 100 % 100, dayCode % 100)
            .atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli()

    private fun event(
        isAllDay: Boolean = false,
        startDay: Int = 20260310,
        endDay: Int = 20260310,
        startHour: Int = 9,
        endHour: Int = 10,
    ): DisplayEvent.Room {
        val start = dayEpoch(startDay) + if (isAllDay) 0L else startHour * 3_600_000L
        val end = dayEpoch(endDay) + if (isAllDay) 24 * 3_600_000L else endHour * 3_600_000L
        val event = Event(
            id = 1L,
            uid = "uid-1",
            calendarId = 10L,
            title = "Standup",
            startTs = start,
            endTs = end,
            dtstamp = start,
            isAllDay = isAllDay,
            transp = "OPAQUE",
        )
        val occurrence = Occurrence(
            id = 1L,
            eventId = 1L,
            calendarId = 10L,
            startTs = start,
            endTs = end,
            startDay = startDay,
            endDay = endDay,
        )
        return DisplayEvent.Room(event, occurrence, cal, zone = ZoneOffset.UTC)
    }

    private fun render(
        event: DisplayEvent,
        showTimes: Boolean,
        widthDp: Dp = 360.dp,
        timePattern: String = "HH:mm",
        displayZone: ZoneId = ZoneOffset.UTC,
        year: Int = 2026,
        month0: Int = 2,
    ) {
        // The data layer puts a multi-day event in every day it covers; do the same here.
        val events = if (event.startDay == event.endDay) {
            persistentMapOf<Int, ImmutableList<DisplayEvent>>(event.startDay to persistentListOf(event))
        } else {
            persistentMapOf<Int, ImmutableList<DisplayEvent>>(
                event.startDay to persistentListOf(event),
                event.endDay to persistentListOf(event),
            )
        }
        composeTestRule.setContent {
            MaterialTheme {
                Box(modifier = Modifier.size(widthDp, 600.dp)) {
                    MonthFullPage(
                        year = year,
                        month = month0,
                        selectedDate = 0L,
                        monthEventsMap = events,
                        onDayTap = { _, _ -> },
                        firstDayOfWeek = JavaCalendar.SUNDAY,
                        showWeekNumbers = false,
                        showEventEmojis = false,
                        showMonthEventTimes = showTimes,
                        timePattern = timePattern,
                        displayZone = displayZone,
                        nowMs = 0L,
                        todayDayCode = 0,
                        zoom = 1f,
                        onZoomChange = {},
                    )
                }
            }
        }
        composeTestRule.waitForIdle()
    }

    @Test
    fun `timed event shows a time line when the setting is on`() {
        render(event(), showTimes = true)

        composeTestRule
            .onNodeWithTag("month_event_time", useUnmergedTree = true)
            .assertTextContains("09:00", substring = true)
            .assertTextContains("10:00", substring = true)
    }

    @Test
    fun `narrow cell falls back to the start time without the end`() {
        render(event(), showTimes = true, widthDp = 120.dp, timePattern = "h:mm a")

        val texts = composeTestRule
            .onNodeWithTag("month_event_time", useUnmergedTree = true)
            .fetchSemanticsNode()
            .config[SemanticsProperties.Text]
            .map { it.text }

        assertTrue("expected the start time, got $texts", texts.any { it.contains("9:00") })
        assertFalse("the end time must be omitted, got $texts", texts.any { it.contains("10:00") })
    }

    @Test
    fun `day description includes the time when the setting is on`() {
        render(event(), showTimes = true)

        val description = composeTestRule
            .onNodeWithTag("month_cell_20260310")
            .fetchSemanticsNode()
            .config[SemanticsProperties.ContentDescription]
            .joinToString()

        assertTrue("expected the time in '$description'", description.contains("09:00"))
    }

    @Test
    fun `timed event has no time line when the setting is off`() {
        render(event(), showTimes = false)

        composeTestRule
            .onAllNodesWithTag("month_event_time", useUnmergedTree = true)
            .assertCountEquals(0)
    }

    @Test
    fun `all-day event never shows a time line`() {
        render(event(isAllDay = true), showTimes = true)

        composeTestRule
            .onAllNodesWithTag("month_event_time", useUnmergedTree = true)
            .assertCountEquals(0)
    }

    @Test
    fun `multi-day event puts start and end on the bar's edges`() {
        render(event(startDay = 20260310, endDay = 20260311), showTimes = true)

        composeTestRule
            .onNodeWithTag("month_event_span_start", useUnmergedTree = true)
            .assertTextContains("09:00", substring = true)
        composeTestRule
            .onNodeWithTag("month_event_span_end", useUnmergedTree = true)
            .assertTextContains("10:00", substring = true)
    }

    @Test
    fun `multi-day event with the same clock end still shows both edges`() {
        render(
            event(startDay = 20260310, endDay = 20260311, startHour = 9, endHour = 9),
            showTimes = true,
        )

        composeTestRule
            .onNodeWithTag("month_event_span_start", useUnmergedTree = true)
            .assertTextContains("09:00", substring = true)
        composeTestRule
            .onNodeWithTag("month_event_span_end", useUnmergedTree = true)
            .assertTextContains("09:00", substring = true)
    }

    @Test
    fun `left-flush final segment shows only the end`() {
        render(
            event(startDay = 20260525, endDay = 20260602),
            showTimes = true,
            year = 2026,
            month0 = 5,
        )

        composeTestRule
            .onNodeWithTag("month_event_span_end", useUnmergedTree = true)
            .assertTextContains("10:00", substring = true)
        composeTestRule
            .onAllNodesWithTag("month_event_span_start", useUnmergedTree = true)
            .assertCountEquals(0)
    }

    @Test
    fun `right-flush first segment shows only the start`() {
        render(
            // The end is beyond the visible month, so the June grid only contains the
            // right-flush first segment and no later week can add an end time.
            event(startDay = 20260601, endDay = 20260731),
            showTimes = true,
            year = 2026,
            month0 = 5,
        )

        composeTestRule
            .onNodeWithTag("month_event_span_start", useUnmergedTree = true)
            .assertTextContains("09:00", substring = true)
        composeTestRule
            .onAllNodesWithTag("month_event_span_end", useUnmergedTree = true)
            .assertCountEquals(0)
    }
}
