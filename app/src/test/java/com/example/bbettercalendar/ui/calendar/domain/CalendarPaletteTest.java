package com.example.bbettercalendar.ui.calendar.domain;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import org.junit.Test;
import org.junit.runner.RunWith;
import org.junit.runners.Parameterized;
import org.w3c.dom.Document;
import org.w3c.dom.Element;
import org.w3c.dom.NodeList;

import java.io.File;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;

import javax.xml.parsers.DocumentBuilderFactory;

/**
 * Reads the real palette.xml and colors.xml of each mode (values/ = night, values-notnight/ = day), resolves
 * the calendar aliases and checks the colour system: item types share one neutral mark, only the deadline has a
 * colour of its own, the focus layer grows in three opaque steps, today and selected use different colours, and
 * the day number stays WCAG AA readable on every tint.
 */
@RunWith(Parameterized.class)
public class CalendarPaletteTest {

    private static final double WCAG_AA_TEXT = 4.5;
    private static final String[] FOCUS = {"bb_cal_focus_1", "bb_cal_focus_2", "bb_cal_focus_3"};

    @Parameterized.Parameters(name = "{0}")
    public static String[] modes() {
        return new String[]{"values", "values-notnight"};
    }

    private final Map<String, String> colors = new HashMap<>();

    public CalendarPaletteTest(String mode) throws Exception {
        File res = valuesDir().getParentFile();
        read(new File(res, "values/palette.xml"));
        read(new File(res, mode + "/colors.xml"));
    }

    @Test
    public void itemTypesShareOneNeutralMarkAndOnlyTheDeadlineHasItsOwnColour() {
        for (String gone : new String[]{"calendar_item_task", "calendar_item_event", "calendar_item_reminder"}) {
            assertNull(gone + " must not come back: the item type is not encoded in colour", colors.get(gone));
        }
        assertTrue("default mark is a neutral: saturation " + saturation(rgb("calendar_item_default")),
                saturation(rgb("calendar_item_default")) < 0.25);
        assertTrue("deadline is a real colour: saturation " + saturation(rgb("calendar_item_deadline")),
                saturation(rgb("calendar_item_deadline")) > 0.4);
        // A mark must stay visible on the cell, with and without the light wash. Over the two strong ones it takes
        // the colour of the text there (MonthDayBinder.markOver).
        for (String mark : new String[]{"calendar_item_default", "calendar_item_deadline"}) {
            assertTrue(mark + " on the surface", contrast(rgb(mark), rgb("bb_surface")) >= 3.0);
            assertTrue(mark + " on the light wash", contrast(rgb(mark), rgb("bb_cal_focus_1")) >= 3.0);
        }
    }

    @Test
    public void focusLayerIsOpaqueAndGrowsInThreeVisibleSteps() {
        int surface = rgb("bb_surface");
        int previous = surface;
        for (String name : FOCUS) {
            int tint = rgb(name); // hex() inside checks that it is opaque
            assertTrue(name + " differs from the step before: " + labDistance(tint, previous),
                    labDistance(tint, previous) >= 8);
            assertTrue(name + " is further from the surface than the step before",
                    labDistance(tint, surface) > labDistance(previous, surface));
            previous = tint;
        }
    }

    @Test
    public void todayMarkAndSelectionMarkUseDifferentColours() {
        int today = rgb("bb_cal_today_fill");
        int selected = rgb("bb_cal_selected_outline");
        assertTrue("not just a different hex: " + labDistance(today, selected), labDistance(today, selected) >= 20);
        assertTrue("selection outline on the surface", contrast(selected, rgb("bb_surface")) >= 3.0);
        assertTrue("today circle on the surface", contrast(today, rgb("bb_surface")) >= 3.0);
    }

    @Test
    public void dayNumberIsWcagAaOnEveryTintAndOnTheTodayCircle() {
        assertReadable("bb_on_surface", "bb_surface");
        assertReadable("bb_on_surface", "bb_cal_focus_1");
        assertReadable("bb_on_surface", "bb_cal_focus_2");
        assertReadable("bb_cal_on_focus_3", "bb_cal_focus_3");
        assertReadable("bb_cal_on_today", "bb_cal_today_fill");
        // A day of another month is not a control: 3:1 is enough to read it and to see that it is apart.
        assertTrue("outside day", contrast(rgb("bb_cal_outside"), rgb("bb_surface")) >= 3.0);
    }

