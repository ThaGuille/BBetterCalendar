# Calendario del móvil dentro de BBetter (lectura, escritura y extras)

**Status:** in progress
**Created:** 2026-12-01
**Last updated:** 2026-12-27

## Summary

BBetter pasa a mostrar los eventos del calendario del teléfono (Google Calendar, Outlook, Samsung,
festivos, cumpleaños: todo lo que el móvil ya tiene sincronizado) junto a sus propias entradas, a
crear sus eventos en ese calendario, y a dejar añadir funciones de BBetter (enfoque, proyecto,
seguimiento) a cualquier evento, también a los de solo lectura. Se usa el calendario de Android
(`CalendarContract`), no la API REST de Google: dos permisos, sin OAuth ni verificación de Google,
funciona sin conexión y la sincronización con la nube la sigue haciendo el teléfono.

Es un solo plan con un solo mecanismo para las dos direcciones. Lo que lo mantiene pequeño:

- **Un evento del móvil no se copia.** Se lee al vuelo para el rango visible, como ya se hace con
  las entregas de proyecto.
- **Solo se guarda algo en nuestra base de datos cuando hay un vínculo**: el usuario le añade una
  función de BBetter a un evento del móvil, o BBetter exporta un evento suyo. En los dos casos es
  una fila `CalendarEntry` con tres columnas nuevas que apuntan al evento del móvil. Todo lo que ya
  funciona por `entryId` (enfoque, proyecto, etiqueta, recordatorios) sirve sin tocarlo.
- **Editar un evento ajeno se delega en la app de calendario** (un `Intent`). Así no hay que
  implementar excepciones de eventos repetidos, invitados ni zonas horarias de edición.

## Estado actual que condiciona el plan

- `CalendarViewModel.mergedItems` ya mezcla dos fuentes con un `MediatorLiveData` (entradas y
  entregas de proyecto): `app/src/main/java/com/example/bbettercalendar/ui/calendar/CalendarViewModel.java:88`.
  El calendario del móvil es la tercera.
- Tocar un elemento del calendario hoy no hace nada salvo en las entregas
  (`CalendarFragmentMonth.onDayDetailItemClick`, `CalendarFragmentWeek.onAgendaItemClick`), y
  `AddEventActivity` no tiene modo edición. **No existe una ficha de evento**: hay que crearla, y es
  la pieza de interfaz más grande de este plan.
- Una sesión de enfoque se liga a una `CalendarEntry` por `entryId` (`ui/focus/TaskFocusRequest.java`).
  Por eso el vínculo es una fila `CalendarEntry` y no una tabla aparte.
- El manifiesto no declara permisos de calendario y no hay ningún uso de `CalendarContract`.
- Base de datos en v16 con migraciones reales. Este plan la sube a v17 con una migración aditiva
  (regla 6 de `CLAUDE.md`).

## Reglas del diseño (invariantes)

1. **El calendario del móvil manda en título, hora, lugar y descripción** de cualquier evento
   vinculado. **BBetter manda en los extras** (proyecto, meta de enfoque, minutos, etiqueta, hecho,
   nota). Ninguno escribe lo del otro, así que no hay conflictos que resolver.
2. **Un evento se pinta una sola vez.** Si un evento del móvil tiene fila vinculada, se pinta la
   fila (con los datos frescos del móvil) y se oculta la instancia leída.
3. **Sin doble aviso.** BBetter no programa recordatorios para eventos del móvil sin vínculo (ya
   avisa la app de calendario). Los eventos que BBetter exporta se insertan sin recordatorio en el
   móvil y avisa BBetter.
4. **Sin permiso, todo sigue como hoy.** El permiso se pide cuando el usuario pulsa «Conectar», no
   al arrancar.
5. **Si el evento del móvil desaparece**, la fila vinculada no se borra: pasa a ser una entrada
   local normal (conserva minutos de enfoque e historial).

## Plan

