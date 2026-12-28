# Bienvenida, permisos y primeros días

**Status:** in progress (aprobado por el usuario el 2026-12-28; prototipo v1 hecho, a falta de sus cinco decisiones; primera mitad de la fase 1 hecha y comprobada en el emulador)
**Created:** 2026-12-28
**Last updated:** 2026-12-28

## Summary

Una persona que instala BBetter hoy aterriza en Inicio sin explicación, y el diálogo de avisos de Android
aparece solo al abrir. Este plan añade: una bienvenida de cinco pasos que **configura** la app en vez de
explicarla, una primera sesión real nada más acabar, un motivo concreto para volver al día siguiente, los
permisos explicados y pedidos en el momento de usarlos, y la cuenta ofrecida una vez, sin obligar.

Este documento guarda la investigación, las decisiones y las fases. El plan detallado de cada fase se escribe
al abrirla (`bienvenida-fN-*.md`), con las restricciones R1 a R9 de [`bloqueo-por-tramos.md`](bloqueo-por-tramos.md) §6.

## Estado actual que condiciona el plan

- **Primera apertura.** `SplashActivity` crea las filas `Stats` y `Configuration` si no existen y abre
  `MainActivity` en Inicio. No hay bienvenida. Que `statsDao.getStats() == null` antes de sembrar es la señal
  de «instalación nueva».
- **Avisos.** Hasta el 2026-12-28 el diálogo del sistema salía solo en `MainActivity.onStart()`. Ahora se ofrece en
  contexto con `NotificationAskSheet` (ver [`notifications.md`](../docs/systems/notifications.md)).
- **Acceso al uso y accesibilidad.** Ya se piden en contexto (al crear una regla o al activar el bloqueo de
  Focus), con `UsageDisclosureDialog` y `AccessibilityDisclosureDialog`, y el consentimiento queda en
  `ConsentRecord`. Lo mejorable es la forma: son diálogos de texto largo.
- **Cuenta.** Google, correo, puerta de edad y perfil están hechos (F1 de [`sistema-social.md`](sistema-social.md)),
  con `FEATURE_SOCIAL = false` en release hasta cerrar L.6. La cuenta solo sirve para amigos: **no guarda tareas,
  calendario ni proyectos en la nube**, así que ningún texto puede prometer copia de seguridad.
- **D-008** (`docs/social/decisiones.md`): login perezoso, la app completa funciona sin cuenta.
- **Piezas que se reutilizan:** `WeeklyGoalStore` (objetivo 1 a 7 días, 3 por defecto), `TaskStartScheduler`
  (aviso a la hora de empezar una tarea, que arranca la sesión), `NudgePolicy` (máximo 2 avisos diarios,
  silencio de 22:00 a 08:00, se retira tras 3 ignorados), `FirstFocusCelebrationPopup`, `CelebrationView`,
  `SocialEntryRouter`, `JoinFriendsSheet`.
- **Sin analítica.** PostHog está diferido en `docs/defered.md`.

## Investigación

Consultada el 2026-12-28. «Experimento» significa que hubo grupo de comparación; «dato de empresa», que lo
cuenta la propia empresa sin publicar método.

