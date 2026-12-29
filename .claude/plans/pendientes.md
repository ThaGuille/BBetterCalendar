# Pendientes de BBetter

**Status:** in progress (lista viva)
**Created:** 2026-12-28
**Last updated:** 2026-12-29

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
| 1 | Bienvenida y primeros días | Hecha, a falta de verla con personas | Probarla con cinco personas nuevas |
| 2 | Amigos y parte social | Construido, apagado en release | Pulido final |
| 3 | Icono de la app | Dos rondas de propuestas, sin elegir | Esperar al nombre y al estilo (11 y 13) |
| 4 | Pulido visual: botones e iconos | Iconos hechos, botones no | Esperar al rediseño (13) |
| 5 | Progreso, social y recompensas | En pausa | Rehacer la pantalla con el estilo nuevo (13) |
| 8 | Modelo de ingresos | Investigado | Que el usuario decida |
| 9 | Google Play y parte legal | Textos de la ficha aprobados y guía al día | Crear la cuenta de desarrollador |
| 10 | Marketing y cuenta de Instagram | Pendiente, sin cuenta creada | Esperar al nombre (11) |
| 11 | Nombre de la app | Candidato casi decidido | Comprobar marcas y confirmarlo |
| 12 | Datos de uso para mejorar la app | Idea | Comparar herramientas y plan de medición |
| 13 | Rediseño con estilo propio | Se está decidiendo el estilo | Que el usuario elija |
| 14 | Imágenes y vídeos para Google Play | Pendiente | Esperar al rediseño (13) |

## Los temas

### 1. Bienvenida y primeros días

- **Objetivo:** que quien instala la app la entienda, no se asuste con los permisos y tenga un motivo para volver al día
  siguiente.
- **Estado:** investigación, recorrido y fases en [`bienvenida-y-primeros-dias.md`](bienvenida-y-primeros-dias.md).
  Todo programado y visto en el emulador (2026-12-28, [`bienvenida-f2-implementacion.md`](bienvenida-f2-implementacion.md)):
  bienvenida, permisos explicados y dados ahí mismo, primera sesión en Focus, cuenta al acabarla y «Primeros pasos». Cómo
  funciona: [`welcome.md`](../docs/systems/welcome.md). La oferta de cuenta solo sale con `FEATURE_SOCIAL`.
- **Sin el usuario:** ajustes según lo que se vea en la prueba.
- **Necesita al usuario:** la prueba con cinco personas nuevas, y ver en su móvil la advertencia de accesibilidad del
  fabricante y la entrada con Google real.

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
- **Estado:** hay dos rondas de propuestas en un artefacto privado del usuario y ninguna elegida. En la app sigue el icono
  por defecto de Android Studio (`drawable-v24/ic_launcher_foreground.xml` y los
  `mipmap-*`).
- **Sin el usuario:** varias propuestas vistas en tamaño real y con distintas máscaras. Con una elegida: icono
  adaptativo, versión monocroma para los iconos temáticos y PNG de 512×512 para Play.
- **Necesita al usuario:** elegir.
- **Ojo:** va después del nombre (11) y con el estilo nuevo (13), por si comparten símbolo o mascota.

### 4. Pulido visual: botones e iconos

- **Objetivo:** que la app se vea acabada. Hay botones feos e iconos por mejorar.
- **Estado:** la paleta y las pantallas ya se rediseñaron ([`mejora-visual.md`](mejora-visual.md)). Proyectos ya pasó su
  pulido con lo que señaló el usuario (2026-12-28, [`rediseno-proyectos.md`](rediseno-proyectos.md) §1.1). Del resto de
  pantallas aún no ha dicho qué botones no le gustan. Los iconos ya son una sola familia de trazo redondo, aprobada por
  el usuario el 2026-12-28; las reglas para los nuevos están en [`style_guide.md`](../docs/style_guide.md).
- **Sin el usuario:** inventario con capturas de los botones de cada pantalla e incoherencias señaladas. Con `impeccable`.
- **Necesita al usuario:** señalar los que no le gustan y aprobar la propuesta antes de cambiar toda la app.
- **Ojo:** espera al rediseño (13), que puede cambiar todos los botones y también los iconos.

