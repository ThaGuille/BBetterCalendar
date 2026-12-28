# System — App usage limits (`usage/` + `usage/limits/` + `blocking/`)

**Last verified:** 2026-12-28 (DB v19, bloqueo-f2: pestaña Bloqueo; pausa limitada en modo bloqueo; alarma de avisos sin despertar el movil) · Code wins on conflict — if you find drift, fix this doc and bump the date.

Measure → warn → enforce pipeline for per-app daily usage limits. Reads real usage via
`UsageStatsManager` (special-access permission, no runtime dialog), lets the user set one or two
limits per app or for the whole phone, warns before a limit via a scheduled alarm poll, and covers
the app full-screen via an `AccessibilityService` once a limit is reached. UI: the **Bloqueo** tab (`ui/blocking/`, below) is the only place that shows and edits limits.

## Motor por tramos (bloqueo-f1, DB v17) — manda sobre lo descrito mas abajo

Desde la entrega F1 de `bloqueo-por-tramos` el limite ya no es solo "minutos al dia": una **regla** (`limit_rule`) de una app o de todo el movil (`@phone`) lleva 1 o 2 **limites** (`usage_limit`: X minutos cada N horas; tramos de 1, 2, 3, 4, 6, 8, 12 o 24 h alineados a las 00:00 locales). Donde este bloque y el texto de abajo (que habla de `AppRule.dailyLimitMinutes`, cache de `observeEnforced()` y "bloqueado hasta medianoche") discrepen, manda este bloque.

**Datos (v17, `MIGRATION_16_17`, `DBMigration.migration16To17()`):** tres tablas nuevas, ver `data-model.md`. `limit_rule` (regla: target, enabled, dias/horario, `warnBeforeMinutes`, `createdAtMillis`), `usage_limit` (regla + `periodHours` + minutos, indice unico target+periodo), `limit_pause` (pausa guardada: target, inicio del tramo, hora de vuelta). La migracion convierte cada `app_rule.dailyLimitMinutes > 0` en una regla y un limite de 24 h (`createdAtMillis` = `limitSinceMillis`, o la hora de la migracion si era 0) y siembra la regla `@phone` apagada, 30 min cada 1 h. `app_rule` ya no manda en nada (F2 quito el puente de `instantBlock`): toda regla encendida (`limit_rule.enabled = 1`) avisa y pausa. `MIGRATION_18_19` borra las reglas de apps que el usuario habia dejado de seguir, para que no despierten. Unica puerta: `limits/data/LimitRulesRepository` (`save` valida con `RuleValidator`; `currentPauses` para la pestaña).

**Logica pura (`limits/`, sin Android):** `Tramo` (tramos en hora de pared; cambio de hora sin tramos negativos), `LimitEvaluator` (estado del limite: con margen / ultimos / agotado / inactivo; fuera de dias u horario ni cuenta ni pausa, P-05), `RuleValidator` (1-2 limites, periodos distintos, 5..tramo-5), `LimitSteps` (pasos del selector), `LimitClock`/`LimitClocks` (reloj sustituible en depuracion, valor publicado con `volatile`). El uso entra por `usage/UsageSource` (`RealUsageSource`; sustituible por `UsageSources`, tambien `volatile`); los exentos del movil son `blocking/ExemptPackages` (lanzador, asistente, marcador, pantalla de llamada, apps siempre permitidas), compartidos con el modo enfoque.

**Pausa por tramo:** `BlockDecisionEngine.decide` ordena modo enfoque -> interruptor general -> pausa guardada en curso -> reglas aplicables -> `LimitEvaluator`. En cuanto se agota cualquier limite se guarda una fila en `limit_pause` (una por ambito y tramo) y la app queda tapada hasta el final de ese tramo (D-B11); si hay varios agotados (app y movil) manda el que vuelve mas tarde (P-04). La pausa guardada gana aunque la regla se edite o se quite (D-B12) y sobrevive a un reinicio. Ya no hay "bloqueado hasta medianoche" ni latch del dia. Una sola consulta de uso por decision (instantanea del dia de la que salen todos los tramos); memoria de 20 s solo para resultados negativos.

