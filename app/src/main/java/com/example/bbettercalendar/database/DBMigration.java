package com.example.bbettercalendar.database;

import android.app.AlarmManager;
import android.app.Application;
import android.content.Context;

import androidx.appcompat.app.AppCompatDelegate;
import androidx.room.Room;
import androidx.room.RoomDatabase;
import androidx.room.migration.Migration;
import androidx.sqlite.db.SupportSQLiteDatabase;

import com.example.bbettercalendar.notifications.NotificationChannels;
import com.example.bbettercalendar.projects.Project;
import com.example.bbettercalendar.projects.Tag;
import com.example.bbettercalendar.projects.TagSeeds;
import com.example.bbettercalendar.social.SocialFeature;
import com.example.bbettercalendar.social.firebase.AppCheckInstaller;
import com.example.bbettercalendar.social.invite.InstallReferrerReader;
import com.example.bbettercalendar.social.common.ProcessForeground;
import com.example.bbettercalendar.social.push.FriendsNotificationsCleaner;
import com.example.bbettercalendar.social.push.PushTokenRegistrar;
import com.example.bbettercalendar.social.stats.StatsPublisher;
import com.example.bbettercalendar.usage.UsageSnapshotter;
import com.example.bbettercalendar.usage.limits.UsageLimitScheduler;
import com.example.bbettercalendar.limits.data.LimitPauseEntity;
import com.example.bbettercalendar.limits.data.LimitRulesRepository;

import java.util.List;
import java.util.concurrent.ExecutorService;

import javax.inject.Inject;

import dagger.Lazy;
import dagger.hilt.android.HiltAndroidApp;

@HiltAndroidApp
public class DBMigration extends Application {

    // Inyectados por Hilt (spec di-threading-consolidation): @HiltAndroidApp también soporta
    // inyección de campos en la propia clase Application, disponible antes de onCreate().
    @Inject LimitRulesRepository limitRules;
    @Inject @IoExecutor ExecutorService ioExecutor;
    // F2-u6: invitación por Install Referrer; solo con FEATURE_SOCIAL y una vez por instalación.
    @Inject InstallReferrerReader installReferrerReader;
    // F3-u4: publicación de stats/ (03 §9). Lazy: sin FEATURE_SOCIAL (release) nunca se crea ni toca Firebase.
    @Inject Lazy<StatsPublisher> statsPublisher;
    // F5-u6: token FCM en users/{uid}.fcmTokens al tener sesión y perfil. Lazy por lo mismo que el anterior.
    @Inject Lazy<PushTokenRegistrar> pushTokenRegistrar;
    // L-u7: quita los avisos de Amigos de la bandeja al perder la sesion.
    @Inject Lazy<FriendsNotificationsCleaner> friendsNotificationsCleaner;
    // mejora-visual u1: histórico diario de uso por app (app_usage_daily) en cada arranque en frío.
    @Inject UsageSnapshotter usageSnapshotter;

    @Override
    public void onCreate() {
        // L-u3: App Check antes de cualquier cliente de Firebase (antes de la inyeccion de Hilt); sin FEATURE_SOCIAL o con emulador no hace nada.
        AppCheckInstaller.installOnce(this);
        super.onCreate();
        // App solo oscura (plan migracion-visual-stitch, u5): los tokens oscuros viven en values/ y
        // Theme.BBetter hereda de DayNight. Forzarlo aquí, antes de crear cualquier actividad, hace
        // que AppCompat aplique el modo noche al adjuntar la actividad (sin recrearla).
        AppCompatDelegate.setDefaultNightMode(AppCompatDelegate.MODE_NIGHT_YES);
        NotificationChannels.createAll(this);
        armUsageLimitScheduler();
        // Fuera del hilo principal (regla #3): snapshotAsync encola el volcado en el executor de IO.
        usageSnapshotter.snapshotAsync();
        installReferrerReader.readOnce();
        if (SocialFeature.isAccountEnabled()) {
            // U10.1: en el primer paso a primer plano, no en cada arranque del proceso: las alarmas de límites, un push o
            // el encendido del móvil también lo arrancan, y ahí no hay nada que publicar. start() repetido no hace nada.
            ProcessForeground.observe(() -> {
                statsPublisher.get().start();
                pushTokenRegistrar.get().start();
            });
            friendsNotificationsCleaner.get().start();
        }
    }

