# Bloqueo por tramos (especificación y tablero)

Status: in progress (motor en main; pantalla construida y probada en el emulador; faltan la prueba en el móvil y la notificación con widgets)
Created: 2026-12-01
Last updated: 2026-12-28

Especificación completa y tablero de la función «Bloqueo por tramos»: limitar una app, o todo el móvil, a X minutos cada N horas. Está escrita para quien no estuvo en la conversación de diseño: todo lo necesario para construirla está aquí o en los ficheros que se enlazan.

**Prototipo de referencia (diseño final, aprobado el 1 de diciembre de 2026):**
- Copia en el repo: [`docs/bloqueo/prototipo-v4.html`](../../docs/bloqueo/prototipo-v4.html). Ábrelo en un navegador: los controles de edición funcionan.
- Una imagen por maqueta en [`docs/bloqueo/ref/`](../../docs/bloqueo/ref/) (tabla en §3). Son la referencia de **geometría**: orden, jerarquía, proporciones, espaciado y textos.
- Los colores y la tipografía **no** se copian del HTML: salen de los tokens `bb_*` y de `TextAppearance.BBetter.*`.
- Los nombres de app del prototipo (Instagram, TikTok, YouTube) son de ejemplo; en el emulador se usan las apps que haya instaladas.
- Original en claude.ai: `https://claude.ai/artifact/MpBH2AobFohsHGJwL3iXqn`. Es privado; los agentes leen la copia del repo.

**Entregas** (cada una se ejecuta por separado y el usuario la prueba en su móvil antes de empezar la siguiente):

| Entrega | Plan | Qué deja |
|---|---|---|
| F1 Motor y datos | [`bloqueo-f1-motor.md`](bloqueo-f1-motor.md) | Base de datos v17, lógica de tramos, pausa por tramo y cierre estando dentro de la app. Sin pantalla nueva. |
| F2 Pantalla Bloqueo | [`bloqueo-f2-pantalla.md`](bloqueo-f2-pantalla.md) | Quinta pestaña, edición en la fila, hoja de regla, portada nueva; Progreso sin bloqueo. |
| F3 Fuera de la app | [`bloqueo-f3-fuera-de-la-app.md`](bloqueo-f3-fuera-de-la-app.md) | Notificación fija con número y widget. |

---

## 0. Alcance

| Dentro | Fuera (no implementar) |
|---|---|
| Reglas de «X min cada N horas» para una app o para todo el móvil, con uno o dos límites por regla. | Burbuja flotante sobre la app (aparcada; se diseñará después). |
| Pausa con la portada del candado hasta que termina el tramo, también si el tiempo se agota estando dentro de la app. | Plantillas guardadas por el usuario y bloqueo con amigos: solo sus huecos «Pronto». |
| Pestaña Bloqueo, edición en la fila, hoja de crear regla, opciones avanzadas (días, horario, aviso). | Modo estricto: el bloqueo sigue siendo suave (la portada se puede cerrar). |
| Notificación fija con el número junto a la hora, y widget de escritorio en dos tamaños. | Chip de Android 16 (Live Update), porcentaje sobre el icono de la app, anillo en Inicio sobre el Pomodoro. |
| Migración real de la base de datos y de los límites diarios que ya existen. | Historial por horas en la pestaña; la pantalla de Hábitos. |

---

## 1. Decisiones del usuario

Cada decisión lleva su motivo. No se reabren sin preguntar al usuario.

