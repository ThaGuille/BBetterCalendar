# Pantalla por pantalla: hoy, el diseño y lo que no se puede romper

Las rutas son de `app/src/main/`; `J` es `java/com/example/bbettercalendar/`. Los números de línea son del 2026-12-31 (commit
`831a064e`); si no cuadran, manda el nombre. Antes de tocar una pantalla, lee su documento en `.claude/docs/systems/`. Los datos de
hoy salen de leer el código, sin ejecutar la app.

**Los bocetos definitivos** están en la carpeta local `v7/referencia/`, uno por pantalla y modo (`inicio_dia.png`, `inicio_noche.png`…), al
doble de 412 de ancho. En cada pantalla, «Boceto» dice cuáles son. Son la referencia para comparar capturas; los nombres de personas y
tareas son de ejemplo, y donde ponga el nombre futuro de la app se escribe «BBetter».

## Inicio (entrega 1)

**Boceto:** `inicio`, `inicio_en_marcha`, `inicio_primer_dia`. **Dibujo:** `art_home_*`.
**Ficheros:** `J ui/home/` (`HomeFragment`, `HomeViewModel`, `TodayTaskAdapter`), `ui/welcome/FirstStepsCard`, `fragment_home.xml`,
`item_today_task.xml`, `card_first_steps.xml`.

| Diseño | Hoy | Qué hay que hacer |
|---|---|---|
| Dibujo arriba, a sangre bajo la barra de estado | No | Cabecera nueva; el texto encima cambia de color con el modo |
| «Siguiente, a las 21:30» y la tarea | Solo el título, `homeCycleText` | `firstPendingTitle` (`HomeFragment:259`) debe devolver la tarea entera, con su hora |
| «Empezar 25 min» | Botón redondo, `homePlayButton` | Botón ancho. Los minutos son los de la tarea o los configurados. **Debe empezar la tarea que enseña:** hoy el botón arranca sin atarla (`:488-497`) |
| «Cambiar el tiempo» | `homeCycleChip` | Abre lo mismo (`TimerPopup`) |
| Sesión en marcha: «Volver a Focus, 14:20» y «Pausar» | Cuenta atrás en la tarjeta | Estado nuevo del mismo bloque |
| Hoy, con «3 hechas» y «Añadir» | Lista con barra de progreso | Se quita la barra |
| Atrasada, con «Quitar» | Sección plegada (`:421-463`) | Una fila; si hay más, «y 3 más», que despliega |
| A continuación; amigos estudiando | `homeNextUpCard`, `homeFriendsCard` | Filas. Amigos conserva sus estados: sin cuenta, sin amigos, nadie, apagado |
| Primeros pasos | `card_first_steps.xml` | Lista con casillas, al final |

**Se retira:** la racha (pasa a Progreso, y con ella `FocusStreakPopup`, que solo se abre desde aquí) y la barra de tareas.
**No romper:** `FocusSessionViewModel` es de la actividad y no se crea antes de `onCreateView`; el presentador de eventos y su `recheck()`
en `onResume`; `syncBlockState()`, `firstSteps.refresh()`, `consumePendingAutoStart()`; `FocusSwitchDialog`; tareas que solo se completan con
pomodoro; la tarea en marcha, la primera; `NavOnce`. La transición a Focus sale de `homeTimerCard`, que desaparece: anclarla al
botón o usar un fundido.

## Proyectos

**Boceto:** `proyectos`, `proyectos_vacio`. **Dibujo:** `art_projects_empty_*`.
**Ficheros:** `J ui/projects/` (`ProjectsFragment`, `ProjectsScreenModel`, `list/ProjectsSelectorAdapter`, `list/ProjectsListAdapter`).

| Diseño | Hoy | Qué hay que hacer |
|---|---|---|
| Nombres de proyecto con raya de su color, «Nuevo» | Burbujas con icono, anillo y aviso | Selector nuevo. Un proyecto con algo atrasado lleva un punto rojo junto al nombre: si no, el retraso de los demás no se ve |
| «10 de 14 hechas», barra y «Entrega el jueves 22, en 7 días» | Anillo y días | Los datos ya están (`softDeadlineMillis`, `daysToDue`) |
| Tarjeta con la siguiente, casilla y «Empezar 25 min» | `projectsSummaryNext` | La casilla pasa por `PomodoroLock`. Una tarea sin pomodoro empieza con el tiempo configurado, **sin** activárselo |
| La siguiente no se repite abajo | Se repite | Cambio en `ProjectsScreenModel` y su prueba |
| Secciones que se pliegan, con «6 de 8» y «Añadir» | Tarjetas | Aplanar; «Añadir» sube a la cabecera |
| «Agenda» y «Más» | Menús | En «Más»: ordenar, añadir tarea sin sección, editar, área, ver hechas, borrar |

