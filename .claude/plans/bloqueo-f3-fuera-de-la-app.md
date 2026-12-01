# Bloqueo F3 — Fuera de la app

Status: proposed
Created: 2026-12-01
Last updated: 2026-12-01

> Especificación y tablero: [bloqueo-por-tramos.md](bloqueo-por-tramos.md) · Prototipo: [`docs/bloqueo/prototipo-v4.html`](../../docs/bloqueo/prototipo-v4.html) · Referencias: [`docs/bloqueo/ref/`](../../docs/bloqueo/ref/)
> Decisiones que aplica: D-B05, D-B10, D-B14 · Restricciones: §6 de la especificación, todas

## Objetivo

Ver el uso sin abrir BBetter: una notificación fija con el número de minutos que quedan junto a la hora, encendida por defecto, y un widget de escritorio en dos tamaños.

## Prerrequisitos

1. **F2 integrada en `main` y probada por el usuario en su móvil.**
2. **El móvil físico del usuario conectado por `adb`** para la parte 1. Sin él, la entrega no empieza.
3. El permiso de notificaciones ya lo pide `PermissionGate`; no se añade ningún permiso nuevo.

## Alcance

- **Entra:** la prueba del icono con número en un móvil real; el resumen «qué límite está más cerca de agotarse»; la notificación fija y su interruptor en Bloqueo; el widget pequeño y el grande.
- **No entra:** la burbuja flotante; el chip de Android 16; un servicio en primer plano nuevo (la notificación la mantienen el servicio de accesibilidad y la alarma que ya existen).

## Cómo se construye

Las rutas cuelgan de `app/src/main/java/com/example/bbettercalendar/`.

- **El número junto a la hora es el icono pequeño de la notificación**, dibujado como mapa de bits con la cifra (`Icon.createWithBitmap`, API 23 o superior). Va en un solo color, caben dos cifras, y Android lo esconde si hay muchas notificaciones. **No está confirmado por documentación**: por eso la parte 1 lo prueba antes de construir nada encima.
- **Resumen en Java puro.** A partir de las reglas y sus estados (lógica de F1), elige qué enseñar y da el texto, el progreso y la cifra. Regla: entre los límites que aún tienen margen, el que menos minutos tiene por delante, sea del móvil o de una app. Si el móvil está en pausa, o no queda ningún límite con margen, enseña la pausa (la del móvil antes que la de una app). Con margen: «Instagram · llevas 12 de 20 min». En pausa: «Instagram en pausa hasta las 17:00» y candado. La cifra del icono son los minutos que quedan (única excepción a «llevas», D-B05).
- **Notificación.** Canal nuevo y silencioso, declarado en `notifications/NotificationChannels`. Fija, con barra de progreso. Solo existe mientras haya alguna regla activa (D-B14) y el interruptor esté encendido (por defecto, sí).
- **Quién la actualiza.** Con el servicio de accesibilidad concedido, un tictac por minuto mientras la pantalla está encendida y en cada cambio de app; sin él, la alarma de avisos de F1 (cada 5 minutos). Nunca un bucle sobre `UsageStatsRepository`: se reutiliza el estado que el motor ya calcula.
- **Si el usuario la descarta** (se puede desde Android 14), vuelve a salir al empezar el tramo siguiente.
- **Interruptor** «Uso en la barra de arriba» en la sección «Más» de la pestaña, como en `01-pestana.png`.
- **Widgets.** Un `AppWidgetProvider` por tamaño, con `RemoteViews` (solo vistas admitidas: texto, imagen y barra de progreso). El pequeño enseña un límite; el grande, una barra por regla hasta donde quepa. Android los refresca despacio: además del refresco periódico, se actualizan con el mismo tictac que la notificación. Tocar un widget abre la pestaña Bloqueo.

## Partes

Seis.

