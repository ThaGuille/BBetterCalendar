package com.example.bbettercalendar.notifications.task;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.util.Log;

import com.example.bbettercalendar.R;
import com.example.bbettercalendar.calendarEntries.CalendarEntry;
import com.example.bbettercalendar.calendarEntries.CalendarEntryDAO;
import com.example.bbettercalendar.database.IoExecutor;
import com.example.bbettercalendar.notifications.BBetterNotifier;
import com.example.bbettercalendar.notifications.NotificationChannels;
import com.example.bbettercalendar.notifications.NotificationSpec;

import java.util.concurrent.ExecutorService;

import javax.inject.Inject;

import dagger.hilt.android.AndroidEntryPoint;

/**
 * Recibe las alarmas de {@link TaskDeadlineScheduler}. Re-lee la tarea en el executor de IO (goAsync)
 * porque la alarma se programó en el pasado: una tarea ya hecha, borrada o con la fecha límite
 * movida no debe avisar (mismo criterio que ProjectDeadlineReceiver).
 */
@AndroidEntryPoint
public class TaskDeadlineReceiver extends BroadcastReceiver {

    private static final String TAG = "TaskDeadlineRcv";

    // Una alarma inexacta (cuando el dispositivo deniega las exactas) puede llegar tarde.
    private static final long STALE_GRACE_MILLIS = 5L * 60_000L;

    @Inject CalendarEntryDAO calendarEntryDao;
    @Inject BBetterNotifier notifier;
    @Inject @IoExecutor ExecutorService IO;

    @Override
    public void onReceive(Context context, Intent intent) {
        final int entryId = intent.getIntExtra(TaskDeadlineScheduler.EXTRA_ENTRY_ID, -1);
        final int offsetIndex = intent.getIntExtra(TaskDeadlineScheduler.EXTRA_OFFSET_INDEX, -1);
        if (entryId < 0 || offsetIndex < 0) return;

        final Context appContext = context.getApplicationContext();
        final PendingResult pendingResult = goAsync();
        IO.execute(() -> {
            try {
                CalendarEntry entry = calendarEntryDao.getEventById(entryId);
                if (!shouldNotify(entry, offsetIndex, System.currentTimeMillis())) {
                    Log.i(TAG, "Dropping stale task deadline alarm for entry " + entryId);
                    return;
                }
                String title = entry.getTitle() != null && !entry.getTitle().trim().isEmpty()
                        ? entry.getTitle()
                        : appContext.getString(R.string.notif_task_deadline_default_title);
                notifier.notifyLatest(new NotificationSpec.Builder(
                        NotificationChannels.CHANNEL_PROJECT_DEADLINES,
                        TaskDeadlineScheduler.notificationIdFor(entryId, offsetIndex))
                        .title(title)
                        .body(appContext.getString(TaskDeadlineScheduler.bodyResFor(offsetIndex)))
                        .openMainActivity(appContext)
                        .build(), offsetIndex, TaskDeadlineScheduler.OFFSET_MILLIS.length,
                        i -> TaskDeadlineScheduler.notificationIdFor(entryId, i));
            } catch (Exception e) {
                Log.e(TAG, "onReceive failed", e);
            } finally {
                pendingResult.finish();
            }
        });
    }

    /**
     * Válida solo si la tarea sigue viva y su fecha límite sigue donde estaba: lo que falta debe caer
     * entre el offset siguiente (excluido) y el de esta alarma más la gracia (incluido). Pura.
     */
    static boolean shouldNotify(CalendarEntry entry, int offsetIndex, long nowMillis) {
        if (!TaskDeadlineScheduler.isEligible(entry)) return false;
        long[] offsets = TaskDeadlineScheduler.OFFSET_MILLIS;
        if (offsetIndex < 0 || offsetIndex >= offsets.length) return false;
        long remaining = entry.getDeadlineMillis() - nowMillis;
        if (remaining <= 0L) return false;
        if (remaining > offsets[offsetIndex] + STALE_GRACE_MILLIS) return false;
        int next = offsetIndex + 1;
        return next >= offsets.length || remaining > offsets[next];
    }
}
