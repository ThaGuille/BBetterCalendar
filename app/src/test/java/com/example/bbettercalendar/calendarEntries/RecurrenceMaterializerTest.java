package com.example.bbettercalendar.calendarEntries;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;

import com.example.bbettercalendar.notifications.event.EventReminderScheduler;
import com.example.bbettercalendar.popups.RepetitionOptions;
import com.example.bbettercalendar.projects.TaskStartAlarm;

import org.junit.Test;

import java.util.ArrayList;
import java.util.Calendar;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * JVM unit tests for {@link RecurrenceMaterializer#occurrenceStarts(int, long, int, int, long, long)}
 * — the pure occurrence-date math of the tasks-recurrence spec: daily interval, weekly weekday
 * bitmask, and the idempotent-top-up invariant (consecutive windows never overlap). No Android
 * runtime needed; only {@link Calendar} is used.
 */
public class RecurrenceMaterializerTest {

    private static final long DAY = 24L * 60 * 60 * 1000;

    /** Anchor at a fixed, timezone-stable instant with a non-midnight time-of-day. */
    private static long anchorAt(int year, int month0, int day, int hour, int minute) {
        Calendar c = Calendar.getInstance();
        c.clear();
        c.set(year, month0, day, hour, minute, 0);
        return c.getTimeInMillis();
    }

    private static int dayOfMonth(long millis) {
        Calendar c = Calendar.getInstance();
        c.setTimeInMillis(millis);
        return c.get(Calendar.DAY_OF_MONTH);
    }

    private static int weekdayBit(long millis) {
        Calendar c = Calendar.getInstance();
        c.setTimeInMillis(millis);
        // SUNDAY=1..SATURDAY=7 -> lunes=0..domingo=6, mismo mapeo que RepetitionSpec.weekdayBit.
        return (c.get(Calendar.DAY_OF_WEEK) + 5) % 7;
    }

    // ---------------------------------------------------------------- daily interval math

    @Test
    public void daily_everyDay_producesConsecutiveDays() {
        long anchor = anchorAt(2026, Calendar.JULY, 11, 9, 30);
        long until = anchor + 5 * DAY; // horizon 5 days out, inclusive

        List<Long> starts = RecurrenceMaterializer.occurrenceStarts(
                RepetitionOptions.DAILY, anchor, /*interval*/ 1, /*mask*/ 0,
                /*afterExclusive*/ anchor - 1, until);

        // anchor .. anchor+5*DAY inclusive = 6 occurrences, one per day, preserving time-of-day.
        assertEquals(6, starts.size());
        for (int i = 0; i < starts.size(); i++) {
            assertEquals(anchor + i * DAY, (long) starts.get(i));
        }
    }

    @Test
    public void daily_everyThreeDays_respectsInterval() {
        long anchor = anchorAt(2026, Calendar.JULY, 11, 8, 0);
        long until = anchor + 10 * DAY;

        List<Long> starts = RecurrenceMaterializer.occurrenceStarts(
                RepetitionOptions.DAILY, anchor, /*interval*/ 3, /*mask*/ 0,
                anchor - 1, until);

        // day 0, 3, 6, 9 fall within [0,10]. day 12 is past the horizon.
        assertEquals(4, starts.size());
        assertEquals(anchor + 0 * DAY, (long) starts.get(0));
        assertEquals(anchor + 3 * DAY, (long) starts.get(1));
        assertEquals(anchor + 6 * DAY, (long) starts.get(2));
        assertEquals(anchor + 9 * DAY, (long) starts.get(3));
    }

    @Test
    public void daily_intervalZero_treatedAsOne() {
        long anchor = anchorAt(2026, Calendar.JULY, 11, 8, 0);
        long until = anchor + 3 * DAY;

        // interval 0 would be an infinite loop if not clamped; occurrenceStarts uses max(1, interval).
        List<Long> starts = RecurrenceMaterializer.occurrenceStarts(
                RepetitionOptions.DAILY, anchor, /*interval*/ 0, /*mask*/ 0,
                anchor - 1, until);

        assertEquals(4, starts.size());
    }

    @Test
    public void afterExclusiveIsStrict_anchorAtBoundaryExcluded() {
        long anchor = anchorAt(2026, Calendar.JULY, 11, 8, 0);
        long until = anchor + 3 * DAY;

        // afterExclusive == anchor: the anchor day itself must be excluded (strict >).
        List<Long> starts = RecurrenceMaterializer.occurrenceStarts(
                RepetitionOptions.DAILY, anchor, 1, 0, /*afterExclusive*/ anchor, until);

        assertEquals(3, starts.size());
        assertEquals(anchor + 1 * DAY, (long) starts.get(0));
    }

    // ---------------------------------------------------------------- weekly bitmask

    @Test
    public void weekly_monWedFri_onlyEmitsSelectedWeekdays() {
        // Anchor Monday 2026-07-13. Mask = Mon|Wed|Fri (bits 0,2,4).
        long anchor = anchorAt(2026, Calendar.JULY, 13, 7, 0);
        assertEquals("anchor must be Monday", 0, weekdayBit(anchor));
        int mask = (1 << 0) | (1 << 2) | (1 << 4);
        long until = anchor + 14 * DAY; // two full weeks

        List<Long> starts = RecurrenceMaterializer.occurrenceStarts(
                RepetitionOptions.WEEKLY, anchor, /*interval*/ 1, mask,
                anchor - 1, until);

        // Every emitted day must be Mon/Wed/Fri, and no other weekday appears.
        Set<Integer> allowed = new HashSet<>();
        allowed.add(0);
        allowed.add(2);
        allowed.add(4);
        for (long m : starts) {
            assertTrue("emitted a non-selected weekday", allowed.contains(weekdayBit(m)));
        }
        // 2 weeks + boundary day 14 (also a Monday) -> Mon,Wed,Fri x2 + trailing Mon = 7.
        assertEquals(7, starts.size());
    }

    @Test
    public void weekly_emptyMask_fallsBackToAnchorWeekday() {
        // Anchor Wednesday 2026-07-15, no days marked -> weekly on the anchor's own weekday.
        long anchor = anchorAt(2026, Calendar.JULY, 15, 7, 0);
        int anchorBit = weekdayBit(anchor);
        long until = anchor + 21 * DAY;

        List<Long> starts = RecurrenceMaterializer.occurrenceStarts(
                RepetitionOptions.WEEKLY, anchor, 1, /*mask*/ 0, anchor - 1, until);

        for (long m : starts) {
            assertEquals("empty mask must stick to anchor weekday", anchorBit, weekdayBit(m));
        }
        // anchor, +7, +14, +21 -> 4 occurrences.
        assertEquals(4, starts.size());
    }

    // ---------------------------------------------------------------- monthly (day-of-month clamp)

    @Test
    public void monthly_endOfMonthAnchor_reDerivesDayAndDoesNotDrift() {
        // Anchor Jan 31 2026 (2026 is not a leap year -> Feb has 28 days). A naive add(MONTH,1)
        // would clamp to Feb 28 and stick there (28 Mar, 28 Apr...). Correct behavior: clamp only
        // for short months, then snap back to 31.
        long anchor = anchorAt(2026, Calendar.JANUARY, 31, 9, 0);
        long until = anchorAt(2026, Calendar.AUGUST, 1, 0, 0);

        List<Long> starts = RecurrenceMaterializer.occurrenceStarts(
                RepetitionOptions.MONTHLY, anchor, /*interval*/ 1, /*mask*/ 0,
                anchor - 1, until);

        int[] expectedDays = {31, 28, 31, 30, 31, 30, 31}; // Jan..Jul 2026
        assertEquals(expectedDays.length, starts.size());
        for (int i = 0; i < expectedDays.length; i++) {
            assertEquals("month " + i + " day-of-month drifted",
                    expectedDays[i], dayOfMonth(starts.get(i)));
        }
    }

    // ---------------------------------------------------------------- idempotent top-up

    @Test
    public void topUp_consecutiveWindowsAreDisjointAndCoverFullRange_daily() {
        long anchor = anchorAt(2026, Calendar.JULY, 11, 9, 0);
        long fullHorizon = anchor + 30 * DAY;
        long firstWatermark = anchor + 10 * DAY; // first run only materialized 10 days out

        // Run 1: (anchor-1, firstWatermark]
        List<Long> first = RecurrenceMaterializer.occurrenceStarts(
                RepetitionOptions.DAILY, anchor, 2, 0, anchor - 1, firstWatermark);
        // Run 2 (top-up): afterExclusive advances to the previous watermark.
        List<Long> second = RecurrenceMaterializer.occurrenceStarts(
                RepetitionOptions.DAILY, anchor, 2, 0, firstWatermark, fullHorizon);
        // A single full-window run for comparison.
        List<Long> whole = RecurrenceMaterializer.occurrenceStarts(
                RepetitionOptions.DAILY, anchor, 2, 0, anchor - 1, fullHorizon);

        // Disjoint: no instant appears in both windows (idempotent top-up = no duplicate rows).
        Set<Long> firstSet = new HashSet<>(first);
        for (long m : second) {
            assertFalse("top-up re-emitted an already-materialized occurrence", firstSet.contains(m));
        }
        // Complete: the two windows union exactly to the single full-range computation.
        List<Long> union = new ArrayList<>(first);
        union.addAll(second);
        assertEquals(whole, union);
    }

    @Test
    public void topUp_atOrPastWatermark_emitsNothing() {
        long anchor = anchorAt(2026, Calendar.JULY, 11, 9, 0);
        long watermark = anchor + 30 * DAY;

        // Re-running with afterExclusive == untilInclusive == watermark yields no new occurrences.
        List<Long> starts = RecurrenceMaterializer.occurrenceStarts(
                RepetitionOptions.DAILY, anchor, 1, 0, watermark, watermark);

        assertTrue(starts.isEmpty());
    }

    @Test
    public void nonPositiveAnchor_yieldsNoOccurrences() {
        List<Long> starts = RecurrenceMaterializer.occurrenceStarts(
                RepetitionOptions.DAILY, /*anchor*/ 0L, 1, 0, -1, DAY * 10);
        assertTrue(starts.isEmpty());
    }

    // ---------------------------------------------------------------- project series (rediseno-proyectos 3.8)

    private static final int PROJECT = 7;

    private static CalendarEntry projectTemplate(int projectId, long anchor) {
        Calendar start = Calendar.getInstance();
        start.setTimeInMillis(anchor);
        boolean[] flags = new boolean[8];
        flags[2] = true; // 15 min antes
        flags[7] = true; // A la hora (aviso de empezar)
        return new CalendarEntry.EventBuilder()
                .setEventType(2)
                .setEventTitle("Regar el huerto")
                .setEventProjectId(projectId)
                .setSectionId(4)
                .setPriority(CalendarEntry.PRIORITY_HIGH)
                .setTagId(6)
                .setBlockOnFocus(true)
                .setEventDuration(30 * 60_000)
                .setEventTargetMinutes(30)
                .setEventNotifications(flags)
                .setEventStartDayAndHour(start)
                .setEventRepetition(RepetitionOptions.DAILY)
                .setEventRepetitionInterval(1)
                .setEventIsTemplate(true)
                .build();
    }

    private static long threeHoursAgo() {
        return System.currentTimeMillis() - 3 * 60 * 60 * 1000L;
    }

    @Test
    public void archivedProjectTemplate_getsNoOccurrences() {
        InMemoryEntries table = new InMemoryEntries();
        table.statusOf = id -> com.example.bbettercalendar.projects.Project.STATUS_ARCHIVED;
        EventReminderScheduler reminders = mock(EventReminderScheduler.class);
        int templateId = table.put(projectTemplate(PROJECT, threeHoursAgo()));

        new RecurrenceMaterializer(table.dao, reminders, mock(TaskStartAlarm.class)).materializeAll();

        assertTrue(table.occurrencesOf(templateId).isEmpty());
        verify(reminders, never()).scheduleFor(any());
    }

    @Test
    public void completedProjectTemplate_getsNoOccurrences() {
        InMemoryEntries table = new InMemoryEntries();
        table.statusOf = id -> com.example.bbettercalendar.projects.Project.STATUS_COMPLETED;
        int templateId = table.put(projectTemplate(PROJECT, threeHoursAgo()));

        new RecurrenceMaterializer(table.dao, mock(EventReminderScheduler.class), mock(TaskStartAlarm.class))
                .materializeTemplate(templateId);

        assertTrue(table.occurrencesOf(templateId).isEmpty());
    }

    @Test
    public void unarchivedProjectTemplate_resumesItsOccurrences() {
        InMemoryEntries table = new InMemoryEntries();
        int[] status = {com.example.bbettercalendar.projects.Project.STATUS_ARCHIVED};
        table.statusOf = id -> status[0];
        long anchor = threeHoursAgo();
        int templateId = table.put(projectTemplate(PROJECT, anchor));
        RecurrenceMaterializer materializer = new RecurrenceMaterializer(table.dao,
                mock(EventReminderScheduler.class), mock(TaskStartAlarm.class));

        materializer.materializeAll();
        assertTrue("archived: nothing yet", table.occurrencesOf(templateId).isEmpty());

        status[0] = com.example.bbettercalendar.projects.Project.STATUS_ACTIVE;
        materializer.materializeAll();

        List<CalendarEntry> occurrences = table.occurrencesOf(templateId);
        // Daily from the anchor to the 35-day horizon.
        assertTrue("got " + occurrences.size(), occurrences.size() >= RecurrenceMaterializer.HORIZON_DAYS);
        assertEquals(anchor, occurrences.get(0).getStartMillis());
        assertEquals(anchor + DAY, occurrences.get(1).getStartMillis(), 60 * 60 * 1000L);
    }

    /** Benchmark: escrituras en calendarEntry de un segundo arranque el mismo día, con 10 series. */
    @Test
    public void secondStartOfTheDay_writesNothing_andTheNextDayAddsOneOccurrencePerSeries() {
        InMemoryEntries table = new InMemoryEntries();
        List<Integer> ids = new ArrayList<>();
        for (int i = 0; i < 10; i++) ids.add(table.put(projectTemplate(0, threeHoursAgo())));
        RecurrenceMaterializer materializer = new RecurrenceMaterializer(table.dao,
                mock(EventReminderScheduler.class), mock(TaskStartAlarm.class));
        materializer.materializeAll();
        int filled = table.occurrencesOf(ids.get(0)).size();

        org.mockito.Mockito.clearInvocations(table.dao);
        materializer.materializeAll();
        long updates = org.mockito.Mockito.mockingDetails(table.dao).getInvocations().stream()
                .filter(c -> c.getMethod().getName().equals("update")
                        || c.getMethod().getName().equals("insert")).count();
        System.out.println("BENCH series-recurrentes: escrituras en calendarEntry por arranque con 10 series "
                + "10 -> " + updates);
        assertEquals(0, updates);

        // Un día después (marca de agua un día atrás) la ventana vuelve a avanzar.
        for (int id : ids) {
            CalendarEntry t = table.rows.get(id);
            t.setMaterializedUntilMillis(t.getMaterializedUntilMillis() - DAY);
            table.occurrencesOf(id).stream()
                    .filter(o -> o.getStartMillis() > t.getMaterializedUntilMillis())
                    .forEach(o -> table.rows.remove(o.getId()));
        }
        materializer.materializeAll();
        assertEquals(filled, table.occurrencesOf(ids.get(0)).size());
    }

    @Test
    public void projectOccurrence_copiesTheProjectAndTaskFields_andGetsItsAlarms() {
        InMemoryEntries table = new InMemoryEntries();
        table.statusOf = id -> com.example.bbettercalendar.projects.Project.STATUS_ACTIVE;
        EventReminderScheduler reminders = mock(EventReminderScheduler.class);
        TaskStartAlarm startAlarm = mock(TaskStartAlarm.class);
        int templateId = table.put(projectTemplate(PROJECT, threeHoursAgo()));

        new RecurrenceMaterializer(table.dao, reminders, startAlarm).materializeTemplate(templateId);

        CalendarEntry first = table.occurrencesOf(templateId).get(0);
        assertFalse(first.isTemplate());
        assertEquals(templateId, first.getTemplateId());
        assertEquals(PROJECT, first.getProjectId());
        assertEquals(4, first.getSectionId());
        assertEquals(CalendarEntry.PRIORITY_HIGH, first.getPriority());
        assertEquals(6, first.getTagId());
        assertTrue(first.isBlockOnFocus());
        assertEquals(30, first.getTargetMinutes());
        assertEquals(30 * 60_000, first.getDuration());
        assertTrue(first.getNotifications()[2]);
        assertTrue(first.getNotifications()[7]);
        assertFalse(first.isDone());
        verify(reminders).scheduleFor(first);
        verify(startAlarm).schedule(first);
    }

    @Test
    public void calendarTemplateWithoutProject_stillMaterializes_withoutStartAlarm() {
        InMemoryEntries table = new InMemoryEntries();
        TaskStartAlarm startAlarm = mock(TaskStartAlarm.class);
        CalendarEntry template = projectTemplate(0, threeHoursAgo());
        template.setNotifications(new boolean[8]);
        int templateId = table.put(template);

        new RecurrenceMaterializer(table.dao, mock(EventReminderScheduler.class), startAlarm).materializeAll();

        assertFalse(table.occurrencesOf(templateId).isEmpty());
        verify(startAlarm, never()).schedule(any());
    }

    @Test
    public void looseSeriesAtTime_armsTheStartAlarmOfEveryOccurrence() {
        InMemoryEntries table = new InMemoryEntries();
        TaskStartAlarm startAlarm = mock(TaskStartAlarm.class);
        int templateId = table.put(projectTemplate(0, threeHoursAgo())); // con «A la hora»

        new RecurrenceMaterializer(table.dao, mock(EventReminderScheduler.class), startAlarm).materializeAll();

        int occurrences = table.occurrencesOf(templateId).size();
        assertTrue(occurrences > 1);
        verify(startAlarm, times(occurrences)).schedule(any());
    }

    @Test
    public void oldOccurrenceWithoutProject_inheritsItFromItsTemplate() {
        InMemoryEntries table = new InMemoryEntries();
        table.statusOf = id -> com.example.bbettercalendar.projects.Project.STATUS_ARCHIVED;
        CalendarEntry template = projectTemplate(PROJECT, threeHoursAgo());
        int templateId = table.put(template);
        CalendarEntry legacy = RecurrenceMaterializer.buildOccurrence(template, threeHoursAgo());
        legacy.setProjectId(0); // as materialized before occurrences carried projectId
        int legacyId = table.put(legacy);

        new RecurrenceMaterializer(table.dao, mock(EventReminderScheduler.class), mock(TaskStartAlarm.class))
                .materializeAll();

        assertEquals(PROJECT, table.rows.get(legacyId).getProjectId());
        assertEquals(templateId, table.rows.get(legacyId).getTemplateId());
    }
}
