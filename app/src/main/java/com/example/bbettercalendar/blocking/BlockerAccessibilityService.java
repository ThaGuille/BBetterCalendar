package com.example.bbettercalendar.blocking;

import android.accessibilityservice.AccessibilityService;
import android.content.ComponentName;
import android.content.Intent;
import android.content.pm.ApplicationInfo;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.graphics.PixelFormat;
import android.os.Handler;
import android.os.Looper;
import android.view.ContextThemeWrapper;
import android.view.LayoutInflater;
import android.view.View;
import android.view.WindowManager;
import android.view.accessibility.AccessibilityEvent;
import android.view.inputmethod.InputMethodInfo;
import android.view.inputmethod.InputMethodManager;
import android.widget.ImageView;
import android.widget.TextView;

import androidx.lifecycle.LiveData;
import androidx.lifecycle.Observer;

import com.example.bbettercalendar.R;
import com.example.bbettercalendar.ui.common.widget.ProgressRingView;
import com.example.bbettercalendar.database.IoExecutor;
import com.example.bbettercalendar.helpers.FormatHelper;
import com.example.bbettercalendar.limits.LimitClock;
import com.example.bbettercalendar.limits.LimitClocks;
import com.example.bbettercalendar.limits.RuleSpec;
import com.example.bbettercalendar.limits.data.LimitRulesRepository;
import com.example.bbettercalendar.stats.AppRule;
import com.example.bbettercalendar.stats.AppRuleDAO;

import java.util.Collections;
import java.util.Date;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TimeZone;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutorService;

import javax.inject.Inject;

import dagger.hilt.android.AndroidEntryPoint;

// Servicio de Accesibilidad que hace cumplir los límites diarios (Phase 4a). Sólo escucha
// TYPE_WINDOW_STATE_CHANGED: cuando una app entra en primer plano, pregunta al motor si superó su
// límite (consulta EN VIVO, no el poll con lag de Phase 3) y, si procede, dibuja una portada de
// pantalla completa (TYPE_ACCESSIBILITY_OVERLAY). Si el overlay no puede engancharse, cae a
// GLOBAL_ACTION_HOME (rebote a inicio). No lee ni transmite contenido de pantalla — sólo el nombre
// del paquete en primer plano. La decisión pesada corre en un executor (regla #3); addView/removeView
// vuelven al hilo principal.
@AndroidEntryPoint
public class BlockerAccessibilityService extends AccessibilityService {

    @Inject AppRuleDAO appRuleDao;
    @Inject LimitRulesRepository limitRules;
    @Inject @IoExecutor ExecutorService executor;

    private Handler mainHandler;
    private WindowManager windowManager;
    private BlockDecisionEngine engine;

    // Bloqueo por tramos (F1): reglas nuevas (limit_rule + usage_limit) y, para el puente P-01, las
    // apps seguidas con el interruptor antiguo instantBlock. Ambas se observan desde el hilo
    // principal y se retiran en teardown().
    private LiveData<List<RuleSpec>> limitRuleList;
    private Observer<List<RuleSpec>> limitRuleObserver;
    private LiveData<List<AppRule>> trackedRules;
    private Observer<List<AppRule>> trackedObserver;

    // Marcador por defecto + pantalla(s) de llamada, resueltos al conectar (exentos del móvil, P-02).
    private Set<String> dialerPackages = Collections.emptySet();

    private View coverView;
    private String coveredPackage;

    // Cierre estando dentro (bloqueo F1): un único temporizador para la app que está delante. Lo
    // alimentan solo las ventanas reales (ya pasadas por isNoise e isActivityWindow); su disparo
    // consulta el uso en el executor y pide la portada en el hilo principal. Se para en teardown().
    private ExhaustionTimer exhaustionTimer;
    // Orden de los eventos de ventana (hilo principal): el executor es un pool, así que dos
    // decisiones pueden volver desordenadas; la de una ventana anterior a la ya aplicada se descarta
    // para que ni la portada ni el temporizador sigan a una app que ya no está delante.
    private long eventSeq;
    private long appliedSeq;

    // Se pone a true al arrancar teardown() (onDestroy/onUnbind, hilo principal). Una decisión que
    // ya estaba en curso en el executor cuando arrancó el teardown termina y hace mainHandler.post()
    // DESPUÉS de que teardown() ya haya corrido: sin esta guarda, ese post podría enganchar una
    // portada nueva vía un WindowManager atado a un servicio ya desvinculado -> portada huérfana que
    // nadie vuelve a retirar (su propio botón Cerrar llama a performGlobalAction en un servicio ya
    // destruido). Se comprueba dentro del propio Runnable posteado, en el hilo principal.
    private volatile boolean destroyed;

