package com.example.bbettercalendar.blocking;

import android.accessibilityservice.AccessibilityService;
import android.app.KeyguardManager;
import android.content.BroadcastReceiver;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.pm.PackageManager;
import android.graphics.PixelFormat;
import android.os.Handler;
import android.os.Looper;
import android.os.PowerManager;
import android.view.View;
import android.view.WindowManager;
import android.view.accessibility.AccessibilityEvent;
import android.view.inputmethod.InputMethodInfo;
import android.view.inputmethod.InputMethodManager;

import androidx.core.content.ContextCompat;
import androidx.lifecycle.LiveData;
import androidx.lifecycle.Observer;

import com.example.bbettercalendar.R;
import com.example.bbettercalendar.database.IoExecutor;
import com.example.bbettercalendar.limits.LimitClocks;
import com.example.bbettercalendar.limits.RuleSpec;
import com.example.bbettercalendar.limits.data.LimitRulesRepository;
import com.example.bbettercalendar.usage.UsageAccess;
import com.example.bbettercalendar.usage.UsageStatsRepository;

import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutorService;

import javax.inject.Inject;

import dagger.hilt.android.AndroidEntryPoint;

// Servicio de Accesibilidad que hace cumplir los límites por tramos (Phase 4a, bloqueo F1/F2). Sólo escucha
// TYPE_WINDOW_STATE_CHANGED: cuando una app entra en primer plano, pregunta al motor si superó su
// límite (consulta EN VIVO, no el poll con lag de Phase 3) y, si procede, dibuja una portada de
// pantalla completa (TYPE_ACCESSIBILITY_OVERLAY). Si el overlay no puede engancharse, cae a
// GLOBAL_ACTION_HOME (rebote a inicio). No lee ni transmite contenido de pantalla — sólo el nombre
// del paquete en primer plano. La decisión pesada corre en un executor (regla #3); addView/removeView
// vuelven al hilo principal.
@AndroidEntryPoint
public class BlockerAccessibilityService extends AccessibilityService {

    @Inject LimitRulesRepository limitRules;
    @Inject @IoExecutor ExecutorService executor;

    private Handler mainHandler;
    private WindowManager windowManager;
    private BlockDecisionEngine engine;

    // Bloqueo por tramos: reglas (limit_rule + usage_limit). Se observan desde el hilo principal y se
    // retiran en teardown().
    private LiveData<List<RuleSpec>> limitRuleList;
    private Observer<List<RuleSpec>> limitRuleObserver;

    // Marcador por defecto + pantalla(s) de llamada, resueltos al conectar (exentos del móvil, P-02).
    private Set<String> dialerPackages = Collections.emptySet();

    private View coverView;
    private String coveredPackage;
    private BlockCover cover;
    private BlockDecisionEngine.Decision coveredDecision;
    // Con la portada puesta: al cambiar de minuto pone al día lo que queda de concentración y, a la
    // hora de vuelta de un límite, vuelve a decidir (sin cambio de ventana nadie más lo haría).
    private final Runnable coverTick = this::onCoverTick;
    private final Runnable recheckTask = this::recheckForeground;

    // Cierre estando dentro (bloqueo F1): un único temporizador para la app que está delante. Lo
    // alimentan solo las ventanas reales (ya pasadas por isNoise e isActivityWindow); su disparo
    // consulta el uso en el executor y pide la portada en el hilo principal. Se para en teardown().
    private ExhaustionTimer exhaustionTimer;
    // Orden de los eventos de ventana (hilo principal): el executor es un pool, así que dos
    // decisiones pueden volver desordenadas; la de una ventana anterior a la ya aplicada se descarta
    // para que ni la portada ni el temporizador sigan a una app que ya no está delante.
    private long eventSeq;
    private long appliedSeq;
    // Lo mismo entre dos rechecks sin cambio de ventana: solo vale el último pedido.
    private long recheckSeq;
    // Última ventana real aplicada (hilo principal) y escucha del modo bloqueo total: si se activa con
    // el usuario ya dentro de una app (acaba la pausa, o el descanso con auto-ciclo), o acaba con la
    // portada delante, no hay evento de ventana, así que se vuelve a decidir para esa app.
    private volatile String foregroundPackage; // lo escribe el hilo principal y lo lee el executor
    private FocusAllowlist.Subscription focusBlockSubscription;

