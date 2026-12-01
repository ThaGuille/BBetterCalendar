# Bloqueo F1 — Motor y datos

Status: in progress
Created: 2026-12-01
Last updated: 2026-12-01

> Especificación y tablero: [bloqueo-por-tramos.md](bloqueo-por-tramos.md) · Prototipo: [`docs/bloqueo/prototipo-v4.html`](../../docs/bloqueo/prototipo-v4.html)
> Decisiones que aplica: D-B03, D-B05, D-B11, D-B12, D-B13, P-01, P-02, P-04, P-05, P-06 · Restricciones: §6 de la especificación (R3, R4, R6, R7, R8, R9)

## Objetivo

Que el motor entienda reglas de «X minutos cada N horas», con uno o dos límites, para una app o para todo el móvil, y que pause por tramo en vez de hasta medianoche, también cuando el tiempo se agota con el usuario dentro de la app.

**No hay pantalla nueva.** Las pantallas actuales (Tiempo de pantalla, Detalle de app, Progreso) siguen funcionando igual, ahora sobre los datos nuevos: el límite diario que editan pasa a ser un límite «al día».

**Se demuestra con tests JVM y reloj falso**, no con recorridos del emulador: el emulador no puede probar una ventana de una hora (R9). Lo único que usa el emulador es el test instrumentado de la migración y una pasada de humo al cierre.

## Alcance

- **Entra:** base de datos v17 con su migración; lógica de tramos en Java puro; uso por tramo, también de todo el móvil; decisión de bloqueo por tramo con pausa persistente; temporizador que tapa la app al agotarse el tiempo; avisos por límite y tramo; adaptación de los lectores y escritores actuales; ganchos de depuración (escenarios fijos y crear reglas por `adb`); documentación viva.
- **No entra:** la pestaña, la hoja, la portada nueva (F2); notificación fija y widget (F3). No se toca ningún layout ni ningún `*Fragment.java` salvo lo imprescindible para que compilen; la portada actual solo cambia sus textos desde código.

## Diseño técnico

Las rutas cuelgan de `app/src/main/java/com/example/bbettercalendar/`. Los nombres de clase son una propuesta; lo obligatorio es el comportamiento y las fronteras (qué es Java puro, qué se prueba).

### Datos: versión 16 → 17

Una migración real `MIGRATION_16_17` en `database/DBMigration`, con el mismo patrón que `migration15To16` (una fábrica pública que delega en un método estático de paquete, probado aparte), registrada en `AppDatabase.builder(...)`, con `app/schemas/.../17.json` exportado.

| Tabla nueva | Columnas | Notas |
|---|---|---|
| `limit_rule` | `target` (TEXT, clave: el paquete, o `@phone` para todo el móvil), `enabled` (INT 0/1), `warnBeforeMinutes` (INT, 5), `daysMask` (INT, 127 = todos; bit 0 = lunes), `startMinute` (INT, 0), `endMinute` (INT, 1440 = todo el día), `createdAtMillis` | Una fila por regla. Las reglas de app nacen con `enabled = 1`; el interruptor solo lo usa la del móvil. |
| `usage_limit` | `id` (autogenerado), `target`, `minutes`, `periodHours` (1, 2, 3, 4, 6, 8, 12 o 24) | Índice único (`target`, `periodHours`). Como mucho dos por `target`: lo impone el repositorio, no SQL. |
| `limit_pause` | `id` (autogenerado), `target`, `minutes`, `periodHours`, `startedAtMillis`, `releaseAtMillis` | Una fila cada vez que una regla entra en pausa. Da la pausa en curso (sobrevive a un reinicio del proceso) y el recuento «Bloqueos» de la portada. Se purgan las de más de 90 días. |

**Relleno de la migración:**
- Por cada fila de `app_rule` con `dailyLimitMinutes > 0`: una `limit_rule` (`enabled = 1`, `warnBeforeMinutes` copiado, resto por defecto) y un `usage_limit` (`minutes = dailyLimitMinutes`, `periodHours = 24`).
- Una `limit_rule` para `@phone` con `enabled = 0` y un `usage_limit` de 30 minutos cada 1 hora (D-B13).
- `app_rule` no pierde columnas. `dailyLimitMinutes`, `warnBeforeMinutes` y `limitSinceMillis` quedan como legado: se migran y dejan de leerse y escribirse. `tracked` sigue igual. `instantBlock` sigue vivo hasta F2 (P-01, puente).

