# Pendientes de BBetter

**Status:** in progress (lista viva)
**Created:** 2026-12-28
**Last updated:** 2026-12-28

## Summary

Lo que falta para que BBetter esté completa y publicada, según el usuario. Sirve para dos cosas: recordarle qué queda
cuando lo pregunte y dar contexto a quien trabaje en ello por su cuenta. Aquí van el objetivo y el estado de cada
tema; el detalle vive en el plan enlazado.

**Cómo usarla**

- Antes de empezar un punto, comprueba su estado en el plan enlazado y en `git log`: esta lista puede ir por detrás.
- Estar en la lista no autoriza a empezar. El usuario dice qué punto se hace; «Sin el usuario» marca hasta dónde se
  puede llegar entonces sin preguntarle.
- Las decisiones de diseño se le presentan con un prototipo interactivo y varias opciones.
- Crear cuentas, pagar, publicar, desplegar en Firebase y escribir en redes lo hace siempre el usuario.
- Al cerrar un punto, pásalo a «Hecho» con la fecha. Si crece, dale su propio plan y deja aquí el enlace.

## Vista rápida

| # | Tema | Estado | Lo siguiente |
|---|---|---|---|
| 1 | Bienvenida y primeros días | En curso: prototipo v1 | Cinco decisiones del prototipo; pantallas de uso y accesibilidad |
| 2 | Amigos y parte social | Construido, apagado en release | Pulido final |
| 3 | Icono de la app | Sin empezar | Propuestas de icono |
| 4 | Pulido visual: botones e iconos | Sin empezar | Inventario con capturas |
| 5 | Progreso, social y recompensas | Idea | Explorar conceptos |
| 6 | Música de fondo en Focus | Hecha, en `main` | Probarla en el móvil |
| 7 | Más efectos de sonido | Sin empezar | Elegir los cuatro que faltan |
| 8 | Modelo de ingresos | Sin investigar | Investigación |
| 9 | Google Play y parte legal | Textos en borrador | Crear la cuenta de desarrollador |
| 10 | Marketing | Sin empezar | Propuesta de Instagram y contenido |

## Los temas

### 1. Bienvenida y primeros días

- **Objetivo:** que quien instala la app la entienda, no se asuste con los permisos y tenga un motivo para volver al día
  siguiente.
- **Estado:** investigación, recorrido y fases en [`bienvenida-y-primeros-dias.md`](bienvenida-y-primeros-dias.md).
  Prototipo v1 en `docs/bienvenida/`. El permiso de avisos ya no se pide al abrir la app.
- **Sin el usuario:** nada hasta tener sus respuestas; luego, las pantallas de permisos y la bienvenida.
- **Necesita al usuario:** las preguntas P1 a P5 del plan, que son las del final del prototipo.

### 2. Amigos y parte social

- **Objetivo:** que la gente agregue a sus amigos y compare estadísticas con ellos. Es una de las razones para entrar
  cada día y mejorar.
- **Estado:** cuenta, perfil, solicitudes e invitaciones, ranking semanal, «Estudiando ahora», ánimos y avisos están
  construidos y probados contra el emulador de Firebase. No hay nada desplegado y `FEATURE_SOCIAL` es `false` en
  release. Tablero: [`sistema-social.md`](sistema-social.md).
- **Sin el usuario:** el pulido de [`social-pulido-final.md`](social-pulido-final.md): 14 unidades, tres de ellas con
  fallos que bloquean la prueba con usuarios o el despliegue.
- **Necesita al usuario:** revisar las decisiones D1 a D10 de ese plan, y los pasos L.1 a L.7 de
  [`social-l-lanzamiento.md`](social-l-lanzamiento.md): App Check, despliegue, moderación y una semana de prueba con al
  menos 3 personas.
- **Más adelante:** sesiones conjuntas, proyectos compartidos y grupos, en
  [`docs/social/05-futuro.md`](../../docs/social/05-futuro.md).

### 3. Icono de la app

