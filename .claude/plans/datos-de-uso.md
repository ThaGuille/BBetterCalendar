# Datos de uso: recuentos anónimos

**Status:** approved (opción A, elegida por el usuario el 2026-12-30; nada programado)
**Created:** 2026-12-29
**Last updated:** 2026-12-30

> Punto 12 de [`pendientes.md`](pendientes.md). Cierra Q-02 de [`sistema-social.md`](sistema-social.md).

## Summary

Saber qué se usa de la app y qué se deja a medias, para decidir qué mejorar, **sin preguntar nada a quien la usa**.

- El móvil cuenta lo que pasa en el día y envía una sola vez la suma, sin nada que diga de quién es.
- El servidor la añade al total del día y no guarda el envío.
- Se explica en la política de privacidad. No hay pantalla de permiso.
- Va en nuestro Firebase, sin proveedor nuevo.

## Por qué así

El usuario descartó la pantalla de permiso: molesta, y casi ninguna app la enseña. Se comparó:

| Opción | Mensaje | Se sabe | Riesgo legal |
|---|---|---|---|
| **A. Recuentos anónimos (elegida)** | Ninguno | Qué se usa, se acaba y se abandona, en total | Bajo |
| B. Seguir a cada persona, con aviso solo en la política | Ninguno | También quién vuelve y dónde se va cada uno | Real: en España pide permiso |
| C. Seguir a cada persona, con permiso | Pregunta | Lo mismo que B, solo de quien acepta | Bajo |