    // Paquetes de teclados (IME) instalados: sus ventanas emiten TYPE_WINDOW_STATE_CHANGED sin que
    // el usuario haya cambiado de app — se ignoran (ver isNoise). Se resuelven una vez al conectar.
    private Set<String> imePackages = Collections.emptySet();

    // Launcher + asistente resueltos al conectar; base del conjunto exento del modo bloqueo total.
    private Set<String> systemExemptPackages = Collections.emptySet();
    // Escucha de FocusAllowlist (u10). Retiene el listener (SharedPreferences lo guarda débil);
    // se cancela en teardown().
    private FocusAllowlist.Subscription allowlistSubscription;

    @Override
    protected void onServiceConnected() {
        super.onServiceConnected();
        mainHandler = new Handler(Looper.getMainLooper());
        windowManager = (WindowManager) getSystemService(WINDOW_SERVICE);
        engine = new BlockDecisionEngine(this, limitRules);
        final Handler timerHandler = mainHandler;
        exhaustionTimer = new ExhaustionTimer(
                new ExhaustionTimer.Scheduler() {
                    @Override
                    public void schedule(Runnable task, long delayMillis) {
                        timerHandler.postDelayed(task, delayMillis);
                    }

                    @Override
                    public void cancel(Runnable task) {
                        timerHandler.removeCallbacks(task);
                    }
                },
                executor, timerHandler::post, engine::decide, this::onExhausted);

        InputMethodManager imm = (InputMethodManager) getSystemService(INPUT_METHOD_SERVICE);
        Set<String> imes = new HashSet<>();
        if (imm != null) {
            for (InputMethodInfo info : imm.getInputMethodList()) {
                imes.add(info.getPackageName());
            }
        }
        imePackages = imes;

        // OJO: resolveActivity(MATCH_DEFAULT_ONLY), NO queryIntentActivities. queryIntentActivities
        // devuelve TODO paquete que pueda manejar HOME, y en AOSP/emuladores eso incluye la
        // FallbackHome de Settings (com.android.settings) -- exentar por ese resultado eximía TODA
        // la app de Ajustes del bloqueo, no sólo su pantalla de inicio de respaldo (visto en pruebas
        // manuales: Ajustes se abría sin portada con el modo bloqueo total activo). resolveActivity
        // con MATCH_DEFAULT_ONLY sólo devuelve el launcher REALMENTE seleccionado por defecto.
        Set<String> homePackages = ExemptPackages.resolveHomeAndAssist(this);
        // u10: exentos = launcher + asistente (los de arriba) ∪ apps siempre permitidas del usuario
        // (FocusAllowlist). La lista se escucha mientras el servicio está conectado y el conjunto se
        // recalcula en cada cambio, así que quitar una app la vuelve a bloquear sin reconectar.
        systemExemptPackages = Collections.unmodifiableSet(homePackages);
        dialerPackages = Collections.unmodifiableSet(ExemptPackages.resolveDialerAndCallScreens(this));
        applyExemptions(FocusAllowlist.get(this));
        if (allowlistSubscription != null) allowlistSubscription.cancel();
        allowlistSubscription = FocusAllowlist.observe(this, this::applyExemptions);

        // El servicio comparte proceso con la app (sin android:process): si el proceso muere con el
        // modo bloqueo total armado, no queda ningún timer vivo para desarmarlo -> "kill-trap" que
        // dejaría el teléfono bloqueado. El sistema reconecta este servicio al reiniciar el proceso,
        // así que limpiar aquí es el punto de auto-sanación. Una sesión en curso lo vuelve a activar
        // DESPUÉS de esta línea (FocusSessionViewModel sólo lo pone a true mientras el
        // timer corre, con el servicio ya conectado), así que esto nunca corta un bloqueo real.
        FocusBlockState.setActive(this, false);

        // observeForever desde el hilo principal (onServiceConnected lo es); se retiran en teardown().
        // Las reglas salen del repositorio nuevo (única puerta a limit_rule / usage_limit).
        limitRuleList = limitRules.observeAll();
        limitRuleObserver = rules -> engine.setRules(rules);
        limitRuleList.observeForever(limitRuleObserver);
        // Puente P-01 (hasta F2): una regla de app solo pausa si la app está seguida y con
        // "bloquear al llegar al límite" (columna instantBlock) encendido, como hasta ahora.
        trackedRules = appRuleDao.observeTracked();
        trackedObserver = rules -> {
            Set<String> instant = new HashSet<>();
            if (rules != null) {
                for (AppRule rule : rules) {
                    if (rule.enforceAtLimit) instant.add(rule.packageName);
                }
            }
            engine.setInstantBlockPackages(instant);
        };
        trackedRules.observeForever(trackedObserver);
    }

