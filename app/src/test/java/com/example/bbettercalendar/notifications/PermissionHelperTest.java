package com.example.bbettercalendar.notifications;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

public class PermissionHelperTest {

    @Test
    public void slowAnswerWithoutDialogStillCounts() {
        // Medido en el emulador: 1154 ms desde que se pide hasta que Android contesta solo.
        assertTrue(PermissionHelper.refusedWithoutDialog(false, false, false, 1154L));
    }

    @Test
    public void firstRefusalInTheDialogDoesNotCount() {
        assertFalse(PermissionHelper.refusedWithoutDialog(false, false, true, 800L));
    }

    @Test
    public void secondRefusalInTheDialogDoesNotCount() {
        assertFalse(PermissionHelper.refusedWithoutDialog(false, true, false, 800L));
    }

    @Test
    public void firstDialogClosedWithBackDoesNotCount() {
        assertFalse(PermissionHelper.refusedWithoutDialog(false, false, false, 4000L));
    }

    @Test
    public void firstDialogClosedQuicklyButNotInstantlyDoesNotCount() {
        assertFalse(PermissionHelper.refusedWithoutDialog(false, false, false, 1500L));
        assertFalse(PermissionHelper.refusedWithoutDialog(false, false, false, 2000L));
    }

    @Test
    public void grantedNeverCounts() {
        assertFalse(PermissionHelper.refusedWithoutDialog(true, false, false, 100L));
    }
}