**Se queda aunque el boceto no lo dibuje:** renombrar y borrar sección (pulsación larga y menú), prioridad, etiqueta, repetición, nota y
candado como iconos pequeños en la segunda línea, subtareas, filtro de área, «Hechas», nota al completar y deshacer.
**Se retira:** el icono y el anillo de la burbuja, y el botón flotante (lo sustituye «Añadir»).
**No romper:** borrados con deshacer que se confirman al salir; una tarea recién hecha no se mueve mientras se puede deshacer; el
argumento `projectId` se consume una sola vez.

## Ajustes (nueva)

**Boceto:** `ajustes`. **Ficheros:** `J ui/notifications/NotificationSettingsFragment`, `ui/permissions/PermissionRows`.

Junta «Avisos y permisos», «Aspecto» y dos cosas de Focus que hoy están en Bloqueo. Se abre desde el perfil (sin cuenta, el icono de
perfil abre Ajustes). Conserva todo lo de hoy: los cuatro permisos, cómo quitarlos, recordatorio por defecto, fin de fase, efectos de
sonido, tu día, racha, planear mañana, resumen semanal, los tres canales del sistema y la bienvenida.

**El escudo** (`BlockingSettings:45-52`, clave `focus_shield`, que **no cambia**) se muda con todo lo suyo: `onShieldToggled` y `setShield`
(`BlockingFragment:457-466, 485`), el bloqueo mientras te concentras, la petición de consentimiento y su estado «apagado hasta aceptar».

## Bloqueo

**Boceto:** `bloqueo`, `bloqueo_abierto`, `bloqueo_movil_cerrado`, `bloqueo_primer_dia`, `bloqueo_sin_permisos`, `limite_app`.
**Ficheros:** `J ui/blocking/` (`BlockingFragment`, `BlockingViewModel`, `BlockingStateBuilder`, `LimitEditorView`, `sheet/RuleSheet`).

| Diseño | Hoy | Qué hay que hacer |
|---|---|---|
| Franja azul «2 h 14 de 3 h hoy» | Tarjeta del móvil | La regla por defecto es solo por horas: entonces «30 min cada hora, 2 h 14 hoy», y la barra es la de ese tramo |
| Abierta: «Al día», «Cada hora», permitidas, horario | `LimitEditorView`, 1 o 2 límites con tramo de 1 a 24 h | Dos filas fijas: la del día y la del tramo. Tocar «Cada hora» elige el tramo (1, 2, 3, 4, 6, 8 o 12 h). «Libre» es sin límite. El valor se puede tocar para escribirlo |
| Cerrada: se pone roja, «hasta las 22:00» | Subtítulo rojo | Puede ser «hasta mañana» |
| «Cerradas ahora» | Van en la lista | Filtrar por `isPaused()`; icono apagado con candado |
| «Con límite», cuadrícula de iconos con su barra | Filas que se editan ahí | Tocar una abre la hoja del límite (`limite_app`). Si hay dos límites, la barra enseña el que antes se acaba |
| «Sin límite» y «Ver todas» | Se despliega | Lista con «Limitar», como el primer día |

**Reglas guardadas que no encajan:** dos límites por tramo (por ejemplo cada hora y cada 4) se enseñan los dos tal como están; no se
convierten ni se borran solos.
**Estados:** sin permiso, primer día, móvil sin límite, regla apagada (gris, «Apagado»), últimos cinco minutos (barra roja), «ahora no
cuenta» por horario, y móvil cerrado con apps también cerradas.
**Se retira:** la frase de la portada (`CoverPhraseSheet`, `blocking_phrase_*`), la media de 7 días de la lista (sigue en el detalle).
**No romper:** todo cambio pasa por `LimitRulesRepository`, con `flush()` en `onPause`; subir un límite acaba la pausa; confirmar antes de
quitar una regla que está cerrando algo; las explicaciones antes de los ajustes de Android; interruptores con `saveEnabled=false`.

## App tapada

**Boceto:** `tapada_app`, `tapada_movil`, `tapada_sesion`. **Dibujo:** `art_cover_*` (el cartel va en blanco: el icono y
«Cerrada» los escribe la app encima, para poder traducirlos).
**Ficheros:** `J blocking/` (`BlockCover`, `CoverContent`, `CoverTime`, `BlockerAccessibilityService`), `view_block_cover.xml`.