| ID | Decisión | Motivo |
|---|---|---|
| D-B01 | Quinta y última pestaña, «Bloqueo». Todo lo de bloqueo sale de Progreso (escudo de la cabecera y tarjeta «Tus apps»). | Es una función que la gente usará; no puede estar escondida. El usuario añadirá más opciones ahí. |
| D-B02 | Una sola pantalla: «Todo el móvil» arriba, en su tarjeta con borde e interruptor; las apps debajo, en lista. Sin gráfica por horas y sin selector de ámbito. | La gráfica «hacía ver que no aprovechas tus minutos» y ocupaba mucho; la doble pantalla sumaba toques y repetía maquetación. |
| D-B03 | Una regla es un ámbito (todo el móvil, o una app) con **uno o dos límites**. Un límite son minutos de uso por tramo de 1, 2, 3, 4, 6, 8 o 12 horas, o de 1 día. Los tramos empiezan en punto, contando desde las 00:00. | El usuario quiere combinar, por ejemplo, 20 min cada hora y 3 h al día. Dos como máximo, elegido por el usuario el 1 de diciembre. |
| D-B04 | Cada límite se dibuja como una línea: la regla a la izquierda, el estado a la derecha y una barra que se llena debajo. Dos límites se apilan, el del tramo corto encima. Igual en el móvil que en las apps. | Barra elegida frente a bloques y arco: ocupa una línea y la app ya la tiene. |
| D-B05 | Textos: con margen, «llevas 12 min»; en los últimos 5 minutos, «quedan 4 min»; en pausa, candado y «hasta las 17:00» o «hasta mañana». Sin cuenta atrás en ningún sitio, salvo la portada de concentración, que dice los minutos que quedan, sin segundos (usuario, 2026-12-28). | Enseñar lo que queda invita a gastarlo; cerca del final sí sirve para cerrar lo que se está haciendo; una espera con final conocido se lleva mejor y una cuenta atrás frustra más (§8). |
| D-B06 | El primer día la tarjeta del móvil ya enseña su valor por defecto, apagada y en gris, con lo que llevarías. Debajo, las apps más usadas hoy con un botón «Limitar». | Que el valor no aparezca de la nada al encender; crear la primera regla en un toque. |
| D-B07 | No hay pantalla de editor. Minutos y horas se cambian en la propia fila, que se abre; crear una regla es una hoja inferior; las opciones avanzadas son la misma hoja estirada. | Menos toques y menos pantallas, sin perder las opciones avanzadas. |
| D-B08 | Minutos y horas se cambian con botones de menos y más. Pasos de 5 min hasta una hora y de 15 min a partir de ahí; tocando la cifra se escribe a mano. Los botones se ven pequeños (unos 28 dp) con zona táctil de 48 dp. | Es lo mejor disponible; al usuario no le convence del todo y se revisará (aparcado). |
| D-B09 | Portada K2: candado grande, qué límite ha saltado, a qué hora vuelve, tres cifras (tramo, hoy, bloqueos) y botón ámbar «Empezar un pomodoro». La del móvil entero no lleva cabecera: su título es «Móvil en pausa» y enseña las apps siempre permitidas. | La portada con más datos gustó; el anillo que se vaciaba sobraba; «Todo el móvil» arriba sobraba. |
| D-B10 | Fuera de la app: notificación fija con el número (minutos que quedan) junto a la hora, **encendida por defecto**, y widget en dos tamaños. El número se prueba en un móvil real como primer paso de F3; si no se ve bien, el icono es un candado fijo y los minutos se leen al desplegar. | El usuario quiere ver el uso sin abrir BBetter. El icono con número no está confirmado por documentación. |
| D-B11 | Una regla pausa en cuanto se agota cualquiera de sus límites y vuelve cuando termina ese tramo y no queda otro agotado. Si el móvil y una app tienen regla, manda el que se agote antes y la portada dice cuál ha sido. | Regla simple de explicar. |
| D-B12 | Una regla en pausa se puede editar o quitar, pero el cambio entra cuando termina la pausa en curso. **Anulada por el usuario el 2026-12-28:** el cambio entra al momento; quitar una regla en pausa avisa antes y queda registrado. | Frena el impulso sin un modo estricto. |
| D-B13 | Valores por defecto: móvil 30 min cada hora, apagado; app 20 min cada hora; aviso 5 min antes; segundo límite al añadirlo, 3 h al día en el móvil y 1 h al día en una app. Plantillas de la hoja: Suave 30, Equilibrada 20, Estricta 10 minutos cada hora. | Confirmados el 1 de diciembre. |
| D-B14 | La notificación fija solo existe mientras haya alguna regla activa y enseña el límite más cercano a agotarse, sea del móvil o de una app. | Con la regla del móvil, una notificación «solo dentro de la app» aparecería y desaparecería todo el rato. |
| D-B15 | Hábitos irá junto a Progreso y no pide pestaña; Progreso puede acabar como subpantalla. | Dicho por el usuario; no entra en este plan. |

### Decisiones del plan (tomadas al escribirlo; el usuario puede cambiarlas)

