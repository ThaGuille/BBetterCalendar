package com.example.bbettercalendar.database;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;

import android.content.Context;
import android.database.Cursor;
import android.database.sqlite.SQLiteDatabase;

import androidx.room.Room;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;

import com.example.bbettercalendar.limits.data.LimitPauseEntity;
import com.example.bbettercalendar.limits.data.LimitRulesDao;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;

import java.io.File;

/** v22: las pausas en curso que ninguna regla pide se cortan al actualizar; las demas siguen. */
@RunWith(AndroidJUnit4.class)
public class Migration21To22Test {

    private static final String DB_NAME = "migration-21-22-test.db";
    private static final long NOW = System.currentTimeMillis();
    private static final long RELEASE = NOW + 3_600_000L;

    private static final String[] V21_SCHEMA = {
            "CREATE TABLE IF NOT EXISTS `calendarEntry` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `title` TEXT, `description` TEXT, `limitDate` TEXT, `startDayAndHour` TEXT, `endDayAndHour` TEXT, `startMillis` INTEGER NOT NULL, `endMillis` INTEGER NOT NULL, `notifications` TEXT, `repetition` INTEGER NOT NULL, `repetitionInterval` INTEGER NOT NULL, `repetitionDays` INTEGER NOT NULL, `duration` INTEGER NOT NULL, `targetMinutes` INTEGER NOT NULL, `isDone` INTEGER NOT NULL, `completedAtMillis` INTEGER NOT NULL, `isTemplate` INTEGER NOT NULL, `templateId` INTEGER NOT NULL, `materializedUntilMillis` INTEGER NOT NULL, `isDismissed` INTEGER NOT NULL, `projectId` INTEGER NOT NULL, `hiddenInCalendar` INTEGER NOT NULL, `priority` INTEGER NOT NULL DEFAULT 0, `tagId` INTEGER NOT NULL DEFAULT 0, `sectionId` INTEGER NOT NULL DEFAULT 0, `blockOnFocus` INTEGER NOT NULL DEFAULT 0, `completionNote` TEXT, `pomodoroOnly` INTEGER NOT NULL DEFAULT 0, `deadlineMillis` INTEGER NOT NULL DEFAULT 0, `externalEventId` INTEGER NOT NULL DEFAULT 0, `externalBeginMillis` INTEGER NOT NULL DEFAULT 0, `externalSyncId` TEXT, `exportedToPhone` INTEGER NOT NULL DEFAULT 0, `type` INTEGER NOT NULL)",
            "CREATE INDEX IF NOT EXISTS `index_calendarEntry_externalEventId_externalBeginMillis` ON `calendarEntry` (`externalEventId`, `externalBeginMillis`)",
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
            "INSERT OR REPLACE INTO room_master_table (id,identity_hash) VALUES(42, 'e55d304e16ac9351a81d6b75ae69346c')"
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
        for (String sql : V21_SCHEMA) db.execSQL(sql);
        rule(db, "com.kept", 1, 10);
        rule(db, "com.raised", 1, 60);
        rule(db, "@phone", 0, 10);
        pause(db, "com.kept", RELEASE);
        pause(db, "com.raised", RELEASE);
        pause(db, "@phone", RELEASE);
        pause(db, "com.removed", RELEASE);
        pause(db, "com.removed", NOW - 1000L); // ya habia acabado: no se toca
        db.setVersion(21);
        db.close();
        room = Room.databaseBuilder(context, AppDatabase.class, DB_NAME)
                .addMigrations(DBMigration.MIGRATION_21_22, DBMigration.MIGRATION_22_23)
                .allowMainThreadQueries()
                .build();
    }

    private static void rule(SQLiteDatabase db, String target, int enabled, int minutes) {
        db.execSQL("INSERT INTO limit_rule (target, enabled, warnBeforeMinutes, daysMask, startMinute, endMinute, "
                + "createdAtMillis) VALUES (?, ?, 5, 127, 0, 1440, 0)", new Object[]{target, enabled});
        db.execSQL("INSERT INTO usage_limit (target, minutes, periodHours) VALUES (?, ?, 24)",
                new Object[]{target, minutes});
    }

    private static void pause(SQLiteDatabase db, String target, long release) {
        db.execSQL("INSERT INTO limit_pause (target, minutes, periodHours, startedAtMillis, releaseAtMillis) "
                + "VALUES (?, 10, 24, ?, ?)", new Object[]{target, NOW - 60_000L, release});
    }

    @After
    public void tearDown() {
        if (room != null) room.close();
        context.deleteDatabase(DB_NAME);
    }

    @Test
    public void soloSigueLaPausaQueSuReglaPide() {
        LimitRulesDao dao = room.limitRulesDao();
        assertNotNull(dao.getActivePause("com.kept", NOW));
        assertNull(dao.getActivePause("com.raised", NOW));
        assertNull(dao.getActivePause("@phone", NOW));
        assertNull(dao.getActivePause("com.removed", NOW));
        assertEquals(LimitPauseEntity.END_RULE_EDITED, reason("com.raised", RELEASE));
        assertEquals(LimitPauseEntity.END_RULE_OFF, reason("@phone", RELEASE));
        assertEquals(LimitPauseEntity.END_RULE_REMOVED, reason("com.removed", RELEASE));
        assertEquals(LimitPauseEntity.END_ON_TIME, reason("com.removed", NOW - 1000L));
    }

    private int reason(String target, long release) {
        try (Cursor c = room.query("SELECT endReason FROM limit_pause WHERE target = ? AND releaseAtMillis = ?",
                new Object[]{target, release})) {
            c.moveToFirst();
            return c.getInt(0);
        }
    }
}