### 5. Progreso, social y recompensas

- **Objetivo:** que ver el progreso apetezca. El usuario duda entre mejorar la pantalla de Progreso, cambiarla entera o
  juntarla con la social, y quiere gamificarla un poco: recompensas, amigos y algo propio que crezca, como el bosque de
  Forest pero con otra idea.
- **Estado:** en pausa por decisión del usuario (2026-12-29): la pantalla se rehará con el estilo propio de la app (13).
  Hasta entonces no se toca. El concepto «Tu cielo», programado en una rama local, no pasa a `main`. Cómo es hoy:
  [`progress-screen.md`](../docs/systems/progress-screen.md).
- **Sin el usuario:** nada hasta que haya estilo. Después, investigar qué recompensas funcionan y proponer 3 o 4
  conceptos en un prototipo, cada uno con y sin la parte social dentro.
- **Necesita al usuario:** elegir el concepto. Es la decisión de producto más abierta de la lista.
- **Ojo:** la investigación social ya recoge riesgos: los rankings pueden desmotivar a quien va último y perder una
  racha compartida sienta mal ([`01-investigacion.md`](../../docs/social/01-investigacion.md), E6 y E8). Amigos es hoy un
  destino secundario por la decisión D-012; juntar las pantallas la cambiaría.

### 8. Modelo de ingresos

- **Objetivo:** saber si la app puede dar dinero y cómo, comparando anuncios y versión premium: cuánto da cada uno y qué
  viabilidad tiene. Al usuario le parece que los anuncios no van mucho con la app.
- **Estado:** investigado el 2026-12-28; el informe está en un artefacto privado del usuario, porque el repositorio es
  público. El usuario quiere que la mayoría de las funciones sean gratis (2026-12-29).
- **Sin el usuario:** ampliar el informe si queda alguna duda.
- **Necesita al usuario:** decidir el modelo.
- **Ojo:** la política de privacidad publicada dice «BBetter shows no ads» y que ningún SDK de publicidad recibe datos.
  Poner anuncios obliga a cambiarla, junto con Data safety y el consentimiento. Lo que se lee por accesibilidad o acceso
  al uso no se puede usar para anuncios. El público es 13+, así que hay que mirar las normas para menores.

### 9. Google Play y parte legal

- **Objetivo:** publicar la app y pasar la revisión, que será exigente por los permisos de accesibilidad y acceso al uso.
- **Estado:** la guía paso a paso es [`play-release-guide.md`](../../docs/legal/play-release-guide.md), al día el
  2026-12-29. Los textos de la ficha, aprobados por el usuario ese día, están en
  [`ficha-play.md`](../../docs/play/ficha-play.md); falta ponerles el nombre nuevo (11). Hay política de
  privacidad publicada y borradores de la v2, los términos, el borrado de cuenta y las respuestas de Play, en
  `docs/legal/`.
- **Sin el usuario:** añadir al manifest `PROPERTY_SPECIAL_USE_FGS_SUBTYPE` para el servicio del temporizador; Android la
  pide y hace falta antes de la primera subida. Y volver a comprobar los requisitos de Play poco antes de publicar.
- **Necesita al usuario:** cuenta de desarrollador (25 $ y verificación de identidad), clave de firma y su copia,
  formularios y testers. Las imágenes y los vídeos son el punto 14.
- **Ojo:** según la guía, una cuenta personal nueva exige una prueba cerrada con 12 personas durante 14 días seguidos.
  Es lo que más tarda. Los textos legales son borradores que no ha revisado un abogado.

### 10. Marketing y cuenta de Instagram

- **Objetivo:** que la gente conozca la app: cuenta de Instagram y algo de promoción.
- **Estado:** la cuenta de Instagram está pendiente. El usuario no la crea todavía porque el nombre de la app va a cambiar
  (2026-12-29). Hay un primer borrador de tres publicaciones en un artefacto privado, con el nombre y el aspecto actuales:
  habrá que rehacerlo.
