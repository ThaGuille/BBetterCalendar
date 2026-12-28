# Bienvenida: implementación completa

**Status:** done (2026-12-28)
**Created:** 2026-12-28
**Last updated:** 2026-12-28

Cubre lo que quedaba de [`bienvenida-y-primeros-dias.md`](bienvenida-y-primeros-dias.md): segunda mitad de la fase 1 y
fases 2, 3 y 4. Pantallas: `docs/bienvenida/prototipo-v1.html` y `docs/bienvenida/ref/`. **Donde este documento y el
prototipo no coincidan, manda este.**

## Lo que cambió el usuario al probar el prototipo (2026-12-28)

| ID | Prototipo v1 | Ahora |
|---|---|---|
| U1 | El paso 4 informa de los permisos y no pide nada | Los permisos **se dan ahí**, cada uno con su botón. Una pantalla solo informativa no le importa a la mayoría |
| U2 | La primera sesión parece una pantalla hecha para la bienvenida | Es la pantalla Focus real, sin nada añadido |
| U3 | La cuenta sale después de planear la siguiente sesión | Sale al acabar la primera sesión, **la complete o la corte**, y antes de planear |
| U4 | «Planear la siguiente» se puede tocar sin haber acabado la primera | Está bloqueado hasta completar la primera |

El resto se aprueba como está: P1 A, P2 «Avisos y permisos», P3 una pantalla, P4 10 minutos, P5 lista abierta.

**U1 y la norma de Play (W6).** La lista del paso 4 no es la explicación de accesibilidad: «Permitir» abre la suya, a
pantalla completa, sola y con aceptación, y de ahí se va a Ajustes. El orden depende del objetivo (los del bloqueo van
primero para «usar menos el móvil»). Todo se puede dejar para luego.

## Recorrido real

1. `SplashActivity`: sin fila `Stats` es una instalación nueva, `WelcomePrefs.markFreshInstall()`.
2. `MainActivity` abre `navigation_welcome` encima de Inicio. Portada, objetivo, días, hora, permisos, empezar. El paso se
   guarda: cerrar la app lo retoma.
3. «Empezar ahora» crea la tarea (o el proyecto y su tarea) y arranca Focus con `startTaskFocus`. «Usar menos el móvil»
   crea el límite y abre la pestaña Bloqueo.
4. Al acabar la primera sesión, `FollowUp` decide: cuenta (una vez, solo con `FEATURE_SOCIAL` y sin sesión iniciada) y, si
   se completó, «¿Cuándo es la siguiente?».
5. Inicio enseña «Primeros pasos» hasta completarlos, cerrarlos o 7 días.

**La hora aceptada se cumple.** «Avísame a las 18:00» deja la cita puesta al tocarlo, para la próxima vez que sean las
18:00. Se cumple aunque después cierre la app, salte, lo deje para más tarde o corte la sesión.

**Duraciones.** 10, 15 y 20 minutos. El prototipo ofrecía 25, que con el temporizador de serie (20) sale partido en 20 + 5.

**Avisos rechazados.** La bienvenida cuenta como un ofrecimiento (`recordOffer`). Planear una sesión es una petición
explícita (`AskReason.NEXT_SESSION`): se salta la espera de 7 días, no el máximo de 3.

## Piezas

| Pieza | Qué es |
|---|---|
| `welcome/WelcomePrefs`, `WelcomeGoal`, `WelcomeSteps`, `FollowUp`, `FirstSteps`, `SessionTimes` | Estado y reglas puras, con tests JVM |
| `welcome/WelcomeSetup` | Crea tarea, proyecto o límite; pone y mueve la cita |
| `ui/welcome/*` | `WelcomeFragment`, `AccountOfferFragment`, `PlanNextSheet`, `FirstStepsCard` |
| `ui/permissions/*` | Explicación a pantalla completa y filas de permiso (bienvenida y «Avisos y permisos») |
| `blocking/AdvancedProtection` | Protección avanzada de Android: dice que no se puede y no manda a Ajustes |

## Verify

`bash scripts/check.sh`, y recorridos en el emulador con instalación limpia: `welcome-study`, `welcome-cut`,
`welcome-later`, `welcome-phone`, `welcome-perms`; más los `notif-ask-*`. Las demás pruebas arrancan sin bienvenida
(`--ez bb_skip_welcome true`, solo debug, lo pone `START`).

**No verificable en el emulador:** la advertencia de accesibilidad de cada fabricante y la entrada con Google real.

**Visto el 2026-12-28** en Android 16 y 17, en español y en inglés: todos esos recorridos; una sesión real de 10 minutos
hasta «Primeros pasos» con 3 de 5; el aviso prometido, que salió solo a las 18:00 y arrancó Focus; los permisos de uso y
accesibilidad concedidos y sin conceder al volver de Ajustes; y la Protección avanzada encendida.
