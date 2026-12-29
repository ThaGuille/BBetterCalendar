package com.example.bbettercalendar.database;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;

import android.content.Context;
import android.database.sqlite.SQLiteDatabase;

import androidx.room.Room;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;

import com.example.bbettercalendar.calendarEntries.AddEventActivity;
import com.example.bbettercalendar.calendarEntries.CalendarEntry;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;

import java.io.File;
import java.util.Calendar;

/**
 * calendario-del-movil: migracion real 19 -> 20 (regla #6), el vinculo de una entrada con un evento del
 * telefono. Misma tecnica que Migration17To18Test: base v19 con los CREATE exactos de 19.json, filas, y se
 * abre con Room SIN fallbackToDestructiveMigration (si el esquema no cuadra, la validacion lanza al abrir).
 */
@RunWith(AndroidJUnit4.class)
public class Migration19To20Test {

    private static final String DB_NAME = "migration-19-20-test.db";
    private static final long START = 1_796_000_000_000L;
    private static final long HOUR = 3_600_000L;

    private static final String[] V19_SCHEMA = {
            "CREATE TABLE IF NOT EXISTS `calendarEntry` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `title` TEXT, `description` TEXT, `limitDate` TEXT, `startDayAndHour` TEXT, `endDayAndHour` TEXT, `startMillis` INTEGER NOT NULL, `endMillis` INTEGER NOT NULL, `notifications` TEXT, `repetition` INTEGER NOT NULL, `repetitionInterval` INTEGER NOT NULL, `repetitionDays` INTEGER NOT NULL, `duration` INTEGER NOT NULL, `targetMinutes` INTEGER NOT NULL, `isDone` INTEGER NOT NULL, `completedAtMillis` INTEGER NOT NULL, `isTemplate` INTEGER NOT NULL, `templateId` INTEGER NOT NULL, `materializedUntilMillis` INTEGER NOT NULL, `isDismissed` INTEGER NOT NULL, `projectId` INTEGER NOT NULL, `hiddenInCalendar` INTEGER NOT NULL, `priority` INTEGER NOT NULL DEFAULT 0, `tagId` INTEGER NOT NULL DEFAULT 0, `sectionId` INTEGER NOT NULL DEFAULT 0, `blockOnFocus` INTEGER NOT NULL DEFAULT 0, `completionNote` TEXT, `deadlineMillis` INTEGER NOT NULL DEFAULT 0, `type` INTEGER NOT NULL)",
            "CREATE TABLE IF NOT EXISTS `stats` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `totalTimeStudied` INTEGER NOT NULL, `todayTimeStudied` INTEGER NOT NULL, `totalTasksDone` INTEGER NOT NULL, `todayTasksDone` INTEGER NOT NULL, `maxStreak` INTEGER NOT NULL, `currentStreak` INTEGER NOT NULL, `lastDayStreak` TEXT, `totalFails` INTEGER NOT NULL, `todayFails` INTEGER NOT NULL)",
            "CREATE TABLE IF NOT EXISTS `configuration` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `homeTimerTime` INTEGER NOT NULL, `homeRestTime` INTEGER NOT NULL, `homeNumberOfCycles` INTEGER NOT NULL, `homeIsRestEnabled` INTEGER NOT NULL, `homeIsInfiniteCycleEnabled` INTEGER NOT NULL, `homeIsAutoCycle` INTEGER NOT NULL, `homeIsPauseEnabled` INTEGER NOT NULL, `homeIsAlarmEnabled` INTEGER NOT NULL, `homeIsVibrationEnabled` INTEGER NOT NULL, `country` TEXT, `notificationPermissionAskCount` INTEGER NOT NULL, `notificationPermissionLastAskedMillis` INTEGER NOT NULL)",
            "CREATE TABLE IF NOT EXISTS `daily_stat` (`day` TEXT NOT NULL, `focusMinutes` INTEGER NOT NULL, `fails` INTEGER NOT NULL, `tasksDone` INTEGER NOT NULL, `phoneUsageMinutes` INTEGER NOT NULL, PRIMARY KEY(`day`))",
            "CREATE TABLE IF NOT EXISTS `focus_event` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `timestamp` INTEGER NOT NULL, `type` INTEGER NOT NULL, `durationMin` INTEGER NOT NULL, `entryId` INTEGER NOT NULL, `elapsedMin` INTEGER NOT NULL, `pauseCount` INTEGER NOT NULL)",
            "CREATE TABLE IF NOT EXISTS `app_rule` (`packageName` TEXT NOT NULL, `tracked` INTEGER NOT NULL, `dailyLimitMinutes` INTEGER NOT NULL, `warnBeforeMinutes` INTEGER NOT NULL, `instantBlock` INTEGER NOT NULL, `blockedToday` INTEGER NOT NULL, `blockStyle` INTEGER NOT NULL, `limitSinceMillis` INTEGER NOT NULL, PRIMARY KEY(`packageName`))",
            "CREATE TABLE IF NOT EXISTS `consent_record` (`key` TEXT NOT NULL, `acceptedAt` INTEGER NOT NULL, `disclosureVersion` INTEGER NOT NULL, PRIMARY KEY(`key`))",
            "CREATE TABLE IF NOT EXISTS `project` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `name` TEXT, `notes` TEXT, `status` INTEGER NOT NULL, `softDeadlineMillis` INTEGER NOT NULL, `colorIndex` INTEGER NOT NULL, `createdAtMillis` INTEGER NOT NULL, `completedAtMillis` INTEGER NOT NULL, `iconKey` TEXT NOT NULL DEFAULT 'box', `areaId` INTEGER NOT NULL DEFAULT 0)",
            "CREATE TABLE IF NOT EXISTS `app_usage_daily` (`day` TEXT NOT NULL, `packageName` TEXT NOT NULL, `minutes` INTEGER NOT NULL, PRIMARY KEY(`day`, `packageName`))",
            "CREATE TABLE IF NOT EXISTS `project_section` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `projectId` INTEGER NOT NULL, `name` TEXT, `position` INTEGER NOT NULL)",
            "CREATE TABLE IF NOT EXISTS `task_subtask` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `entryId` INTEGER NOT NULL, `title` TEXT, `done` INTEGER NOT NULL, `position` INTEGER NOT NULL)",
            "CREATE TABLE IF NOT EXISTS `tag` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `name` TEXT, `iconKey` TEXT, `colorKey` TEXT, `kind` INTEGER NOT NULL, `position` INTEGER NOT NULL)",
            "CREATE TABLE IF NOT EXISTS `limit_rule` (`target` TEXT NOT NULL, `enabled` INTEGER NOT NULL, `warnBeforeMinutes` INTEGER NOT NULL, `daysMask` INTEGER NOT NULL, `startMinute` INTEGER NOT NULL, `endMinute` INTEGER NOT NULL, `createdAtMillis` INTEGER NOT NULL, PRIMARY KEY(`target`))",
            "CREATE TABLE IF NOT EXISTS `usage_limit` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `target` TEXT NOT NULL, `minutes` INTEGER NOT NULL, `periodHours` INTEGER NOT NULL)",
            "CREATE UNIQUE INDEX IF NOT EXISTS `index_usage_limit_target_periodHours` ON `usage_limit` (`target`, `periodHours`)",
            "CREATE TABLE IF NOT EXISTS `limit_pause` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `target` TEXT NOT NULL, `minutes` INTEGER NOT NULL, `periodHours` INTEGER NOT NULL, `startedAtMillis` INTEGER NOT NULL, `releaseAtMillis` INTEGER NOT NULL)",
            "CREATE TABLE IF NOT EXISTS room_master_table (id INTEGER PRIMARY KEY,identity_hash TEXT)",
            "INSERT OR REPLACE INTO room_master_table (id,identity_hash) VALUES(42, '435e88065640faec144f9ee46da140bd')"
    };