| # | Parte | Ficheros principales | Referencia y escenario | Aceptación | Depende de |
|---|---|---|---|---|---|
| 1 | **Prueba en un móvil real del icono con número.** Una notificación de prueba, solo en depuración, que recorre las cifras 0, 8, 12, 45, 99 y el candado | `src/debug/**` | `10-notificacion.png` (la barra de estado) | Capturas de la barra de estado del **móvil físico** (`adb -d exec-out screencap`) con cada cifra, guardadas en `.claude/plans/bloqueo-f3/captures/`. **El usuario decide** mirando su móvil y las capturas: número, o candado fijo. La decisión se anota en el tablero antes de seguir. Esta parte no se da por buena con el emulador. | — |
| 2 | **Resumen para fuera de la app** en Java puro | `limits/**` o `notifications/blocking/**` y su test | — | Tests JVM con reloj falso sobre los escenarios fijos: en `reglas` elige la app A (quedan 8) aunque B esté en pausa; en `pausa-movil`, el candado y «hasta las 17:00»; sin reglas activas, nada que enseñar; textos exactos. | — |
| 3 | **Notificación fija** e interruptor en Bloqueo | `notifications/NotificationChannels`, `notifications/blocking/**` (nuevo), `blocking/BlockerAccessibilityService` (tictac), `usage/limits/**`, `ui/blocking/**`, `*_blocking.xml` | `10-notificacion.png`, `11-notificacion-pausa.png`, fila de «Más» en `01-pestana.png` · `reglas` y `pausa-movil` | Recorrido: con `reglas`, la notificación existe (`dumpsys notification`) con el texto del resumen; al apagar el interruptor desaparece; al encenderlo vuelve. Dos capturas del panel de notificaciones desplegado comparadas con su referencia (R1). Tests JVM: se repone en el tramo siguiente tras descartarla; no existe sin reglas activas. | 1, 2 |
| 4 | **Widget pequeño** | `widget/**` (nuevo), `res/xml/` y `res/layout/` del widget, `AndroidManifest.xml` | Mitad superior de `12-widget.png` · `reglas` | El proveedor está registrado (`dumpsys appwidget` lo lista). Captura del widget pintado en una actividad de depuración que lo aloja, comparada con la referencia. Test JVM de los datos que pinta. | 2 |
| 5 | **Widget grande** | `widget/**` | Mitad inferior de `12-widget.png` · `reglas` | Lo mismo que la 4: una barra por regla, la app en pausa con su hora en rojo y candado. | 2 |
| 6 | **Recorrido y cierre** | `steps/bq-fuera.steps`, `systems/notifications.md`, `systems/app-limits.md`, CLAUDE.md, tablero, este plan, `notes/avisos.md` | Todas | Recorrido completo sin `FATAL EXCEPTION`. Una invocación: `assembleDebug testDebugUnitTest lint`. La auditoría de tokens no sube. «No verificado» actualizado (R6) y lista de avisos menores (R7). | todas |

**Orden.** La 1 y la 2 a la vez. La 3 espera a la decisión de la 1. La 4 y la 5 pueden ir a la vez que la 3. La 6 al final.

**Si la parte 1 sale mal** (el número no se lee, se recorta o el sistema lo sustituye): el icono es un candado fijo y los minutos se leen al desplegar. La parte 3 se hace igual, sin el dibujo de la cifra; la referencia `10-notificacion.png` vale salvo por el número.

**Modelos.** Sonnet para todas.

## Riesgos

- **El icono con número es la apuesta de esta entrega.** Por eso va primero y lo decide una persona mirando su móvil.
- **Otros fabricantes.** Lo que se ve bien en el móvil del usuario puede verse distinto en otra capa de Android. Queda anotado; no se resuelve aquí.
- **Batería.** Un tictac por minuto solo con la pantalla encendida, reutilizando el estado del motor. El cierre anota cuántas consultas de uso hace una sesión.
- **Widgets en el emulador.** Colocar un widget en el lanzador no se automatiza bien; por eso se prueba el dibujo en una actividad de depuración y el registro con `dumpsys`. Colocarlo de verdad va a «No verificado».
- **Declaración de Google Play.** El servicio de accesibilidad gana un uso (mantener la notificación al día). El texto de consentimiento y la declaración se revisan en el cierre.

## Hecho cuando

1. La decisión sobre el número está tomada por el usuario y anotada.
2. Con reglas activas hay una notificación fija con el límite más cercano a agotarse; se apaga y se enciende desde Bloqueo; viene encendida.
3. Los dos widgets se pueden añadir y enseñan lo mismo que la pestaña.
4. `assembleDebug testDebugUnitTest lint` en verde; la auditoría de tokens no sube.

## No verificado

Lo que solo se puede comprobar en el móvil físico.

1. El número junto a la hora durante un día normal: que cambia cada minuto mientras se usa una app con regla y que se lee a simple vista.
2. Que al descartar la notificación vuelve en el tramo siguiente, y que no molesta (sin sonido ni vibración).
3. Colocar los dos widgets en el escritorio real, con su tamaño, y que se actualizan en unos minutos.
4. Que con muchas notificaciones el icono no desaparece siempre.
5. El consumo de batería de un día con la notificación encendida.
6. Cómo se ve en un móvil de otro fabricante, si hay alguno a mano.