- **Objetivo:** un icono propio y reconocible. Importante: hace falta para la ficha de Play y para las redes.
- **Estado:** sigue el icono por defecto de Android Studio (`drawable-v24/ic_launcher_foreground.xml` y los
  `mipmap-*`).
- **Sin el usuario:** varias propuestas vistas en tamaño real y con distintas máscaras. Con una elegida: icono
  adaptativo, versión monocroma para los iconos temáticos y PNG de 512×512 para Play.
- **Necesita al usuario:** elegir.
- **Ojo:** conviene decidirlo a la vez que la idea del punto 5, por si comparten símbolo o mascota.

### 4. Pulido visual: botones e iconos

- **Objetivo:** que la app se vea acabada. Hay botones feos e iconos por mejorar.
- **Estado:** la paleta y las pantallas ya se rediseñaron ([`mejora-visual.md`](mejora-visual.md)). Proyectos ya pasó su
  pulido con lo que señaló el usuario (2026-12-28, [`rediseno-proyectos.md`](rediseno-proyectos.md) §1.1). Del resto de
  pantallas aún no ha dicho qué botones e iconos no le gustan.
- **Sin el usuario:** inventario con capturas de los botones e iconos de cada pantalla, incoherencias señaladas y una
  propuesta de familia única de iconos. Con `impeccable` y [`style_guide.md`](../docs/style_guide.md).
- **Necesita al usuario:** señalar los que no le gustan y aprobar la propuesta antes de cambiar toda la app.

### 5. Progreso, social y recompensas

- **Objetivo:** que ver el progreso apetezca. El usuario duda entre mejorar la pantalla de Progreso, cambiarla entera o
  juntarla con la social, y quiere gamificarla un poco: recompensas, amigos y algo propio que crezca, como el bosque de
  Forest pero con otra idea.
- **Estado:** solo la idea. Cómo es hoy: [`progress-screen.md`](../docs/systems/progress-screen.md).
- **Sin el usuario:** investigar qué recompensas funcionan y proponer 3 o 4 conceptos en un prototipo, cada uno con y
  sin la parte social dentro.
- **Necesita al usuario:** elegir el concepto. Es la decisión de producto más abierta de la lista.
- **Ojo:** la investigación social ya recoge riesgos: los rankings pueden desmotivar a quien va último y perder una
  racha compartida sienta mal ([`01-investigacion.md`](../../docs/social/01-investigacion.md), E6 y E8). Amigos es hoy un
  destino secundario por la decisión D-012; juntar las pantallas la cambiaría.

### 6. Música de fondo en Focus

- **Objetivo:** sonido opcional que ayude a concentrarse, apagado por defecto.
- **Estado:** construida el 2026-12-28: nueve sonidos (8,2 MB) hechos con fragmentos cortos que se encadenan sin fin, icono
  para activarla y desplegable en Focus. Probada en el emulador (`steps/focus-sound.steps`). Cómo funciona: `systems/pomodoro-timer.md`, «Sonido de fondo».
- **Necesita al usuario:** probarla en el móvil (sonido real, batería, pantalla apagada en una sesión larga) y, al publicar,
  el vídeo y la declaración de Google Play (`docs/legal/play-declarations-phase4.md` §3).

### 7. Más efectos de sonido

- **Objetivo:** que las acciones importantes suenen: empezar, parar, completar una sesión, tocar un botón.
- **Estado:** solo suenan las cadenas de Focus. `SoundFeedback` ya tiene las llamadas para `tap`, `start`, `stop` y
  `success`, pero faltan los ficheros y hoy no suena nada. Formato y fuentes en `app/src/main/res/raw/readme.txt`.
- **Sin el usuario:** buscar o sintetizar candidatos con licencia libre y ponerlos en una página para escucharlos.
- **Necesita al usuario:** elegir, y decir si quiere sonido en algún otro momento.

### 8. Modelo de ingresos

