# Modo ciclos: opcional, visible y con avisos

**Status:** proposed (diseños entregados; falta que el usuario elija)
**Created:** 2026-12-29
**Last updated:** 2026-12-29

## Summary

El modo ciclos (encadenar rondas y descansos) viene encendido y solo se nota en «1 de 3». Pasa a estar apagado de
fábrica, se propone a quien ya encadena pomodoros, avisa cuando se acaba el descanso y se ve de un vistazo. Prototipo
interactivo: https://claude.ai/artifact/Ud9itUQJTiuRqXVGFEEMBZ

## Decidido por el usuario (2026-12-29)

1. Apagado al principio.
2. Si alguien hace varios pomodoros seguidos, se le propone. El margen depende del rato de estudio: 2 de 20 min con
   menos de 10 min entre ellos.
3. En el descanso se recomienda no salir de la app. Si sale, se avisa claramente antes de que acabe (vibración,
   notificación y sonido).
4. La ronda que empieza sola con el usuario fuera falla si no vuelve en 1 minuto. Hoy cuenta como completada.
5. El modo se tiene que ver: quizá un segundo círculo más pequeño, con la misma luz más tenue y otro color de la
   paleta, ni el verde ni el ámbar (probar uno azulado).

## Open questions

Con la recomendación de Claude:

- **Diseño:** Luna (círculo pequeño a las 6 del anillo, un tramo por ronda), Órbita (anillo interior) o Camino (un
  círculo por ronda). Recomendado: Luna.
- **Color:** azul `dusk_300`, lila, turquesa o un azul frío nuevo. Recomendado: `dusk_300`.
- **Propuesta:** tarjeta en el descanso u hoja inferior. Recomendado: tarjeta.
- **Al fallar una ronda:** poder repetirla o terminar el ciclo. Recomendado: repetirla.
- **Instalaciones que ya existen:** apagarlo también una vez al actualizar. Recomendado: sí.

## Plan

1. **Ajuste.** `Configuration()` nace con `homeIsAutoCycle = false` y 4 rondas. `TimerPopup`: un interruptor «Modo
   ciclos» que despliega rondas y «Sin límite». Con el modo apagado, Home y Focus no enseñan la cuenta ni los puntos.
2. **Fallo.** `FocusSessionViewModel`: si una ronda arranca sola con la app en segundo plano y sin bloqueo efectivo, se
   arma una gracia de 60 s, no la de 4 s (`FocusSessionConstants`). `FocusAwayLedger` ya guarda el límite, para que valga
   con el proceso muerto. Con el móvil bloqueado se retiene y empieza al desbloquear, como hoy.
3. **Avisos.** Uno suave a 1 min del final del descanso; el fuerte (`CHANNEL_FOCUS_ROUND_START`) al empezar, con cuenta
   atrás de 1 min; otro a los 20 s, reutilizando el mismo id. Se retiran al volver.
4. **Pantalla.** El diseño elegido en `FocusRingView` / `FocusFragment`, con el anillo de rondas en Java puro y
   probado en la JVM. Tarjeta «Quédate por aquí» en el descanso.
5. **Propuesta.** Regla pura: hueco entre el fin de un pomodoro y el inicio del siguiente ≤ máx(mitad del pomodoro,
   descanso + 5 min). Sale en el descanso del segundo; las rondas hechas cuentan. «Ahora no» la calla hasta el día
   siguiente y tras tres negativas no vuelve.

## Verify

`bash scripts/check.sh`, pruebas JVM de la regla y de la gracia de 60 s, y en el emulador: ciclo con la app fuera (vuelve
a tiempo, no vuelve, proceso muerto, pantalla bloqueada), propuesta aceptada y rechazada, letra grande y bloqueo activo.
Actualizar `pomodoro-timer.md` y `notifications.md`.