**Pantalla de bloqueo:** la portada (de modo enfoque o de pausa por tramo) nunca se engancha con el movil bloqueado o la pantalla apagada (`blocking/CoverGate`, comprobado en `showCover`); al apagar la pantalla se retira y al desbloquear (`USER_PRESENT`, o `SCREEN_ON` sin bloqueo) `BlockerAccessibilityService` vuelve a decidir para la app de delante.

**Temporizador (`blocking/ExhaustionTimer`):** un unico temporizador para la app que esta delante; si la decision es libre con un limite activo programa el disparo para el agotamiento previsto, vuelve a consultar el uso real en el executor y, si agoto y el paquete sigue delante, tapa sin esperar al cambio de ventana (nunca reprograma con menos de 1 s). Lo alimenta solo `BlockerAccessibilityService` y se cancela al salir de la app o en `teardown()`.

**Avisos por tramo:** `usage/limits/LimitWarnPlanner` (puro) decide el aviso "quedan pocos minutos" (`warnBeforeMinutes`) y el "agotado" una vez por limite y tramo (marca por tipo, ambito, periodo e inicio de tramo en `WarnedTodayStore`, que se repite en el tramo siguiente); una consulta de uso por intervalo distinto y por tick. El uso no crece mas deprisa que el reloj, asi que `Plan.nextAlarmMillis` es el primer momento en que puede haber algo que avisar: lo que falta de uso hasta el umbral mas cercano, o el final del tramo, entre 1 y 30 min. Un limite fuera de sus dias u horario no puede crecer: cuenta la apertura del horario de hoy o el final del tramo. Sin conocer el uso (`arm()`: arranque, regla nueva, cambio en las apps siempre permitidas desde `AppPickerActivity`, ganchos de depuracion) son como mucho 5 min. `UsageLimitChecker`/`UsageLimitScheduler` lo ejecutan; `UsageLimitNotifier.warn/reached` por limite y tramo, tambien para `@phone`.

**Ganchos de depuracion por adb (solo debug, P-06):** `debug/DebugLimitsReceiver` (exportado solo en `app/src/debug/AndroidManifest.xml`; resultado en logcat, etiqueta `BBDebugLimits`). Comandos exactos (applicationId `io.github.thaguille.bbettercalendar`):

- `LIMITS_RULE`: `adb shell am broadcast -f 32 -n io.github.thaguille.bbettercalendar/com.example.bbettercalendar.debug.DebugLimitsReceiver -a io.github.thaguille.bbettercalendar.debug.LIMITS_RULE --es target com.android.settings --ei minutes 1 --ei period 1 [--ez remove true]` -> `rule saved: target=com.android.settings minutes=1 period=1` (target `phone` = todo el movil).
- `LIMITS_SCENARIO`: `adb shell am broadcast -f 32 -n io.github.thaguille.bbettercalendar/com.example.bbettercalendar.debug.DebugLimitsReceiver -a io.github.thaguille.bbettercalendar.debug.LIMITS_SCENARIO --es name reglas` -> `scenario loaded: reglas`. Nombres: `reglas`, `primer-dia`, `ultimos-5`, `pausa-dia`, `pausa-movil`; `real` vuelve al reloj y al uso reales (`scenario loaded: real`). Un escenario fija el reloj (`FixedLimitClock`) y el uso (`ScenarioUsageSource`) y escribe sus reglas; hay que volver a `real` al terminar.

## Surface (manifest + entry points)
| Kind | Entry |
|---|---|
| Permission (special-access) | `PACKAGE_USAGE_STATS` — granted in Settings → Usage access, not a runtime dialog |
| `<queries>` | `MAIN`/`LAUNCHER` intent — package visibility (API 30+) for picker + label resolution |
| Receiver | `.usage.limits.UsageLimitReceiver` (`exported=false`) — fires the periodic limit check |
| Service | `.blocking.BlockerAccessibilityService` (`BIND_ACCESSIBILITY_SERVICE`, `exported=false`, no gesture capability) — live per-foreground-event enforcement |
| Receiver | `.notifications.event.BootReceiver` — re-arms `UsageLimitScheduler` after reboot (shared with `calendar.md`) |
| Notification channel | `CHANNEL_USAGE_LIMITS` (`bb_usage_limits`) — see `notifications.md` |