**Test de migración** instrumentado `Migration16To17Test`, con el patrón de `Migration15To16Test`: crea la v16 con el SQL exacto del JSON exportado, inserta reglas con y sin límite, migra y comprueba el relleno; más la comprobación de instalación limpia.

### Lógica de tramos (Java puro, paquete nuevo `limits/`)

Sin Android, sin Room, sin Hilt. Todo recibe la hora por una interfaz de reloj (instante y zona horaria).

- **Tramo:** dado un periodo y un instante, el tramo que lo contiene. Empieza en un múltiplo del periodo desde las 00:00 locales y termina al empezar el siguiente o a medianoche. Debe ser correcto el día del cambio de hora.
- **Estado de un límite:** minutos usados en el tramo, y uno de `CON_MARGEN`, `ULTIMOS` (faltan 5 minutos o menos), `AGOTADO`. Con días u horario, fuera de ellos es `INACTIVO` y el uso solo cuenta dentro (P-05).
- **Estado de una regla:** el de sus límites; en pausa si alguno está agotado; hora de vuelta = el final más tardío entre los tramos agotados.
- **Decisión para una app:** combina su regla y la del móvil. Si las dos piden pausa, nombra la que vuelve más tarde (P-04).
- **Validación de una regla:** de 1 a 2 límites, periodos distintos, minutos entre 5 y el tramo menos 5; aviso (no error) si el largo no permite más que el corto.
- **Pasos del selector:** el valor siguiente y anterior de minutos (5 hasta una hora, 15 después) y de periodo (saltando el que ya usa el otro límite). Vive aquí para que F2 solo lo pinte.

### Uso por tramo

- Una interfaz de fuente de uso: minutos en primer plano de un ámbito entre dos instantes. La implementación real usa `UsageStatsRepository.foregroundMillis(inicio, fin)`; para `@phone` suma todos los paquetes menos los exentos.
- **Exentos (P-02):** BBetter, lanzador, asistente, teclados, interfaz del sistema, marcador por defecto y su pantalla de llamada, más `FocusAllowlist`. El conjunto que hoy calcula el servicio para el modo de enfoque se extrae a una clase compartida.
- `UsageStatsRepository` es caro: una consulta por decisión como mucho, con la misma memoria de 20 s para resultados negativos que hoy.

### Decisión y pausa (`blocking/BlockDecisionEngine`)

Orden: modo de enfoque (no se toca) → interruptor general → **pausa en curso** (`limit_pause` con `releaseAtMillis` en el futuro) → reglas aplicables → evaluación.

- Al detectar un límite agotado se escribe una fila en `limit_pause`. Mientras su `releaseAtMillis` no pase, la app sigue en pausa **aunque la regla se edite o se quite** (D-B12). Pasada la hora, se evalúa con las reglas vigentes.
- El mapa `blockedToday` y `resetIfNewDay` desaparecen.
- **Puente de P-01:** una regla de app solo pausa si `app_rule.instantBlock = 1`. La del móvil, si `enabled = 1`.
- `Decision` se amplía con lo que la portada necesita: ámbito que causó la pausa, minutos y periodo del límite, hora de vuelta, minutos del tramo, minutos de hoy y pausas de hoy.
- El reloj se inyecta. El motor deja de llamar a `System.currentTimeMillis()` y `LocalDate.now()`.

### Cierre estando dentro (`blocking/BlockerAccessibilityService`)

- Al entrar en una app con regla aplicable y sin pausa, el servicio programa **un** temporizador para el instante previsto de agotamiento (uso actual más el tiempo que falta). Al dispararse vuelve a consultar el uso real; si está agotado, muestra la portada; si no, reprograma. Se cancela al cambiar de ventana.
- La lógica de cuándo programar, reprogramar y cancelar va en una clase pura con un planificador falso para tests (precedente: `FakeClockScheduler`). El servicio solo la conecta a un `Handler`.
- El servicio observa las reglas nuevas en vez de `AppRuleDAO.observeEnforced()`.
- La portada actual sigue; solo cambia su nota desde código: «Vuelve a las 17:00» o «Vuelve mañana». No se toca `view_block_cover.xml` (es de F2).

### Avisos (`usage/limits/`)

`UsageLimitChecker`, `UsageLimitScheduler` y `WarnedTodayStore` pasan a trabajar por regla, límite y tramo: aviso «antes» y aviso «agotado» una vez por límite y tramo. La alarma siguiente es lo que llegue antes: los 5 minutos de hoy o el final del tramo más cercano. La decisión de qué avisar y cuándo va en una clase pura probada con reloj falso.

