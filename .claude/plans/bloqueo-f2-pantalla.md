# Bloqueo F2 — Pantalla Bloqueo

Status: in progress (construida y probada en el emulador; falta probarla en el móvil)
Created: 2026-12-01
Last updated: 2026-12-27

> Especificación y tablero: [bloqueo-por-tramos.md](bloqueo-por-tramos.md) · Prototipo: [`docs/bloqueo/prototipo-v4.html`](../../docs/bloqueo/prototipo-v4.html) · Referencias: [`docs/bloqueo/ref/`](../../docs/bloqueo/ref/)
> Decisiones que aplica: D-B01, D-B02, D-B04 a D-B09, D-B12, D-B13, P-01, P-02, P-03 · Restricciones: §6 de la especificación, todas

## Objetivo

La quinta pestaña, «Bloqueo», con todo lo que el usuario necesita para crear, ver y cambiar reglas sin salir de ella; la portada nueva del candado; y Progreso sin nada de bloqueo.

## Prerrequisitos

1. **F1 integrada en `main` y probada por el usuario en su móvil.** Esta entrega usa su repositorio de reglas, su lógica pura (estados, validación, pasos del selector) y sus escenarios fijos.
2. **Visto bueno del usuario a P-03** (Tiempo de pantalla y Detalle de app se quedan bajo «Más»). Si dice otra cosa, la parte 6 cambia antes de empezar.
3. Dos instancias del AVD `api36` (`avd-up.ps1 -Count 2`).

## Alcance

- **Entra:** pestaña y navegación; tarjeta de todo el móvil y lista de apps con sus estados; primer día; edición en la fila; hoja de crear regla y sus opciones avanzadas; portada K2 en sus dos variantes; retirada del bloqueo en Progreso; reubicación de Tiempo de pantalla y Detalle de app; fin del puente de `instantBlock`; texto de consentimiento de accesibilidad.
- **No entra:** el interruptor «Uso en la barra de arriba», la notificación fija y el widget (F3: un interruptor sin efecto sería un control muerto). Plantillas guardadas y «Con amigos»: solo sus casillas «Pronto». La burbuja.

## Cómo se construye

Las rutas cuelgan de `app/src/main/java/com/example/bbettercalendar/`. Paquete de interfaz nuevo: `ui/blocking/`. Recursos: `strings_blocking.xml` (y su gemelo `values-es`), `dimens_blocking.xml`, `styles_blocking.xml`.

- **Estado de pantalla en Java puro.** Una clase construye, a partir de las reglas y sus estados (lógica de F1), lo que se pinta: filas, textos «llevas / quedan / hasta las…», progreso de cada barra, si la fila está en pausa. Se prueba en JVM con los escenarios fijos; el fragment solo lo dibuja.
- **Línea de límite.** Un widget reutilizable en `ui/common/widget` (regla a la izquierda, estado a la derecha, barra debajo, con tamaño normal y grande y estado apagado) sobre `LimitBarView`. Se documenta en `style_guide.md`.
- **Selector pequeño.** `StepperView` gana un tamaño pequeño (círculo de unos 28 dp, zona táctil de 48 dp) y la posibilidad de saltar entre valores fijos; los valores siguiente y anterior salen de la lógica de F1.
- **Guardado.** La edición en la fila se guarda sola, a través del repositorio de F1 y fuera del hilo principal. La hoja guarda con su botón.
- **Permisos.** Encender el límite del móvil o crear la primera regla pide, si falta, el acceso al uso y el servicio de accesibilidad, con el aviso de consentimiento actualizado para decir que también se puede pausar todo el móvil.
- **Portada.** La dibuja el servicio de accesibilidad con los datos de la `Decision` de F1. Sus textos salen de una clase pura probada en JVM. Para la captura se usa una actividad de galería de depuración que pinta la portada con un escenario fijo (ya hay actividades de galería en `app/src/debug/AndroidManifest.xml`).
- **«Empezar un pomodoro»** abre BBetter en la pantalla de Focus. **«Cerrar»** quita la portada y va al inicio, como hoy.

## Partes

Siete. Cada parte de pantalla: implementar, **un recorrido corto** que empieza cargando su escenario fijo (R2), **la captura comparada con su referencia** (R1), una sola invocación de Gradle (R3), commit de la grabación si se regenera (R5), y su nota en `.claude/plans/bloqueo-f2/notes/`. Las capturas van a `.claude/plans/bloqueo-f2/captures/`.

