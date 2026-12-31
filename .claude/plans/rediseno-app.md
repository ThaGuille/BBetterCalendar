# Rediseño de la app con estilo propio

**Status:** in-progress. La entrega 1 está hecha en la rama `rediseno`, sin juntar con `main`; falta que el usuario la pruebe en su móvil. La entrega 2 no se empieza antes
**Created:** 2026-12-31
**Last updated:** 2026-12-31

## Summary

La app cambia de aspecto entera: dibujos grandes de un templo en Inicio, Focus, Progreso y la portada de app bloqueada;
colores nuevos con **modo de día y de noche** (hoy solo hay oscuro); letras nuevas y botones de esquina suave. El usuario ya
eligió el estilo, una opción de cada pantalla principal, la noche «A» (azules con rojo teja) y la franja azul claro de «Todo el
móvil». Este plan dice en qué orden se programa y qué no se puede romper. No cambia la base de datos: no hay migración de Room.

Tres documentos acompañan a este, en [`rediseno-app/`](rediseno-app/):

- [`estilo.md`](rediseno-app/estilo.md): letras, botones, tarjetas, avisos, medidas, y cómo se traducen a los estilos de hoy.
- [`colores.md`](rediseno-app/colores.md): los 117 colores de día y de noche. Desde la entrega 1 están en
  la app (`values/palette.xml`, `values/colors.xml` de noche y `values-notnight/colors.xml` de día): esos son los que valen.
- [`pantallas.md`](rediseno-app/pantallas.md): por pantalla, qué hay hoy, qué pide el diseño, qué estados tiene y qué no romper.

**Material que no está en el repositorio** (carpeta local de Windows, ignorada por git; en la otra máquina hay que pedirlo):
`.claude/worktrees/estudio-marca/bocetos/v7/`, con `referencia/` (50 capturas: cada pantalla, de día y de noche), `arte/` (18 dibujos
`art_*.webp` sin textos, 0,7 MB en total) y `fuentes/` (cuatro grosores de la letra de texto, la de títulos y sus licencias). Los
bocetos se ven también en el lienzo privado del usuario, página «Ronda 7».

## Plan

### Cómo se trabaja

- Rama `rediseno` en un worktree propio (copia `local.properties`). `main` sigue publicable: **no se junta hasta que acabe la
  entrega 2 y el usuario lo diga**. Es la excepción a la regla 8 de `CLAUDE.md`, porque una app con media pantalla nueva y media
  vieja no se puede dar por buena. La rama se sube a `origin/rediseno` como copia, y trae `main` cada vez que empieza una entrega.
- Una entrega cada vez, y dentro, un commit por paso. Después de cada pantalla: capturas en el emulador, de día y de noche, junto
  a su boceto, y se comparan una a una. Lo que no coincida se arregla o se apunta como cambio a propósito.
- El usuario prueba en su móvil al final de la entrega 1 y al final de cada pantalla de la 2.
- Nada de lo que hoy se puede hacer desaparece sin estar en la lista «Se retira» de `pantallas.md`.
- El nombre futuro de la app no se escribe en el repositorio: donde un boceto lo lleve, la app dice «BBetter».

### Entrega 1. La base y el Inicio (pantalla piloto)

Objetivo: que el usuario tenga en su móvil el Inicio nuevo, de día y de noche, y decida si el estilo funciona de verdad. El resto
de pantallas cambia solo de colores, letras y esquinas; se verá a medias y es normal.

1. **Separar los dobles sentidos, todavía con los colores de hoy.** Con dos modos, un color no puede ser fondo y letra a la vez.
   - `bb_primary` y `bb_accent_reward` quedan solo para fondos. Como letra o icono pasan a `bb_primary_bright` (en layouts son 4 y
     13 usos; buscar también en Java, estilos y drawables).
   - `bb_sanct_*` queda solo para lo que va encima del dibujo de Focus. Hoy lo usan también Proyectos, el editor de tarea, la hoja
     del calendario, las filas de Inicio, `activity_create_task`, `dialog_quick_add` y `styles_typography.xml`: pasan a `bb_*`.
   - `bb_on_surface` significaba también «el claro»: `WeekViewItemAdapter:64` y `DeviceCalendarAdapter:137` eligen la letra según la
     luz del fondo; que comparen contraste con los dos candidatos.
   - Acabado cuando: `check.sh` pasa y las pantallas se ven casi igual que antes.
2. **Letras.** Copiar `fuentes/` a `res/font`; `bb_font*.xml` apunta a la letra de texto (400, 500, 600, 700; desaparece 800) y
   `bb_font_title.xml` nuevo lleva la de títulos (solo 400). Qué estilo usa cada una: [`estilo.md`](rediseno-app/estilo.md).
   Cambiar las licencias de `.stitch/assets/fonts/OFL.txt`.