    private Context context;
    private AppDatabase room;

    @Before
    public void setUp() {
        context = InstrumentationRegistry.getInstrumentation().getTargetContext();
        context.deleteDatabase(DB_NAME);
        File file = context.getDatabasePath(DB_NAME);
        file.getParentFile().mkdirs();
        SQLiteDatabase db = SQLiteDatabase.openOrCreateDatabase(file, null);
        for (String sql : V19_SCHEMA) db.execSQL(sql);
        db.execSQL("INSERT INTO calendarEntry (id, title, startMillis, endMillis, repetition, repetitionInterval, "
                + "repetitionDays, duration, targetMinutes, isDone, completedAtMillis, isTemplate, templateId, "
                + "materializedUntilMillis, isDismissed, projectId, hiddenInCalendar, type) "
                + "VALUES (2, 'Evento viejo', " + START + ", " + (START + HOUR)
                + ", 0, 1, 0, 0, 0, 0, 0, 0, 0, 0, 0, 4, 0, 1)");
        db.setVersion(19);
        db.close();
        room = Room.databaseBuilder(context, AppDatabase.class, DB_NAME)
                .addMigrations(DBMigration.MIGRATION_19_20, DBMigration.MIGRATION_20_21,
                        DBMigration.MIGRATION_21_22, DBMigration.MIGRATION_22_23)
                .allowMainThreadQueries()
                .build();
    }