### 1. Datos: vínculo en `CalendarEntry` (DB v16 → v17)

- Tres columnas nuevas en `CalendarEntry` (`calendarEntries/CalendarEntry.java`), con setters en
  `EventBuilder` y copia en `build()`:
  - `externalEventId` (long, 0 = sin vínculo): `Events._ID` del móvil.
  - `externalBeginMillis` (long): inicio de la instancia. Distingue las ocurrencias de un evento
    repetido; el vínculo es por ocurrencia.
  - `externalSyncId` (String, nullable): `Events._SYNC_ID`, clave de respaldo si el `_ID` local
    cambia (cuenta quitada y vuelta a añadir). Comprobar en dispositivo que se puede leer.
- `MIGRATION_16_17` en `database/DBMigration` (tres `ALTER TABLE ... ADD COLUMN` + índice sobre
  `externalEventId, externalBeginMillis`), registrada en `AppDatabase`; esquema exportado a
  `app/schemas/`. Sin relleno de datos.
- `CalendarEntryDAO`: `getLinkedBetween(start, end)` (filas con `externalEventId != 0` en el rango,
  síncrona para el repositorio) y `findLinked(eventId, beginMillis)`.

### 2. Lectura: `devicecalendar/` (paquete nuevo)

- `DeviceCalendar` (id, nombre, cuenta, color, `canWrite`) y `DeviceEvent` (eventId, calendarId,
  título, inicio, fin, `allDay`, lugar, descripción, `syncId`, `canWrite`): modelos inmutables.
- `DeviceCalendarSource`: lo único que toca `ContentResolver`.
  - `calendars()` sobre `CalendarContract.Calendars`.
  - `instancesBetween(start, end, calendarIds)` sobre `CalendarContract.Instances` (Android ya
    expande las repeticiones).
- `DeviceEventTimes` (Java puro, con tests): los eventos de día completo vienen en medianoche UTC;
  se convierten al día local para que un cumpleaños no salte al día anterior o siguiente.
- `DeviceCalendarRepository` (`@Singleton`, Hilt): `observeEvents(start, end)` devuelve
  `LiveData<List<DeviceEvent>>`; consulta en `@IoExecutor` y publica con `postValue` (regla 3).
  Registra un `ContentObserver` en `CalendarContract.CONTENT_URI` mientras haya observadores
  activos y vuelve a consultar al cambiar algo. Sin permiso o sin calendarios elegidos devuelve
  lista vacía.
- `DeviceCalendarPrefs` (SharedPreferences, mismo patrón que `NotificationPrefs`): calendarios
  visibles, calendario de destino, exportación activada. No va a Room: no hace falta migración.

### 3. Mezcla en el calendario

- `CalendarItem` (`ui/calendar/domain/CalendarItem.java`) gana un campo opcional `DeviceRef`
  (eventId, beginMillis, calendarId, nombre y color del calendario, `allDay`, `canWrite`). `null`
  en todo lo que no venga del móvil. El `Type` sigue siendo `EVENT`.
- `DeviceEventItemMapper` (puro): `DeviceEvent` → `CalendarItem`.
- `CalendarMerge` (puro, con tests): entradas + entregas + eventos del móvil. Aplica la regla 2
  (oculta la instancia que tenga fila vinculada y le pone a la fila el título y la hora del móvil)
  y ordena por inicio. Sustituye a `combine` en `CalendarViewModel.java:113`.
- `CalendarViewModel.mergedItems` añade la tercera fuente. Las lambdas siguen solo componiendo
  listas en el hilo principal.
- `LinkReconciler` (ejecutor): cuando una fila vinculada difiere del evento del móvil, actualiza
  título y horas de la fila y reprograma sus recordatorios; si el evento ya no existe, busca por
  `externalSyncId`; si tampoco, pone `externalEventId = 0` (regla 5). Se lanza desde el
  repositorio al recibir datos, con el rango visible.