    // Arma el chequeo periódico de límites en cada arranque en frío. BootReceiver hace lo mismo
    // tras un reinicio del dispositivo. Corre fuera del hilo principal, ya que arm() lee app_rule
    // (regla #3), en el executor de IO compartido (@IoExecutor -- no se cierra: es @Singleton).
    private void armUsageLimitScheduler() {
        ioExecutor.execute(() -> {
            AlarmManager alarmManager = (AlarmManager) getSystemService(Context.ALARM_SERVICE);
            new UsageLimitScheduler(this, alarmManager, limitRules).arm();
            com.example.bbettercalendar.notifications.nudge.DailyNudgeScheduler.rescheduleAll(this);
        });
    }

    static final Migration MIGRATION_1_2 = new Migration(1, 2) {
        @Override
        public void migrate(SupportSQLiteDatabase database) {
            database.execSQL("ALTER TABLE Event ADD COLUMN dayAndHour TEXT");
        }
    };
    static final Migration MIGRATION_2_3 = new Migration(2, 3) {
        @Override
        public void migrate(SupportSQLiteDatabase database) {
            database.execSQL("DROP TABLE IF EXISTS Event");
            database.execSQL("CREATE TABLE IF NOT EXISTS Event (id INTEGER PRIMARY KEY NOT NULL, title TEXT, description TEXT, " +
                    "limitDate TEXT, startDayAndHour TEXT, endDayAndHour TEXT, notifications TEXT)");

        }
    };
    static final Migration MIGRATION_3_4 = new Migration(3, 4) {
        @Override
        public void migrate(SupportSQLiteDatabase database) {
            database.execSQL("CREATE TABLE IF NOT EXISTS Stats (id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                    "completedEvents INTEGER NOT NULL, missedEvents INTEGER NOT NULL, totalTimeSpent INTEGER NOT NULL)");

        }
    };

    // Adds long mirror columns for date-range queries. Pre-existing rows get 0 for both
    // (new rows from EventBuilder.build() populate them from the Calendar fields).
    static final Migration MIGRATION_6_7 = new Migration(6, 7) {
        @Override
        public void migrate(SupportSQLiteDatabase database) {
            database.execSQL("ALTER TABLE calendarEntry ADD COLUMN startMillis INTEGER NOT NULL DEFAULT 0");
            database.execSQL("ALTER TABLE calendarEntry ADD COLUMN endMillis INTEGER NOT NULL DEFAULT 0");
        }
    };

    static final Migration MIGRATION_7_8 = new Migration(7, 8) {
        @Override
        public void migrate(SupportSQLiteDatabase database) {
            database.execSQL("ALTER TABLE configuration ADD COLUMN notificationPermissionAskCount INTEGER NOT NULL DEFAULT 0");
            database.execSQL("ALTER TABLE configuration ADD COLUMN notificationPermissionLastAskedMillis INTEGER NOT NULL DEFAULT 0");
        }
    };

    // Phase 2 (uso de apps): añade las tablas app_rule (apps seguidas + campos de límite/bloqueo
    // reservados para Phases 3-4) y consent_record (acuse de la divulgación de Usage Access).
    // Migración aditiva (sólo CREATE TABLE) -> el histórico v9 (daily_stat / focus_event) se conserva.
    static final Migration MIGRATION_9_10 = new Migration(9, 10) {
        @Override
        public void migrate(SupportSQLiteDatabase database) {
            database.execSQL("CREATE TABLE IF NOT EXISTS app_rule (" +
                    "packageName TEXT NOT NULL PRIMARY KEY, tracked INTEGER NOT NULL DEFAULT 0, " +
                    "dailyLimitMinutes INTEGER NOT NULL DEFAULT 0, warnBeforeMinutes INTEGER NOT NULL DEFAULT 5, " +
                    "instantBlock INTEGER NOT NULL DEFAULT 0, blockedToday INTEGER NOT NULL DEFAULT 0, " +
                    "blockStyle INTEGER NOT NULL DEFAULT 0)");
            database.execSQL("CREATE TABLE IF NOT EXISTS consent_record (" +
                    "`key` TEXT NOT NULL PRIMARY KEY, acceptedAt INTEGER NOT NULL DEFAULT 0, " +
                    "disclosureVersion INTEGER NOT NULL DEFAULT 0)");
        }
    };