| # | Parte | Ficheros principales | Referencia y escenario | Aceptación | Depende de |
|---|---|---|---|---|---|
| 1 | **Pestaña y Progreso.** Quinta pestaña con su fragment vacío con título; Progreso pierde el escudo y la tarjeta «Tus apps»; recorridos existentes actualizados | `ui/blocking/` (esqueleto), `MainActivity` (`TOP_LEVEL_DESTINATIONS`, pestaña de depuración), `bottom_nav_menu.xml`, `mobile_navigation.xml`, `ui/progress/ProgressFragment`, `fragment_progress.xml`, `ProgressViewModel`, `steps/*.steps` que tocaban `progressShieldButton` o `progressAppsCard` | Barra inferior de `01-pestana.png` · `reglas` | Recorrido: las cinco pestañas se abren por id; Progreso no contiene `progressShieldButton` ni `progressAppsCard`. Captura de la barra con cinco pestañas en el orden Inicio, Progreso, Calendario, Proyectos, Bloqueo. Los recorridos que ya existían pasan y sus grabaciones regeneradas están en el commit. | — |
| 2 | **Lectura de la pestaña.** Tarjeta del móvil, lista de apps con sus estados, primer día, sección «Más» (escudo de enfoque y las dos casillas «Pronto») | `ui/blocking/**`, `fragment_blocking.xml`, widget de línea de límite, clase pura de estado de pantalla y su test, `*_blocking.xml` | `01-pestana.png`, `03-primer-dia.png`, `04-estados.png` · `reglas`, `primer-dia`, `ultimos-5`, `pausa-dia` | Tests JVM del estado de pantalla para los cuatro escenarios (textos exactos de D-B05). Cuatro capturas, una por escenario, comparadas con su referencia en los cinco puntos de R1. «Limitar» crea la regla de 20 minutos cada hora. | 1 |
| 3 | **Edición en la fila.** La fila de app y la tarjeta del móvil se abren; un bloque por límite; menos y más; añadir y quitar límite; quitar regla; interruptor del móvil con sus permisos; «Siempre permitidas» abre el selector existente | `ui/blocking/**`, `StepperView` (tamaño pequeño), `AccessibilityDisclosureDialog` (texto) | `02-pestana-editando.png`, `05-fila-abierta.png` · `reglas` | Recorrido: abrir la fila de A, subir los minutos, añadir y quitar el segundo límite, cerrar y ver el texto de la regla cambiado sin botón de guardar. Con dos límites no se ofrece «Añadir otro límite». Dos capturas comparadas. Tests JVM de lo que la pantalla añada a la lógica de F1. | 2 |
| 4 | **Hoja de regla.** «+ Añadir» sube la hoja: apps, plantillas, límites, «Guardar»; «Más opciones» la estira: días, horario, avisar antes y las filas «Pronto». La misma hoja edita una regla desde «Más opciones» de su fila | `ui/blocking/sheet/**`, `sheet_limit_rule.xml` | `06-hoja-crear.png`, `07-hoja-opciones.png` · `primer-dia` | Recorrido: crear una regla para dos apps con la plantilla «Estricta» y verla en la lista; abrir «Más opciones», quitar sábado y domingo, guardar y reabrir para ver que se conservó. Dos capturas comparadas. El teclado y la barra del sistema no tapan «Guardar». | 2 |
| 5 | **Portada K2.** Candado, qué límite saltó, hora de vuelta, tres cifras, botón de pomodoro, «Cerrar»; variante del móvil entero sin cabecera y con las apps siempre permitidas; la portada del modo de enfoque sigue funcionando | `view_block_cover.xml`, `blocking/BlockerAccessibilityService` (pintado), clase pura de textos de la portada y su test, actividad de galería de depuración | `08-portada-app.png`, `09-portada-movil.png` · `reglas` (app B) y `pausa-movil` | Tests JVM de los textos: «Has usado tus 20 min de esta hora», «tu hora de hoy», «Vuelve a las 17:00», «Vuelve mañana», cifras con y sin límite del día. Dos capturas de la galería comparadas; la del móvil **no** lleva «Todo el móvil» arriba. | — |
| 6 | **Tiempo de pantalla y detalle de app** (P-03), y fin del puente | `ui/screentime/**`, sus layouts, `blocking/BlockDecisionEngine` (quitar la condición de `instantBlock`), fila «Tiempo de pantalla» en «Más» | Sección «Más» de `01-pestana.png`, con una fila más · `reglas` | Recorrido: «Más» → Tiempo de pantalla → una app → «Límites · Editar en Bloqueo» vuelve a la pestaña con esa fila abierta. Ninguna de las dos pantallas edita ya un límite. Test JVM: una regla de app pausa aunque `instantBlock` sea 0. Captura de las dos pantallas (sin referencia: se revisa que no queden controles de límite). | 3 |
| 7 | **Recorrido completo y cierre** | `steps/bq-tour.steps`, `systems/app-limits.md`, `progress-screen.md`, `architecture.md`, `style_guide.md`, CLAUDE.md, tablero, este plan, `notes/avisos.md` | Todas | Recorrido completo de la pestaña con los escenarios en orden, sin `FATAL EXCEPTION` en `logcat -b crash`. Una invocación: `assembleDebug testDebugUnitTest lint`. La auditoría de tokens no sube. «No verificado» actualizado (R6) y lista de avisos menores (R7). | todas |

**Orden.** La 1 primero. La 5 no depende de ninguna y puede ir a la vez que la 1 o la 2. Tras la 2, la 3 y la 4 a la vez (hay dos emuladores). La 6 tras la 3. La 7 al final.

