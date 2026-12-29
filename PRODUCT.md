# Product

<!-- impeccable:product-schema 1 -->

> **Última revisión:** 2026-12-29 · Qué es la app, para quién y cómo quiere verse. Es la referencia para marketing,
> vídeos, icono, nombre, textos y estilo. El aspecto visual vive en [`.stitch/DESIGN.md`](.stitch/DESIGN.md) y
> [`style_guide.md`](.claude/docs/style_guide.md); lo que falta por hacer, en
> [`pendientes.md`](.claude/plans/pendientes.md).
>
> Lo marcado con **(deducido)** lo ha inferido Claude del código o de la conversación y el usuario no lo ha confirmado.

## Platform

android

## Users

Cualquier persona que necesite organizarse mejor para concentrarse, sea estudiando, trabajando o haciendo otra cosa. La
app es para gente de todos los contextos, no solo para estudiantes.

- **Quien quiere concentrarse y no puede.** El móvil y las apps que buscan atención constante lo sacan de lo que hace.
  Les pasa sobre todo a los jóvenes, y ya no solo a ellos.
- **Quien se dispersa por falta de orden.** Tiene tareas, proyectos y fechas, y no sabe por dónde empezar ni cuánto lleva.
- **Los estudiantes son la puerta de entrada (deducido).** La bienvenida ofrece cuatro objetivos: estudiar con
  constancia, usar menos el móvil, organizar tareas y acabar un proyecto. Nada de la marca debe excluir a quien trabaja.

Público 13+ (ver [`pendientes.md`](.claude/plans/pendientes.md) §8). La parte social tiene su propia puerta de edad
([`docs/social/04-cumplimiento.md`](docs/social/04-cumplimiento.md)).

## Product Purpose

Resolver dos problemas que se alimentan entre sí: el enganche a las apps del móvil, que rompe la concentración, y la
falta de herramientas para organizar lo que uno quiere hacer. La app ayuda a dejar el móvil a un lado y, en ese hueco, da
con qué trabajar: temporizador, tareas, proyectos, calendario, constancia semanal y amigos que estudian a la vez.

**Lo primero es concentrarse y usar menos el móvil.** El calendario y los proyectos apoyan eso y son, según el usuario,
lo menos importante de la app. No deben llevar el peso del nombre, del icono ni de los anuncios.

Al abrirla se crea **un espacio seguro**: una zona aparte, sin distracciones, dedicada a crecer.

Éxito es que la gente vuelva cada semana y se concentre más, no que pase más tiempo dentro de la app (deducido).

## Positioning

**Una solución profesional, de confianza y asequible.** Quita la distracción y ayuda a concentrarse; el orden de tareas
y fechas acompaña. Los bloqueadores solo hacen lo primero (deducido).

- **Profesional:** seria y bien acabada. Puede tener gracia o un personaje, pero no parecer infantil.
- **De confianza:** pide permisos delicados (accesibilidad y acceso al uso), así que explica qué ve y qué no.
- **Asequible:** la mayoría de las funciones son gratis. Qué se cobra, si se cobra algo, está sin decidir.

## Operating Context

- Se usa en ratos de concentración, con el móvil al lado o boca abajo, muchas veces de noche (deducido).
- El nombre y el tono se ven en sitios exigentes: la pantalla que bloquea una app, la lista de permisos de Android, la
  invitación que un amigo recibe por mensaje y las notificaciones.
- **Lanzamiento:** primera versión para España y, poco después, el resto del mundo. Todo lo que se decida ahora (nombre,
  símbolo, chistes, referencias) tiene que aguantar esa salida.

## Capabilities and Constraints

**Hoy:** temporizador de concentración con sonidos de fondo, constancia semanal, calendario con el del móvil incluido,
tareas y proyectos, límites y bloqueo de apps, pantalla de progreso y bienvenida guiada. La parte social (amigos, ranking
semanal, «Estudiando ahora», ánimos) está construida y apagada en release.

**Ideas a futuro, si todo va bien.** No son compromisos ni se pueden anunciar:

1. Temas de estudio generales, técnicas de estudio profesionales y tutoriales.
2. Mucho más adelante, una librería popular de apuntes.

**Límites:**

- El `applicationId` no puede cambiar nunca; el nombre visible, sí.
- La política de privacidad publicada dice que no hay anuncios.
- La app está en inglés y español.
- Un solo desarrollador, sin presupuesto ni experiencia en marketing. La marca tiene que explicarse sola y correr de
  boca en boca; una palabra vacía que necesite campañas para significar algo es mala opción.

## Brand Commitments

**Nombre: sin decidir.** «BBetter» se sustituye: se pronuncia y se escribe mal, y hay apps parecidas. El nombre nuevo:

- Se dice a un amigo sin que suene raro. Nada de diminutivos ni de palabras infantiles o anticuadas.
- Pertenece a hoy: lo usaría un estudiante y también alguien que trabaja.
- No es genérico: fuera «foco» y «calma».
- Se entiende sin explicarlo y no parece otra cosa.
- Funciona fuera de España. Una sola marca en todos los idiomas; se traduce el subtítulo de la tienda.
- Suena internacional y con fuerza, al estilo de Strava o Asana, y no solo a español. Tiene que poder gustar en Estados
  Unidos, el resto de Europa o India.
- Suena profesional y con algo de caché. Una palabra de la calle demasiado informal también sobra.
- Es una palabra que la gente conoce y usa, no una rara que haya que buscar.
- Evoca ese espacio seguro y aparte: un sitio propio, bueno y cómodo donde estudiar o trabajar.
- Se encuentra al buscarla en Google Play.

Los candidatos no se escriben aquí porque el repositorio es público y alguien podría registrarlos antes.

**Un mundo propio alrededor del nombre.** El usuario quiere que nombre y app se recuerden juntos, con un personaje, una
temática u otro recurso que se integre en la app. Le gusta en particular **la luz**: una lámpara que acompaña la sesión y
luces que señalan lo importante. Está abierto a un personaje guía.

**Tono (deducido de los textos actuales):** cercano y adulto. No riñe, no culpa por fallar y no asusta.

## Evidence on Hand

- Investigación social con fuentes: [`docs/social/01-investigacion.md`](docs/social/01-investigacion.md).
- Bienvenida, recorrido y decisiones: [`bienvenida-y-primeros-dias.md`](.claude/plans/bienvenida-y-primeros-dias.md).
- **No existe todavía, y no se inventa:** usuarios, reseñas, testimonios, cifras de mejora, avales de profesionales ni
  estudios sobre la app.

## Product Principles

Resumen de lo anterior hecho por Claude, pendiente de que el usuario lo confirme.

1. **La concentración manda.** Primero, concentrarse y usar menos el móvil. El calendario y los proyectos están al
   servicio de eso.
2. **Gratis de verdad.** Lo gratuito tiene que servir por sí solo.
3. **Ayuda, no riñe.** Se celebra la constancia y no se castiga el fallo.
4. **Confianza antes que crecimiento.** Se explica cada permiso y no se comparte nada íntimo
   ([`docs/social/02-producto.md`](docs/social/02-producto.md) §2).
5. **Pensada para salir de España.** Ninguna decisión de marca depende de un chiste que no se pueda traducir.

**Cuidado con las promesas (deducido):** «adicción» describe el problema, pero la publicidad no debe prometer curarla ni
tratarla. Es más seguro decir «usa menos el móvil» y «recupera la concentración».