    // Phase 2 tareas (spec tasks-recurrence): recurrencia real basada en plantilla + ocurrencias
    // materializadas. Aditiva (sólo ADD COLUMN) -> el histórico de calendarEntry se conserva.
    //   isTemplate/templateId  -> fila-definición de la serie / vínculo ocurrencia->plantilla
    //   repetitionInterval     -> "cada X días" (default 1 para no romper filas legacy diarias)
    //   repetitionDays         -> bitmask de días de la semana (weekly)
    //   materializedUntilMillis-> marca de agua por plantilla (top-up idempotente)
    //   isDismissed            -> tarea retirada de las listas sin borrado (datos para stats)
    static final Migration MIGRATION_10_11 = new Migration(10, 11) {
        @Override
        public void migrate(SupportSQLiteDatabase database) {
            database.execSQL("ALTER TABLE calendarEntry ADD COLUMN isTemplate INTEGER NOT NULL DEFAULT 0");
            database.execSQL("ALTER TABLE calendarEntry ADD COLUMN templateId INTEGER NOT NULL DEFAULT 0");
            database.execSQL("ALTER TABLE calendarEntry ADD COLUMN repetitionInterval INTEGER NOT NULL DEFAULT 1");
            database.execSQL("ALTER TABLE calendarEntry ADD COLUMN repetitionDays INTEGER NOT NULL DEFAULT 0");
            database.execSQL("ALTER TABLE calendarEntry ADD COLUMN materializedUntilMillis INTEGER NOT NULL DEFAULT 0");
            database.execSQL("ALTER TABLE calendarEntry ADD COLUMN isDismissed INTEGER NOT NULL DEFAULT 0");
        }
    };

    // Phase 3 (spec projects-mvp): tabla `project` + columna `projectId` en calendarEntry —
    // los items de un proyecto son CalendarEntry (type task) normales, no una tabla propia
    // (decisión de datos del roadmap). Aditiva -> el histórico se conserva (regla #6).
    static final Migration MIGRATION_11_12 = new Migration(11, 12) {
        @Override
        public void migrate(SupportSQLiteDatabase database) {
            database.execSQL("CREATE TABLE IF NOT EXISTS project (" +
                    "id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, name TEXT, notes TEXT, " +
                    "status INTEGER NOT NULL DEFAULT 0, softDeadlineMillis INTEGER NOT NULL DEFAULT 0, " +
                    "colorIndex INTEGER NOT NULL DEFAULT 0, createdAtMillis INTEGER NOT NULL DEFAULT 0, " +
                    "completedAtMillis INTEGER NOT NULL DEFAULT 0)");
            database.execSQL("ALTER TABLE calendarEntry ADD COLUMN projectId INTEGER NOT NULL DEFAULT 0");
        }
    };

    // Phase 4 (spec focus-attribution): objetivo de minutos en la tarea + atribución de la sesión.
    //   calendarEntry.targetMinutes -> objetivo de concentración (0 = sin objetivo)
    //   focus_event.entryId         -> tarea/item a la que se atribuye la sesión (0 = genérica)
    // Aditiva (sólo ADD COLUMN) -> el histórico se conserva (regla #6).
    static final Migration MIGRATION_12_13 = new Migration(12, 13) {
        @Override
        public void migrate(SupportSQLiteDatabase database) {
            database.execSQL("ALTER TABLE calendarEntry ADD COLUMN targetMinutes INTEGER NOT NULL DEFAULT 0");
            database.execSQL("ALTER TABLE focus_event ADD COLUMN entryId INTEGER NOT NULL DEFAULT 0");
        }
    };