- **Objetivo:** saber si la app puede dar dinero y cómo, comparando anuncios y versión premium: cuánto da cada uno y qué
  viabilidad tiene. Al usuario le parece que los anuncios no van mucho con la app.
- **Estado:** sin investigar.
- **Sin el usuario:** un informe con fuentes: ingresos por usuario de cada modelo en apps parecidas, escenarios con
  distintos números de usuarios, qué ventajas podrían ser premium, qué cobran los competidores, comisión de Play y
  obligaciones fiscales y de datos públicos del vendedor en España.
- **Necesita al usuario:** decidir el modelo.
- **Ojo:** la política de privacidad publicada dice «BBetter shows no ads» y que ningún SDK de publicidad recibe datos.
  Poner anuncios obliga a cambiarla, junto con Data safety y el consentimiento. Lo que se lee por accesibilidad o acceso
  al uso no se puede usar para anuncios. El público es 13+, así que hay que mirar las normas para menores.

### 9. Google Play y parte legal

- **Objetivo:** publicar la app y pasar la revisión, que será exigente por los permisos de accesibilidad y acceso al uso.
- **Estado:** la guía paso a paso es [`play-release-guide.md`](../../docs/legal/play-release-guide.md). Hay política de
  privacidad publicada y borradores de la v2, los términos, el borrado de cuenta y las respuestas de Play, en
  `docs/legal/`.
- **Sin el usuario:** poner al día la guía y las declaraciones, que son de julio, y comprobar los requisitos actuales de
  Play. Desfases vistos el 2026-12-28: la guía aún manda a Progreso para crear límites (están en Bloqueo) y dice que nada
  necesita login; ningún documento de `docs/legal/` cubre `USE_EXACT_ALARM`. También los textos de la ficha y las
  capturas.
- **Necesita al usuario:** cuenta de desarrollador (25 $ y verificación de identidad), clave de firma y su copia, vídeo
  de demostración en el móvil, formularios y testers.
- **Ojo:** según la guía, una cuenta personal nueva exige una prueba cerrada con 12 personas durante 14 días seguidos.
  Es lo que más tarda. Los textos legales son borradores que no ha revisado un abogado.

### 10. Marketing

- **Objetivo:** que la gente conozca la app: cuenta de Instagram y algo de promoción.
- **Estado:** sin empezar.
- **Sin el usuario:** propuesta de nombre de cuenta, biografía, tono, primeras publicaciones y calendario; imágenes a
  partir de capturas de la app; y otras vías que probar.
- **Necesita al usuario:** crear la cuenta, publicar y decidir si hay presupuesto.
- **Ojo:** necesita antes el icono (3) y las pantallas acabadas (4). La campaña para conseguir testers del punto 9 puede
  ser el primer contenido.

## Orden recomendado

Propuesta de Claude, sin confirmar por el usuario.

1. Crear ya la cuenta de Play, porque la verificación tarda y no depende de nada más.
2. Icono (3), bienvenida (1) y pulido social (2).
3. Prueba cerrada de Play (9), aprovechando a los mismos testers para la semana de prueba social.
4. Mientras corre la prueba: pulido visual (4), sonidos (6 y 7) e investigación de ingresos (8).
5. Marketing (10) al abrir al público. La gamificación (5) puede ser la primera gran actualización.

## Pendiente en otros planes

- Probar en el móvil físico el bloqueo por tramos y el calendario del móvil: «No verificado» de
  [`bloqueo-f1-motor.md`](bloqueo-f1-motor.md), [`bloqueo-f2-pantalla.md`](bloqueo-f2-pantalla.md) y
  [`calendario-del-movil.md`](calendario-del-movil.md). Lo hace el usuario.
- Notificación y widgets del bloqueo: [`bloqueo-f3-fuera-de-la-app.md`](bloqueo-f3-fuera-de-la-app.md). Espera a esa
  prueba.
- Funciones aplazadas a propósito: [`docs/defered.md`](../../docs/defered.md).

## Hecho

Nada todavía.