En un [estudio de 1.297 apps de Android](https://arxiv.org/abs/2106.09407) (Reino Unido, 2019-2020), solo el 9,9 % pedía
permiso. Sus autores lo leen como un incumplimiento extendido, así que no sirve de justificación para la B.

**Qué se pierde con la A:** la retención (quién vuelve a los 7 o 30 días), los embudos por persona y comparar grupos. Play Console
da una parte con sus datos de instalaciones y desinstalaciones. Si algún día hace falta más, se vuelve a la C; la comparación de herramientas
(PostHog en la UE, Firebase Analytics) está en la versión del 2026-12-29 de este fichero, en git.

## Requisitos

Leído en las fuentes el 2026-12-29 y el 2026-12-30. No sustituye a un abogado.

| Requisito | Fuente | Cómo se cumple |
|---|---|---|
| Leer datos del móvil de alguien pide permiso, salvo lo estrictamente necesario | [LSSI, art. 22.2](https://www.boe.es/buscar/act.php?id=BOE-A-2002-13758) | Con la excepción de la fila siguiente |
| La medición de audiencia está exenta, también en apps, si solo produce estadísticas anónimas para el editor. Entre las admitidas: visitas y tiempo por página, de dónde se llega, tipo de dispositivo y acciones de los usuarios «por página y agregadas diariamente» | [Guía de la AEPD, enero de 2024](https://www.aepd.es/guias/guia-cookies-analiticas-externas.pdf), págs. 3 y 4 | Totales por día. Nada que no encaje en esa lista |
| No se puede cruzar con otros datos, pasar a terceros ni seguir a la persona en otras apps | Ídem, pág. 3 | Sin identificador, sin cuenta y sin herramientas externas. Google actúa como encargado |
| Informar, por ejemplo en la política de privacidad de la app | Ídem, pág. 4 | Sección nueva en la política |
| Conservar 25 meses como mucho, y revisar si hacen falta | Ídem, pág. 4 | Los totales se borran a los 25 meses |
| En Data safety, «recoger» es sacar datos del móvil. Lo que es del todo anónimo queda fuera | [Ayuda de Play](https://support.google.com/googleplay/android-developer/answer/10787469) | Se declara «App interactions» para analítica igualmente: es lo prudente |

La guía habla de webs y sus «páginas»; aquí cada pantalla cuenta como una. Esa lectura es nuestra.

**Menores:** no hace falta tratamiento aparte, porque no se pide permiso ni se guarda nada de una persona concreta.

## Qué se cuenta

Todo son números por día y versión de la app. Las cantidades van en tramos (por ejemplo «16 a 25 min»). El idioma y la versión de Android
se cuentan aparte, sin cruzarlos con lo demás.

| Zona | Recuentos | Pregunta |
|---|---|---|
| Uso general | Móviles que abrieron la app; aperturas desde icono, aviso o enlace | ¿Crece el uso? ¿Los avisos traen gente? |
| Pantallas | Visitas y tiempo (tramo) de cada una | ¿Qué pantallas no visita nadie? |
| Bienvenida | Veces que se ve cada paso; acabadas y saltadas; objetivo y días elegidos | ¿En qué paso cae el total? ¿Qué viene a buscar la gente? |
| Permisos | Cuál, sí o no, y desde qué pantalla | ¿Qué permiso frena, y dónde se pide mejor? |
| Cuenta | Google, correo o ahora no | ¿Interesa la cuenta tras la primera sesión? |
| Concentración | Empezadas, acabadas y abandonadas, por duración (tramo) y con o sin bloqueo; empezadas con o sin tarea y desde dónde | ¿Cuántas se acaban? ¿El bloqueo ayuda? |
| Concentración | Pausas y abandonos según la parte hecha (tramo) | ¿Cuándo se rinden? |
| Ajustes del temporizador | Sonido elegido; trabajo y descanso (tramos) | ¿Qué sonidos sobran? ¿Son buenos los valores de fábrica? |
| Constancia | Objetivo semanal cambiado (a cuántos días) y cumplido; siguiente sesión planeada | ¿El objetivo inicial es demasiado alto? ¿Se usa planear? |
| Tareas y proyectos | Tareas creadas (editor rápido o completo; con fecha, repetición o proyecto) y completadas (a mano o con sesiones); proyectos creados | ¿Basta el editor rápido? ¿Se usan los proyectos? |
| Límites | Reglas creadas y apagadas por tipo; una app o todo el móvil, nunca cuál | ¿Qué límite se entiende y se usa? |
| Calendario del móvil | Conexiones, y si exporta | ¿Compensa mantenerlo? |

Los porcentajes salen de dividir totales: 300 acabadas de 500 empezadas, sin saber de quién era cada una. Los amigos se añaden
cuando lo social llegue a la app publicada.

**Quitado de la lista del 2026-12-29,** porque obliga a seguir a alguien varios días: semanas seguidas, días que duró un límite y quién
vuelve.

**No se recoge nunca:**

- Qué apps se usan, se limitan o se bloquean, cuánto, ni cuántas veces salta un bloqueo.
- Títulos, notas, nombres de proyectos o etiquetas, y nada del calendario.
- Nombre, correo, `@usuario`, amigos, cuenta, identificador de instalación o de publicidad, IP y ubicación.

## Cómo funciona

1. `UsageCounters` suma en el móvil, con una lista cerrada en el código. Lo que no está en ella no compila o no se envía.
2. Una vez al día, a una hora al azar, un `WorkManager` envía las sumas de los días ya terminados y las borra del móvil.
3. La función `reportUsage` (`callableOptions`, con App Check y sin exigir sesión) valida la lista y pone un máximo a cada número.
   Suma en `usageDaily/{día}_{versión}` y no guarda ni escribe en los registros el contenido del envío.
4. Las reglas de Firestore prohíben a cualquier cliente leer o escribir `usageDaily`.
5. Un script de solo lectura saca los totales para que la IA haga un informe: qué cambió, qué se abandona y tres propuestas.

**Detalles que no son obvios:**

- El envío no lleva la sesión: hay que comprobar que el SDK de Functions no adjunta el token de la cuenta cuando la hay. Si lo
  hace, se usa una petición HTTP con solo el token de App Check.
- Sin identificador no se pueden detectar duplicados. Si el envío falla sin respuesta clara, se descarta: mejor contar de menos.
- Los registros de peticiones de Google pueden guardar la IP. Se comprueba y se excluyen los de esta función.
- Con muy poca gente, el total de un día puede ser el de una sola persona, aunque sin decir quién. Los informes son
  por semanas.
- Un solo documento por día y versión aguanta el volumen inicial. Si se queda corto, se reparte en varios.

## Plan

1. Código, detrás de un interruptor de compilación apagado en release: contador, envío, función, reglas y pruebas.
2. Textos: política v1 y borrador v2, Data safety en [`play-release-guide.md`](../../docs/legal/play-release-guide.md) y los párrafos «on-device-only» de
   [`07-legal-and-compliance.md`](../../docs/progress/07-legal-and-compliance.md) §4. La promesa de que el uso de apps y el
   calendario no salen del móvil ni se usan para analítica se mantiene.
3. **Usuario:** desplegar la función con el resto de Firebase ([`DEPLOY.md`](../../firebase/DEPLOY.md)).
4. Publicar la política y, después, encenderlo en release.
5. Script de lectura y primer informe, al mes de tener gente usándola.

## Open questions

Ninguna bloquea. Opcional: un interruptor en Ajustes para apagar los recuentos. La guía de la AEPD no lo pone entre las garantías
mínimas, y por eso no está en el plan.

## Verify

- La prueba de la lista cerrada falla si se añade un recuento sin apuntarlo aquí.
- Pruebas del servidor: rechaza nombres desconocidos, recorta números absurdos y ningún cliente lee `usageDaily`.
- En el emulador, el envío capturado solo lleva día, versión, idioma, versión de Android y números, también con la sesión iniciada.
- Política y Data safety dicen lo mismo que esta lista.
