package com.example.bbettercalendar.ui.focus;

import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;

/** Source guards: every finished focus and every task start sounds, whatever screen it came from. */
public class FocusSessionSoundTest {

    private static String body(String signature) throws Exception {
        Path p = Paths.get("src/main/java/com/example/bbettercalendar/ui/focus/FocusSessionViewModel.java");
        if (!Files.exists(p)) p = Paths.get("app").resolve(p);
        String src = new String(Files.readAllBytes(p), StandardCharsets.UTF_8).replace("\r\n", "\n");
        int start = src.indexOf(signature);
        assertTrue(signature + " missing", start >= 0);
        return src.substring(start, src.indexOf("\n    }\n", start));
    }

    @Test
    public void everyFinishedFocusSoundsOnlyInForeground() throws Exception {
        String b = body("public void onFocusCompleted(");
        int guard = b.indexOf("isAppInForeground()");
        assertTrue(guard >= 0 && guard < b.indexOf("playSuccess()"));
    }

    @Test
    public void everyTaskPlanStartsItsFocusedMinutesFromZero() throws Exception {
        for (String signature : new String[]{"public boolean startTaskFocus(", "private boolean beginTaskSession("}) {
            assertTrue(signature, body(signature).contains("machine.hasPlan()) focused.planStarted();"));
        }
    }

    @Test
    public void taskStartSoundsOnlyWhenItReallyStarts() throws Exception {
        String b = body("public boolean startTaskFocus(");
        int refused = b.indexOf("return false;");
        assertTrue(refused >= 0 && refused < b.indexOf("playStart()"));
    }
}
