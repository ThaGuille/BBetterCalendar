package com.example.bbettercalendar.social;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

public class SocialFeatureTest {

    @Test
    public void releaseWithRealSocial_showsTheBlocksWithoutTheMock() {
        assertTrue(SocialFeature.isEnabled(true, false));
    }

    @Test
    public void mockAlone_showsTheBlocks() {
        assertTrue(SocialFeature.isEnabled(false, true));
    }

    @Test
    public void defaultRelease_hidesTheBlocks() {
        assertFalse(SocialFeature.isEnabled(false, false));
    }
}