- **Sin el usuario:** propuesta de nombre de cuenta, biografía, tono, primeras publicaciones y calendario; imágenes a
  partir de capturas de la app; y otras vías que probar.
- **Necesita al usuario:** crear la cuenta, publicar y decidir si hay presupuesto.
- **Contexto:** público, posicionamiento, tono y qué no se puede prometer, en [`PRODUCT.md`](../../PRODUCT.md).
- **Ojo:** necesita antes el nombre (11), el icono (3) y las pantallas rediseñadas (13). La campaña para conseguir testers
  del punto 9 puede ser el primer contenido.

### 11. Nombre de la app

- **Objetivo:** cambiar «BBetter» por un nombre que se diga y se recuerde bien, con un mundo propio (personaje, temática
  o luz) que se note dentro de la app.
- **Estado:** el usuario tiene un candidato casi decidido (2026-12-29). Criterios en [`PRODUCT.md`](../../PRODUCT.md),
  «Brand Commitments». Ni el candidato ni las propuestas se escriben aquí, porque el repositorio es público: están en
  artefactos privados del usuario.
- **Sin el usuario:** comprobar tiendas y dominios, y cambiar los textos cuando haya nombre: la app, la ficha de Play y los
  documentos legales.
- **Necesita al usuario:** confirmarlo, consultar las marcas registradas y comprar el dominio.
- **Ojo:** va antes que el icono (3), porque puede traer el símbolo.

### 12. Datos de uso para mejorar la app

- **Objetivo:** saber con detalle cómo se usa la app (qué se usa y qué no, dónde se abandona, quién vuelve y por qué) y
  que la IA lo analice para proponer mejoras. El usuario quiere recoger todo lo que sea legal y útil (2026-12-29).
- **Estado:** idea. La app no envía hoy ningún dato de uso. Candidata: PostHog, con servidores en la UE y un plan gratis de
  un millón de eventos al mes y un año de historial. Notas previas en [`docs/defered.md`](../../docs/defered.md).
- **Qué se recogería:** pantallas y duración de las visitas, funciones usadas, embudos (bienvenida, permisos, primera
  sesión, primera regla de bloqueo), retención, sesiones de Focus empezadas, acabadas y abandonadas, ajustes elegidos,
  errores y encuestas cortas dentro de la app.
- **Qué no sale del móvil:** qué apps usa o bloquea la persona, lo leído por accesibilidad o acceso al uso, el calendario,
  los títulos de tareas y proyectos y los datos de amigos. Lo prometen la política y los avisos de permisos. Sin
  grabaciones de pantalla al principio, porque enseñarían justo eso.
- **Sin el usuario:** comparar PostHog con Firebase Analytics y con un sistema propio; escribir el plan de medición (cada
  evento con la pregunta que responde); proponer cómo lo consulta la IA; preparar los textos legales y la pantalla de
  consentimiento; programarlo apagado, sin enviar nada.
- **Necesita al usuario:** elegir herramienta, crear la cuenta y aceptar su contrato de tratamiento de datos, aprobar la
  lista de eventos y los textos, y decidir qué se hace con los menores de 18.
- **Ojo:**
  - Propuesta prudente: pedir permiso antes de enviar nada, con un «no» igual de fácil y un interruptor en Ajustes. Parte
    de la gente dirá que no, así que los datos serán una muestra. Falta confirmar los requisitos legales con fuentes.
  - «Todo lo posible» tiene límite: el RGPD solo deja recoger lo necesario para un fin concreto. Por eso cada evento
    lleva su pregunta.
  - Hay que cambiar la política de privacidad (v1 y borrador v2) y Data safety antes de activarlo.
  - PostHog no debe arrancar hasta tener el permiso: con `optOut` activado sigue pidiendo sus «feature flags» al servidor.
    Además, solo detecta solas las Activities; los fragments hay que registrarlos a mano.
  - Choca con la propuesta de Q-02 en [`sistema-social.md`](sistema-social.md) («solo contadores»), aún abierta.

