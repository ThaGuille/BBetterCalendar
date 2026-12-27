package com.example.bbettercalendar.social;

import android.view.View;

import androidx.annotation.Nullable;

import com.example.bbettercalendar.BuildConfig;

/**
 * Single switch for the social blocks (u11). They show with the real social system
 * ({@code BuildConfig.FEATURE_SOCIAL}) or with the mock ({@code FEATURE_SOCIAL_MOCK}); both are true
 * in debug and false in a default release (app/build.gradle).
 *
 * <p>Screens call {@link #applyVisibility(View...)} on the ROOT of each social block (the whole
 * card/row, not its children) so that with the flag off the block is {@link View#GONE} and leaves
 * no gap.
 */
public final class SocialFeature {

    private SocialFeature() { }

    public static boolean isEnabled() {
        return isEnabled(BuildConfig.FEATURE_SOCIAL, BuildConfig.FEATURE_SOCIAL_MOCK);
    }

    /** A release built with {@code -PfeatureSocial=true} has no mock and must still show the blocks. */
    static boolean isEnabled(boolean featureSocial, boolean featureSocialMock) {
        return featureSocial || featureSocialMock;
    }

    /**
     * F1: whether real accounts (age gate, sign-in, profile) are on. Backed by
     * {@code BuildConfig.FEATURE_SOCIAL}: true in debug, false in release. Implies
     * {@link #isEnabled()}.
     */
    public static boolean isAccountEnabled() {
        return BuildConfig.FEATURE_SOCIAL;
    }

    /** VISIBLE when the feature is on, GONE otherwise. Null views are skipped. */
    public static void applyVisibility(@Nullable View... blocks) {
        if (blocks == null) return;
        int visibility = isEnabled() ? View.VISIBLE : View.GONE;
        for (View v : blocks) {
            if (v != null) v.setVisibility(visibility);
        }
    }
}