| ID | Hallazgo | Tipo | Qué cambia aquí |
|---|---|---|---|
| W1 | Mover el registro unos pasos más tarde dio a Duolingo ~20 % más usuarios diarios; afinar las peticiones con «Más tarde», un 8,2 % acumulado ([First Round, 2017](https://review.firstround.com/the-tenets-of-a-b-testing-from-duolingos-master-growth-hacker)) | Dato de empresa | La cuenta va después de la primera sesión y se puede aplazar |
| W2 | La guía de Android pide enseñar el valor antes de pedir permisos o cuenta, y dejar siempre saltar y retomar ([Android](https://developer.android.com/design/ui/mobile/guides/patterns/onboarding)) | Guía oficial | Orden de todo el recorrido |
| W3 | Tutorial de tarjetas frente a saltarlo: éxito 91 % y 94 % (sin diferencia significativa); con tutorial las tareas parecieron más difíciles, 4,92 frente a 5,49 sobre 7 ([NN/g, 2020](https://www.nngroup.com/articles/mobile-tutorials/), 70 personas, 4 apps de iPhone) | Experimento | Nada de carrusel explicativo; se aprende haciendo |
| W4 | Permiso al abrir y sin explicar: 74 % acepta. En contexto y explicado: 92 % ([Elbitar 2021](https://www.usenix.org/conference/usenixsecurity21/presentation/elbitar), 473 personas, maquetas) | Experimento | Quitar el diálogo de avisos del arranque |
| W5 | Decir para qué **no** se usa un permiso y que se puede quitar sube la aceptación y la sensación de control. Solo vale si es verdad ([Elbitar 2025](https://ndss-symposium.org/wp-content/uploads/2025-544-paper.pdf), 960 personas, viñetas) | Experimento | Texto de las pantallas de permiso |
| W6 | Play exige que la explicación de accesibilidad vaya sola, justo antes de pedirlo, en el uso normal de la app y con aceptación activa ([política](https://support.google.com/googleplay/android-developer/answer/10964491), [datos de usuario](https://support.google.com/googleplay/android-developer/answer/10144311)) | Norma | La bienvenida informa, pero **no** pide accesibilidad ni recoge ese consentimiento |
| W7 | Separar la racha del objetivo diario (basta una lección) subió la retención del día 14 un 3,3 % y un 19 % los usuarios nuevos con racha ([Duolingo, 2020](https://blog.duolingo.com/improving-the-streak)) | Experimento | Objetivo inicial pequeño: una sesión y el día cuenta |
| W8 | Dejar elegir la meta y que el botón diga «me comprometo» «subió mucho» la retención; los primeros siete días son los más frágiles ([Lenny, 2024](https://www.lennysnewsletter.com/p/behind-the-product-duolingo-streaks)) | Dato de empresa, sin cifras | Paso 2 y foco en la primera semana |
| W9 | Fijar cuándo y dónde se hará algo ayuda a cumplirlo: d = 0,65 en 94 estudios ([Gollwitzer y Sheeran 2006](https://cancercontrol.cancer.gov/brp/research/constructs/implementation-intentions), cita secundaria) | Metaanálisis | Paso 3 y la cita para mañana |
| W10 | Una tarjeta con dos sellos ya puestos se completó más: 34 % frente a 19 % (Nunes y Drèze 2006, 300 clientes; [cifras de fuente secundaria](https://whito.co.uk/cafes/cafe-loyalty-card-head-start/)) | Experimento | «Primeros pasos» empieza con uno hecho, porque de verdad está hecho |
| W11 | La bienvenida media tiene 25 pantallas y 24,3 en productividad; solo el 7,9 % incluye tutorial. El estudio dice que no mide si funciona ([Mobbin, 2026](https://mobbin.com/blog/the-long-onboarding-a-study-of-1-460-flows), 1.460 recorridos) | Descriptivo | Muchas alargan para vender suscripción; BBetter no vende nada y puede ser corta |
| W12 | En Android, de media, vuelve el 20,3 % al día siguiente, el 5,6 % a los 7 días y el 2,1 % a los 30 (AppsFlyer, vía [Stream](https://getstream.io/blog/app-retention-guide/)) | Referencia | Contexto, no objetivo |
| W13 | Android 17 con Protección avanzada, un modo que el usuario enciende, no deja usar accesibilidad a apps como esta ([Android Authority](https://www.androidauthority.com/android-17-beta-2-advanced-protection-mode-accessibility-apps-3648860)). La documentación oficial leída no lo menciona | Prensa | Hace falta un estado «tu móvil no lo permite» |

**Contraste con lo que ya se decidió:** `NotificationPrefs` deja apagado «Planear mañana» porque la evidencia de
W9 se consideró débil para un aviso diario no pedido. No se cambia: aquí la persona elige la hora ella misma.

**Qué no se copia:** proyecciones de «años de vida perdidos» (parten de una estimación y el público es 13+),
falsas pantallas de «creando tu plan», culpa por fallar, y «Ahora no» escondido o en letra pequeña.

## Recorrido

### El primer minuto (cinco pasos, barra de progreso, «Saltar» siempre visible)

0. **Portada.** Una frase, «Empezar» y «Ya tengo cuenta» (solo con `FEATURE_SOCIAL`).
1. **¿Qué quieres conseguir?** Estudiar con constancia, usar menos el móvil, organizar mis tareas, acabar un
   proyecto. Cambia la primera acción y el orden de «Primeros pasos». Si no cambiara nada, no se preguntaría.
2. **¿Cuántos días a la semana?** `WeeklyGoalStore.setGoal`. 3 recomendado. Botón «Me comprometo a N días».
3. **¿A qué hora te viene bien?** Con «Avísame a esa hora». Solo al pedir el aviso sale el permiso de Android.
4. **Tú decides los permisos.** Informa, no pide nada: qué hay, para qué y cuándo se pediría.
5. **Tu primera sesión.** En qué y cuánto (10, 20 o 25 min). «Empezar ahora» abre Focus con todo puesto. Quien
   eligió «usar menos el móvil» ve aquí «Elige la app que más te distrae» y crea su primer límite.

Quien llega con una invitación de un amigo ve la cuenta antes: es el motivo por el que ha instalado la app.

### Al acabar la primera sesión

6. **Día 1 de N.** Celebración y «¿Cuándo es la siguiente?»: mañana a la misma hora, otra hora, ahora no. Crea la
   tarea y su aviso de empezar.
7. **Estudia con tus amigos.** Google, correo o «Ahora no», una sola vez. La edad se pregunta solo a quien quiere cuenta.

### La primera semana

8. **«Primeros pasos» en Inicio**, cinco puntos: objetivo (ya hecho), primera sesión, planificar la siguiente, un
   límite para la app que más distrae, y amigos (o conectar el calendario si lo social está apagado). Se va al
   completarla, al cerrarla o a los 7 días.
9. **Una pista por pestaña** la primera vez que se entra, dentro del estado vacío y no como capa encima.
10. **Sin avisos nuevos.** Valen los de `NudgePolicy`, con la hora elegida en el paso 3.

## Permisos

| Permiso | Hoy | Propuesta |
|---|---|---|
| Avisos | Al abrir, sin explicar | En el paso 3 o al planificar la siguiente sesión, siempre tras pedir un aviso |
| Acceso al uso | Al crear un límite | Igual, con pantalla propia: para qué, qué ve, qué no |
| Accesibilidad | Al crear un límite o bloquear en Focus | Igual, en pantalla propia y separada: qué ve, qué no ve, qué aviso enseñará Android, los toques exactos y, al volver, la confirmación de que funciona |
| Calendario | Al conectar | Igual |

Además, una pantalla «Permisos» con el estado de cada uno y cómo quitarlo.

## Plan

| Fase | Qué se entrega | Tamaño | Depende de |
|---|---|---|---|
| **0 · Prototipo** (v1 hecha, faltan decisiones P1 a P5) | [Artefacto interactivo](https://claude.ai/artifact/T5pjYdELFLuQ3suym2if5m) con todas las pantallas y alternativas; copia en `docs/bienvenida/prototipo-v1.html` y capturas en `docs/bienvenida/ref/` | Pequeño | D-W1 |
| **1 · Permisos sin susto** | Programado: fuera el diálogo del arranque y hoja que explica los avisos. Visto en el emulador (recorridos `notif-ask-focus`, `-reminder`, `-limit` y `-denied`). Falta: pantallas de uso y accesibilidad; pantalla «Permisos»; estado de Protección avanzada | Pequeño | Que esté en `main` el cambio en curso de `AccessibilityDisclosureDialog` y `AccessibilityConsent` |
| **2 · Bienvenida y primera sesión** | Pasos 0 a 5, detección de instalación nueva, «Ver la bienvenida otra vez» | Grande | 0 |
| **3 · Volver mañana** | Pasos 6, 8, 9 y 10 | Mediano | 2 |
| **4 · Cuenta** | Paso 7, «Ya tengo cuenta» y el camino de la invitación, todo tras `FEATURE_SOCIAL` | Mediano | 2 |
| **5 · Prueba con personas** | Cinco personas nuevas usando la app sin ayuda; ajustes | Pequeño | 1 a 4; coincide con la semana de L.6 |

Conviene grabar el vídeo de accesibilidad para Play después de la fase 1, para que enseñe las pantallas definitivas.

### Detalles que no se deben olvidar

- Quien ya usa la app no ve la bienvenida al actualizar. Al restaurar una copia de Android se restauran las
  preferencias pero no los permisos: el estado de cada permiso se lee del sistema, nunca se recuerda.
- Un aviso, un enlace de invitación o el widget pueden abrir la app antes de la bienvenida.
- Cerrar la app a mitad retoma en el mismo paso.
- `TaskStartPolicy` se escribió para tareas de proyecto: comprobar que sirve para una tarea sin proyecto.
- Textos en `strings_welcome.xml` y su gemelo `values-es`; colores `bb_*`.

## Cómo sabremos si funciona

- **Señal principal:** la persona termina una sesión el primer día y otra en un día distinto de esa semana.
- **Con cinco personas no hay porcentajes.** Se mira dónde dudan, qué saltan y qué creen que hace cada permiso.
- Fechas de cada paso guardadas solo en el móvil. Medir en remoto necesita PostHog y consentimiento.

## Decisiones

| ID | Decisión | Estado |
|---|---|---|
| D-W1 | Cuándo se ofrece la cuenta. A: tras la primera sesión, con «Ahora no» y «Ya tengo cuenta» en la portada (recomendada). B: un paso más de la bienvenida, que se puede saltar. Obligatoria queda descartada por D-008, W1 y W2 | **A** (usuario, 2026-12-28) |
| D-W2 | Cinco pasos que configuran, sin carrusel | aceptada (usuario, 2026-12-28) |
| D-W3 | La bienvenida no pide accesibilidad ni acceso al uso | aceptada (W6 obliga a separar la de accesibilidad) |

## Open questions

Son las del final del prototipo; bloquean las fases 1 (segunda mitad), 2 y 3.

- **P1.** Portada A (una frase) o B (las tres cosas que hace la app). Recomendada: A.
- **P2.** Dónde vive «Permisos». Recomendada: ampliar la pantalla de Notificaciones y llamarla «Avisos y permisos».
- **P3.** Accesibilidad en una pantalla (A) o en dos (B). Recomendada: A.
- **P4.** Duración marcada en la primera sesión. Recomendada: 10 minutos.
- **P5.** «Primeros pasos» como lista abierta (A) o solo el siguiente (B). Recomendada: A.

### Para el plan de la fase 2

- Hasta que la bienvenida de la fase 2 ofrezca los avisos a todo el mundo, a quien solo use tareas sin hora (avisos
  diarios) o amigos no se le preguntan.
- La hora del paso 3 no puede ser un aviso diario suelto: «Tu día» solo sale si hay algo planeado. Sirve de hora por
  defecto para la sesión que se planea en el paso 6, y es esa tarea la que avisa.
- Quien rechaza los avisos en el paso 3 no debe volver a verlos ofrecidos al empezar la primera sesión: la bienvenida
  tiene que llamar a `PermissionGate.recordOffer()`. La cita del paso 6 los ofrece otra vez, y ahí la espera de 7 días
  de `shouldOffer()` lo impediría: decidirlo en ese plan.

## Verify

Cada fase cierra con `bash scripts/check.sh`, capturas comparadas con el prototipo y un recorrido corto en el
emulador con instalación limpia. Solo el móvil real prueba el aviso de accesibilidad de cada fabricante.