    @After
    public void tearDown() {
        if (room != null) room.close();
        context.deleteDatabase(DB_NAME);
    }

    @Test
    public void lasFilasSiguenYNacenSinVinculo() {
        assertEquals(23, room.getOpenHelper().getWritableDatabase().getVersion());
        CalendarEntry old = room.eventDao().getEventById(2);
        assertNotNull(old);
        assertEquals("Evento viejo", old.getTitle());
        assertEquals(4, old.getProjectId());
        assertEquals(0L, old.getExternalEventId());
        assertEquals(0L, old.getExternalBeginMillis());
        assertNull(old.getExternalSyncId());
        assertFalse(old.isExportedToPhone());
        assertEquals(0, room.eventDao().getPhoneLinked().size());
    }

    @Test
    public void losExtrasSeEncuentranSeActualizanYSobrevivenAlProyecto() {
        int id = (int) room.eventDao().insert(extras());
        assertEquals(id, room.eventDao().findPhoneExtras(77L, START).getId());
        assertNull(room.eventDao().findPhoneExtras(77L, START + 1));

        Calendar start = Calendar.getInstance();
        start.setTimeInMillis(START + HOUR);
        Calendar end = Calendar.getInstance();
        end.setTimeInMillis(START + 2 * HOUR);
        // Con un vinculo que ya no es el de la fila no se escribe nada.
        assertEquals(0, room.eventDao().updateFromPhone(id, 1L, START, 77L, START + HOUR, "s", "Nuevo", null,
                start, end, START + 2 * HOUR));
        assertEquals(1, room.eventDao().updateFromPhone(id, 77L, START, 77L, START + HOUR, "s", "Nuevo", null,
                start, end, START + 2 * HOUR));
        CalendarEntry moved = room.eventDao().findPhoneExtras(77L, START + HOUR);
        assertEquals("Nuevo", moved.getTitle());
        assertEquals(START + HOUR, moved.getStartMillis());
        assertEquals(START + HOUR, moved.getStartDayAndHour().getTimeInMillis());
        assertEquals(START + 2 * HOUR, moved.getEndMillis());
        assertEquals("nota", moved.getCompletionNote());
        assertEquals(4, moved.getProjectId());

        // Borrar el proyecto borra sus items, no los extras de un evento del movil.
        room.eventDao().deleteItemsByProject(4);
        room.eventDao().detachPhoneExtrasFromProject(4);
        assertNull(room.eventDao().getEventById(2));
        assertEquals(0, room.eventDao().getEventById(id).getProjectId());

        assertEquals(1, room.eventDao().unlinkFromPhone(id, 77L));
        assertEquals(0L, room.eventDao().getEventById(id).getExternalEventId());
        assertEquals(1, room.eventDao().getPhoneLinked().size()); // conserva su syncId
    }

    private static CalendarEntry extras() {
        Calendar start = Calendar.getInstance();
        start.setTimeInMillis(START);
        return new CalendarEntry.EventBuilder()
                .setEventType(AddEventActivity.TYPE_EVENT)
                .setEventTitle("Dentista")
                .setEventProjectId(4)
                .setEventStartDayAndHour(start)
                .setCompletionNote("nota")
                .setExternalLink(77L, START, null, false)
                .build();
    }
}