    // spec recurrence-calendar-visibility: flag por fila para sacarla de la pantalla de Calendario
    // sin sacarla de las listas de Home. Las filas ya existentes de una serie recurrente (plantillas,
    // sus ocurrencias y las repetitivas legacy aún sin adoptar) se marcan ocultas de golpe: el
    // comportamiento nuevo por defecto se aplica también a lo que ya había, que es justo el
    // calendario saturado que motivó el cambio. Las tareas sueltas y los eventos no se tocan.
    static final Migration MIGRATION_13_14 = new Migration(13, 14) {
        @Override
        public void migrate(SupportSQLiteDatabase database) {
            database.execSQL("ALTER TABLE calendarEntry ADD COLUMN hiddenInCalendar INTEGER NOT NULL DEFAULT 0");
            database.execSQL("UPDATE calendarEntry SET hiddenInCalendar = 1 " +
                    "WHERE isTemplate = 1 OR templateId != 0 " +
                    "OR (repetition != 0 AND type = 2)");
        }
    };

    // mejora-visual u1: datos nuevos de la mejora visual. Aditiva (ADD COLUMN ... NOT NULL DEFAULT 0 y
    // CREATE TABLE IF NOT EXISTS) -> no se pierde ninguna fila (regla #6). El SQL de app_usage_daily es
    // el createSql que Room exporta en app/schemas/.../15.json (si no coincide, la validación de Room
    // al abrir la BD falla). Rellenos con el instante de la migración:
    //   app_rule.limitSinceMillis        -> las reglas que ya tienen límite (no se sabe desde cuándo)
    //   calendarEntry.completedAtMillis  -> las filas ya hechas: su startMillis si lo tienen, si no ahora
    // focus_event.elapsedMin / pauseCount se quedan a 0 en el histórico: el dato no existía.
    static final Migration MIGRATION_14_15 = new Migration(14, 15) {
        @Override
        public void migrate(SupportSQLiteDatabase database) {
            migrate14To15(database, System.currentTimeMillis());
        }
    };

    static void migrate14To15(SupportSQLiteDatabase database, long nowMillis) {
        database.execSQL("CREATE TABLE IF NOT EXISTS `app_usage_daily` (`day` TEXT NOT NULL, " +
                "`packageName` TEXT NOT NULL, `minutes` INTEGER NOT NULL, " +
                "PRIMARY KEY(`day`, `packageName`))");
        database.execSQL("ALTER TABLE app_rule ADD COLUMN limitSinceMillis INTEGER NOT NULL DEFAULT 0");
        database.execSQL("ALTER TABLE focus_event ADD COLUMN elapsedMin INTEGER NOT NULL DEFAULT 0");
        database.execSQL("ALTER TABLE focus_event ADD COLUMN pauseCount INTEGER NOT NULL DEFAULT 0");
        database.execSQL("ALTER TABLE calendarEntry ADD COLUMN completedAtMillis INTEGER NOT NULL DEFAULT 0");
        database.execSQL("UPDATE app_rule SET limitSinceMillis = ? WHERE dailyLimitMinutes > 0",
                new Object[]{nowMillis});
        database.execSQL("UPDATE calendarEntry SET completedAtMillis = " +
                        "CASE WHEN startMillis > 0 THEN startMillis ELSE ? END WHERE isDone = 1",
                new Object[]{nowMillis});
    }

    // rediseno-proyectos (DB v16, spec §4): secciones, subtareas, etiquetas y áreas, y campos nuevos de
    // proyecto y de tarea. Aditiva (ADD COLUMN ... NOT NULL DEFAULT y CREATE TABLE IF NOT EXISTS) -> no se
    // pierde ninguna fila (regla #6). Los CREATE son los createSql que Room exporta en
    // app/schemas/.../16.json (si no coinciden, la validación de Room al abrir la BD falla). Rellenos:
    //   project_section -> una sección por proyecto existente, en la posición 0, con el nombre «Tareas»
    //                      en el idioma del móvil en ese momento (decisión del usuario d8)
    //   calendarEntry.sectionId -> todas las filas de ese proyecto (de cualquier tipo, plantillas
    //                      incluidas) apuntan a esa sección; las sueltas (projectId 0) se quedan a 0
    //   tag             -> las 4 etiquetas y las 4 áreas predefinidas (TagSeeds), en el mismo idioma
    // Es una fábrica y no un campo estático porque los nombres sembrados necesitan un Context.
    public static Migration migration15To16(final Context context) {
        final Context app = context.getApplicationContext() != null ? context.getApplicationContext() : context;
        return new Migration(15, 16) {
            @Override
            public void migrate(SupportSQLiteDatabase database) {
                migrate15To16(database, TagSeeds.sectionName(app), TagSeeds.build(app));
            }
        };
    }