    // Recalcula los dos conjuntos exentos con la lista de apps siempre permitidas: el del modo
    // bloqueo total (launcher + asistente + lista, como siempre) y el del móvil (P-02: además
    // BBetter, teclados, interfaz del sistema, marcador y pantalla de llamada).
    private void applyExemptions(Set<String> allowed) {
        if (engine == null) return;
        engine.setFocusExemptPackages(ExemptPackages.focusExempt(systemExemptPackages, allowed));
        engine.setPhoneExemptPackages(ExemptPackages.phoneExempt(getPackageName(),
                systemExemptPackages, imePackages, dialerPackages, allowed));
    }

    @Override
    public void onAccessibilityEvent(AccessibilityEvent event) {
        if (event == null || event.getEventType() != AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED) {
            return;
        }
        CharSequence pkgCs = event.getPackageName();
        if (pkgCs == null) return;
        final String fg = pkgCs.toString();
        final CharSequence className = event.getClassName();
        // executor es un singleton inyectado (@IoExecutor) -- nunca es null; destroyed marca si el
        // servicio ya está en teardown (mismo propósito que la antigua guarda "executor == null").
        if (engine == null || destroyed) return;
        if (isNoise(fg, className)) return;
        final long seq = ++eventSeq;

        executor.execute(() -> {
            // Sólo una ventana que sea una Activity REAL del paquete cuenta como "el usuario cambió
            // de app". La consulta a PackageManager es I/O -> aquí en el executor, no en el hilo
            // principal (regla #3).
            if (!isActivityWindow(fg, className)) return;
            BlockDecisionEngine.Decision decision = engine.decide(fg);
            mainHandler.post(() -> {
                if (destroyed) return;
                // Ya se aplicó una ventana posterior: esta app ya no está delante.
                if (seq < appliedSeq) return;
                appliedSeq = seq;
                // Cambio de ventana: cancela el temporizador anterior y, si la app sigue libre con
                // un límite aplicable, programa el cierre para su agotamiento previsto.
                exhaustionTimer.onForeground(fg, decision);
                if (decision.block) {
                    showCover(fg, decision);
                } else if (coveredPackage != null && !coveredPackage.equals(fg)) {
                    // El usuario salió de la app cubierta (inicio / otra app) -> retirar la portada.
                    removeCover();
                }
            });
        });
    }

    // El temporizador se disparó y el uso real ya agota el límite de la app que sigue delante (el
    // temporizador descarta el resultado si hubo cambio de ventana mientras se consultaba). Hilo
    // principal.
    private void onExhausted(String packageName, BlockDecisionEngine.Decision decision) {
        if (destroyed) return;
        showCover(packageName, decision);
    }

    @Override
    public void onInterrupt() {
        // Sin acción: no procesamos gestos ni feedback continuo.
    }

    // Eventos de ventana que NO significan "el usuario cambió de app". Si se dejaran pasar, la rama
    // de removeCover() los tomaría por una salida de la app cubierta y retiraría la portada:
    //  - Nuestra PROPIA portada al engancharse: addView(TYPE_ACCESSIBILITY_OVERLAY) emite un
    //    TYPE_WINDOW_STATE_CHANGED con nuestro paquete y el className del layout raíz (no de una
    //    Activity nuestra) -> el servicio se quitaba su propia portada un instante después de
    //    ponerla (el icono 🚫 parpadeaba y la app seguía usable). Una Activity NUESTRA real en
    //    primer plano sí pasa (className empieza por nuestro paquete) y retira la portada.
    //  - System UI (persiana de notificaciones, transiciones de recents): abrirla no es salir.
    //  - El teclado: la app cubierta conserva el foco (la portada es FLAG_NOT_FOCUSABLE) y puede
    //    abrir el IME justo al arrancar; la ventana del IME no es un cambio de app.
    private boolean isNoise(String pkg, CharSequence className) {
        if ("com.android.systemui".equals(pkg)) return true;
        if (imePackages.contains(pkg)) return true;
        // OJO: className viene del namespace (com.example.bbettercalendar.*), que tras el rename de
        // applicationId (Phase 4b) YA NO coincide con getPackageName() (io.github.thaguille...). Hay
        // que comparar contra el namespace, no contra el applicationId: si no, una Activity NUESTRA
        // real en primer plano no se reconocería y la portada se quedaría pegada sobre BBetter.
        if (getPackageName().equals(pkg)) {
            // R está generado en el namespace (com.example.bbettercalendar), que es lo que prefijan
            // los className de NUESTRAS Activities — no getPackageName() (el applicationId renombrado).
            // R.class.getPackage() puede devolver null según el ClassLoader (no garantizado en
            // Android) -> se deriva del nombre de clase, que nunca es null, en vez de reflexión.
            String rClassName = R.class.getName();
            String namespace = rClassName.substring(0, rClassName.lastIndexOf('.'));
            return className == null || !className.toString().startsWith(namespace);
        }
        return false;
    }