**Modelos.** Opus para la 3 (edición con guardado automático, permisos y estados); Sonnet para el resto, con `impeccable` para lo visual que el prototipo no fije.

## Cómo se compara una captura (R1)

Quien verifica abre las dos imágenes y responde por escrito, en la nota de la parte, a estos cinco puntos. Un «no» en cualquiera devuelve la parte.

1. **Orden:** ¿los bloques y, dentro de cada uno, los elementos, están en el mismo orden que en la referencia?
2. **Jerarquía:** ¿lo que es grande, en negrita o destacado en la referencia lo es en la captura, y lo secundario sigue siendo secundario?
3. **Proporciones:** ¿las barras, los iconos, los botones de menos y más y las tarjetas guardan entre sí la relación de tamaños de la referencia?
4. **Espaciado:** ¿los márgenes y separaciones se parecen, sin elementos pegados ni huecos nuevos?
5. **Textos:** ¿los textos son los de la referencia (en el idioma del emulador), con los números del escenario?

No se comparan colores ni fuentes exactas: esos salen de los tokens.

**Diferencias esperadas con las referencias** (no son fallos):
- Los nombres e iconos de las apps son los del emulador, no Instagram, TikTok ni YouTube.
- En «Más» falta la fila «Uso en la barra de arriba» y el número junto a la hora: llegan en F3.
- Tras la parte 6, «Más» tiene una fila «Tiempo de pantalla» que el prototipo no dibuja (P-03).
- La barra de estado y la de navegación son las del sistema.

## Riesgos

- **Que nadie compare.** La otra vez el plan decía «del prototipo solo el comportamiento». Aquí la comparación es parte de la aceptación y se responde por escrito.
- **Guardado automático.** Cada toque de menos o más escribe; los toques seguidos deben agruparse para no escribir veinte veces ni perder el último valor al cerrar la fila.
- **Editar una regla en pausa.** La pantalla debe decir que el cambio entrará después, o parecerá un fallo. Texto propuesto bajo el editor: «Entra cuando termine la pausa».
- **La portada es del servicio, no de una actividad.** La galería de depuración prueba el dibujo, no que el servicio la muestre: eso va a «No verificado».
- **Recorridos antiguos.** Varios tocan el escudo o «Tus apps» de Progreso; la parte 1 los actualiza y confirma sus grabaciones.
- **Pantallas estrechas y letra grande.** La línea de límite lleva dos textos en una fila; con letra grande el estado baja a una segunda línea en vez de cortarse.

## Hecho cuando

1. El usuario puede hacer todo lo de §9 de la especificación, puntos 1, 2, 3, 4 y 6, desde la pestaña.
2. Cada captura de las partes 2 a 5 tiene su comparación escrita y aprobada.
3. Progreso no enseña nada de bloqueo y todas las reglas pausan (P-01).
4. El recorrido completo pasa sin cierres inesperados.
5. `assembleDebug testDebugUnitTest lint` en verde; la auditoría de tokens no sube.

## No verificado

Lo que solo se puede comprobar en el móvil físico. El usuario lo prueba antes de empezar F3.

1. Con datos reales: que los minutos de la pestaña coinciden con lo que de verdad ha usado cada app.
2. Que la portada nueva aparece sobre la app real al agotar un límite, con el límite y la hora correctos, y que «Empezar un pomodoro» abre Focus.
3. Que la portada del móvil entero deja abrir las apps siempre permitidas desde sus iconos.
4. Que encender el límite del móvil sin permisos lleva por los dos avisos y vuelve a la pestaña con el interruptor encendido.
5. Que editar una regla en pausa no la suelta, y que el cambio se nota en el tramo siguiente.
6. Días y horario: que una regla de lunes a viernes no pausa en sábado.
7. Cómo se ve con la letra del sistema en grande y en una pantalla pequeña.

## Lo construido (2026-12-27)

Decisión del usuario que cambia P-03: «Tiempo de pantalla» no va bajo «Más», **desaparece como pantalla**. Cada app de la
pestaña enseña siempre su uso («Hoy 41 min · media 52 min al día»), también las que no tienen regla, y tocarla abre el
detalle de app que antes colgaba de Progreso. El gráfico «día a día» se quitó.

**Comparación con las referencias** (escenarios `reglas`, `primer-dia`, `ultimos-5`, `pausa-dia`, `pausa-movil`; emulador
de 360 dp de ancho en español). Orden, jerarquía, proporciones, espaciado y textos: iguales, salvo lo esperado arriba y:
- «Siempre permitidas» ocupa dos líneas en la casilla (la referencia dibuja un texto más pequeño).
- La fila de app lleva la línea de uso que pidió el usuario; en el primer día parte en dos líneas.

Fallos que solo se vieron en las capturas y quedaron corregidos: las filas de casillas salían aplastadas (el separador de
1 dp fijaba la altura de la fila), «Días» se partía en la hoja de regla y el selector de plantillas no tenía fondo.

El recorrido `steps/bq-tour.steps` repite la pestaña con esos escenarios.
