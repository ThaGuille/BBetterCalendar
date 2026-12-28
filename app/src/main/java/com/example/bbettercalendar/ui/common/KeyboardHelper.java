package com.example.bbettercalendar.ui.common;

import android.view.View;
import android.view.ViewTreeObserver;
import android.view.Window;
import android.widget.EditText;

import androidx.annotation.NonNull;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowCompat;
import androidx.core.view.WindowInsetsCompat;

/** Keyboard of the dialogs whose only job is to write something. */
public final class KeyboardHelper {

    private KeyboardHelper() {}

    /**
     * Focuses {@code field} and brings the keyboard up as soon as {@code window} (a dialog about to show) has the
     * focus. SOFT_INPUT_STATE_VISIBLE alone is ignored in a dialog that opens over a window without focus on a
     * text field, and asking before the window has the focus (from onShow, for example) does nothing.
     */
    public static void showWhenFocused(@NonNull Window window, @NonNull EditText field) {
        field.requestFocus();
        View root = window.getDecorView();
        if (root.hasWindowFocus()) {
            show(window, field);
            return;
        }
        root.getViewTreeObserver().addOnWindowFocusChangeListener(new ViewTreeObserver.OnWindowFocusChangeListener() {
            @Override
            public void onWindowFocusChanged(boolean hasFocus) {
                if (!hasFocus) return;
                if (root.getViewTreeObserver().isAlive()) {
                    root.getViewTreeObserver().removeOnWindowFocusChangeListener(this);
                }
                show(window, field);
            }
        });
    }

    public static boolean isUp(@NonNull View view) {
        WindowInsetsCompat insets = ViewCompat.getRootWindowInsets(view);
        return insets != null && insets.isVisible(WindowInsetsCompat.Type.ime());
    }

    private static void show(Window window, EditText field) {
        field.post(() -> WindowCompat.getInsetsController(window, field).show(WindowInsetsCompat.Type.ime()));
    }
}