| ID | Decisión | Por qué |
|---|---|---|
| P-01 | **Todas las reglas pausan.** No existe el modo «solo avisar». Si el servicio de accesibilidad no está concedido, la regla avisa por notificación y la pestaña pide el permiso. | El diseño no tiene interruptor por app. **Puente en F1:** mientras exista el interruptor antiguo «Bloquear al llegar al límite» (hasta F2), una regla de app solo pausa si `app_rule.instantBlock = 1`, como hoy. F2 retira el interruptor y la condición. |
| P-02 | «Siempre permitidas» es **una sola lista**, la de `FocusAllowlist`, que vale para el escudo de enfoque y para la pausa del móvil. Además quedan siempre fuera: BBetter, el lanzador, el asistente, los teclados, la interfaz del sistema y el marcador por defecto con su pantalla de llamada. **Desde el 28 de diciembre (decisión del usuario):** Ajustes y la ventana de desinstalar no se tapan nunca, ni con un límite propio, y no se ofrecen para limitar. | Una lista en vez de dos; nunca se tapa una llamada ni se deja al usuario encerrado. |
| P-03 | **Cambiada por el usuario (27 de diciembre).** «Tiempo de pantalla» deja de ser una pantalla: su información se integra en la pestaña. Cada app de «Por app» enseña siempre su uso (hoy y media) y al tocarla se abre su detalle, solo de consulta, con «Editar en Bloqueo». Las gráficas día a día y antes/después pasan a «Todo tu progreso». | Ver el uso al lado del límite ayuda a ajustar los tiempos; la gráfica día a día importa menos. |
| P-04 | Si hay más de un límite agotado a la vez, la portada nombra el que tarda más en volver. | Para que la hora de «Vuelve a las…» sea cierta. |
| P-05 | Con días u horario puestos, la regla solo cuenta y solo pausa dentro de ellos; el uso de fuera no suma. | Lo contrario pausaría a las 9:00 por lo usado a las 8:00. |
| P-06 | Las compilaciones de depuración tienen escenarios fijos (reloj, reglas y uso falsos) que se cargan por `adb`. Los recorridos del emulador y las capturas usan solo esos escenarios. | El uso real del emulador y la hora no se pueden sembrar; sin esto ninguna comprobación sería repetible (§6 R2). |

---

## 2. Lo que ya existe (sacado del código el 1 de diciembre de 2026)

Las rutas cuelgan de `app/src/main/java/com/example/bbettercalendar/`. Si el código cambió desde entonces, manda el código. Documento vivo de partida: [`systems/app-limits.md`](../docs/systems/app-limits.md).

**Hechos del motor que este plan cambia:**
- **Los límites son solo diarios.** `stats/AppRule` (tabla `app_rule`, clave `packageName`) guarda `dailyLimitMinutes`, `warnBeforeMinutes`, `instantBlock` (el campo Java `enforceAtLimit`), `limitSinceMillis` y `tracked`. No hay regla para todo el móvil.
- **La pausa dura hasta medianoche.** `blocking/BlockDecisionEngine` guarda en memoria un mapa `blockedToday` que solo se limpia al cambiar de día (`resetIfNewDay`). Un resultado negativo se recuerda 20 s (`NEGATIVE_TTL_MILLIS`). La hora no es inyectable: usa `System.currentTimeMillis()` y `LocalDate.now()`.
- **La portada solo se muestra al cambiar de ventana.** `blocking/BlockerAccessibilityService` solo atiende `TYPE_WINDOW_STATE_CHANGED`. No hay temporizador: quien ya está dentro de la app sigue usándola pasado el límite hasta el siguiente cambio de ventana.
- **Base de datos en la versión 16**, con migraciones reales (`DBMigration.migration15To16(Context)`, que delega en un método estático probado aparte) y `fallbackToDestructiveMigration()` de red. El esquema se exporta a `app/schemas/`. Los tests de migración son instrumentados (`androidTest/.../database/Migration15To16Test`): crean la base vieja con el SQL exacto del JSON exportado, sin `MigrationTestHelper`.

**Piezas que se reutilizan:**

