package com.example.bbettercalendar.database;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import android.content.Context;
import android.database.Cursor;
import android.database.sqlite.SQLiteDatabase;

import androidx.room.Room;
import androidx.sqlite.db.SupportSQLiteDatabase;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;

import com.example.bbettercalendar.limits.RuleSpec;
import com.example.bbettercalendar.limits.data.LimitRuleEntity;
import com.example.bbettercalendar.limits.data.UsageLimitEntity;
import com.example.bbettercalendar.stats.AppRule;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;

import java.io.File;
import java.util.List;

/**
 * bloqueo-por-tramos: migracion real 16 -> 17 (regla #6). Misma tecnica que Migration15To16Test: crea una
 * base v16 con los CREATE exactos de app/schemas/.../16.json, mete filas, y la abre con Room a v17 solo con
 * {@link DBMigration#migration16To17()} y SIN fallbackToDestructiveMigration (si el SQL no deja el esquema
 * que Room espera, la validacion lanza al abrir).
 */
@RunWith(AndroidJUnit4.class)
public class Migration16To17Test {

    private static final String DB_NAME = "migration-16-17-test.db";
    private static final String FRESH_DB_NAME = "fresh-17-test.db";
    private static final long SINCE = 1_762_000_000_000L;

    // Los CREATE de 16.json (createSql con ${TABLE_NAME} sustituido) + la tabla de Room.
    private static final String[] V16_SCHEMA = {
            "CREATE TABLE IF NOT EXISTS `calendarEntry` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `title` TEXT, `description` TEXT, `limitDate` TEXT, `startDayAndHour` TEXT, `endDayAndHour` TEXT, `startMillis` INTEGER NOT NULL, `endMillis` INTEGER NOT NULL, `notifications` TEXT, `repetition` INTEGER NOT NULL, `repetitionInterval` INTEGER NOT NULL, `repetitionDays` INTEGER NOT NULL, `duration` INTEGER NOT NULL, `targetMinutes` INTEGER NOT NULL, `isDone` INTEGER NOT NULL, `completedAtMillis` INTEGER NOT NULL, `isTemplate` INTEGER NOT NULL, `templateId` INTEGER NOT NULL, `materializedUntilMillis` INTEGER NOT NULL, `isDismissed` INTEGER NOT NULL, `projectId` INTEGER NOT NULL, `hiddenInCalendar` INTEGER NOT NULL, `priority` INTEGER NOT NULL DEFAULT 0, `tagId` INTEGER NOT NULL DEFAULT 0, `sectionId` INTEGER NOT NULL DEFAULT 0, `blockOnFocus` INTEGER NOT NULL DEFAULT 0, `completionNote` TEXT, `type` INTEGER NOT NULL)",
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
            "CREATE TABLE IF NOT EXISTS room_master_table (id INTEGER PRIMARY KEY,identity_hash TEXT)",
            "INSERT OR REPLACE INTO room_master_table (id,identity_hash) VALUES(42, '01e32b4c30c4f6b25846550bce469c36')",
    };

    private Context context;
    private AppDatabase room;

    @Before
    public void setUp() {
        context = InstrumentationRegistry.getInstrumentation().getTargetContext();
        context.deleteDatabase(DB_NAME);
        context.deleteDatabase(FRESH_DB_NAME);
        createV16WithRows();
    }

    @After
    public void tearDown() {
        if (room != null) {
            room.close();
        }
        context.deleteDatabase(DB_NAME);
        context.deleteDatabase(FRESH_DB_NAME);
    }

    @Test
    public void limitesDiariosConvertidosAReglasDe24Horas() {
        long before = System.currentTimeMillis();
        openV17();
        SupportSQLiteDatabase db = room.getOpenHelper().getWritableDatabase();
        assertEquals(23, db.getVersion());

        LimitRuleEntity limited = room.limitRulesDao().getRule("com.limited");
        assertTrue(limited.enabled);
        assertEquals(10, limited.warnBeforeMinutes);
        assertEquals(127, limited.daysMask);
        assertEquals(0, limited.startMinute);
        assertEquals(1440, limited.endMinute);
        assertEquals(SINCE, limited.createdAtMillis);
        List<UsageLimitEntity> limits = room.limitRulesDao().getLimits("com.limited");
        assertEquals(1, limits.size());
        assertEquals(45, limits.get(0).minutes);
        assertEquals(24, limits.get(0).periodHours);

        // limitSinceMillis 0: cuenta desde la hora de la migracion
        LimitRuleEntity noSince = room.limitRulesDao().getRule("com.nosince");
        assertTrue(noSince.createdAtMillis >= before);
        assertEquals(90, room.limitRulesDao().getLimits("com.nosince").get(0).minutes);

        // sin limite diario: no hay regla
        assertNull(room.limitRulesDao().getRule("com.free"));
        assertNull(room.limitRulesDao().getRule("com.untracked"));
    }

