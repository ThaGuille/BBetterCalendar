package com.example.bbettercalendar.welcome;

import android.content.Context;
import android.content.SharedPreferences;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.lifecycle.LiveData;
import androidx.lifecycle.MutableLiveData;

import javax.inject.Inject;
import javax.inject.Singleton;

import dagger.hilt.android.qualifiers.ApplicationContext;

/**
 * Por dónde va la bienvenida y lo que contestó la persona. Lecturas y escrituras mínimas ({@code apply()}
 * escribe de fondo), así que vale desde el hilo principal. Quien ya usaba la app no tiene nada guardado:
 * ni bienvenida, ni oferta de cuenta, ni «Primeros pasos».
 */
@Singleton
public class WelcomePrefs {

    private static final String FILE = "welcome";
    private static final String PENDING = "pending";
    private static final String STEP = "step";
    private static final String GOAL = "goal";
    private static final String HOUR = "hour_minutes";
    private static final String APPOINTMENT_ID = "appointment_task_id";
    private static final String APPOINTMENT_AT = "appointment_at";
    private static final String NOTICE_ASKED = "notice_asked";
    private static final String FINISHED_AT = "finished_at";
    private static final String TASK_ID = "first_task_id";
    private static final String TITLE = "session_title";
    private static final String MINUTES = "session_minutes";
    private static final String PROJECT_ID = "session_project_id";
    private static final String PROJECT_NAME = "session_project_name";
    private static final String SESSION_RUNNING = "session_running";
    private static final String SESSION_ENDED = "session_ended";
    private static final String SESSION_COMPLETED = "session_completed";
    private static final String ACCOUNT_OFFERED = "account_offered";
    private static final String PLAN_OFFERED = "plan_offered";
    private static final String PLANNED = "planned";
    private static final String CARD_CLOSED = "first_steps_closed";

    public static final int DEFAULT_MINUTES = 10;

    private final SharedPreferences prefs;
    private final MutableLiveData<Boolean> changes = new MutableLiveData<>(true);

    @Inject
    public WelcomePrefs(@ApplicationContext Context context) {
        prefs = context.getSharedPreferences(FILE, Context.MODE_PRIVATE);
    }

    /** Emite al suscribirse y cada vez que cambia algo de lo que enseña «Primeros pasos». */
    public LiveData<Boolean> getChanges() {
        return changes;
    }

    // ---- la bienvenida ----

    /** SplashActivity, antes de sembrar la base: es una instalación nueva. */
    public void markFreshInstall() {
        // clear(): una copia de seguridad puede traer las respuestas de otro móvil sin su base de datos.
        prefs.edit().clear().putBoolean(PENDING, true).apply();
    }

    /** Solo pruebas en debug: como quien ya usaba la app. */
    public void forget() {
        prefs.edit().clear().apply();
    }

    public boolean isPending() {
        return prefs.getBoolean(PENDING, false);
    }

    /** Terminada o saltada. */
    public void finish(long nowMillis) {
        if (!isPending()) return;
        prefs.edit().putBoolean(PENDING, false).putLong(FINISHED_AT, nowMillis).remove(STEP).apply();
        changes.postValue(true);
    }

    /** 0 = no ha pasado por la bienvenida. */
    public long finishedAt() {
        return prefs.getLong(FINISHED_AT, 0L);
    }

    @NonNull
    public WelcomeSteps.Step step() {
        return WelcomeSteps.restore(prefs.getString(STEP, null), goal() != null);
    }

    public void setStep(@NonNull WelcomeSteps.Step step) {
        prefs.edit().putString(STEP, step.name()).apply();
    }

    // ---- respuestas ----

    @Nullable
    public WelcomeGoal goal() {
        return WelcomeGoal.of(prefs.getString(GOAL, null));
    }

    public void setGoal(@NonNull WelcomeGoal goal) {
        prefs.edit().putString(GOAL, goal.name()).apply();
        changes.postValue(true);
    }

    public int hourMinutes() {
        return SessionTimes.clamp(prefs.getInt(HOUR, SessionTimes.AFTERNOON));
    }

    public void setHourMinutes(int minutes) {
        prefs.edit().putInt(HOUR, SessionTimes.clamp(minutes)).apply();
    }

