# Datos de uso: herramienta, requisitos y plan de medición

**Status:** proposed (no hay nada programado; faltan decisiones del usuario)
**Created:** 2026-12-29
**Last updated:** 2026-12-29

> Sale del punto 12 de [`pendientes.md`](pendientes.md). Si se aprueba, cierra Q-02 de [`sistema-social.md`](sistema-social.md).

## Summary

Saber qué se usa de la app, dónde se abandona y quién vuelve, para decidir qué mejorar, y que la IA pueda consultarlo.

- **Herramienta recomendada: PostHog en la UE**, apagado hasta que la persona acepte.
- **Hace falta pedir permiso.** Seguir a una misma persona por embudos y días queda fuera de lo que la AEPD exime.
- **Primera entrega: 22 eventos**, cada uno con la pregunta que responde. Ninguno dice qué apps usa nadie, ni lleva textos
  escritos por la persona, calendario ni amigos.

## Qué exige la ley y qué exige Play

Leído en las fuentes el 2026-12-29. No sustituye a un abogado.

| Requisito | Fuente | Qué significa aquí |
|---|---|---|
| Guardar o leer datos en el móvil de alguien pide su consentimiento informado, salvo lo «estrictamente necesario» para el servicio que ha pedido | [LSSI, art. 22.2](https://www.boe.es/buscar/act.php?id=BOE-A-2002-13758) | Es la regla general |
| Lo que no sale del dispositivo no cuenta como acceso; si se envía a un servidor, sí, aunque se haya generado en el móvil. También un identificador único leído desde una app | [Directrices 2/2023 del CEPD](https://edpb.europa.eu/system/files/2024-10/edpb_guidelines_202302_technical_scope_art_53_eprivacydirective_v2_en_0.pdf), §44, §53 y §63 | Un identificador de instalación propio no evita la regla |
| Medir audiencia puede no necesitar permiso, pero solo para estadísticas anónimas y agregadas por página; vale también para apps. Cualquier otro tratamiento «ha de contar con el consentimiento» | [Guía de la AEPD, enero de 2024](https://www.aepd.es/guias/guia-cookies-analiticas-externas.pdf), págs. 2 y 3 | Los embudos y la retención por persona no están en esa lista: hay que pedir permiso |
| Retirar el permiso debe ser tan fácil como darlo; solo se recoge lo necesario para un fin concreto | RGPD, arts. [5](https://gdpr-info.eu/art-5-gdpr/) y [7](https://gdpr-info.eu/art-7-gdpr/) | Interruptor en Ajustes, y ningún evento sin su pregunta |
| Decir para qué, con qué base, cuánto tiempo se guarda y cómo retirarlo | RGPD, [art. 13](https://gdpr-info.eu/art-13-gdpr/) | Va en la pantalla del permiso y en la política |
| En España consiente uno mismo desde los 14 años; por debajo, sus padres | [LOPDGDD, art. 7](https://www.boe.es/buscar/act.php?id=BOE-A-2018-16673) | Ver la decisión 3 |
| En Data safety se declara todo dato que sale del móvil, también lo que envía una librería. Que sea opcional se marca, pero no exime. El identificador de instalación va en «Device or other IDs» | [Ayuda de Play](https://support.google.com/googleplay/android-developer/answer/10787469) | Declarar «App interactions» y «Device or other IDs», opcionales, para analítica |
| El aviso va dentro de la app, antes de recoger, con un toque afirmativo; cerrarlo no es aceptar | [Política de datos de Play](https://support.google.com/googleplay/android-developer/answer/10144311) | Pantalla propia, separada de la de accesibilidad |

**Lo que decide un abogado:** si la LSSI alcanza a una app gratuita sin ingresos (el RGPD se aplica igual) y si con menores de
14 a 17 años conviene algo más que su propio permiso.

**Lo que ya prometemos:** la [política v1](../../docs/legal/privacy-policy.md) dice que el uso de apps y el calendario no salen del
móvil ni se usan para analítica. Este plan lo mantiene. La v1 dice también que no se envía nada a ningún servidor, así que
hay que cambiarla antes de encender esto.

## Comparación

| | PostHog (UE) | Firebase Analytics | Sistema propio |
|---|---|---|---|
| Coste | [Gratis](https://posthog.com/pricing) hasta 1 millón de eventos al mes, sin tarjeta | Gratis; exportar a BigQuery, hasta 1 millón de eventos al día y con [forma de pago](https://support.google.com/analytics/answer/9823238) | El de Functions y la base de datos |
| Historial por persona | 1 año en el plan gratis | [2 o 14 meses](https://support.google.com/analytics/answer/7667196) | El que se decida |
| Dónde se guarda | [Fráncfort](https://posthog.com/eu) | Entra por servidores de la UE y [se reenvía](https://support.google.com/analytics/answer/12017362); no dice dónde acaba | La región del proyecto |
| Embudos y retención hechos | Embudos sí; retención con eventos anónimos, sin confirmar | Sí | No, hay que hacerlos |
| Consulta de la IA | [Servidor MCP oficial](https://posthog.com/docs/model-context-protocol), con modo solo lectura | [MCP oficial](https://developers.google.com/analytics/devguides/MCP), pide proyecto de Google Cloud y OAuth propio | Una exportación o un script |
| Apagado hasta el permiso | Sí, si no se arranca | [Sí, por manifest](https://firebase.google.com/docs/analytics/android/configure-data-collection) | Sí |
| Encuestas y errores | Incluidos: 1.500 respuestas y 100.000 errores al mes | No; los errores, con Crashlytics | No |
| Trabajo nuestro | Poco | Poco | Mucho, y mantenerlo |

**Por qué PostHog:** trae los embudos hechos, guarda los datos en la UE y la IA puede preguntarle en solo lectura.
**En contra:** suma un proveedor nuevo, mientras que Firebase ya está en el proyecto.

El millón gratis da para unas 1.300 personas activas cada día, suponiendo 25 eventos por persona y día.

## Plan de medición

Todo evento lleva versión de la app, versión de Android e idioma. Las cantidades van en tramos (por ejemplo «16 a 25 min»).

### Llegada

| Evento | Datos | Pregunta |
|---|---|---|
| `welcome_step_viewed` | paso | ¿En qué paso se va la gente? |
| `welcome_finished` | completa o saltada, objetivo elegido, días por semana | ¿Qué viene a buscar? ¿Quien la salta vuelve menos? |
| `permission_result` | cuál (uso, accesibilidad, avisos, calendario), sí o no, desde dónde | ¿Qué permiso frena, y dónde se pide mejor? |
| `account_offer_answered` | Google, correo o ahora no | ¿Interesa la cuenta justo tras la primera sesión? |

### Concentración

| Evento | Datos | Pregunta |
|---|---|---|
| `focus_started` | duración (tramo), con o sin tarea, bloqueo, desde dónde | ¿Se usan las tareas y el bloqueo? ¿Por dónde se entra? |
| `focus_completed` | duración (tramo), pausas (tramo) | ¿Cuántas sesiones se acaban? |
| `focus_abandoned` | parte hecha (tramo), con o sin bloqueo | ¿Cuándo se rinden? ¿El bloqueo ayuda a acabar? |
| `focus_paused` | parte hecha (tramo) | ¿La pausa lleva a acabar o a abandonar? |
| `focus_sound_changed` | sonido o ninguno | ¿Qué sonidos sobran? |
| `timer_settings_changed` | trabajo y descanso (tramos) | ¿Son buenos los valores de fábrica? |

### Constancia

| Evento | Datos | Pregunta |
|---|---|---|
| `app_opened` | desde icono, aviso o enlace | ¿Quién vuelve a los 1, 7 y 30 días? ¿Traen de vuelta los avisos? |
| `weekly_goal_changed` | de cuántos días a cuántos | ¿El objetivo inicial es demasiado alto? |
| `weekly_goal_reached` | semanas seguidas (tramo) | ¿Quien cumple la semana se queda? |
| `next_session_planned` | hoy, mañana u otro día | ¿Planear la siguiente hace volver? |

### Resto de la app

| Evento | Datos | Pregunta |
|---|---|---|
| `screen_viewed` | pantalla, duración (tramo) | ¿Qué pantallas no visita nadie? |
| `task_created` | desde dónde, con fecha, repetición o proyecto | ¿Se usa el editor completo o basta el rápido? |
| `task_completed` | a mano o con sesiones | ¿Las tareas se cierran o se acumulan? |
| `project_created` | con o sin fecha límite | ¿Tienen sentido los proyectos para esta gente? |
| `limit_rule_created` | tipo de regla; una app o todo el móvil, nunca cuál | ¿Qué tipo de límite se entiende y se usa? |
| `limit_rule_disabled` | tipo, días que duró (tramo) | ¿Los límites cansan? |
| `phone_calendar_connected` | si exporta | ¿Compensa mantener esa conexión? |
| `usage_data_turned_off` | nada más | ¿Cuánta gente se arrepiente? Es el último evento que se envía |

Los eventos de amigos se añaden cuando lo social llegue a la app publicada.

### Lo que no se recoge nunca

- Qué apps se usan, se limitan o se bloquean, y cuánto. Tampoco cuántas veces salta un bloqueo, porque sale del permiso de
  accesibilidad.
- Títulos, notas, nombres de proyectos o etiquetas, y nada del calendario.
- Nombre, correo, `@usuario`, amigos y el identificador de la cuenta.
- Grabaciones de pantalla, identificador de publicidad, dirección IP y ubicación.

### Cómo se comprueba

Una lista cerrada en el código: un evento o un dato que no esté en ella no se puede enviar, y una prueba lo verifica.

## Plan

1. El usuario toma las decisiones de abajo.
2. Textos: pantalla del permiso, política (v1 y v2), Data safety y los párrafos «on-device-only» de
   [`07-legal-and-compliance.md`](../../docs/progress/07-legal-and-compliance.md) §4.
3. Programarlo apagado: una clase `UsageEvents` con la lista cerrada, una salida falsa en debug y el interruptor en Ajustes.
4. Conectar PostHog con estas condiciones, sacadas de su [documentación de Android](https://posthog.com/docs/libraries/android):
   - No llamar a `setup` hasta tener el permiso. `optOut` no basta: sigue pidiendo sus «feature flags» con un identificador.
   - Apagar lo automático: `captureScreenViews` (solo ve Activities, y aquí las pantallas son fragments),
     `captureApplicationLifecycleEvents`, `preloadFeatureFlags`, `setDefaultPersonProperties`, la grabación de pantalla y
     `capturePushNotificationSubscriptions`, que registraría el token de los avisos.
   - `personProfiles = NEVER`, `disableGeoIp = true` y descartar la IP en el proyecto.
   - Al retirar el permiso: borrar la cola pendiente, porque la librería aún puede enviarla, y el identificador.
5. Probar con el tráfico a la vista que sin permiso no sale nada, y activarlo.
6. Conectar la IA en solo lectura y sacar un informe al mes: qué cambió, qué se abandona y tres propuestas.

## Open questions

Decisiones del usuario:

1. **Herramienta.** Recomendado: PostHog en la UE. Hay que crear la cuenta y firmar su contrato de tratamiento de datos.
2. **Lista de eventos.** ¿Sobra o falta alguno?
3. **Menores de 14.** La app solo pregunta la edad al crear cuenta. Recomendado: que la pantalla del permiso diga «solo si tienes 14 años
   o más», y no pedirlo a quien ya haya dado una edad menor.
4. **Cuándo se pide.** Recomendado: tras la primera sesión acabada, no en la bienvenida, que ya pide varios permisos. Lo de antes se
   guarda en el móvil y se envía solo si acepta; quien se vaya durante la bienvenida no se verá.
5. **Cuánto se guarda.** Recomendado: 12 meses.

Por comprobar antes de programar: si PostHog calcula retención con eventos anónimos, si su filtro `beforeSend` funciona en Android (su
documentación se contradice), cómo se borran los datos de una persona con `personProfiles = NEVER`, y qué subcontratistas usa.

## Verify

- Sin permiso, una captura de red de una sesión completa no muestra ninguna petición a PostHog.
- La prueba de la lista cerrada falla si se añade un evento sin apuntarlo aquí.
- Política, Data safety y pantalla del permiso dicen lo mismo que esta lista.