### Adaptación y depuración

- Un repositorio de reglas (leer, observar y guardar con validación) es la **única** puerta a las tablas nuevas.
- `ui/screentime/AppDetailViewModel` escribe el límite diario como límite de 24 horas a través del repositorio; `ScreenTimeViewModel`, `ProgressViewModel` y `AllProgressViewModel` leen de él. Las pantallas se ven y se comportan igual que antes.
- `.claude/scripts/seed_progress_db.py` pasa al esquema v17 y siembra las tablas nuevas.
- **Ganchos de depuración** (solo en `src/debug` o tras `BuildConfig.DEBUG`; nada llega a release):
  - cargar un escenario fijo de §6 de la especificación (reloj, reglas y uso falsos) y volver al modo real, por `adb shell am broadcast`;
  - crear o quitar una regla real por `adb` (paquete, minutos, periodo), para que el usuario pruebe en su móvil sin pantalla.
  - Los comandos exactos se documentan en `systems/app-limits.md`.

## Partes

Ocho. Cada parte: implementar, sus comprobaciones en **una sola invocación de Gradle** (R3), un commit, y su nota en `.claude/plans/bloqueo-f1/notes/`.

| # | Parte | Ficheros principales | Aceptación | Depende de |
|---|---|---|---|---|
| 1 | **Lógica de tramos** en Java puro | `limits/**` (nuevo) y sus tests | Tests JVM con reloj falso: tramo de cada periodo en sus bordes (16:59:59 y 17:00:00), último tramo del día, día de cambio de hora en Europe/Madrid, estados `CON_MARGEN` / `ULTIMOS` / `AGOTADO` / `INACTIVO`, dos límites con hora de vuelta la más tardía, móvil y app a la vez, validación, pasos de 5 y 15. Al menos 30 tests. | — |
| 2 | **Datos v17**: entidades, DAO, migración y repositorio | `limits/data/**` o `stats/**`, `database/AppDatabase`, `DBMigration`, `app/schemas/**/17.json`, `androidTest/.../Migration16To17Test` | El test instrumentado de migración pasa en el emulador (límites diarios convertidos, regla del móvil sembrada apagada, instalación limpia). Tests JVM del repositorio: máximo dos límites, periodos distintos, límites fuera de rango rechazados. | 1 |
| 3 | **Uso por tramo y exentos** | `usage/**`, `blocking/` (conjunto de exentos) | Tests JVM con intervalos falsos: uso de una app en un tramo, uso de todo el móvil sin los exentos, intervalo abierto cerrado en «ahora», uso solo dentro del horario. | 1 |
| 4 | **Decisión por tramo** | `blocking/BlockDecisionEngine` y su test | Tests JVM con reloj falso, con estos nombres de caso: *cambio de ventana* (pausa a las 16:50, libre a las 17:00), *gana el que se agota antes* (móvil y app), *una regla en pausa editada entra en la ventana siguiente* (y lo mismo al quitarla), *la pausa sobrevive a un reinicio*, *límite del día: hasta mañana*, *puente de `instantBlock`*, *el modo de enfoque sigue yendo primero*. Los 11 tests actuales siguen pasando o se reescriben con el mismo significado. | 1, 2, 3 |
| 5 | **Cierre al agotar**, estando dentro de la app | `blocking/BlockerAccessibilityService`, clase pura del temporizador y su test | Tests JVM con planificador falso: *cierre al agotar* (entra con 3 minutos de margen, la portada se pide a los 3 minutos sin cambio de ventana), reprogramación si el uso real va por detrás, cancelación al salir, nada programado para apps sin regla ni para exentas. | 4 |
| 6 | **Avisos por límite y tramo** | `usage/limits/**`, `notifications/usage/UsageLimitNotifier` | Tests JVM con reloj falso: aviso «antes» una vez por tramo, aviso «agotado» una vez por tramo, se repiten en el tramo siguiente, siguiente alarma = lo que llegue antes entre 5 minutos y el final del tramo. | 1, 2, 3 |
| 7 | **Adaptación y depuración** | `ui/screentime/*ViewModel`, `ui/progress/*ViewModel`, `src/debug/**`, `.claude/scripts/seed_progress_db.py` | Tests JVM: el límite diario del detalle de app se guarda y se lee como límite de 24 horas; los escenarios fijos cargan los números de §6; el reloj por defecto es el del sistema. `grep` de que nada de `src/main` fuera de `BuildConfig.DEBUG` nombra los escenarios, con `| wc -l` (R4). | 2, 4 |
| 8 | **Cierre de F1** | `systems/app-limits.md`, `systems/data-model.md`, tablero, este plan, `notes/avisos.md` | Una invocación: `assembleDebug testDebugUnitTest lint`. Pasada de humo en el emulador (`replay` de `smoke`) sin `FATAL EXCEPTION`. Documentación al día (versión 17, tablas nuevas, tramos, pausa, temporizador, comandos de depuración). Sección «No verificado» actualizada (R6) y lista de avisos menores (R7). | todas |