    // Caché (paquete/clase -> ¿es una Activity real?) para no golpear PackageManager en cada
    // evento. Desde la consolidación T1, @IoExecutor es un pool de varios hilos (no uno solo),
    // así que necesita ser thread-safe -> ConcurrentHashMap.
    private final Map<String, Boolean> activityWindowCache = new ConcurrentHashMap<>();

    // ¿El className del evento es una Activity REAL declarada en el paquete? Los launchers y el
    // buscador de Google emiten TYPE_WINDOW_STATE_CHANGED por ventanas TRANSITORIAS (widgets,
    // overlays, className de View o null) durante cada transición de app, SIN que el usuario haya
    // cambiado de app de verdad. Tratarlos como cambio de app causaba dos bugs vistos en uso real:
    //  - portada fantasma "Google" al salir a inicio (la ventana transitoria de
    //    googlequicksearchbox se cubría si la exención de ASSIST no resolvía a ese paquete, p. ej.
    //    con Gemini como asistente por defecto);
    //  - portada retirada al segundo de cubrir una app bloqueada (el evento transitorio de un
    //    paquete exento llegaba después, decidía block=false con paquete distinto y disparaba
    //    removeCover() mientras la app bloqueada seguía delante y usable, porque la portada es
    //    FLAG_NOT_FOCUSABLE y la app nunca se pausó).
    // Visibilidad de paquetes (API 30+): getActivityInfo sólo ve paquetes declarados en <queries>
    // (apps con Activity LAUNCHER/HOME/ASSIST). Un paquete invisible se trata como transitorio
    // (no se bloquea) — aceptable: sin Activity de launcher el usuario no puede "usarlo".
    private boolean isActivityWindow(String pkg, CharSequence className) {
        if (className == null) return false;
        String key = pkg + "/" + className;
        Boolean cached = activityWindowCache.get(key);
        if (cached != null) return cached;
        boolean isActivity;
        try {
            getPackageManager().getActivityInfo(new ComponentName(pkg, className.toString()), 0);
            isActivity = true;
        } catch (PackageManager.NameNotFoundException e) {
            isActivity = false;
        }
        activityWindowCache.put(key, isActivity);
        return isActivity;
    }

    // --- portada de bloqueo ---