    @Test
    public void reglaDelMovilSembradaApagada() {
        openV17();
        room.getOpenHelper().getWritableDatabase();
        assertPhoneRuleOff();
        assertEquals(3, room.limitRulesDao().getRules().size()); // 2 de app + @phone
    }

    @Test
    public void appRuleConservaTodasSusFilasYColumnas() {
        openV17();
        SupportSQLiteDatabase db = room.getOpenHelper().getWritableDatabase();
        Cursor c = db.query("SELECT COUNT(*) FROM app_rule");
        c.moveToFirst();
        assertEquals(4, c.getInt(0));
        c.close();
        AppRule limited = room.appRuleDao().getByPackage("com.limited");
        assertEquals(45, limited.dailyLimitMinutes);
        assertEquals(10, limited.warnBeforeMinutes);
        assertEquals(SINCE, limited.limitSinceMillis);
        assertTrue(limited.enforceAtLimit);
        assertTrue(limited.tracked);
        assertEquals(0, room.appRuleDao().getByPackage("com.free").dailyLimitMinutes);
    }

    @Test
    public void instalacionLimpiaTieneLaReglaDelMovilApagada() {
        room = AppDatabase.builder(context, FRESH_DB_NAME).allowMainThreadQueries().build();
        SupportSQLiteDatabase db = room.getOpenHelper().getWritableDatabase();
        assertEquals(23, db.getVersion());
        assertPhoneRuleOff();
        assertEquals(1, room.limitRulesDao().getRules().size());
    }

    private void assertPhoneRuleOff() {
        LimitRuleEntity phone = room.limitRulesDao().getRule(RuleSpec.PHONE);
        assertEquals(false, phone.enabled);
        assertEquals(5, phone.warnBeforeMinutes);
        assertEquals(127, phone.daysMask);
        assertEquals(0, phone.startMinute);
        assertEquals(1440, phone.endMinute);
        List<UsageLimitEntity> limits = room.limitRulesDao().getLimits(RuleSpec.PHONE);
        assertEquals(1, limits.size());
        assertEquals(30, limits.get(0).minutes);
        assertEquals(1, limits.get(0).periodHours);
    }

    private void openV17() {
        // SIN fallbackToDestructiveMigration: una migracion que falte o no cuadre lanza en vez de borrar.
        room = Room.databaseBuilder(context, AppDatabase.class, DB_NAME)
                .addMigrations(DBMigration.migration16To17(),
                        DBMigration.MIGRATION_17_18, DBMigration.MIGRATION_18_19, DBMigration.MIGRATION_19_20, DBMigration.MIGRATION_20_21,
                        DBMigration.MIGRATION_21_22, DBMigration.MIGRATION_22_23)
                .allowMainThreadQueries()
                .build();
    }

    private void createV16WithRows() {
        File file = context.getDatabasePath(DB_NAME);
        File dir = file.getParentFile();
        if (dir != null && !dir.exists()) {
            assertTrue(dir.mkdirs());
        }
        SQLiteDatabase db = SQLiteDatabase.openOrCreateDatabase(file, null);
        try {
            for (String sql : V16_SCHEMA) {
                db.execSQL(sql);
            }
            String cols = "INSERT INTO app_rule (packageName, tracked, dailyLimitMinutes, warnBeforeMinutes, "
                    + "instantBlock, blockedToday, blockStyle, limitSinceMillis) VALUES ";
            db.execSQL(cols + "('com.limited', 1, 45, 10, 1, 0, 0, " + SINCE + ")");
            db.execSQL(cols + "('com.nosince', 1, 90, 5, 0, 0, 0, 0)");
            db.execSQL(cols + "('com.free', 1, 0, 5, 0, 0, 0, 0)");
            db.execSQL(cols + "('com.untracked', 0, 0, 5, 0, 0, 0, 0)");
            db.setVersion(16);
        } finally {
            db.close();
        }
    }
}