    static void migrate15To16(SupportSQLiteDatabase database, String sectionName, List<Tag> seeds) {
        database.execSQL("ALTER TABLE project ADD COLUMN iconKey TEXT NOT NULL DEFAULT '"
                + Project.DEFAULT_ICON_KEY + "'");
        database.execSQL("ALTER TABLE project ADD COLUMN areaId INTEGER NOT NULL DEFAULT 0");
        database.execSQL("ALTER TABLE calendarEntry ADD COLUMN priority INTEGER NOT NULL DEFAULT 0");
        database.execSQL("ALTER TABLE calendarEntry ADD COLUMN tagId INTEGER NOT NULL DEFAULT 0");
        database.execSQL("ALTER TABLE calendarEntry ADD COLUMN sectionId INTEGER NOT NULL DEFAULT 0");
        database.execSQL("ALTER TABLE calendarEntry ADD COLUMN blockOnFocus INTEGER NOT NULL DEFAULT 0");
        database.execSQL("ALTER TABLE calendarEntry ADD COLUMN completionNote TEXT");
        database.execSQL("CREATE TABLE IF NOT EXISTS `project_section` (`id` INTEGER PRIMARY KEY "
                + "AUTOINCREMENT NOT NULL, `projectId` INTEGER NOT NULL, `name` TEXT, `position` INTEGER NOT NULL)");
        database.execSQL("CREATE TABLE IF NOT EXISTS `task_subtask` (`id` INTEGER PRIMARY KEY "
                + "AUTOINCREMENT NOT NULL, `entryId` INTEGER NOT NULL, `title` TEXT, `done` INTEGER NOT NULL, "
                + "`position` INTEGER NOT NULL)");
        database.execSQL("CREATE TABLE IF NOT EXISTS `tag` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, "
                + "`name` TEXT, `iconKey` TEXT, `colorKey` TEXT, `kind` INTEGER NOT NULL, "
                + "`position` INTEGER NOT NULL)");

        database.execSQL("INSERT INTO project_section (projectId, name, position) "
                + "SELECT id, ?, 0 FROM project ORDER BY id", new Object[]{sectionName});
        database.execSQL("UPDATE calendarEntry SET sectionId = (SELECT s.id FROM project_section s "
                + "WHERE s.projectId = calendarEntry.projectId AND s.position = 0) "
                + "WHERE projectId != 0 AND projectId IN (SELECT projectId FROM project_section)");
        insertTags(database, seeds);
    }

    // bloqueo-por-tramos (DB v17): reglas con limites por tramo. Cada app_rule con dailyLimitMinutes > 0
    // pasa a una limit_rule (enabled 1, warnBeforeMinutes copiado, createdAtMillis = limitSinceMillis o la
    // hora de la migracion si era 0) y un usage_limit de 24 h; se siembra la regla @phone apagada (30 min
    // cada 1 h). app_rule conserva todas sus columnas (las de legado ya no se leen fuera de aqui).
    // Fabrica publica que delega en un metodo estatico de paquete, como migration15To16.
    public static Migration migration16To17() {
        return new Migration(16, 17) {
            @Override
            public void migrate(SupportSQLiteDatabase database) {
                migrate16To17(database, System.currentTimeMillis());
            }
        };
    }