3. **Colores.** `palette.xml` y `colors.xml` (noche) sustituyen a los de hoy; el de día va en `values-notnight/colors.xml`. A la vez:
   `check-legacy-palette.js:39` con las familias nuevas; `token_audit.py` con una comprobación nueva: todo token está en los dos
   ficheros, y `bb_primary` no se usa como letra ni tinte; `CalendarPaletteTest` lee los dos modos (hoy solo uno) y cambia tres
   reglas que eran del modo oscuro (ver `pantallas.md`, Calendario); `check_project_colours.py`, igual.
4. **Día, Noche y Automático.** `AppearancePrefs` (SharedPreferences, como `NotificationPrefs`; **no** en la tabla de configuración
   de Room) leída en `DBMigration.onCreate:63` en lugar del `MODE_NIGHT_YES` fijo. Por defecto, Automático. Y lo que no sigue solo:
   - iconos de las barras del sistema: un booleano de recursos en `InsetsHelper:76-77`, `themes.xml:42-43` y `:120`;
   - la portada (`BlockCover:57`) se dibuja desde un servicio y seguiría al sistema, no a la app: crear su contexto con
     `createConfigurationContext` y el modo elegido;
   - la tarjeta de compartir se fija en noche, para que la imagen salga siempre igual;
   - la pantalla de arranque puede dar un fogonazo si el modo elegido no es el del sistema: en Android 12+,
     `UiModeManager.setApplicationNightMode` (sin probar);
   - cambiar de modo recrea la pantalla: comprobarlo **con una sesión en marcha**, con una hoja abierta y con texto a medias.
5. **Formas.** `radius_card` 20 → 14. Los botones no son `ShapeAppearance.BBetter.Pill` (esa la usan también fichas y otros):
   forma `.Button` nueva de 14 en `styles_components.xml:68, 98, 117`. Esquinas sueltas que hay que revisar: `estilo.md`.
6. **Piezas comunes:** botón de 56 y de 52, interruptor, casilla, selector de tres, fila con raya, tarjeta, tarjeta roja, enlace.
   Lo que ya existe se reestiliza; no se crean gemelos.
7. **Inicio.** Cabecera con el dibujo (`art_home_dia` y `_noche`) detrás de saludo, campana y perfil; un degradado de
   `bb_surface` transparente a opaco lo funde con el fondo. Detalle y estados en `pantallas.md`. Incluye con una sesión en
   marcha, el primer día y sin tareas.
8. **Dónde se elige el modo:** de momento una fila «Aspecto» en la pantalla de avisos y permisos de hoy. La pantalla de Ajustes
   entera llega en la entrega 2.

**Los dibujos:** van en `drawable-nodpi` y `drawable-notnight-nodpi` con el mismo nombre (1236 px de ancho, el triple de 412).
Cargarlos al tamaño de la pantalla, no enteros. Medir en el emulador el arranque y la memoria antes y después, y apuntarlo
aquí. Si el arranque empeora de forma visible, cargar el dibujo después del primer fotograma.

**Medido (2026-12-31)**, versión debug, mismo emulador y mismo momento: el arranque pasa de 3,20 a 3,34 s de media (+0,15 s) y
la memoria de 117 a 124 MB (+7 MB). No se nota a simple vista, así que el dibujo se carga con la pantalla y no después.

**Cambios a propósito frente a los bocetos:**

- La tarea de «Lo siguiente» también sale en la lista «Hoy», y tocar una fila la pone como siguiente. Las filas no llevan botón de
  empezar.
- «Quitar», en una tarea atrasada, enseña «Deshacer» durante 6 segundos.
- La campana ya no lleva un punto fijo cuando no hay cuenta, y el perfil es siempre crema, de día y de noche.
- Donde una captura y `colores.md` no dan el mismo tono, manda `colores.md` («Añadir», el rojo de atrasada).
- En Inicio, solo los segundos del botón «Volver a Focus» tienen cifras de ancho fijo: con todas quedaba un hueco raro.
- El botón de empezar de Focus no hace caso durante 0,7 s al abrirse, para que un segundo toque desde Inicio no pause la sesión.

- La invitación a estudiar con amigos no sale mientras se ve «Primeros pasos», que ya lleva la misma.

**Se deja para la entrega 2:** la tarjeta roja, que solo usan Bloqueo y la app tapada; y el número de semanas de la racha, que vuelve
con las fichas de Progreso (mientras tanto, la ventana de la racha enseña los días y la meta).

**Sin comprobar:** un móvil de verdad (contraste al sol, gasto y soltura), Android 11 o anterior (allí el modo se cambia por otro
camino) y los amigos con cuentas reales (se vieron con datos de mentira).

**Parada:** el usuario lo prueba. Con sus cambios se corrige `estilo.md` antes de seguir, porque todo lo demás sale de ahí.

