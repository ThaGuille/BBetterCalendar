package com.example.bbettercalendar.database;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;

import android.content.Context;
import android.database.sqlite.SQLiteDatabase;

import androidx.room.Room;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;

import com.example.bbettercalendar.limits.data.LimitRulesDao;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;

import java.io.File;

/**
 * Bloqueo por tramos: migracion real 18 -> 19 (regla #6), solo de datos. Borra las reglas de las apps que se
 * dejaron de seguir (no pausaban y ahora cualquier regla encendida pausa) y no toca nada mas. Misma tecnica
 * que Migration17To18Test: SIN fallbackToDestructiveMigration.
 */
@RunWith(AndroidJUnit4.class)
public class Migration18To19Test {

    private static final String DB_NAME = "migration-18-19-test.db";

    // Los CREATE de 18.json (createSql con ${TABLE_NAME} sustituido) + la tabla de Room.
    private static final String[] V18_SCHEMA = {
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
            "INSERT OR REPLACE INTO room_master_table (id,identity_hash) VALUES(42, '435e88065640faec144f9ee46da140bd')",
    };

    private Context context;
    private AppDatabase room;

    @Before
    public void setUp() {
        context = InstrumentationRegistry.getInstrumentation().getTargetContext();
        context.deleteDatabase(DB_NAME);
    }

    @After
    public void tearDown() {
        if (room != null) room.close();
        context.deleteDatabase(DB_NAME);
    }

    @Test
    public void soloSeVanLasReglasDeAppsSinSeguimiento() {
        createV18WithRows();
        room = Room.databaseBuilder(context, AppDatabase.class, DB_NAME)
                .addMigrations(DBMigration.MIGRATION_18_19, DBMigration.MIGRATION_19_20, DBMigration.MIGRATION_20_21,
                        DBMigration.MIGRATION_21_22, DBMigration.MIGRATION_22_23)
                .allowMainThreadQueries()
                .build();
        assertEquals(23, room.getOpenHelper().getWritableDatabase().getVersion());
        LimitRulesDao dao = room.limitRulesDao();

        assertNull(dao.getRule("com.dejada"));
        assertEquals(0, dao.getLimits("com.dejada").size());

        assertNotNull(dao.getRule("com.seguida"));
        assertEquals(2, dao.getLimits("com.seguida").size());
        // Una regla sin fila en app_rule (creada con la pantalla nueva) y la del movil se quedan.
        assertNotNull(dao.getRule("com.nueva"));
        assertEquals(1, dao.getLimits("com.nueva").size());
        assertNotNull(dao.getRule("@phone"));
        // La pausa en curso y la fila antigua de app_rule tampoco se tocan.
        assertEquals(1, dao.countPauses("com.dejada"));
        assertNotNull(room.appRuleDao().getByPackage("com.dejada"));
    }

    private void createV18WithRows() {
        File file = context.getDatabasePath(DB_NAME);
        file.getParentFile().mkdirs();
        SQLiteDatabase db = SQLiteDatabase.openOrCreateDatabase(file, null);
        for (String sql : V18_SCHEMA) db.execSQL(sql);
        for (String app : new String[]{"('com.seguida', 1", "('com.dejada', 0"}) {
            db.execSQL("INSERT INTO app_rule (packageName, tracked, dailyLimitMinutes, warnBeforeMinutes, "
                    + "instantBlock, blockedToday, blockStyle, limitSinceMillis) VALUES " + app
                    + ", 30, 5, 0, 0, 0, 1)");
        }
        for (String target : new String[]{"com.seguida", "com.dejada", "com.nueva", "@phone"}) {
            db.execSQL("INSERT INTO limit_rule (target, enabled, warnBeforeMinutes, daysMask, startMinute, "
                    + "endMinute, createdAtMillis) VALUES ('" + target + "', 1, 5, 127, 0, 1440, 1)");
            db.execSQL("INSERT INTO usage_limit (target, minutes, periodHours) VALUES ('" + target + "', 30, 24)");
        }
        db.execSQL("INSERT INTO usage_limit (target, minutes, periodHours) VALUES ('com.seguida', 10, 1)");
        db.execSQL("INSERT INTO limit_pause (target, minutes, periodHours, startedAtMillis, releaseAtMillis) "
                + "VALUES ('com.dejada', 30, 24, 1, 2)");
        db.setVersion(18);
        db.close();
    }
}