    static void migrate16To17(SupportSQLiteDatabase database, long nowMillis) {
        database.execSQL("CREATE TABLE IF NOT EXISTS `limit_rule` (`target` TEXT NOT NULL, "
                + "`enabled` INTEGER NOT NULL, `warnBeforeMinutes` INTEGER NOT NULL, `daysMask` INTEGER NOT NULL, "
                + "`startMinute` INTEGER NOT NULL, `endMinute` INTEGER NOT NULL, `createdAtMillis` INTEGER NOT NULL, "
                + "PRIMARY KEY(`target`))");
        database.execSQL("CREATE TABLE IF NOT EXISTS `usage_limit` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, "
                + "`target` TEXT NOT NULL, `minutes` INTEGER NOT NULL, `periodHours` INTEGER NOT NULL)");
        database.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS `index_usage_limit_target_periodHours` "
                + "ON `usage_limit` (`target`, `periodHours`)");
        database.execSQL("CREATE TABLE IF NOT EXISTS `limit_pause` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, "
                + "`target` TEXT NOT NULL, `minutes` INTEGER NOT NULL, `periodHours` INTEGER NOT NULL, "
                + "`startedAtMillis` INTEGER NOT NULL, `releaseAtMillis` INTEGER NOT NULL)");

        database.execSQL("INSERT INTO limit_rule (target, enabled, warnBeforeMinutes, daysMask, startMinute, "
                + "endMinute, createdAtMillis) SELECT packageName, 1, warnBeforeMinutes, 127, 0, 1440, "
                + "CASE WHEN limitSinceMillis > 0 THEN limitSinceMillis ELSE ? END "
                + "FROM app_rule WHERE dailyLimitMinutes > 0", new Object[]{nowMillis});
        database.execSQL("INSERT INTO usage_limit (target, minutes, periodHours) "
                + "SELECT packageName, dailyLimitMinutes, 24 FROM app_rule WHERE dailyLimitMinutes > 0");
        insertPhoneRule(database, nowMillis);
    }

    // calendario-items-pulido (DB v18): fecha límite de las tareas. Aditiva (ADD COLUMN ... NOT NULL
    // DEFAULT 0) -> no se pierde ninguna fila (regla #6); 0 = sin fecha límite, así que no hay relleno.
    static final Migration MIGRATION_17_18 = new Migration(17, 18) {
        @Override
        public void migrate(SupportSQLiteDatabase database) {
            database.execSQL("ALTER TABLE calendarEntry ADD COLUMN deadlineMillis INTEGER NOT NULL DEFAULT 0");
        }
    };

    // bloqueo por tramos, pantalla (DB v19): solo datos, el esquema no cambia. Desde aquí cualquier regla
    // encendida pausa, sin mirar app_rule. Una app con límite que se dejó de seguir conservaba su regla
    // muda: se borra para que no empiece a pausar sola. Las pausas no se tocan.
    static final Migration MIGRATION_18_19 = new Migration(18, 19) {
        @Override
        public void migrate(SupportSQLiteDatabase database) {
            String untracked = " WHERE target IN (SELECT packageName FROM app_rule WHERE tracked = 0)";
            database.execSQL("DELETE FROM usage_limit" + untracked);
            database.execSQL("DELETE FROM limit_rule" + untracked);
        }
    };

    // calendario-del-movil (DB v20): vínculo de una entrada con un evento del calendario del móvil.
    // Aditiva: las filas que había nacen sin vínculo (externalEventId 0).
    static final Migration MIGRATION_19_20 = new Migration(19, 20) {
        @Override
        public void migrate(SupportSQLiteDatabase database) {
            database.execSQL("ALTER TABLE calendarEntry ADD COLUMN externalEventId INTEGER NOT NULL DEFAULT 0");
            database.execSQL("ALTER TABLE calendarEntry ADD COLUMN externalBeginMillis INTEGER NOT NULL DEFAULT 0");
            database.execSQL("ALTER TABLE calendarEntry ADD COLUMN externalSyncId TEXT");
            database.execSQL("ALTER TABLE calendarEntry ADD COLUMN exportedToPhone INTEGER NOT NULL DEFAULT 0");
            database.execSQL("CREATE INDEX IF NOT EXISTS index_calendarEntry_externalEventId_externalBeginMillis "
                    + "ON calendarEntry (externalEventId, externalBeginMillis)");
        }
    };

    // pomodoro-obligatorio: tareas que solo se completan con Pomodoro. Las que ya existian, no.
    static final Migration MIGRATION_20_21 = new Migration(20, 21) {
        @Override
        public void migrate(SupportSQLiteDatabase database) {
            database.execSQL("ALTER TABLE calendarEntry ADD COLUMN pomodoroOnly INTEGER NOT NULL DEFAULT 0");
        }
    };

    // pausas-y-avisos (DB v22): una pausa que el usuario corta (quita la regla, la apaga o sube el limite)
    // queda registrada. Las que ya estaban en curso sin una regla que las pida se cortan aqui: hasta v21
    // seguian tapando la app hasta su hora.
    static final Migration MIGRATION_21_22 = new Migration(21, 22) {
        @Override
        public void migrate(SupportSQLiteDatabase database) {
            migrate21To22(database, System.currentTimeMillis());
        }
    };

    static void migrate21To22(SupportSQLiteDatabase database, long nowMillis) {
        database.execSQL("ALTER TABLE limit_pause ADD COLUMN endedAtMillis INTEGER NOT NULL DEFAULT 0");
        database.execSQL("ALTER TABLE limit_pause ADD COLUMN endReason INTEGER NOT NULL DEFAULT 0");
        database.execSQL("UPDATE limit_pause SET endedAtMillis = ?, endReason = CASE "
                + "WHEN target NOT IN (SELECT target FROM limit_rule) THEN " + LimitPauseEntity.END_RULE_REMOVED
                + " WHEN target IN (SELECT target FROM limit_rule WHERE enabled = 0) THEN "
                + LimitPauseEntity.END_RULE_OFF + " ELSE " + LimitPauseEntity.END_RULE_EDITED + " END "
                + "WHERE releaseAtMillis > ? AND NOT EXISTS (SELECT 1 FROM limit_rule r "
                + "JOIN usage_limit l ON l.target = r.target WHERE r.target = limit_pause.target "
                + "AND r.enabled = 1 AND l.periodHours = limit_pause.periodHours "
                + "AND l.minutes <= limit_pause.minutes)", new Object[]{nowMillis, nowMillis});
    }

    // El modo ciclos pasa a ser opcional y antes venia encendido: se apaga una vez al actualizar. Solo datos.
    static final Migration MIGRATION_22_23 = new Migration(22, 23) {
        @Override
        public void migrate(SupportSQLiteDatabase database) {
            database.execSQL("UPDATE configuration SET homeIsAutoCycle = 0");
        }
    };

    // La regla de todo el movil (D-B13): apagada, 30 minutos cada hora. Migracion 16 -> 17 y base nueva.
    static void insertPhoneRule(SupportSQLiteDatabase database, long nowMillis) {
        database.execSQL("INSERT OR IGNORE INTO limit_rule (target, enabled, warnBeforeMinutes, daysMask, "
                + "startMinute, endMinute, createdAtMillis) VALUES ('@phone', 0, 5, 127, 0, 1440, ?)",
                new Object[]{nowMillis});
        database.execSQL("INSERT OR IGNORE INTO usage_limit (target, minutes, periodHours) "
                + "VALUES ('@phone', 30, 1)");
    }

    // Inserta las etiquetas y áreas predefinidas (migración 15 -> 16 y base nueva).
    static void insertTags(SupportSQLiteDatabase database, List<Tag> tags) {
        for (Tag t : tags) {
            database.execSQL("INSERT INTO tag (name, iconKey, colorKey, kind, position) VALUES (?, ?, ?, ?, ?)",
                    new Object[]{t.name, t.iconKey, t.colorKey, t.kind, t.position});
        }
    }

    // rediseno-proyectos (DB v16): una instalación nueva nace con las mismas etiquetas y áreas que deja
    // la migración, con los nombres en el idioma del Context que recibe el builder (nunca uno fijo).
    // onCreate solo corre al crear la base (las tablas ya existen y están vacías).
    public static RoomDatabase.Callback seedCallback(final Context context) {
        final Context app = context.getApplicationContext() != null ? context.getApplicationContext() : context;
        return new RoomDatabase.Callback() {
            @Override
            public void onCreate(SupportSQLiteDatabase db) {
                insertTags(db, TagSeeds.build(app));
                insertPhoneRule(db, System.currentTimeMillis());
            }
        };
    }
}
