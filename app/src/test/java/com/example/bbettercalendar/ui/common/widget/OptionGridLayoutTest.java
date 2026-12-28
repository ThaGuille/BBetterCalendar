package com.example.bbettercalendar.ui.common.widget;

import static org.junit.Assert.assertEquals;

import org.junit.Test;

/** How many columns the option grid takes; the drawing itself is checked on the emulator. */
public class OptionGridLayoutTest {

    private static int columns(int count, int available, int widest, int min, int max) {
        return OptionGridLayout.columnsFor(count, available, widest, 8, min, max);
    }

    @Test
    public void takesTheMostColumnsThatFit() {
        assertEquals(4, columns(4, 344, 80, 1, 4));
        assertEquals(3, columns(3, 344, 109, 1, 4));
    }

    @Test
    public void aLoneOptionInTheLastRowCostsAColumn() {
        // Four options that do not fit in four columns go two by two, not three and one.
        assertEquals(2, columns(4, 344, 90, 1, 4));
        assertEquals(3, columns(5, 344, 90, 1, 3));
    }

    @Test
    public void neverFewerThanTheMinimumEvenIfTheTextIsCut() {
        assertEquals(1, columns(3, 344, 300, 1, 3));
        assertEquals(2, columns(3, 344, 300, 2, 3));
    }
}