- Día completo: los eventos de día completo (cumpleaños, festivos) van en una franja «Todo el día»
  al principio de la agenda del día y **no suman puntos en la celda del mes** (los puntos indican
  carga; un calendario de festivos marcaría medio mes). Tocar `DayPlan`, `MonthDayBinder`,
  `DayDetailAdapter`, `WeekAgenda` y `WeekAgendaAdapter`. Tampoco cuentan en «N cosas · M min
  planificados».

### 4. Conexión y permisos

- Manifiesto: `READ_CALENDAR` y `WRITE_CALENDAR`.
- Pantalla «Calendarios del móvil» (fragmento nuevo en `ui/calendar/`, destino secundario del
  grafo de navegación): botón «Conectar» (pide `READ_CALENDAR`), lista de calendarios agrupados
  por cuenta con casilla, interruptor «Crear mis eventos también en el móvil» (pide
  `WRITE_CALENDAR` al activarlo) y selector de calendario de destino (solo los que admiten
  escritura). Estado «permiso denegado» con acceso a los ajustes del sistema.
- Entrada: acceso en la fila superior del calendario (`view_calendar_mode_toggle.xml`) y una
  tarjeta de invitación en la agenda del día mientras no esté conectado, que se puede descartar.
- Textos en `values/strings_calendar_device.xml` + `values-es`; estilos con tokens `bb_*` y
  `TextAppearance.BBetter.*` (regla 2).

### 5. Ficha de evento (pieza nueva)

- `EventDetailSheet` (hoja inferior, patrón de `architectural_patterns.md`): título, fecha y hora,
  calendario de origen, lugar, descripción; debajo, los extras elegidos (ver «Open questions»); y
  «Abrir en el calendario» (`Intent.ACTION_VIEW` sobre `Events.CONTENT_URI/<id>`), donde se edita
  o borra el evento.
- Se abre al tocar un evento del móvil o un evento de BBetter en Mes y Semana. Las entregas siguen
  yendo a su proyecto; tareas y recordatorios no cambian.
- `EventLinker.linkedEntryFor(DeviceRef)`: devuelve la fila vinculada o la crea (con
  `EventBuilder`, `type = TYPE_EVENT`, título y horas del móvil, sin recordatorios). **Se crea
  solo cuando el usuario aplica el primer extra**, no al abrir la ficha.
- A comprobar al implementar: que las consultas de Proyectos y de enfoque que hoy asumen
  `TYPE_TASK` aceptan una fila `TYPE_EVENT` con `projectId` / `targetMinutes`, o ajustarlas.

### 6. Escritura: eventos de BBetter hacia el móvil

- `DeviceCalendarWriter` (ejecutor): `insert`, `update`, `delete` sobre `Events.CONTENT_URI` en el
  calendario de destino. Guarda el `_ID` devuelto en las columnas de vínculo de la entrada, que a
  partir de ahí se rige por las mismas reglas 1 y 2.
- Se llama desde donde se guardan y borran filas `TYPE_EVENT` (hoy `AddEventActivity.saveAndQuit()`;
  localizar el resto al implementar), solo si la exportación está activada.
- Solo se exportan **eventos**. Tareas, recordatorios y series repetidas de BBetter se quedan en
  BBetter (el calendario del móvil no tiene tareas, y la repetición de BBetter es solo de tareas).
- Al activar la exportación no se suben los eventos antiguos; solo los nuevos.

### 7. Documentación

- `systems/calendar.md`: sección nueva (fuentes, reglas 1–5, ficha de evento) y fecha de
  verificación. `systems/data-model.md`: columnas de v17 y fila en la tabla de contratos.
  `CLAUDE.md`: `devicecalendar/` en «Key directories» y versión de la base de datos.

## Open questions

Diseño:

- **D1. Cómo se distingue un evento del móvil.** Recomendado: misma marca neutra que el resto (el
  sistema actual no codifica el tipo en color) y el nombre del calendario en el texto secundario
  de la fila. Alternativa: barra de la fila con el color que el calendario tiene en Google.