| Pieza | Dónde | Nota |
|---|---|---|
| Uso por app | `usage/UsageStatsRepository` | `foregroundMillis(inicio, fin)` devuelve minutos en primer plano por paquete para cualquier intervalo; es caro y no tiene caché. Excluye a BBetter. |
| Avisos | `usage/limits/UsageLimitScheduler`, `UsageLimitReceiver`, `UsageLimitChecker`, `WarnedTodayStore`; `notifications/usage/UsageLimitNotifier` | Una alarma global cada 5 min; avisa «antes» y «alcanzado» una vez al día por app. Canal `bb_usage_limits`. |
| Motor | `blocking/BlockDecisionEngine` | Interfaz `Env` para tests; `Decision(block, usedMillis, focusMode, limitMinutes)`; lo construye el servicio con `new`, no Hilt. Tests JVM en `BlockDecisionEngineTest` (11). |
| Servicio | `blocking/BlockerAccessibilityService` | Filtros `isNoise` e `isActivityWindow` (su caché debe seguir siendo `ConcurrentHashMap`); portada como `TYPE_ACCESSIBILITY_OVERLAY`; si no se puede añadir, `GLOBAL_ACTION_HOME`. |
| Portada | `res/layout/view_block_cover.xml` | Ids `block_cover_*`; textos en `strings.xml`. |
| Ajustes | `blocking/BlockingSettings` (interruptor general y escudo de enfoque), `blocking/FocusAllowlist` (siempre permitidas), `blocking/FocusBlockState` | Preferencias, sin tabla. El modo de enfoque va antes que cualquier regla y no se toca. |
| Permisos | `blocking/AccessibilityAccess`, `AccessibilityDisclosureDialog`, `usage/UsageAccess` | El aviso de consentimiento debe mencionar la pausa de todo el móvil (F2). |
| Controles | `ui/common/widget/StepperView`, `SegmentedControlView`, `StatTileView`; `ui/common/chart/LimitBarView` | Atributos en `res/values/attrs_widgets.xml`. |
| Hojas | `ui/social/JoinFriendsSheet`, `ui/projects/agenda/AgendaSheet` | Patrón de `BottomSheetDialogFragment` con `InsetsHelper`. No hay clase base. |
| Pantallas actuales | `ui/screentime/ScreenTimeFragment`, `AppDetailFragment` y sus ViewModel; `ui/progress/apppicker/AppPickerActivity` | Hoy el único editor de límites es el detalle de app (`AppDetailViewModel`). |
| Navegación | `MainActivity.TOP_LEVEL_DESTINATIONS`, `res/menu/bottom_nav_menu.xml`, `res/navigation/mobile_navigation.xml` | Cuatro pestañas. Los recorridos tocan las pestañas por id, no por posición. |
| Progreso | `ui/progress/ProgressFragment` (`progressShieldButton`, `progressAppsCard` y sus filas) | Lo que F2 retira. |
| Verificación | `.claude/skills/adb-ui-test/` (`steps/*.steps`, `recordings/*.log`, `bbadb.py run-steps`, `bbadb.py capture --label`), `.claude/scripts/with-emulator.py`, `.claude/scripts/seed_progress_db.py` (esquema v16) | No existe ningún reloj fijo de depuración; lo crea F1 (P-06). |

**Precedentes de reloj inyectado** para copiar el estilo: `FocusTimerStateMachine.Clock`, `FriendsRepository.Clock`, `UsageSnapshotter` (recibe un `Supplier<LocalDate>`), `social/presence/FakeClockScheduler`.

**No existe todavía:** ningún `AppWidgetProvider`; ninguna notificación fija aparte de la del Pomodoro (`notifications/focus/FocusOngoingNotification`, con su servicio en primer plano); ninguna clase de reloj común.

**Trampa de nombres:** `strings_block.xml` es de lo social («bloquear usuario»). Los recursos de esta función se llaman `*_blocking.xml`.

---

## 3. Pantallas y referencias