**Orden.** La 1 va primero. Después, 2 y 3 pueden ir a la vez; luego 4 y 6; luego 5 y 7; la 8 al final. Solo la 2 y la 8 usan el emulador.

**Modelos.** Opus para la 4 y la 5 (concurrencia del servicio y semántica de la pausa); Sonnet para el resto.

## Riesgos

- **Dos cálculos de «agotado».** Hoy el motor y el comprobador de avisos calculan lo mismo por separado y ya han divergido. Aquí los dos usan la misma lógica pura de la parte 1.
- **Coste de `UsageStatsRepository`.** La regla del móvil se evalúa en cada cambio de app. Se acota con la memoria de 20 s y con un único temporizador; el cierre de F1 mide cuántas consultas hace una sesión de humo y lo anota.
- **Cambio de hora y medianoche.** Tramos mal alineados dos días al año. Cubierto por tests de la parte 1.
- **La portada sobre una llamada.** Con la regla del móvil, una llamada entrante no debe taparse (P-02). No se puede probar en el emulador: va a «No verificado».
- **Filtros de ventana del servicio.** `isNoise` e `isActivityWindow` existen por errores reales en móvil (portada fantasma, portada que desaparecía). El temporizador no debe saltárselos ni tapar una ventana que no sea una actividad.
- **Puente de `instantBlock`.** Es deuda deliberada de una entrega; F2 la retira. Está en el tablero para que no se olvide.

## Hecho cuando

1. Actualizar desde la versión 16 conserva cada límite diario como límite «al día» y crea la regla del móvil, apagada.
2. Los tests con reloj falso de las partes 1, 4, 5 y 6 pasan, con los casos nombrados arriba.
3. Las pantallas actuales funcionan igual que antes.
4. Desde `adb` se puede crear una regla de «1 minuto cada hora» para una app y cargar un escenario fijo.
5. `assembleDebug testDebugUnitTest lint` en verde, en una invocación; la auditoría de tokens no sube.
6. La documentación viva describe el motor nuevo.

## No verificado

Lo que solo se puede comprobar en el movil fisico. El usuario lo prueba antes de empezar F2. En el emulador solo se comprobo el cierre: compila con lint, los tests JVM pasan, la pasada de humo recorre la app sin cierres y los ganchos de adb crean una regla de 1 minuto cada hora y cargan los escenarios `reglas` y `real`. La ventana de una hora no se prueba en el emulador (R9).

1. Con una regla de 1 minuto cada hora creada por `adb` (`LIMITS_RULE`, ver `app-limits.md`): usar la app un minuto seguido y ver que la portada aparece **sin salir de la app**, con la nota "Vuelve a las HH:00".
2. Que a la hora en punto siguiente la app se abre con normalidad, sin tocar nada.
3. Con el limite del movil encendido por `adb` y agotado: que una llamada entrante se ve y se puede contestar, y que las apps siempre permitidas se abren.
4. Que tras reiniciar el movil con una pausa en curso, la app sigue en pausa hasta su hora.
5. Que el aviso de "quedan 5 minutos" llega una vez por tramo y no se repite.
6. Que la bateria no se resiente con el limite del movil encendido durante un dia normal.
7. Que el limite diario que ya tenia puesto sigue funcionando tras actualizar.
8. Consultas a `UsageStatsRepository`: la pasada de humo del cierre **no las cuenta** (no hay contador ni log en el repositorio), asi que cuantas hace una pasada real queda sin medir. Por diseno es como mucho una por decision y una por intervalo distinto en cada aviso; el usuario lo vigila con el uso normal (bateria y fluidez al cambiar de app) o con `adb shell dumpsys usagestats` si quiere cifrarlo.
9. Que el temporizador de cierre no se retrasa con la pantalla apagada de forma que tape de mas, y que cerrar la app sin salir de ella la deja libre.
10. El resto de avisos menores esta en `bloqueo-f1/notes/avisos.md`.