### 13. Rediseño con estilo propio

- **Objetivo:** que la app tenga personalidad, con un estilo que se reconozca como suyo.
- **Estado:** el usuario está decidiendo el estilo (2026-12-29); los bocetos están en un artefacto privado. Ve probable
  rediseñar la app entera.
- **Sin el usuario:** más bocetos si los pide. Con el estilo elegido, un plan propio con el orden de las pantallas.
- **Necesita al usuario:** elegir el estilo y aprobar las pantallas antes de programarlas.
- **Ojo:** influye en casi todo: icono (3), botones (4), Progreso (5), Instagram (10) e imágenes de Play (14). Hasta que se
  decida, no conviene pulir pantallas que se van a rehacer.

### 14. Imágenes y vídeos para Google Play

- **Objetivo:** tener el material gráfico de la ficha y los vídeos que pide la revisión, con las pantallas definitivas.
- **Estado:** pendiente. Las primeras imágenes, hechas con el diseño actual, están descartadas (2026-12-29); se hacen de
  nuevo cuando el rediseño (13) esté programado.
- **Qué hace falta:** icono de 512×512, cabecera de 1024×500, al menos dos capturas de móvil y los vídeos de
  accesibilidad, del servicio del temporizador y del sonido de fondo. Medidas y guiones en
  [`play-release-guide.md`](../../docs/legal/play-release-guide.md), parte 5.
- **Sin el usuario:** capturas y cabecera, a partir de la app en el emulador.
- **Necesita al usuario:** aprobar las imágenes y grabar los vídeos en su móvil.

## Orden recomendado

Propuesta de Claude, sin confirmar por el usuario.

1. Crear ya la cuenta de Play, porque la verificación tarda y no depende del diseño.
2. Confirmar el nombre (11) y elegir el estilo (13), que desbloquean casi todo lo demás. Mientras tanto se puede avanzar en
   lo que no es visual: los fallos del pulido social (2) y los datos de uso (12).
3. Rediseño (13), con los botones (4), Progreso (5) y el icono (3) dentro.
4. Prueba de la bienvenida con personas (1), ya con el aspecto nuevo.
5. Imágenes y vídeos de Play (14) y cuenta de Instagram (10).
6. Prueba cerrada de Play (9), aprovechando a los mismos testers para la semana de prueba social.
7. Marketing (10) al abrir al público.

## Pendiente en otros planes

- Probar en el móvil físico los avisos del modo ciclos (sonido y vibración): «No verificado» de
  [`modo-ciclos.md`](modo-ciclos.md). Lo hace el usuario.
- Probar en el móvil físico el bloqueo por tramos y el calendario del móvil: «No verificado» de
  [`bloqueo-f1-motor.md`](bloqueo-f1-motor.md), [`bloqueo-f2-pantalla.md`](bloqueo-f2-pantalla.md) y
  [`calendario-del-movil.md`](calendario-del-movil.md). Lo hace el usuario.
- Notificación y widgets del bloqueo: [`bloqueo-f3-fuera-de-la-app.md`](bloqueo-f3-fuera-de-la-app.md). Espera a esa
  prueba.
- Funciones aplazadas a propósito: [`docs/defered.md`](../../docs/defered.md).

## Hecho

- **7. Más efectos de sonido** (2026-12-28): suenan empezar, parar y completar, en el estilo «madera» que eligió el
  usuario, con un interruptor en Notificaciones. «Tocar» existe pero ningún botón lo usa. También le gustó «cristal»:
  queda reservado para otro momento que pida un sonido distinto (`app/src/main/res/raw/readme.txt`).
- **6. Música de fondo en Focus** (2026-12-28): nueve sonidos, apagados por defecto, con icono y desplegable en Focus. El
  usuario la probó en el móvil y la dio por buena. Cómo funciona: `systems/pomodoro-timer.md`, «Sonido de fondo». La
  declaración y el vídeo que pide Google Play por el audio (`docs/legal/play-declarations-phase4.md` §3) van con el punto 9.