    /** La tarea que avisa a la hora prometida, o 0. Ver {@link WelcomeSetup#bookNotice()}. */
    public int appointmentId() {
        return prefs.getInt(APPOINTMENT_ID, 0);
    }

    /** Para cuándo se puso: si la tarea ya no está a esa hora, la ha movido la persona. */
    public long appointmentAt() {
        return prefs.getLong(APPOINTMENT_AT, 0L);
    }

    public void setAppointment(int taskId, long atMillis) {
        prefs.edit().putInt(APPOINTMENT_ID, taskId).putLong(APPOINTMENT_AT, atMillis).apply();
    }

    /** True solo la primera vez: contestar a los avisos en la bienvenida cuenta como un ofrecimiento, no más. */
    public boolean countNoticeAsk() {
        if (prefs.getBoolean(NOTICE_ASKED, false)) return false;
        prefs.edit().putBoolean(NOTICE_ASKED, true).apply();
        return true;
    }

    // ---- la primera sesión ----

    public void setSession(int taskId, @NonNull String title, int minutes, int projectId) {
        prefs.edit().putInt(TASK_ID, taskId).putString(TITLE, title).putInt(MINUTES, minutes)
                .putInt(PROJECT_ID, projectId).apply();
    }

    public int sessionTaskId() {
        return prefs.getInt(TASK_ID, 0);
    }

    /** Lo que eligió para la primera sesión, o null si no eligió nada. */
    @Nullable
    public String sessionTitle() {
        return prefs.getString(TITLE, null);
    }

    public int sessionMinutes() {
        return prefs.getInt(MINUTES, DEFAULT_MINUTES);
    }

    public int sessionProjectId() {
        return prefs.getInt(PROJECT_ID, 0);
    }

    /** El proyecto que quería acabar, o null. */
    @Nullable
    public String sessionProjectName() {
        return prefs.getString(PROJECT_NAME, null);
    }

    public void setSessionProjectName(@Nullable String name) {
        prefs.edit().putString(PROJECT_NAME, name).apply();
    }

    // ---- después ----

    /** Hay una sesión en marcha. Se guarda porque puede acabar sin pantalla que lo vea: app cerrada o en segundo plano. */
    public boolean isSessionRunning() {
        return prefs.getBoolean(SESSION_RUNNING, false);
    }

    public void setSessionRunning(boolean running) {
        if (finishedAt() == 0L || running == isSessionRunning()) return;
        prefs.edit().putBoolean(SESSION_RUNNING, running).apply();
    }

    /** Una sesión ha acabado, completa o cortada. Solo importa a quien ha pasado por la bienvenida. */
    public void sessionEnded() {
        if (finishedAt() != 0L) put(SESSION_ENDED, true);
    }

    /** Ha completado una concentración. */
    public void focusCompleted() {
        if (finishedAt() != 0L) put(SESSION_COMPLETED, true);
    }

    /** Aún no se le ha propuesto la siguiente sesión: la primera no lleva más celebración que la suya. */
    public boolean isFirstSession() {
        return finishedAt() != 0L && !prefs.getBoolean(PLAN_OFFERED, false);
    }

    public boolean isSessionCompleted() {
        return prefs.getBoolean(SESSION_COMPLETED, false);
    }

    @NonNull
    public FollowUp.Next followUp(boolean canOfferAccount) {
        return FollowUp.next(prefs.getBoolean(SESSION_ENDED, false), isSessionCompleted(), canOfferAccount,
                prefs.getBoolean(ACCOUNT_OFFERED, false), prefs.getBoolean(PLAN_OFFERED, false));
    }

    public void accountOffered() {
        put(ACCOUNT_OFFERED, true);
    }

    public void planOffered() {
        put(PLAN_OFFERED, true);
    }

    public boolean isPlanned() {
        return prefs.getBoolean(PLANNED, false);
    }

    public void planned() {
        put(PLANNED, true);
    }

    public boolean isCardClosed() {
        return prefs.getBoolean(CARD_CLOSED, false);
    }

    public void closeCard() {
        put(CARD_CLOSED, true);
    }

    private void put(String key, boolean value) {
        prefs.edit().putBoolean(key, value).apply();
        changes.postValue(true);
    }
}