### Entrega 2. Las demás pantallas principales

De menos a más riesgo. Cada una con sus vacíos y sus errores.

| Orden | Pantalla | Tamaño | Lo que más puede fallar |
|---|---|---|---|
| 1 | Proyectos | Medio | Perder funciones que el boceto esconde |
| 2 | Ajustes (nueva) | Medio | Mover el escudo sin perder el consentimiento |
| 3 | Bloqueo | Grande | Que el límite nuevo no sepa enseñar reglas ya guardadas |
| 4 | App tapada | Medio | Que tarde en salir o no se pueda cerrar |
| 5 | Calendario | Grande | El mes que se encoge al bajar la lista |
| 6 | Focus y final del ciclo | Grande | Muchos estados sobre un dibujo fijo; pantallas bajas |
| 7 | Progreso, con el dibujo provisional | Grande | La gráfica de esta semana frente a la pasada |

Al terminar la 7: pasar `main` a la rama, recorrido completo en el emulador, prueba del usuario y, con su visto bueno, a `main`.

### Entrega 3. Las secundarias

Editor de tarea y los demás formularios, ajustes del temporizador, perfil y amigos, detalle de una app, «Todo tu progreso», la
ventana de la racha, la bienvenida, la tarjeta de compartir, los iconos de los avisos y las imágenes de Google Play. Salen de
`estilo.md`: solo se dibujan antes las que lo necesiten. El icono de la app va aparte (punto 3 de [`pendientes.md`](pendientes.md)).

### Después

Lo que crece con el uso, en Progreso: es un diseño propio (punto 5 de [`pendientes.md`](pendientes.md)).

### Riesgos

- **El dibujo de Focus con fuego animado encima.** Hoy la llama ya gasta: 33 % de un núcleo medido en el emulador, sin medir en
  un móvil. El dibujo va en capas quietas y solo se repinta la zona del disco. Medir antes y después.
- **Pantallas bajas y letra grande.** Focus y la app tapada se prueban a 360×640 y con letra al 130 %.
- **Contraste de día.** Los pares de `colores.md` están comprobados con cálculo (4,5 en letra, 3 en iconos y gráficas). Falta verlos al sol.
- **Los guiones de prueba.** Las pruebas de pantalla usan los `id` de hoy (`home*`, `focus*`, `progress*`): conservar el `id` cuando la
  pieza sea la misma y actualizar `bbetter-selectors.md` y los `.steps` en el mismo commit cuando no.

## Open questions

Si el usuario no dice otra cosa, se hace lo que pone aquí.

1. **El orden y la rama aparte.** Aprobado por el usuario (2026-12-31).
2. **El modo ciclos en Focus.** El diseño no dibuja la luna que eligió para los ciclos. Propuesta: el disco es el mismo y debajo
   de la tarea pone «Ronda 2 de 3»; la luna se retira. *Preguntar antes de programar Focus.*
3. **Las cadenas al bloquear, y las tarjetas de Focus** (hoy, fallos, racha, amigos). Propuesta: salen de Focus; los datos están en
   Inicio y Progreso. *Preguntar antes de programar Focus.*
4. **El escudo** («cerrar apps al concentrarte») pasa de Bloqueo a Ajustes, y **la frase de la portada** desaparece.
5. **Ajustes** se abre tocando el perfil; la campana queda solo para la bandeja de avisos.
6. **La racha** sale de Inicio y vive en Progreso; tocándola se abre su ventana de hoy. *Hecho en la entrega 1.*
7. **Empezar desde la portada.** Hoy ese botón solo abre Focus. El diseño dice «Empezar 25 min», así que arrancaría la sesión con el
   tiempo configurado.
8. **Un cuarto color de proyecto,** verde agua, que no sale en los bocetos: hay cuatro colores de proyecto y solo tres dibujados.
9. **Una sesión sin tarea.** Con tareas pendientes, el botón de Inicio siempre empieza una de ellas; antes había una sesión suelta con un
   toque. *Preguntar al usuario cuando pruebe la entrega 1.*

## Verify

- `bash scripts/check.sh` en cada commit.
- Entrega 1: Inicio de día y de noche en el emulador junto a sus bocetos, con sesión en marcha, sin tareas y el primer día; cambio de
  modo con una sesión en marcha sin perder el tiempo; tiempo de arranque y memoria apuntados. Después, la prueba del usuario.
- Entrega 2: lo mismo por pantalla, los recorridos que toquen esa pantalla y la lista «No romper» de `pantallas.md`, punto por punto.
- La portada se prueba con `DebugCoverActivity` en sus siete casos, de día y de noche, y una vez con un bloqueo real.
- Al cerrar cada pantalla se actualizan `style_guide.md` y el documento de su sistema.