    private void assertReadable(String text, String background) {
        double ratio = contrast(rgb(text), rgb(background));
        assertTrue(text + " on " + background + " = " + ratio, ratio >= WCAG_AA_TEXT);
    }

    // ---------------------------------------------------------------- helpers

    private static File valuesDir() {
        String[] candidates = {"src/main/res/values", "app/src/main/res/values"};
        for (String c : candidates) {
            File f = new File(c);
            if (new File(f, "colors.xml").isFile()) return f;
        }
        throw new AssertionError("values/colors.xml not found from " + new File(".").getAbsolutePath());
    }

    private void read(File file) throws Exception {
        Document doc = DocumentBuilderFactory.newInstance().newDocumentBuilder().parse(file);
        NodeList nodes = doc.getElementsByTagName("color");
        for (int i = 0; i < nodes.getLength(); i++) {
            Element e = (Element) nodes.item(i);
            colors.put(e.getAttribute("name"), e.getTextContent().trim());
        }
    }

    /** Resolves @color/ aliases down to 0xAARRGGBB. */
    private long argb(String name) {
        String value = colors.get(name);
        assertNotNull("colour not defined: " + name, value);
        int guard = 0;
        while (value.startsWith("@color/")) {
            String next = value.substring("@color/".length());
            value = colors.get(next);
            assertNotNull("alias target not defined: " + next, value);
            assertTrue("alias loop at " + name, ++guard < 10);
        }
        String digits = value.substring(1);
        if (digits.length() == 6) digits = "FF" + digits;
        assertEquals(name + " = " + value, 8, digits.length());
        return Long.parseLong(digits, 16);
    }

    /** "#RRGGBB" of an opaque colour. */
    private String hex(String name) {
        long argb = argb(name);
        assertEquals(name + " must be opaque", 0xFF, (int) (argb >>> 24));
        return String.format(Locale.ROOT, "#%06X", argb & 0xFFFFFF);
    }

    private int rgb(String name) {
        return Integer.parseInt(hex(name).substring(1), 16);
    }

    /** HSV saturation, 0..1. */
    static double saturation(int rgb) {
        double r = ((rgb >> 16) & 0xFF) / 255.0;
        double g = ((rgb >> 8) & 0xFF) / 255.0;
        double b = (rgb & 0xFF) / 255.0;
        double max = Math.max(r, Math.max(g, b));
        double min = Math.min(r, Math.min(g, b));
        return max == 0 ? 0 : (max - min) / max;
    }

    private static double channel(int c) {
        double v = c / 255.0;
        return v <= 0.04045 ? v / 12.92 : Math.pow((v + 0.055) / 1.055, 2.4);
    }

    static double luminance(int rgb) {
        return 0.2126 * channel((rgb >> 16) & 0xFF)
                + 0.7152 * channel((rgb >> 8) & 0xFF)
                + 0.0722 * channel(rgb & 0xFF);
    }

    private static double contrast(int a, int b) {
        return contrastOf(luminance(a), luminance(b));
    }

    private static double contrastOf(double la, double lb) {
        double hi = Math.max(la, lb);
        double lo = Math.min(la, lb);
        return (hi + 0.05) / (lo + 0.05);
    }

    /** Distance in CIE Lab: about 2 is the smallest difference the eye sees side by side. */
    private static double labDistance(int a, int b) {
        double[] p = lab(a);
        double[] q = lab(b);
        return Math.sqrt(Math.pow(p[0] - q[0], 2) + Math.pow(p[1] - q[1], 2) + Math.pow(p[2] - q[2], 2));
    }

    private static double[] lab(int rgb) {
        double r = channel((rgb >> 16) & 0xFF);
        double g = channel((rgb >> 8) & 0xFF);
        double b = channel(rgb & 0xFF);
        double x = curve((0.4124 * r + 0.3576 * g + 0.1805 * b) / 0.95047);
        double y = curve(0.2126 * r + 0.7152 * g + 0.0722 * b);
        double z = curve((0.0193 * r + 0.1192 * g + 0.9505 * b) / 1.08883);
        return new double[]{116 * y - 16, 500 * (x - y), 200 * (y - z)};
    }

    private static double curve(double t) {
        return t > 0.008856 ? Math.cbrt(t) : 7.787 * t + 16.0 / 116;
    }

    @Test
    public void saturationOfGreyAndRed() {
        assertEquals(0.0, saturation(0x808080), 0.001);
        assertEquals(1.0, saturation(0xFF0000), 0.001);
    }
}