## Files
| Class | Path | Role |
|---|---|---|
| `UsageAccess` | `usage/UsageAccess.java` | `hasUsageAccess()` via `AppOpsManager`; settings-intent helper |
| `UsageStatsRepository` | `usage/UsageStatsRepository.java` | Per-app foreground ms from `queryEvents` (state-machine over MOVE_TO_FOREGROUND/BACKGROUND, own package excluded); no caching — callers must throttle. `foregroundMillisByHour(day)` (u19) reuses the same interval walk and splits each interval over the 24 local-clock hours via the pure `UsageHourBuckets` (cross-hour intervals divided, time outside the day ignored; own package and default launcher excluded) |
| `UsageLimitScheduler` | `usage/limits/UsageLimitScheduler.java` | Arms/disarms the exact-alarm-with-inexact-fallback check. `RTC`, not `RTC_WAKEUP`: usage only grows with the screen on, and a due alarm is delivered as soon as the phone wakes. `setExactAndAllowWhileIdle` (inexact fallback `setAndAllowWhileIdle`): without it Battery Saver and the app standby quota defer it with the screen on too. `arm()` and `armAfterTick(next)` only bring an alarm forward, under one class-wide lock; the receiver calls `onFired()` first so the alarm that just rang never counts as pending. Only armed while ≥1 limited app hasn't fired today |
| `UsageLimitReceiver` | `usage/limits/UsageLimitReceiver.java` | `@AndroidEntryPoint`; `goAsync()` + executor → `UsageLimitChecker.run()` → reschedule |
| `UsageLimitChecker` | `usage/limits/UsageLimitChecker.java` | Per limited app: today's foreground ms vs. warn/limit thresholds; fires notifications, de-duped |
| `WarnedTodayStore` | `usage/limits/WarnedTodayStore.java` | `SharedPreferences` day+package de-dup (no schema column) for both warn and reached notifications |
| `UsageLimitNotifier` | `notifications/usage/UsageLimitNotifier.java` | Builds the warn/reached `NotificationSpec`s (per-package IDs, `CHANNEL_USAGE_LIMITS`); see `notifications.md` for the shared `BBetterNotifier` it posts through |
| `AccessibilityAccess` | `blocking/AccessibilityAccess.java` | `isEnabled()` via `Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES`; settings-intent helper |
| `AccessibilityDisclosureDialog` | `blocking/AccessibilityDisclosureDialog.java` | Consent dialog before sending the user to enable the accessibility service |
| `BlockerAccessibilityService` | `blocking/BlockerAccessibilityService.java` | Handles `TYPE_WINDOW_STATE_CHANGED`; on foreground event, asks `BlockDecisionEngine`; shows cover / `GLOBAL_ACTION_HOME` fallback |
| `BlockDecisionEngine` | `blocking/BlockDecisionEngine.java` | In-memory rules + stored pauses + `LimitEvaluator`; short memory of negative results |
| `BlockingSettings` | `blocking/BlockingSettings.java` | Master "enforce app limits" off-switch (disables enforcement without touching OS grants) |
| `FocusAllowlist` | `blocking/FocusAllowlist.java` | (u10) "Always allowed" packages: a string set in the `BlockingSettings` prefs file (`focus_allowlist`), `get`/`set`/`observe` (preference listener, returns a `Subscription`), plus the one-shot suggestion flag. Only exempts from focus block mode; no DB column |
| `FocusBlockState` | `blocking/FocusBlockState.java` | `SharedPreferences`-backed "pomodoro focus block is live right now", with the round's wall-clock end and whether its pause is spent (for the cover) — independent feature from `BlockingSettings`/`AppRule`; written by `HomeFragment` (`pomodoro-timer.md`), read by `BlockDecisionEngine`, reset by `BlockerAccessibilityService.onServiceConnected()` as a kill-trap safety net. The service also observes every change (`observe`) and decides again for the app in front: it covers it when the block comes back, and uncovers it when the round ends, without a window change |

## Flow — non-obvious hops only

