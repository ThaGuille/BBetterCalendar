# Avisos menores de la entrega 1 del calendario del movil (solo lectura)

Uno por linea: `- <donde> · <que> · <baja|media|alta>`. Los de la agenda del Mes (u7) y de la fila ALL_DAY (u2) ya los resolvio la parte de agendas; el recorrido completo los confirma.

- DeviceCalendarSource · `instancesBetween` no se ejecuta contra el proveedor en ningun test JVM; solo lo cubren los recorridos del emulador · media
- seed_device_calendar.py · `--deny` (user-fixed) lo estrena el recorrido completo; funciona en el AVD api36, no probado en otras versiones · baja
- DeviceCalendarRepository.query · si `calendars()` devuelve vacio por un SecurityException transitorio, `syncCalendars` olvida los conocidos y al volver todos saldrian marcados otra vez · baja
- CalendarViewModel · cada cambio de rango crea un LiveData nuevo y una consulta al proveedor, sin cache entre Mes y Semana · baja
- DayDetailAdapter.submitList · la fecha que pasa a `WeekAgenda.dayRows` es `LocalDate.now()` y no se usa para nada · baja
- CalendarFragmentMonth.refreshDayDetail · un dia con solo eventos de dia completo enseña la franja y "Nada previsto" a la vez · baja
- MonthDayBinder.dotCount · usa `loadMarkCount` con tope `MAX_DOTS`; sin test de la celda · baja
- DeviceCalendarsSheet · el estado "denegado para siempre" no se recuerda entre aperturas de la app: vuelve a "Conectar" y el aviso con ajustes sale tras pulsarlo · baja
- DeviceCalendarsViewModel · `reload()` en cada `onResume` de Mes y de la hoja consulta calendarios del proveedor en el pool de E/S · baja
- bbadb.py / _steps.ps1 · el verbo ABSENT es nuevo y solo lo usan los recorridos del calendario del movil · baja
- device-calendar.steps · el estado marcado de la casilla no se lee (la gramatica no tiene `checked`); se comprueba por el efecto en la agenda y por la captura · baja
- plan calendario-del-movil.md · las secciones 1 y 7 siguen hablando de v17 / MIGRATION_16_17; la nota de la entrega 1 dice que se leen como v18 / MIGRATION_17_18 · baja