    // Pantalla apagada: se retira la portada (quedaría encima del bloqueo). Al desbloquear, o al
    // encender sin bloqueo, se vuelve a decidir para la app que sigue delante (modo enfoque y pausas).
    private BroadcastReceiver screenReceiver;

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
    // Ajustes y la ventana de desinstalar: no se tapan nunca.
    private volatile Set<String> neverBlockedPackages = Collections.emptySet(); // lo lee el executor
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
        // FallbackHome de Settings y cualquier otro launcher instalado, que quedarían exentos sin
        // ser el inicio. resolveActivity con MATCH_DEFAULT_ONLY sólo devuelve el launcher REALMENTE
        // seleccionado por defecto. Ajustes sí queda siempre abierto, pero a propósito y aparte
        // (resolveNeverBlocked).
        Set<String> homePackages = ExemptPackages.resolveHomeAndAssist(this);
        // u10: exentos = launcher + asistente (los de arriba) ∪ apps siempre permitidas del usuario
        // (FocusAllowlist). La lista se escucha mientras el servicio está conectado y el conjunto se
        // recalcula en cada cambio, así que quitar una app la vuelve a bloquear sin reconectar.
        systemExemptPackages = Collections.unmodifiableSet(homePackages);
        dialerPackages = Collections.unmodifiableSet(ExemptPackages.resolveDialerAndCallScreens(this));
        neverBlockedPackages = Collections.unmodifiableSet(ExemptPackages.resolveNeverBlocked(this));
        engine.setNeverBlockedPackages(neverBlockedPackages);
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
        if (focusBlockSubscription != null) focusBlockSubscription.cancel();
        focusBlockSubscription = FocusBlockState.observe(this, () -> {
            // Un cambio toca varias claves: una sola decisión para todas.
            mainHandler.removeCallbacks(recheckTask);
            mainHandler.post(recheckTask);
        });
        registerScreenReceiver();