    private void showCover(String packageName, BlockDecisionEngine.Decision decision) {
        final long usedMillis = decision.usedMillis;
        final boolean focusMode = decision.focusMode;
        final int limitMinutes = decision.limitMinutes;
        if (coverView != null) {
            if (packageName.equals(coveredPackage)) return; // ya cubierta
            removeCover();
        }

        // u23: el contexto del servicio no tiene el tema de la app; se envuelve para que cualquier
        // ?attr de los drawables del overlay resuelva (los colores del layout ya son explícitos).
        LayoutInflater inflater = LayoutInflater.from(new ContextThemeWrapper(this, R.style.Theme_BBetter));
        View view = inflater.inflate(R.layout.view_block_cover, null);

        TextView label = view.findViewById(R.id.block_cover_app_label);
        label.setText(labelFor(packageName));
        ImageView appIcon = view.findViewById(R.id.block_cover_app_icon);
        try {
            appIcon.setImageDrawable(getPackageManager().getApplicationIcon(packageName));
        } catch (PackageManager.NameNotFoundException e) {
            appIcon.setVisibility(View.GONE);
        }
        TextView title = view.findViewById(R.id.block_cover_title);
        TextView subtitle = view.findViewById(R.id.block_cover_subtitle);
        TextView note = view.findViewById(R.id.block_cover_note);
        ProgressRingView ring = view.findViewById(R.id.block_cover_ring);
        if (focusMode) {
            title.setText(R.string.block_cover_focus_title);
            subtitle.setText(R.string.block_cover_focus_subtitle);
            note.setText(R.string.block_cover_finish_pomodoro);
            ring.setVisibility(View.GONE);
        } else {
            title.setText(R.string.block_cover_title);
            if (limitMinutes > 0) {
                subtitle.setText(getString(R.string.block_cover_usage_of_limit,
                        FormatHelper.formatDuration(usedMillis),
                        FormatHelper.formatDuration(limitMinutes * 60_000L)));
                long pct = Math.min(100L, usedMillis * 100L / (limitMinutes * 60_000L));
                ring.setProgress((int) pct, true);
            } else {
                subtitle.setText(getString(R.string.block_cover_subtitle,
                        FormatHelper.formatDuration(usedMillis)));
                ring.setVisibility(View.GONE);
            }
            note.setText(backNote(decision.releaseAtMillis));
        }
        view.findViewById(R.id.block_cover_close).setOnClickListener(v -> {
            removeCover();
            performGlobalAction(GLOBAL_ACTION_HOME);
        });

        WindowManager.LayoutParams params = new WindowManager.LayoutParams(
                WindowManager.LayoutParams.MATCH_PARENT,
                WindowManager.LayoutParams.MATCH_PARENT,
                WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE
                        | WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
                PixelFormat.TRANSLUCENT);

        try {
            windowManager.addView(view, params);
            coverView = view;
            coveredPackage = packageName;
        } catch (Exception e) {
            // El overlay no pudo engancharse (p. ej. tipo de ventana no soportado): rebote a inicio.
            coverView = null;
            coveredPackage = null;
            performGlobalAction(GLOBAL_ACTION_HOME);
        }
    }

    private void removeCover() {
        if (coverView != null) {
            try {
                windowManager.removeView(coverView);
            } catch (Exception ignored) {
                // La vista ya podía no estar enganchada; ignorar.
            }
            coverView = null;
            coveredPackage = null;
        }
    }

    // Nota de la portada en pausa (D-B05, sin cuenta atrás): "Vuelve a las 17:00" o "Vuelve
    // mañana". La hora sale del reloj vigente (sustituible en debug) y se formatea en su zona con
    // el formato de hora del usuario (12 / 24 h).
    private String backNote(long releaseAtMillis) {
        LimitClock clock = LimitClocks.current();
        if (CoverNote.returnsTomorrow(clock.nowMillis(), releaseAtMillis, clock.zone())) {
            return getString(R.string.blocking_cover_back_tomorrow);
        }
        java.text.DateFormat format = android.text.format.DateFormat.getTimeFormat(this);
        format.setTimeZone(TimeZone.getTimeZone(clock.zone().getId()));
        return getString(R.string.blocking_cover_back_at, format.format(new Date(releaseAtMillis)));
    }

    private String labelFor(String packageName) {
        PackageManager pm = getPackageManager();
        try {
            ApplicationInfo ai = pm.getApplicationInfo(packageName, 0);
            CharSequence l = pm.getApplicationLabel(ai);
            return l != null ? l.toString() : packageName;
        } catch (PackageManager.NameNotFoundException e) {
            return packageName;
        }
    }

    @Override
    public boolean onUnbind(android.content.Intent intent) {
        teardown();
        return super.onUnbind(intent);
    }

    @Override
    public void onDestroy() {
        teardown();
        super.onDestroy();
    }

    private void teardown() {
        destroyed = true;
        // Cancela el disparo pendiente y descarta una consulta que vuelva después (no programa ni
        // pide nada más).
        if (exhaustionTimer != null) exhaustionTimer.stop();
        if (limitRuleList != null && limitRuleObserver != null) {
            limitRuleList.removeObserver(limitRuleObserver);
            limitRuleObserver = null;
        }
        if (trackedRules != null && trackedObserver != null) {
            trackedRules.removeObserver(trackedObserver);
            trackedObserver = null;
        }
        if (allowlistSubscription != null) {
            allowlistSubscription.cancel();
            allowlistSubscription = null;
        }
        removeCover();
        // executor es el @IoExecutor compartido de la app (Hilt @Singleton) -- no se cierra aquí,
        // lo sigue usando el resto de la app tras desconectarse este servicio.
    }
}