| Referencia | Maqueta (id en el prototipo) | Qué enseña | Entrega |
|---|---|---|---|
| [`01-pestana.png`](../../docs/bloqueo/ref/01-pestana.png) | `m-tab` | Pestaña con reglas: tarjeta del móvil con dos límites, tres apps (una en pausa), sección «Más». | F2 |
| [`02-pestana-editando.png`](../../docs/bloqueo/ref/02-pestana-editando.png) | `m-tab` con «Editar» pulsado | La tarjeta del móvil abierta: un bloque por límite y «Añadir otro límite» cuando solo hay uno. | F2 |
| [`03-primer-dia.png`](../../docs/bloqueo/ref/03-primer-dia.png) | `m-first` | Sin reglas: tarjeta apagada con su valor por defecto y sugerencias «Limitar». | F2 |
| [`04-estados.png`](../../docs/bloqueo/ref/04-estados.png) | `m-states` | Los cuatro estados de una fila: con margen, últimos 5 minutos, en pausa, dos límites con el del día agotado. | F2 |
| [`05-fila-abierta.png`](../../docs/bloqueo/ref/05-fila-abierta.png) | `m-row-open` | Fila de app abierta para editar, con «Más opciones» y «Quitar regla». | F2 |
| [`06-hoja-crear.png`](../../docs/bloqueo/ref/06-hoja-crear.png) | `m-sheet` | Hoja «Nueva regla»: apps, plantillas, límite, «Más opciones». | F2 |
| [`07-hoja-opciones.png`](../../docs/bloqueo/ref/07-hoja-opciones.png) | `m-sheet-more` | La hoja estirada: días, horario, avisar antes y filas futuras. | F2 |
| [`08-portada-app.png`](../../docs/bloqueo/ref/08-portada-app.png) | `m-cover-app` | Portada de una app. | F2 |
| [`09-portada-movil.png`](../../docs/bloqueo/ref/09-portada-movil.png) | `m-cover-phone` | Portada del móvil entero, sin cabecera. | F2 |
| [`10-notificacion.png`](../../docs/bloqueo/ref/10-notificacion.png), [`11-notificacion-pausa.png`](../../docs/bloqueo/ref/11-notificacion-pausa.png) | `m-notif`, `m-notif-paused` | Notificación fija con margen y en pausa; número o candado junto a la hora. | F3 |
| [`12-widget.png`](../../docs/bloqueo/ref/12-widget.png) | `m-widget` | Widget pequeño (un límite) y grande (una barra por regla). | F3 |

En el prototipo son las 16:42 (16:53 en las portadas). Los números de las maquetas son los de los escenarios fijos de §6 R2.

---

## 4. Reglas de comportamiento

| Tema | Regla |
|---|---|
| Qué es una regla | Un ámbito (todo el móvil, o una app) con uno o dos límites. |
| Qué es un límite | Minutos de uso por tramo. Tramos de 1, 2, 3, 4, 6, 8 o 12 horas, o de 1 día. Empiezan en punto, contando desde las 00:00 de la hora local; el último del día termina a medianoche. |
| Dos límites | No se repite el mismo tramo dentro de una regla. Si el del tramo largo no permite más que el del corto, el editor avisa pero deja guardar. |
| Cuándo pausa | En cuanto se agota cualquiera de los límites, también si el usuario está dentro de la app en ese momento. Vuelve cuando termina ese tramo y no queda otro agotado. |
| Móvil y app a la vez | Manda el que se agote antes. La portada dice cuál ha sido (P-04 si hay varios agotados). |
| Todo el móvil | Cuentan juntas todas las apps menos las siempre permitidas y las exentas de P-02. |
| Editar o quitar en pausa | Se puede, pero la pausa en curso se mantiene hasta su hora de vuelta; el cambio entra después. Fuera de pausa, un cambio se aplica al momento. |
| Días y horario | Valen para toda la regla, no para cada límite. Fuera de ellos la regla ni cuenta ni pausa (P-05). |
| Aviso | Una notificación cuando faltan los minutos de «Avisar antes» (5 por defecto) para agotar un límite, y otra al agotarlo. Una vez por límite y tramo. |
| Valores por defecto | Móvil: 30 min cada hora, apagado. App: 20 min cada hora. Aviso 5 min antes. Segundo límite al añadirlo: 3 h al día en el móvil, 1 h al día en una app. Notificación fija: encendida. |
| Menos y más | Pasos de 5 min hasta una hora y de 15 min a partir de ahí; mínimo 5 min y máximo el tramo menos 5 min. Tocando la cifra se escribe a mano. Zona táctil de 48 dp. |
| Qué texto sale | Con margen, «llevas 12 min». En los últimos 5 minutos, «quedan 4 min». En pausa, candado y «hasta las 17:00» o «hasta mañana». Apagada, «llevarías 18 min» en gris. |
| Límite diario actual | Cada límite por día que ya existe pasa a ser un límite «al día» de esa app. Nadie pierde sus reglas. |
| Permisos | Sin acceso al uso no se puede medir: la pestaña lo pide. Sin servicio de accesibilidad las reglas solo avisan (P-01). |

