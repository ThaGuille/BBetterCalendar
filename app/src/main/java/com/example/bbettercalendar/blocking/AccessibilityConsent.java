package com.example.bbettercalendar.blocking;

import android.os.Handler;
import android.os.Looper;

import androidx.annotation.NonNull;
import androidx.fragment.app.Fragment;

import com.example.bbettercalendar.database.IoExecutor;
import com.example.bbettercalendar.stats.ConsentRecord;
import com.example.bbettercalendar.stats.ConsentRecordDAO;

import java.util.concurrent.ExecutorService;

import javax.inject.Inject;
import javax.inject.Singleton;

/**
 * Vuelve a enseñar la divulgación de accesibilidad a quien ya dio el permiso con un texto anterior
 * ({@link ConsentRecord#ACCESSIBILITY_DISCLOSURE_VERSION}). Una vez por arranque hasta que se acepte.
 */
@Singleton
public class AccessibilityConsent {

    private final ConsentRecordDAO dao;
    private final ExecutorService executor;
    private final Handler main = new Handler(Looper.getMainLooper());
    private boolean asked;

    @Inject
    public AccessibilityConsent(ConsentRecordDAO dao, @IoExecutor ExecutorService executor) {
        this.dao = dao;
        this.executor = executor;
    }

    /** Hilo principal, desde onResume. */
    public void renewIfOutdated(@NonNull Fragment host, @NonNull String tag) {
        if (asked || !AccessibilityAccess.isEnabled(host.requireContext())) return;
        executor.execute(() -> {
            ConsentRecord record = dao.get(ConsentRecord.KEY_ACCESSIBILITY_BLOCKING);
            if (record != null
                    && record.disclosureVersion >= ConsentRecord.ACCESSIBILITY_DISCLOSURE_VERSION) return;
            main.post(() -> {
                if (asked || !host.isResumed() || host.getChildFragmentManager().isStateSaved()
                        || host.getChildFragmentManager().findFragmentByTag(tag) != null) return;
                asked = true;
                AccessibilityDisclosureDialog.renewal().show(host.getChildFragmentManager(), tag);
            });
        });
    }
}