- **D2. Dónde se conecta.** Recomendado: acceso en la fila superior del calendario + tarjeta de
  invitación descartable. Alternativa: solo en ajustes.
- **D3. Ficha también para los eventos propios de BBetter.** Recomendado: sí (si no, tocar un
  evento exportado abre ficha y uno sin exportar no hace nada).

Extras sobre un evento (elegir cuáles entran en esta entrega):

- **E1. Enfocar:** empezar una sesión de enfoque ligada al evento; la ficha muestra los minutos.
- **E2. Proyecto y etiqueta:** asignar el evento a un proyecto (aparece en él) y a una etiqueta.
- **E3. Meta de enfoque:** minutos objetivo para el evento, con su progreso.
- **E4. Seguimiento:** marcar «hecho / asistí» y nota de cierre.
- **E5. Tarea de preparación:** crear una tarea de BBetter ligada al evento («comprar regalo»
  para un cumpleaños), con fecha anterior al evento.
- **E6. Recordatorio propio de BBetter** además del de la app de calendario.
- **E7. Bloqueo al enfocar** durante el evento.

Recomendado para esta entrega: E1, E2 y E4 (los tres reutilizan campos que `CalendarEntry` ya
tiene). E5 es el que más aporta a cumpleaños y festivos, pero es interfaz nueva.

Otras:

- Las tareas de Google (Google Tasks) no están en el calendario del móvil. Quedan fuera; si se
  quieren, es otra integración (API de Google Tasks, con OAuth).
- Los extras viven solo en este teléfono. Sincronizarlos entre dispositivos (Firestore) queda fuera.
- ¿Los eventos del móvil de hoy aparecen también en Home? Fuera de esta entrega salvo que se pida.

## Verify

- **Tests JVM:** `DeviceEventTimesTest` (día completo en zonas a ambos lados de UTC, cambio de
  hora), `CalendarMergeTest` (una instancia vinculada no se duplica; la fila toma título y hora
  del móvil; orden), `DeviceEventItemMapperTest`, `LinkReconcilerTest` (evento movido, evento
  borrado, `_ID` cambiado con mismo `syncId`), test de `MIGRATION_16_17` contra el esquema
  exportado.
- **Emulador** (regla 7, subagente `ui-tester`): sembrar por adb un calendario local con eventos
  (`content insert` en `content://com.android.calendar/...` con `caller_is_syncadapter`, cuenta
  `LOCAL`), sin iniciar sesión en Google. Recorrido nuevo `steps/device-calendar.steps`:
  conectar → elegir calendario → el evento aparece en Mes y Semana → un evento de día completo
  sale en «Todo el día» y no añade punto → abrir ficha → aplicar un extra → el evento sigue
  apareciendo una sola vez → crear un evento en BBetter con exportación activa y comprobar por
  `content query` que existe en el móvil → borrar el evento del móvil y comprobar que la fila
  vinculada queda como entrada local.
- **Permiso denegado:** el calendario se comporta como hoy y la pantalla de conexión ofrece ir a
  ajustes.
- **Migración:** instalar sobre una base de datos v16 con datos y comprobar que no se pierde nada.
- **Teléfono real** (no se puede en emulador): cuenta de Google con cumpleaños y festivos; un
  evento creado en BBetter aparece en Google Calendar web; quitar y volver a añadir la cuenta
  conserva los vínculos por `externalSyncId`.
- `./gradlew test lint` en verde.

## Entrega 1 (solo lectura): qué cubrió y qué falta

**Last updated:** 2026-12-01. Detalle técnico en `.claude/docs/systems/calendar.md` (sección «Phone calendar»).