---

## 5. Qué cambia en el código

| Pieza | Hoy | Cambio | Entrega |
|---|---|---|---|
| Barra, menos y más, selector | `LimitBarView`, `StepperView`, `SegmentedControlView` | Se reutilizan; el stepper gana un tamaño pequeño y el salto entre valores fijos. | F2 |
| Reglas | `AppRule` con un solo límite al día | Tablas nuevas de reglas, límites y pausas, y migración real de la versión 16 a la 17. | F1 |
| Lógica de tramos | No existe | Java puro, con el reloj inyectado. | F1 |
| Decisión de bloqueo | `BlockDecisionEngine` bloquea hasta medianoche | Bloquea por tramo, con dos límites, móvil y app, y se suelta solo. | F1 |
| Servicio de accesibilidad | Solo actúa al cambiar de ventana | Un temporizador tapa la app cuando el tiempo se agota estando dentro. | F1 |
| Avisos | Una vez al día por app | Una vez por límite y tramo. | F1 |
| Portada | `view_block_cover` | Texto por límite, tres cifras, botón de pomodoro, variante de móvil entero. | F2 |
| Navegación | Cuatro pestañas | Quinta pestaña. Progreso pierde el escudo y la tarjeta «Tus apps». | F2 |
| Tiempo de pantalla y detalle de app | Editan el límite diario | Dejan de editar; «Tiempo de pantalla» desaparece y el detalle se abre tocando una app (P-03). | F2 |
| Nuevo | — | Hoja de regla (F2), notificación fija y widget (F3). | F2, F3 |

---

## 6. Restricciones del plan (obligatorias en las tres entregas)

Salen de lo que falló en el rediseño de Proyectos. Cada parte las cumple; la verificación las comprueba.

- **R1 · Aceptación visual.** En cada parte de pantalla, la aceptación nombra la referencia de §3 que le toca y exige una **captura** del emulador (`python .claude/skills/adb-ui-test/scripts/bbadb.py capture --label <nombre>`, dentro de `with-emulator.py`). La captura se copia a `.claude/plans/bloqueo-fN/captures/` y se confirma en el commit de la parte. Quien verifica abre la captura y la referencia y las compara en cinco puntos: **orden** de los elementos, **jerarquía** (qué es grande y qué pequeño), **proporciones**, **espaciado** y **textos**. Una diferencia en cualquiera de los cinco es un fallo de la parte, no un aviso. Los colores y la tipografía salen de `bb_*` y `TextAppearance.BBetter.*`; la geometría sale del prototipo. Las referencias miden 320 px de ancho y el emulador es más ancho: se compara la composición, no los píxeles.
- **R2 · Recorridos repetibles.** Cada parte de pantalla tiene un recorrido corto de emulador que empieza cargando un escenario fijo (reloj, reglas y uso falsos, P-06). Ninguna comprobación puede depender del día de la semana, de la hora ni del uso real del emulador. El recorrido completo de la pestaña es una parte final propia, nunca una dependencia de cada pantalla.
- **R3 · Una sola invocación de Gradle por parte**, con todas las tareas y filtros de test en el mismo comando.
- **R4 · Nada de `grep -c` esperando 0** (sale con código 1 y no puede pasar). Para «no debe aparecer», `grep ... | wc -l` y se espera `0`.
- **R5 · Grabaciones.** Si un recorrido regenera su grabación (`recordings/*.log`), la parte hace commit de la grabación antes de integrarse.
- **R6 · «No verificado».** Cada plan de entrega termina con esa sección: lo que solo se puede comprobar en el móvil físico. La parte de cierre la actualiza con lo que de verdad quedó sin comprobar.
- **R7 · Avisos menores.** Al cierre de cada entrega, la parte final reúne en `.claude/plans/bloqueo-fN/notes/avisos.md` todos los avisos menores que dejaron las verificaciones y revisiones (uno por línea: dónde, qué, gravedad), y el informe final los enumera para que el usuario decida cuáles se arreglan.
- **R8 · Tamaño.** Como mucho 8 partes por entrega.
- **R9 · La ventana de una hora no se prueba en el emulador.** El comportamiento en el tiempo se demuestra con tests JVM y reloj falso.

