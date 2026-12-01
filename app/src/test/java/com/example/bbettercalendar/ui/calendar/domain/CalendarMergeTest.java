package com.example.bbettercalendar.ui.calendar.domain;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertSame;

import org.junit.Test;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;

public class CalendarMergeTest {

    private static CalendarItem item(int id, long start, CalendarItem.Type type) {
        return new CalendarItem(id, "i" + id, "", start, start + 60000L, 0, type);
    }

    @Test
    public void ordersByStartAndKeepsSourceOrderOnTies() {
        CalendarItem e1 = item(1, 200, CalendarItem.Type.EVENT);
        CalendarItem e2 = item(2, 100, CalendarItem.Type.TASK);
        CalendarItem d1 = item(-1, 100, CalendarItem.Type.DEADLINE);
        CalendarItem p1 = item(0, 100, CalendarItem.Type.EVENT);
        CalendarItem p2 = item(0, 50, CalendarItem.Type.EVENT);
        List<CalendarItem> out = CalendarMerge.merge(Arrays.asList(e1, e2),
                Collections.singletonList(d1), Arrays.asList(p1, p2));
        // written by hand: 50 phone; at 100 entry, deadline, phone; then 200 entry
        assertEquals(5, out.size());
        assertSame(p2, out.get(0));
        assertSame(e2, out.get(1));
        assertSame(d1, out.get(2));
        assertSame(p1, out.get(3));
        assertSame(e1, out.get(4));
    }

    @Test
    public void withoutPhoneItemsEqualsTheOldRule() {
        CalendarItem e1 = item(1, 300, CalendarItem.Type.EVENT);
        CalendarItem e2 = item(2, 100, CalendarItem.Type.EVENT);
        CalendarItem d1 = item(-1, 100, CalendarItem.Type.DEADLINE);
        CalendarItem d2 = item(-2, 200, CalendarItem.Type.DEADLINE);
        List<CalendarItem> expected = Arrays.asList(e2, d1, d2, e1);
        assertEquals(expected, CalendarMerge.merge(Arrays.asList(e1, e2), Arrays.asList(d1, d2), null));
        assertEquals(expected, CalendarMerge.merge(Arrays.asList(e1, e2), Arrays.asList(d1, d2),
                new ArrayList<CalendarItem>()));
    }

    @Test
    public void nullListsCountAsEmpty() {
        assertEquals(0, CalendarMerge.merge(null, null, null).size());
        CalendarItem p = item(0, 5, CalendarItem.Type.EVENT);
        assertEquals(Collections.singletonList(p),
                CalendarMerge.merge(null, null, Collections.singletonList(p)));
    }
}