1. **Cold start:** `DBMigration.onCreate()` (Application class, `database.md`) arms `UsageLimitScheduler` off the main thread — reads the rules before any Activity exists.
2. **Reboot:** `BootReceiver` (shared with `calendar.md`'s event reminders) re-arms `UsageLimitScheduler.arm()` in the same `goAsync()` executor block that reschedules calendar reminders.
3. **Warn-only poll:** `UsageLimitReceiver` (`AlarmManager`, exact-with-inexact-fallback) → `goAsync()` → `UsageLimitChecker.run()` on an executor → `UsageStatsRepository.foregroundMillis()` (expensive `queryEvents` call) → `UsageLimitNotifier` (see `notifications.md`) → `UsageLimitScheduler.armAfterTick()` with the time `run()` returned (0 = unknown, 5 min).
4. **Live enforcement:** `BlockerAccessibilityService` receives `TYPE_WINDOW_STATE_CHANGED` for every foreground app change (not just tracked ones) → `BlockDecisionEngine.decide(pkg)` → cover overlay or `GLOBAL_ACTION_HOME` if the overlay can't attach. This path **never** goes through the alarm poll — it's a live per-event decision with its own TTL/latch cache specifically so it doesn't call `UsageStatsRepository.queryEvents()` on every window event.
4b. **Pomodoro "focus block mode" pre-empts the per-app logic.** `decide()` checks `FocusBlockState.isActive()` *first*, before the master-switch/`enforcedByPkg` path: if active and `pkg` isn't our own package or in the focus-exempt set, it returns `block=true, focusMode=true` regardless of any `AppRule`. The exempt set (resolved once in `onServiceConnected()` via `PackageManager.resolveActivity(MATCH_DEFAULT_ONLY)`, not `queryIntentActivities`) covers the default launcher (`HOME` intent) and the default assistant (`ASSIST` intent, e.g. the Pixel search widget) — `resolveActivity` was required over enumeration because the latter also matched `com.android.settings`'s `FallbackHome`, silently exempting all of Settings. Since mejora-visual u10 the exempt set is that launcher + assistant set **union the user's `FocusAllowlist`** (`FocusAllowlist.focusExemptPackages`), and since 2026-12-28 **also the dialer and call screens**, so calls always get through; the service observes the list while connected and pushes the recomputed set on every change, so removing an app blocks it again without a reconnect. An exempt app is not returned early: it falls through to the per-app limit path, so an always-allowed app over its daily limit is still covered by its limit (`focusMode=false`, D4). Empty list = the old behaviour. Picked in `AppPickerActivity` with extra `mode=allowlist` (never touches `AppRule`; first opening with an empty list pre-checks the default dialer and maps app, saved only on Save); the Screen time chips remove with the close icon or a long press. See `pomodoro-timer.md` for how `HomeFragment` arms/clears this flag.
5. **Rule cache refresh:** `BlockerAccessibilityService` observes `LimitRulesRepository.observeAll()` on the main thread and pushes the list into `BlockDecisionEngine.setRules()`; `decide()` (on the executor) reads a volatile snapshot, never the DAO directly.

## Contracts
- Reads/Writes: `limit_rule`, `usage_limit`, `limit_pause` (owner: `data-model.md`), only through `LimitRulesRepository` · Shared with: `notifications.md` (`UsageLimitNotifier`), `progress-screen.md` (reads daily limits)

## Pestaña Bloqueo (bloqueo-f2, `ui/blocking/`)

Quinta pestaña (`navigation_blocking`). Plan: [`bloqueo-f2-pantalla.md`](../../plans/bloqueo-f2-pantalla.md).

- **`BlockingViewModel` → `BlockingStateBuilder` (Java puro) → `BlockingState`.** El constructor recibe reglas, uso (`blocking/UsageSnapshots`, una consulta por carga), medias de 7 dias (`app_usage_daily`) y pausas guardadas, y decide cada linea: `USED` «llevas», `LEFT` «quedan» (ultimos 5 min), `PAUSED` «hasta las», `WOULD` «llevarías» (regla apagada), `IDLE` «ahora no cuenta». Los textos los pone `BlockingTexts`; la barra, `ui/common/widget/LimitLineView`. Tests: `BlockingStateBuilderTest`.
- **Cada app enseña su uso** («Hoy 41 min · media 52 min al día»), tambien las que no tienen regla («Sin límite», de mas a menos uso de hoy). Tocar una app abre su detalle (`navigation_app_detail`, solo consulta); «Editar en Bloqueo» vuelve con `BlockingFragment.RESULT_OPEN_TARGET`. Sustituye a «Tiempo de pantalla» (`ScreenTimeFragment`, retirada); sus graficas utiles estan en «Todo tu progreso».
- **Edicion en la fila** (`BlockingAppRowView` + `LimitEditorView` sobre `limits/RuleDraft`, inmutable y siempre valido): se guarda sola, agrupando toques; `BlockingViewModel.flush()` en `onPause`. Una pausa en curso no se suelta al editar (D-B12): la fila lo dice.
- **`sheet/RuleSheet`** crea la regla para una o varias apps (o todo el movil) y edita dias, horario y aviso.
- **Permisos:** la tarjeta de arriba solo sale si hay una regla encendida y falta el acceso al uso o la accesibilidad. Crear o encender una regla los pide, con `AccessibilityDisclosureDialog` (`ACCESSIBILITY_DISCLOSURE_VERSION = 3`: limites, movil entero y bloqueo de Focus). A quien ya dio el permiso con un texto anterior, `AccessibilityConsent` le vuelve a pedir que acepte el nuevo al entrar en Bloqueo o en Focus sin sesion (una vez por arranque hasta que acepte).
- **«Tu frase al bloquear»** (`sheet/CoverPhraseSheet`, `BlockingSettings.getCoverPhrase`): una sola frase para todas las portadas; vacia, la portada elige una segun la situacion.
- **Escudo de enfoque:** `BlockingSettings.isFocusShieldEnabled()` = «cada pomodoro empieza con el bloqueo total armado». `FocusSessionViewModel.restoreFromSavedState()` lo lee; el interruptor tambien arma o desarma la sesion en curso, salvo que este bloqueando una concentracion: entonces no se puede apagar (`isBlockModeLocked`, ver `pomodoro-timer.md`). No es `FocusBlockState` (la marca viva).

**Portada (`blocking/BlockCover`, `view_block_cover.xml`):** la pinta el servicio; que piezas salen lo decide `CoverContent` (puro, `CoverContentTest`): app (icono, tramo, hoy, bloqueos), movil entero (sin cabecera ni «Cerrar» a la vista de la referencia, con las apps que siguen abiertas) y escudo de enfoque (sin cifras: minutos que quedan, hora de fin, «Ir a BBetter» y si queda la pausa de 5 minutos). Un limite de un dia entero dice «Por hoy ya está». Todas dicen «Bloqueado por BBetter». Al abrir una app permitida la portada no se quita a mano: la retira el evento de ventana. Para verla sin agotar nada: `DebugCoverActivity --es kind app|hours|day|phone|focus|focus-spent|focus-last`.

**La portada se mantiene al dia sola** (`BlockerAccessibilityService.onCoverTick`, tiempos en `CoverTime`): en concentracion se repinta en cada cambio de minuto (sin segundos, D-B05); con un limite, a la hora de vuelta se decide otra vez y se retira. Si cambia el motivo o la hora para la misma app, se rehace (`Decision.sameCover`).

## Invariants & gotchas

- **Two callers, one rule engine.** `UsageLimitChecker` (alarm poll, warns, can lag) and `BlockDecisionEngine` (live per window event) both use `limits/LimitEvaluator`, but each has its own usage read and its own memory: check both when a threshold changes.
- **`BlockDecisionEngine` remembers a negative result for 20 s at most**, never past the expected exhaustion; a pause is a row in `limit_pause` and lasts until its return time.
- **`UsageStatsRepository.queryEvents` is expensive and uncached** — every caller (checker, engine) is responsible for throttling; don't add a new caller that polls it on a tight loop.
- **Not every `TYPE_WINDOW_STATE_CHANGED` is an app switch.** Launchers and the Google search widget emit window events for transient non-Activity windows during every transition. `BlockerAccessibilityService` filters twice: `isNoise()` (System UI, IMEs, our own non-Activity windows) on the main thread, then `isActivityWindow()` (event `className` must resolve via `PackageManager.getActivityInfo`) on the executor. Skipping the second filter caused real-device bugs: a phantom "Google" cover flash on going home, and the cover being removed ~1s after covering a blocked app (a trailing transient event from an exempt package hit the `removeCover()` branch while the blocked app — never paused under the `FLAG_NOT_FOCUSABLE` cover — was still in front).
- **`BlockingSettings`'s master off-switch only gates `BlockDecisionEngine.decide()`** — it does not revoke the Android accessibility-service grant, so re-enabling it takes effect immediately without a Settings round-trip.
- **Nothing is covered without** an enabled rule with limits, usage access and the accessibility service: with the service off, limits only notify.
- **`isActivityWindow()`'s cache must stay a `ConcurrentHashMap`.** The service's decision work runs on the shared `@IoExecutor` pool (4 threads, wired by the T1 DI+threading consolidation) rather than a dedicated single-thread executor — a plain `HashMap` here was a real regression caught by a `code-reviewer` pass (fixed 2026-08-29). Don't revert to `HashMap` even though only one field reads/writes it; bursts of window events can land on different pool threads concurrently.
- **Focus block mode's exempt-package resolution is one-shot.** `onServiceConnected()` resolves the default launcher/assistant once; it doesn't re-resolve if the user changes their default launcher or assistant app while the service stays connected (mirrors the pre-existing `imePackages` pattern). A launcher/assistant switch without a service reconnect can leave the exemption stale.

## History

| Date | Change | Ref |
|---|---|---|
| 2026-06-29 | Phase 2 — usage measurement + user-curated tracked-app picker | — |
| 2026-07-04 | Phase 3 — per-app daily limit + warn-only alarm poll + two notifications | — |
| 2026-07-04 | Phase 4a — soft blocking (accessibility service, cover overlay, enforce toggle) | — |
| 2026-07-05 | Pomodoro "focus block mode" — `FocusBlockState` pre-empts `decide()` to cover every app but the launcher/assistant while a concentration run is active; kill-trap reset on service reconnect | — |
| 2026-10-13 | u19 — Screen time & blocking screen, `UsageStatsRepository.foregroundMillisByHour`, Focus shield preference (`BlockingSettings`) | `.claude/plans/migracion-visual-stitch/notes/u19.md` |
| 2026-11-11 | mejora-visual u10 — always-allowed apps (`FocusAllowlist`) exempt from focus block mode only; `BlockDecisionEngine.Env` seam + `BlockDecisionEngineTest` | `.claude/plans/mejora-visual/notes/u10.md` |
| 2026-12-01 | bloqueo-f1 — DB v17 (`limit_rule`, `usage_limit`, `limit_pause`, `MIGRATION_16_17`), pausa por tramo, temporizador, avisos por tramo, ganchos `LIMITS_RULE`/`LIMITS_SCENARIO` | `.claude/plans/bloqueo-f1-motor.md` |
| 2026-12-27 | Limit check at the first moment a warning is possible (1-30 min) and without waking the phone; per simulated day with 60 min of use: 288 -> 27 checks, 221 -> 0 with the screen off (`LimitAlarmDayBenchmarkTest`) | — |
| 2026-12-28 | Cover per situation (time left, «Ir a BBetter», phrase, whole day), it leaves by itself when the round or the pause ends, disclosure v3 | — |
| 2026-12-27 | bloqueo-f2 — Bloqueo tab, rule sheet, new cover, Screen time screen removed, `instantBlock` bridge removed, DB v19 | `.claude/plans/bloqueo-f2-pantalla.md` |

## Detalle de una app (`ui/screentime/AppDetailFragment`)

Solo consulta: «Hoy» y «Media diaria», `CompareBarsView` de 7 o 30 dias con la linea del limite del dia si lo hay, y la tarjeta `appDetailLimits` con la regla y «Editar en Bloqueo» (o «Poner límite», que crea la regla por defecto y la abre). Se llega tocando una app en Bloqueo o en las tarjetas de «Todo tu progreso».