**Escenarios fijos (P-06).** Los crea F1 y los usan F2 y F3. Fecha y hora: miércoles 2 de diciembre de 2026 a las 16:42, hora local. «A», «B» y «C» son tres apps instaladas en el AVD, las mismas que ya siembra `seed_progress_db.py`.

| Escenario | Reglas | Uso (minutos: este tramo / hoy) |
|---|---|---|
| `reglas` | Móvil encendido, 30 cada hora y 180 al día. A: 20 cada hora y 60 al día. B: 20 cada hora. C: 60 al día. | Móvil 18 / 134. A 12 / 41. B 20 / 52 (en pausa hasta las 17:00). C 6 / 21. |
| `primer-dia` | Ninguna; móvil apagado con 30 cada hora. | Móvil 18 / 134. Hoy: A 72, B 52, C 21. |
| `ultimos-5` | A: 20 cada hora. | A 16 / 45. |
| `pausa-dia` | A: 20 cada hora y 60 al día. | A 4 / 60 (en pausa hasta mañana). |
| `pausa-movil` | Móvil encendido, 30 cada hora y 180 al día; hora 16:53. | Móvil 30 / 146 (en pausa hasta las 17:00). |

---

## 7. Normas del proyecto que también aplican

1. **Tokens (regla 2 de CLAUDE.md y [`style_guide.md`](../docs/style_guide.md)):** solo `bb_*` y `TextAppearance.BBetter.*`; nunca hex en layouts ni dibujables, `white`/`black`, `sp` literales, `@font/` ni `setTheme(`. El botón de pomodoro usa los `bb_sanct_*` existentes (ámbar). `python .claude/scripts/token_audit.py` no puede subir respecto a su línea base.
2. **Ficheros por área:** `values/strings_blocking.xml` (inglés) y `values-es/strings_blocking.xml` (español), los dos completos y con `<plurals>`; `dimens_blocking.xml`; `styles_blocking.xml`. Nada nuevo en los genéricos.
3. **Hilos (regla 3):** disco y base de datos fuera del hilo principal; `postValue` desde segundo plano; `getViewLifecycleOwner()` en fragments; Hilt para las dependencias. `UsageStatsRepository` es caro: ningún llamador nuevo lo consulta en bucle.
4. **Base de datos (regla 6):** migración real con relleno, esquema exportado y test de migración; nada se pierde.
5. **Material Components fijado en 1.9.0.**
6. **Accesibilidad:** zonas táctiles de 48 dp, `contentDescription` en los botones de solo icono, nada de información solo por color (la pausa lleva candado y texto), movimiento con `ui/common/motion`.
7. **Comentarios:** no se traducen los existentes (regla 5).
8. **Reutilizar antes de crear:** widgets de `ui/common/widget`; lo nuevo y genérico (la línea de límite, el stepper pequeño) va ahí y se documenta en `style_guide.md`.
9. **Documentación viva:** `systems/app-limits.md` y `systems/data-model.md` en F1 (hoy `data-model.md` dice versión 15 y 9 entidades; el código tiene 16 y 12); `progress-screen.md`, `notifications.md`, `architecture.md` y el índice de CLAUDE.md cuando cambien. Se sube su `Last verified:`.
10. **Notas por parte:** cada parte escribe su nota en `.claude/plans/bloqueo-fN/notes/` y solo la parte de cierre toca este tablero y el plan de la entrega.
11. **Prohibido en los checks:** `pm clear` (borra la base de datos del emulador).

---

## 8. Por qué «llevas» y no «te quedan»

Ningún estudio mide exactamente esto en un bloqueador de apps; la evidencia es cercana, no directa.