        // observeForever desde el hilo principal (onServiceConnected lo es); se retira en teardown().
        // Las reglas salen del repositorio nuevo (única puerta a limit_rule / usage_limit).
        limitRuleList = limitRules.observeAll();
        limitRuleObserver = rules -> {
            engine.setRules(rules);
            // Una regla cambiada tapa o destapa la app que está delante sin esperar a otra ventana.
            mainHandler.removeCallbacks(recheckTask);
            mainHandler.post(recheckTask);
        };
        limitRuleList.observeForever(limitRuleObserver);
    }

    // EXPORTED a propósito: USER_PRESENT lo envía SystemUI, que no corre con el UID del sistema, y con
    // NOT_EXPORTED puede no llegar. Las tres acciones son broadcasts protegidos: ninguna otra app
    // puede enviarlos.
    private void registerScreenReceiver() {
        unregisterScreenReceiver(); // reconexión: nunca dos registrados
        screenReceiver = new BroadcastReceiver() {
            @Override
            public void onReceive(Context context, Intent intent) {
                if (destroyed) return;
                if (Intent.ACTION_SCREEN_OFF.equals(intent.getAction())) {
                    removeCover();
                } else if (mayShowCover()) {
                    recheckForeground();
                }
            }
        };
        IntentFilter filter = new IntentFilter();
        filter.addAction(Intent.ACTION_SCREEN_OFF);
        filter.addAction(Intent.ACTION_SCREEN_ON);
        filter.addAction(Intent.ACTION_USER_PRESENT);
        ContextCompat.registerReceiver(this, screenReceiver, filter, ContextCompat.RECEIVER_EXPORTED);
    }

    private void unregisterScreenReceiver() {
        if (screenReceiver != null) {
            unregisterReceiver(screenReceiver);
            screenReceiver = null;
        }
    }

    private boolean mayShowCover() {
        KeyguardManager keyguard = (KeyguardManager) getSystemService(KEYGUARD_SERVICE);
        PowerManager power = (PowerManager) getSystemService(POWER_SERVICE);
        return CoverGate.mayShowCover(keyguard != null && keyguard.isKeyguardLocked(),
                power == null || power.isInteractive());
    }

    // Recalcula los dos conjuntos exentos con la lista de apps siempre permitidas: el del modo
    // bloqueo total (launcher + asistente + marcador y pantalla de llamada + lista) y el del móvil (P-02: además
    // BBetter, teclados, interfaz del sistema, marcador y pantalla de llamada).
    private void applyExemptions(Set<String> allowed) {
        if (engine == null) return;
        engine.setFocusExemptPackages(ExemptPackages.focusExempt(systemExemptPackages,
                dialerPackages, allowed));
        engine.setPhoneExemptPackages(ExemptPackages.phoneExempt(getPackageName(),
                systemExemptPackages, imePackages, dialerPackages, neverBlockedPackages, allowed));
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
            // principal (regla #3). Un diálogo de la app que se acaba de abrir también cuenta.
            if (!CoverGate.isAppChange(isActivityWindow(fg, className), fg, foregroundPackage,
                    neverBlockedPackages.contains(fg), frontApp)) return;
            BlockDecisionEngine.Decision decision = engine.decide(fg);
            mainHandler.post(() -> {
                if (destroyed) return;
                // Ya se aplicó una ventana posterior: esta app ya no está delante.
                if (seq < appliedSeq) return;
                appliedSeq = seq;
                foregroundPackage = fg;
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

    // Algo cambió sin cambio de ventana (el modo bloqueo total empieza o acaba, un límite llega a su
    // hora de vuelta, se desbloquea el móvil): tapa o destapa la app que está delante. Si entretanto se
    // aplicó otra ventana, se vuelve a decidir para ella. Hilo principal.
    private void recheckForeground() {
        if (engine == null || destroyed || foregroundPackage == null) return;
        final String fg = foregroundPackage;
        final long seq = appliedSeq;
        final long mine = ++recheckSeq;
        executor.execute(() -> {
            BlockDecisionEngine.Decision decision = engine.decide(fg);
            mainHandler.post(() -> {
                if (destroyed) return;
                if (mine != recheckSeq) return;
                if (seq != appliedSeq) {
                    recheckForeground();
                    return;
                }
                exhaustionTimer.onForeground(fg, decision);
                if (decision.block) {
                    showCover(fg, decision);
                } else if (fg.equals(coveredPackage)) {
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

    // La última app abierta, según los eventos de uso: solo se consulta para una ventana que no es una
    // Activity y es de otra app que la que está delante. Executor.
    private static final long LAST_RESUMED_WINDOW_MILLIS = 60_000L;
    private final CoverGate.FrontApp frontApp = new CoverGate.FrontApp() {
        @Override
        public String lastResumedPackage() {
            return new UsageStatsRepository(BlockerAccessibilityService.this)
                    .lastResumedPackage(LAST_RESUMED_WINDOW_MILLIS);
        }

        @Override
        public boolean hasUsageAccess() {
            return UsageAccess.hasUsageAccess(BlockerAccessibilityService.this);
        }

        @Override
        public boolean isLaunchable(String packageName) {
            return getPackageManager().getLaunchIntentForPackage(packageName) != null;
        }
    };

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
        // Todas las vías de poner portada pasan por aquí.
        if (!mayShowCover()) return;
        if (coverView != null) {
            if (packageName.equals(coveredPackage) && decision.sameCover(coveredDecision)) return;
            removeCover(); // otra app, u otro motivo u hora para la misma
        }

        BlockCover painter = new BlockCover(this);
        View view = painter.create(packageName, decision, stillOpenPackages(),
                new BlockCover.Actions() {
                    @Override
                    public void onClose() {
                        removeCover();
                        performGlobalAction(GLOBAL_ACTION_HOME);
                    }

                    @Override
                    public void onOpen(Intent intent) {
                        // La portada no se quita aquí: la retira el evento de ventana de la app abierta,
                        // así la app en pausa no asoma entre medias.
                        try {
                            startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
                        } catch (RuntimeException e) {
                            onClose();
                        }
                    }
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
            cover = painter;
            coveredDecision = decision;
            scheduleCoverTick();
        } catch (Exception e) {
            // El overlay no pudo engancharse (p. ej. tipo de ventana no soportado): rebote a inicio.
            coverView = null;
            coveredPackage = null;
            performGlobalAction(GLOBAL_ACTION_HOME);
        }
    }

    private void scheduleCoverTick() {
        mainHandler.removeCallbacks(coverTick);
        if (coverView == null || coveredDecision.releaseAtMillis <= 0L) return;
        long end = coveredDecision.releaseAtMillis;
        mainHandler.postDelayed(coverTick, coveredDecision.focusMode
                ? CoverTime.untilNextMinute(System.currentTimeMillis(), end)
                : CoverTime.untilRelease(LimitClocks.current().nowMillis(), end));
    }

    private void onCoverTick() {
        if (destroyed || coverView == null) return;
        // El fin de la concentración lo avisa FocusBlockState y aquí solo se repinta; pasada la hora se
        // vuelve a decidir, por si una decisión anterior al aviso puso la portada después.
        if (coveredDecision.focusMode
                && System.currentTimeMillis() < coveredDecision.releaseAtMillis) {
            cover.refreshTime(coverView, coveredDecision);
        } else {
            recheckForeground();
        }
        scheduleCoverTick();
    }

    private void removeCover() {
        if (mainHandler != null) mainHandler.removeCallbacks(coverTick);
        if (coverView != null) {
            try {
                windowManager.removeView(coverView);
            } catch (Exception ignored) {
                // La vista ya podía no estar enganchada; ignorar.
            }
            coverView = null;
            coveredPackage = null;
            cover = null;
            coveredDecision = null;
        }
    }

    // Apps que la portada del móvil deja abrir: las siempre permitidas y el teléfono.
    private Set<String> stillOpenPackages() {
        Set<String> out = new HashSet<>(FocusAllowlist.get(this));
        out.addAll(dialerPackages);
        return out;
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
        if (allowlistSubscription != null) {
            allowlistSubscription.cancel();
            allowlistSubscription = null;
        }
        if (focusBlockSubscription != null) {
            focusBlockSubscription.cancel();
            focusBlockSubscription = null;
        }
        unregisterScreenReceiver();
        if (mainHandler != null) mainHandler.removeCallbacks(recheckTask);
        removeCover();
        // executor es el @IoExecutor compartido de la app (Hilt @Singleton) -- no se cierra aquí,
        // lo sigue usando el resto de la app tras desconectarse este servicio.
    }
}