| Caso | Título | Debajo | Botones |
|---|---|---|---|
| App, por tramo | «Instagram vuelve a las 17:00» | «Has usado tus 20 min de esta hora.» | Empezar 25 min; Salir de Instagram |
| App, por día | «Instagram vuelve mañana» | «Has usado tus 30 min de hoy.» | Los mismos |
| Todo el móvil | «El móvil vuelve a las 17:00» | «Has usado tus 30 min de esta hora.» y las apps abiertas | Empezar 25 min |
| Sesión en marcha | «Te estás concentrando hasta las 9:25» | «Quedan 14 min. Si es urgente, en Focus tienes una pausa de 5 minutos.» (solo si le queda) | Volver a Focus; Salir de Instagram |

Siempre dice quién cierra («Cerrada por BBetter») y siempre hay salida.
**No romper:** se dibuja desde el servicio, en el hilo principal y desde cero cada vez. El dibujo se decodifica **antes**, al conectarse el
servicio, y se guarda; si no está listo, sale sin dibujo, nunca tarde. Colores `@color/bb_*` explícitos (`app:tint` no funciona ahí). No
tapa Ajustes, desinstalar ni permisos (norma de Google Play). `releaseAt` puede ser 0. Con pantalla baja o letra grande, el dibujo encoge
y los botones siguen a la vista.
**Se retira:** las cifras «Esta hora, Hoy, Bloqueos» y la frase.

## Calendario

**Boceto:** `calendario_mes`, `calendario_semana`, `calendario_vacio`.
**Ficheros:** `J ui/calendar/` (`CalendarFragmentMonth`, `CalendarFragmentWeek`, `CalendarViewModel`, `binders/`, `domain/`).

Una sola pantalla donde hoy hay dos: el mes arriba y los días seguidos debajo. Al subir la lista, el mes se encoge a una semana. **Las
flechas están siempre en el mismo sitio:** pasan de mes con el mes entero y de semana con el mes encogido, y el título lo dice
(«Octubre» o «12 a 18 oct»). También se puede deslizar.

- **Lista:** número de día a la izquierda y sus cosas a la derecha; solo días con algo. Al tocar un día vacío, la lista va a su sitio y
  enseña «Nada ese día» con «Añadir».
- **Encoger:** contenedor propio que reduce el mes a una fila según se mueve la lista y se queda en uno de los dos extremos; reutiliza
  los pintores de celda de mes y de semana. Quitar el `NestedScrollView`. `endOfRow` para no pintar siempre seis filas. **Hacer primero una
  prueba pequeña de este gesto;** si no va fino, cambiar entre mes y semana con el asa y las flechas, sin seguir el dedo.
- **Datos:** ventana del mes visible y uno a cada lado, conservando la posición al recargar. `CalendarItem` necesita hecho, proyecto (id,
  nombre y color) y tareas pendientes de una entrega. Las repeticiones solo existen 35 días por delante.
- **«Ver»:** capa de enfoque (apagada al entrar) y calendario del móvil.
- **Colores:** el punto del proyecto sale solo en la lista. En la cuadrícula los puntos siguen siendo neutros: el color nunca dice el tipo.

**Se retira:** la pantalla de semana, los minutos de enfoque por día, «N cosas · M min» y la leyenda. `navigation_calendar_month` se
conserva como destino.
**No romper:** lunes primero; la entrega lleva banderín además de color; tocarla abre el proyecto; permiso del móvil solo al tocarlo;
`contentDescription` de cada celda.
**`CalendarPaletteTest`:** leer los dos ficheros de color; el aro del elegido se compara por contraste, no por ser «más claro»; las capas
de enfoque son colores enteros y no transparencias de `bb_primary`; la saturación máxima del punto neutro sube de 0,15 a 0,25.

## Focus y final del ciclo

**Boceto:** `focus`, `focus_pausa`, `focus_descanso`, `focus_final`.
**Dibujo, por capas:** `art_focus_ciudad_*` (cielo y ciudad), encima el disco, encima `art_focus_sala_*` (mesa y persona; `_vacia_` en el
descanso) y encima `art_focus_columnas_*`.
**Ficheros:** `J ui/focus/` (`FocusFragment`, `FocusRingView`, `FocusFlame`, `CycleCompleteFragment`), `fragment_focus.xml`.

