import android.app.UiAutomation;
import android.graphics.Rect;
import android.hardware.display.DisplayManagerGlobal;
import android.os.HandlerThread;
import android.os.Looper;
import android.view.Display;
import android.view.accessibility.AccessibilityNodeInfo;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.io.PrintStream;
import java.lang.reflect.Constructor;
import java.nio.charset.StandardCharsets;

/**
 * One process that keeps a UiAutomation connection open and answers screen dumps, so a walk does not pay for
 * `uiautomator dump` (a new runtime plus a fixed 1 s of idle wait) on every step. Started by bbadb.py:
 *
 *   adb shell CLASSPATH=/data/local/tmp/bb_ui_server.jar app_process /system/bin UiServer
 *
 * It prints READY, then per line on stdin:  dump <quietMs> <timeoutMs>  ->  <byte length>\n<xml>   (0 = no window)
 * and exits when stdin closes. The xml has the attributes of `uiautomator dump`.
 *
 * It connects with FLAG_DONT_SUPPRESS_ACCESSIBILITY_SERVICES: `uiautomator dump` disconnects every accessibility
 * service while it runs, BlockerAccessibilityService included.
 *
 * Rebuild the jar next to this file after changing it (any platform >= 35, any build-tools):
 *   javac --release 8 -cp $SDK/platforms/android-36/android.jar:stubs -d out UiServer.java   (see build.sh)
 */
public final class UiServer {

    private static final int DONT_SUPPRESS_ACCESSIBILITY_SERVICES = 1;

    public static void main(String[] args) throws Exception {
        PrintStream out = new PrintStream(new java.io.FileOutputStream(java.io.FileDescriptor.out), false);
        Looper.prepareMainLooper(); // AccessibilityInteractionClient builds a Handler on it
        UiAutomation ui;
        try {
            ui = connect();
        } catch (Throwable t) {
            Throwable cause = t.getCause() != null ? t.getCause() : t;
            out.println("ERROR " + cause.toString().replace('\n', ' '));
            out.flush();
            System.exit(1);
            return;
        }
        out.println("READY");
        out.flush();
        BufferedReader in = new BufferedReader(new InputStreamReader(System.in, StandardCharsets.UTF_8));
        String line;
        while ((line = in.readLine()) != null) {
            String[] p = line.trim().split(" ");
            byte[] xml = new byte[0];
            if (p[0].equals("dump")) {
                try {
                    ui.waitForIdle(Long.parseLong(p[1]), Long.parseLong(p[2]));
                } catch (java.util.concurrent.TimeoutException e) {
                    // Still moving after the timeout: dump what there is, the caller polls.
                }
                try {
                    xml = dump(ui);
                } catch (RuntimeException e) {
                    // The window went away half way: an empty answer, the caller tries again.
                }
            }
            out.println(xml.length);
            out.write(xml, 0, xml.length);
            out.flush();
        }
        System.exit(0); // the connection dies with the process
    }

    private static UiAutomation connect() throws Exception {
        HandlerThread thread = new HandlerThread("bb-ui-server");
        thread.start();
        Class<?> connectionInterface = Class.forName("android.app.IUiAutomationConnection");
        Object connection = Class.forName("android.app.UiAutomationConnection").getDeclaredConstructor().newInstance();
        Constructor<UiAutomation> c = UiAutomation.class.getDeclaredConstructor(Looper.class, connectionInterface);
        c.setAccessible(true);
        UiAutomation ui = c.newInstance(thread.getLooper(), connection);
        UiAutomation.class.getMethod("connect", int.class).invoke(ui, DONT_SUPPRESS_ACCESSIBILITY_SERVICES);
        // As `uiautomator dump`: also report views marked not important for accessibility.
        android.accessibilityservice.AccessibilityServiceInfo info = ui.getServiceInfo();
        info.flags |= android.accessibilityservice.AccessibilityServiceInfo.FLAG_REPORT_VIEW_IDS;
        ui.setServiceInfo(info);
        return ui;
    }

    private static byte[] dump(UiAutomation ui) {
        AccessibilityNodeInfo root = ui.getRootInActiveWindow();
        if (root == null) return new byte[0];
        Display display = DisplayManagerGlobal.getInstance().getRealDisplay(Display.DEFAULT_DISPLAY);
        android.graphics.Point size = new android.graphics.Point();
        display.getRealSize(size);
        StringBuilder sb = new StringBuilder(64 * 1024);
        sb.append("<?xml version='1.0' encoding='UTF-8' standalone='yes' ?><hierarchy rotation=\"")
                .append(display.getRotation()).append("\">");
        node(root, 0, new Rect(0, 0, size.x, size.y), sb);
        sb.append("</hierarchy>");
        return sb.toString().getBytes(StandardCharsets.UTF_8);
    }

    private static void node(AccessibilityNodeInfo n, int index, Rect screen, StringBuilder sb) {
        sb.append("<node index=\"").append(index).append('"');
        attr(sb, "text", n.getText());
        attr(sb, "resource-id", n.getViewIdResourceName());
        attr(sb, "class", n.getClassName());
        attr(sb, "package", n.getPackageName());
        attr(sb, "content-desc", n.getContentDescription());
        attr(sb, "checkable", String.valueOf(n.isCheckable()));
        attr(sb, "checked", String.valueOf(n.isChecked()));
        attr(sb, "clickable", String.valueOf(n.isClickable()));
        attr(sb, "enabled", String.valueOf(n.isEnabled()));
        attr(sb, "focusable", String.valueOf(n.isFocusable()));
        attr(sb, "focused", String.valueOf(n.isFocused()));
        attr(sb, "scrollable", String.valueOf(n.isScrollable()));
        attr(sb, "long-clickable", String.valueOf(n.isLongClickable()));
        attr(sb, "password", String.valueOf(n.isPassword()));
        attr(sb, "selected", String.valueOf(n.isSelected()));
        Rect r = new Rect();
        n.getBoundsInScreen(r);
        if (!r.intersect(screen)) r.setEmpty();
        attr(sb, "bounds", r.toShortString());
        sb.append('>');
        for (int i = 0; i < n.getChildCount(); i++) {
            AccessibilityNodeInfo child = n.getChild(i);
            if (child != null && child.isVisibleToUser()) node(child, i, screen, sb);
        }
        sb.append("</node>");
    }

    private static void attr(StringBuilder sb, String name, CharSequence value) {
        sb.append(' ').append(name).append("=\"");
        if (value != null) {
            for (int i = 0; i < value.length(); i++) {
                char c = value.charAt(i);
                switch (c) {
                    case '&': sb.append("&amp;"); break;
                    case '<': sb.append("&lt;"); break;
                    case '>': sb.append("&gt;"); break;
                    case '"': sb.append("&quot;"); break;
                    case '\n': sb.append("&#10;"); break;
                    default:
                        // Not allowed in XML 1.0 (uiautomator writes a dot too).
                        sb.append(c < 0x20 && c != '\t' || c >= 0xFFFE ? '.' : c);
                }
            }
        }
        sb.append('"');
    }
}
