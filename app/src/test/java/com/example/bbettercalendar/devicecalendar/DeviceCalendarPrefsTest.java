package com.example.bbettercalendar.devicecalendar;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.util.Arrays;
import java.util.Collections;
import java.util.HashSet;
import java.util.Set;

public class DeviceCalendarPrefsTest {

    private static Set<Long> ids(Long... v) {
        return new HashSet<>(Arrays.asList(v));
    }

    @Test
    public void defaultsAreEmptyAndInviteNotDismissed() {
        DeviceCalendarPrefs p = new DeviceCalendarPrefs(new MemoryPrefs());
        assertEquals(Collections.emptySet(), p.getVisibleCalendarIds());
        assertEquals(Collections.emptySet(), p.getKnownCalendarIds());
        assertFalse(p.isInviteDismissed());
    }

    @Test
    public void usesTheAgreedFileAndKeys() {
        assertEquals("bb_device_calendar_prefs", DeviceCalendarPrefs.FILE);
        MemoryPrefs raw = new MemoryPrefs();
        DeviceCalendarPrefs p = new DeviceCalendarPrefs(raw);
        p.syncCalendars(ids(7L));
        p.setInviteDismissed(true);
        assertEquals(new HashSet<>(Arrays.asList("7")), raw.getStringSet("visible_calendar_ids", null));
        assertEquals(new HashSet<>(Arrays.asList("7")), raw.getStringSet("known_calendar_ids", null));
        assertTrue(raw.getBoolean("invite_dismissed", false));
    }

    @Test
    public void valuesSurviveANewInstanceOverTheSamePreferences() {
        MemoryPrefs raw = new MemoryPrefs();
        DeviceCalendarPrefs a = new DeviceCalendarPrefs(raw);
        a.syncCalendars(ids(1L, 2L));
        a.setVisibleCalendarIds(ids(2L));
        a.setInviteDismissed(true);
        DeviceCalendarPrefs b = new DeviceCalendarPrefs(raw);
        assertEquals(ids(2L), b.getVisibleCalendarIds());
        assertEquals(ids(1L, 2L), b.getKnownCalendarIds());
        assertTrue(b.isInviteDismissed());
    }

    @Test
    public void firstSyncMarksEveryCalendarVisible() {
        DeviceCalendarPrefs p = new DeviceCalendarPrefs(new MemoryPrefs());
        p.syncCalendars(ids(1L, 2L, 3L));
        assertEquals(ids(1L, 2L, 3L), p.getVisibleCalendarIds());
        assertEquals(ids(1L, 2L, 3L), p.getKnownCalendarIds());
    }

    @Test
    public void untickedCalendarStaysUntickedOnLaterSyncs() {
        DeviceCalendarPrefs p = new DeviceCalendarPrefs(new MemoryPrefs());
        p.syncCalendars(ids(1L, 2L));
        p.setVisibleCalendarIds(ids(1L));
        p.syncCalendars(ids(1L, 2L));
        assertEquals(ids(1L), p.getVisibleCalendarIds());
    }

    @Test
    public void newCalendarIsMarkedVisibleAutomatically() {
        DeviceCalendarPrefs p = new DeviceCalendarPrefs(new MemoryPrefs());
        p.syncCalendars(ids(1L, 2L));
        p.setVisibleCalendarIds(ids(1L));
        p.syncCalendars(ids(1L, 2L, 9L));
        assertEquals(ids(1L, 9L), p.getVisibleCalendarIds());
        assertEquals(ids(1L, 2L, 9L), p.getKnownCalendarIds());
    }

    @Test
    public void vanishedCalendarIsDroppedFromBothSets() {
        DeviceCalendarPrefs p = new DeviceCalendarPrefs(new MemoryPrefs());
        p.syncCalendars(ids(1L, 2L));
        p.syncCalendars(ids(1L));
        assertEquals(ids(1L), p.getVisibleCalendarIds());
        assertEquals(ids(1L), p.getKnownCalendarIds());
    }
}