- **Ver lo gastado cambia la conducta.** En TimeAware (CHI 2016, 24 personas, 8 semanas) solo mejoró quien veía su tiempo en distracciones; quien veía su tiempo productivo no cambió. También acabó más estresado. [Resumen](https://www.microsoft.com/en-us/research/?p=337619), [nota de Penn State](https://www.psu.edu/news/research/story/professor-studies-how-apps-can-affect-productivity).
- **Cerca del final motiva mirar lo que falta** (Koo y Fishbach, 2012). Vale para metas que se quieren alcanzar; aquí «terminar» es gastar el tiempo, así que «te quedan 8 min» invita a usarlos. Esta lectura es del plan, no del estudio. [Resumen](https://ideas.repec.org/a/oup/jconrs/doi10.1086-663827.html).
- **En una espera, el tiempo restante frustra más que el transcurrido**, y no enseñar nada es lo peor (experimento de 2026, 425 personas). Una espera con final conocido se hace más corta que una incierta (Maister, 1985). [Counting the Wait](https://arxiv.org/html/2602.04138v1), [Maister](https://davidmaister.com/?p=747).

De ahí D-B05. La única excepción es el número junto a la hora (D-B10): una cifra sola solo se entiende como «minutos que quedan».

Investigación de plataforma (30 de noviembre de 2026): desde Android 14 una notificación fija se puede descartar deslizando; el chip de Android 16 se reserva para actividades con principio y fin; el icono de la app solo admite punto o recuento; Google Play exige aviso destacado y declaración para el servicio de accesibilidad. [Android 14](https://developer.android.com/about/versions/14/behavior-changes-all), [Live Updates](https://developer.android.com/develop/ui/views/notifications/live-update), [insignias](https://developer.android.com/develop/ui/views/notifications/badges), [Google Play](https://support.google.com/googleplay/android-developer/answer/10964491).

---

## 9. Aceptación (lo que el usuario debe poder hacer al terminar las tres entregas)

1. **Reglas:** limitar una app con «Limitar» o con «+ Añadir»; poner dos límites; cambiar minutos y tramo en la fila; quitar un límite y quitar la regla; encender el límite de todo el móvil y editarlo.
2. **Pausa:** al agotar un límite, la app se tapa con la portada aunque el usuario esté dentro; a la hora de vuelta se abre con normalidad; la portada dice qué límite saltó y a qué hora vuelve.
3. **Móvil entero:** con el móvil en pausa, las apps siempre permitidas, las llamadas y BBetter siguen abriéndose.
4. **Avanzado:** elegir días y horario; cambiar el aviso; editar una regla en pausa y ver que el cambio entra después.
5. **Fuera de la app:** ver la notificación fija con su número (o candado) y los dos widgets; apagarla desde Bloqueo.
6. **Progreso** ya no enseña nada de bloqueo.
7. **Datos:** actualizar desde la versión 16 conserva cada límite diario como límite «al día».

---

## 10. Tablero

| Bloque | Estado | Notas |
|---|---|---|
| Diseño (prototipo v4) | hecho | Aprobado por el usuario el 1 de diciembre de 2026 |
| F1 Motor y datos | hecho, por probar en el móvil | [`bloqueo-f1-motor.md`](bloqueo-f1-motor.md) |
| F2 Pantalla Bloqueo | hecha, por probar en el móvil | [`bloqueo-f2-pantalla.md`](bloqueo-f2-pantalla.md). El usuario eligió construirla antes de probar F1 |
| F3 Fuera de la app | pendiente | Tras probar F2 en el móvil. Empieza con la prueba del número en un móvil real |
| Burbuja flotante | aplazada | Opcional; se diseñará después |
| Plantillas guardadas, bloqueo con amigos | aplazadas | Solo sus huecos «Pronto» |
| Selector mejor que los botones | aplazado | D-B08 |

### Diario
- **2026-12-01:** diseño cerrado en cuatro versiones (30 de noviembre y 1 de diciembre). El usuario confirma los textos «llevas / quedan», dos límites como máximo, pasos de 5 y 15 minutos y la prueba del número como primer paso de F3. Últimos retoques: notificación fija encendida por defecto, botones de menos y más más pequeños, portada del móvil sin cabecera. Especificación y tres planes de entrega escritos.
- **2026-12-01:** F1 (motor y datos) construida y cerrada: base de datos v17 con migración real, tramos, pausa por tramo, temporizador estando dentro de la app, avisos por tramo y ganchos de `adb`. Build con lint, tests JVM y pasada de humo en el emulador en verde; pendiente que el usuario pruebe en el móvil lo de «No verificado» de [`bloqueo-f1-motor.md`](bloqueo-f1-motor.md) antes de F2.
- **2026-12-27:** F2 (pantalla Bloqueo) construida: pestaña, edición en la fila, hoja de regla, portada nueva, Progreso sin bloqueo y «Tiempo de pantalla» integrada en la pestaña (P-03 cambiada por el usuario). Base de datos v19 (solo datos). F1 y F2 se prueban juntas en el móvil antes de F3.