**Cubierto:** paquete `devicecalendar/` (lectura de `CalendarContract`, repositorio con `ContentObserver`,
preferencias en SharedPreferences), tercera fuente en `CalendarViewModel` (`CalendarMerge`), franja «Todo el día»
sin puntos ni minutos planificados, y conexión desde **una hoja sobre el calendario existente (sin pantalla ni
destino nuevo)**, abierta con el botón de la fila superior o con la tarjeta de invitación descartable. Al conectar
por primera vez **se marcan todos los calendarios del móvil**; uno que aparece después también se marca, y uno
desmarcado sigue desmarcado. Tocar un evento del móvil no hace nada. La base de datos sigue en v16.

**Falta (siguientes entregas):** columnas de vínculo en `CalendarEntry`, `LinkReconciler` y ocultar instancias
vinculadas, ficha de evento (`EventLinker`), extras E1-E7, exportación (`DeviceCalendarWriter`, `WRITE_CALENDAR`).

**Cambio de numeración:** la migración del vínculo pasa de v16 -> v17 a **v17 -> v18 (`MIGRATION_17_18`)**, porque
Bloqueo por tramos ocupa v17. Donde la sección 1 y la sección 7 dicen v17 / `MIGRATION_16_17`, léase v18 /
`MIGRATION_17_18`.

**Reglas que ya se aplican:** 3 (sin doble aviso: BBetter no programa recordatorios de eventos del móvil) y 4 (sin
permiso, todo como hoy; el permiso se pide solo al pulsar «Conectar»).

### No verificado (solo en teléfono físico)
- Cuenta de Google real con cumpleaños y festivos (calendarios de solo lectura, muchos eventos de día completo).
- Calendarios de Outlook y Samsung.
- Sincronización real: un evento creado o borrado en la nube aparece o desaparece sin abrir la hoja.
- Cambio de zona horaria del teléfono con eventos de día completo (solo cubierto por `DeviceEventTimesTest`).

## Entrega 2 (extras y escritura), 2026-12-27

Decidido por el usuario: extras E1 (enfocar), E2 (proyecto y etiqueta) y E4 (hecho y nota); exportación sí, con
interruptor apagado al principio. Detalle técnico en `.claude/docs/systems/calendar.md` («Phone event extras and
export»). Migración real: **v19 -> v20 (`MIGRATION_19_20`)**; donde arriba dice v17 o v18, léase v20.

**Cambios respecto al diseño de arriba:**
- Cuarta columna `exportedToPhone`: distingue los extras de un evento ajeno de un evento de BBetter guardado en el móvil.
- Los extras no se pintan como fila propia: se pinta el evento del móvil y su hoja lee la fila. Así conserva su
  calendario, su «Todo el día» y sus datos frescos sin copiarlos en cada pintado.
- Enfocar no lleva meta (E3 no entró): una concentración de la duración configurada, que no marca el evento hecho.
- El evento asignado a un proyecto **no sale en la lista de tareas del proyecto** (E2 decía que sí): esa pantalla
  solo sabe abrir tareas y lo convertiría en una. Sus minutos de Focus sí cuentan al proyecto. Pendiente de decidir
  si merece una sección de eventos en el proyecto.

**Fuera:** tarea de preparación (E5), recordatorio propio (E6), bloqueo al enfocar (E7), meta (E3).

### No verificado (solo en teléfono físico)
- Con una cuenta de Google real: un evento creado en BBetter aparece en Google Calendar web, sin aviso duplicado.
- Quitar y volver a añadir la cuenta conserva los extras (`externalSyncId`).
- Mover o borrar en Google Calendar una sola repetición de un evento con extras.

### Conocido y sin arreglar (leve)
- Móvil recién restaurado de una copia: si se edita un evento guardado en el móvil **antes** de abrir el Calendario
  (`AddEventActivity.writeEdit`), la fila pierde su `externalSyncId` y no se reencuentra; el evento del móvil queda como
  una segunda copia. No se pierde nada de BBetter. Arreglo posible: reencontrar por `syncId` antes de escribir.