**Colocar las capas** (sobre 412 de ancho): ciudad y sala se anclan abajo, y la sala empieza 332 por encima del borde. La viga (los
primeros 92 de las columnas) se ancla arriba y el resto se estira hasta el suelo. Comprobado a 732, 892 y 915 de alto. Abajo, un
degradado hacia `bb_sanct_surface`. En pantallas bajas el disco encoge para que la tarea no pise la acrópolis.

| Estado | Disco | Debajo | Botones |
|---|---|---|---|
| En marcha | Fuego alrededor, línea ámbar con punta brillante, «14:20 de 25 min» | Tarea y «Termina a las 21:55» | Terminar, Pausar, Lluvia |
| En pausa | Halo frío, sin fuego, número apagado | «Vuelves en 4:32. El tiempo sigue solo.» Sin límite de pausa: «En pausa» | Terminar, Seguir ya, Lluvia |
| Descanso | Línea azul, silla vacía | «Estírate un poco. Vuelves a las 22:00.» | Terminar, Seguir ya, Lluvia |
| Ciclo terminado | El sol entero, «1 h 15 de enfoque» | «3 sesiones. Hoy llevas 2 h 5 min.» | Continuar, Compartir mi progreso |
| Sin empezar | Disco sin fuego con el tiempo entero | Tarea o «Sin tarea» | Empezar, tiempo, sonido |

- Arriba a la derecha, «Apps cerradas» o «Apps abiertas», y se toca para cambiarlo como hoy. El boceto dice «3 apps bloqueadas», pero
  Focus cierra todas menos las permitidas: ese número no existe.
- **El fuego:** se reaprovechan el reloj de fotogramas, `FocusLight` y la técnica del mapa pequeño de `FocusFlame`. La forma es otra (una
  corona por fuera) y `FocusFlameTest` fija la de hoy: generador nuevo al lado. Con movimiento reducido, un fotograma quieto.
- Terminar pregunta: acabar la sesión o saltar al descanso (hoy hay un botón de saltar). Lluvia enciende y apaga; pulsación larga, elegir.
- El final se dibuja en Focus y sustituye a `CycleCompleteFragment`; ronda fallida y «oferta de ciclo» conservan sus ventanas.

**Preguntas 2 y 3 del plan, antes de empezar.** **No romper:** el tiempo, el servicio, la alarma y el sonido viven en el ViewModel de la
sesión y el fragmento solo pinta; atrás no cancela; una pausa limitada por concentración; no se puede abrir durante una ronda cerrada;
`FocusFragmentGuardsTest`.

## Progreso

**Boceto:** `progreso`, `progreso_primer_dia`. **Dibujo provisional:** `art_progress_*` y `art_progress_empty_*`.
**Ficheros:** `J ui/progress/` (`ProgressFragment`, `ProgressViewModel`, `ChartStyler`).

| Diseño | Hoy | Qué hay que hacer |
|---|---|---|
| Dibujo y una línea de estado | No | Provisional y **quieto**: no promete nada que la app no haga. El texto es «3 de 4 días. Con uno más, semana cumplida.» |
| Ventanas de la semana | No aquí | Tantas como el objetivo (`WeeklyGoalStore`), no siempre 4 |
| Semana, Mes, Año y flechas | Sí | Reestilizar |
| «3 h 5 min», «45 min más que la pasada a estas alturas» | Porcentaje | `focusMinutesComparison(…, inProgress)` ya lo calcula |
| Línea de esta semana sobre la pasada | Barras | Serie acumulada de los dos periodos, de `DailyStat` y lo de hoy. En Mes por días; en Año por meses |
| Días, sesiones, tareas | Fichas | «3 semanas seguidas» abre la ventana de la racha |
| En qué; Todo tu progreso; compartir | Sí | Reestilizar |
| Amigos | No | Solo con lo social encendido; si no, no sale |

**Se retira:** la píldora de porcentaje y las barras pequeñas. **No romper:** `armUsageLimitMonitor()` en `onResume`; lecturas fuera del
hilo principal; las filas abren su proyecto.

## Editor de tarea y formularios (entrega 3)

**Boceto:** `editor_tarea`. Conserva todos los campos de hoy; cambian el orden y dónde está «Guardar» (abajo, fijo, y sube con el teclado). En
modo edición mantiene hecha, nota final, minutos dedicados, borrar y «¿Descartar los cambios?». `AddEventActivity` y
`QuickAddDialog` siguen el mismo modelo, uno por uno y con sus pruebas.
