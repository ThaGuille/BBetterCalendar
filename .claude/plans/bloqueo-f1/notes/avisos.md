# Avisos menores de F1 (bloqueo-f1)

Reunidos de la seccion "Avisos" de las notas u1 a u7 y de los informes de verificacion de cada parte. Formato: `- donde · que · baja|media|alta`.

- limits/LimitEvaluator · el horario que cruza medianoche (inicio > fin) no esta soportado y nunca esta activo · baja
- limits/Tramo · en la hora repetida de otono el tramo de 1 h dura 2 h reales y cuenta el uso de ambas · baja
- .claude/scripts/seed_progress_db.py · u2 lo dejo leyendo 16.json; u7 lo paso a 17.json y siembra limit_rule y usage_limit, pero no limit_pause · baja
- limits/data/LimitRulesRepository · observeAll no se prueba en JVM (necesita LiveData de Android) · baja
- blocking/ExemptPackages · la resolucion de la pantalla de llamada depende de la visibilidad de paquetes del dispositivo (queries); sin ella solo se exime el marcador · media
- blocking/BlockDecisionEngine · cada decision no cacheada lee limit_pause (dos consultas pequenas a la base de datos) antes de la memoria de 20 s · baja
- blocking/BlockDecisionEngine · la memoria de negativos es por paquete: un agotamiento del movil causado por otra app se nota en esta hasta 20 s tarde (el temporizador lo cubre dentro de la app) · baja
- blocking/BlockerAccessibilityService · el marcador y la pantalla de llamada se resuelven solo al conectar el servicio; cambiar de marcador por defecto no se refleja hasta reconectar · baja
- blocking/BlockDecisionEngine · con una pausa guardada cuya regla se quito, los minutos del tramo se calculan sin recortar a dias y horario de la regla (ya no existe) · baja
- blocking/BlockDecisionEngine · tras una invalidacion concurrente de reglas (setRules) puede quedar un negativo viejo hasta 20 s; se arreglaria con un contador de generacion de reglas en las entradas · baja
- blocking/BlockDecisionEngine · si un limite mas largo se agota durante una pausa en curso se guarda una segunda fila y pausesToday cuenta 2 para una sola pausa continua · baja
- blocking/BlockerAccessibilityService · si el disparo del temporizador vuelve justo mientras la decision de la ventana nueva aun esta en el executor, la portada puede asomar un instante sobre la app nueva · baja
- blocking/ExhaustionTimer · Handler.postDelayed cuenta en tiempo de actividad: con la pantalla apagada el disparo se retrasa hasta despertar (vuelve a consultar el uso, no tapa de mas) · baja
- blocking/ExhaustionTimer · no hay temporizador cuando el limite esta fuera de su horario (INACTIVO): si el horario empieza estando dentro, no cierra la app hasta un cambio de ventana · baja
- blocking/ExhaustionTimer · una excepcion en decide() deja el temporizador parado hasta el siguiente cambio de ventana · baja
- usage/limits/UsageLimitScheduler · con todo agotado se sigue sondeando cada 5 min hasta el final del tramo, sin la relajacion del diseno anterior · baja
- notifications/usage/UsageLimitNotifier · las cadenas notif_app_limit_* de strings.xml quedan sin uso · baja
- usage/limits/WarnedTodayStore · prune y las marcas sobre SharedPreferences no tienen test JVM (necesitan Android) · baja
- blocking/BlockerAccessibilityService · showCover recibe la Decision entera y block_cover_available_tomorrow deja de usarse en la portada por limite; F2 rehace la portada · baja
- debug/DebugLimitsReceiver · el cierre movio la clase de debug.limits a debug y acepta la accion con cualquier prefijo (applicationId o namespace) para casar con los comandos del plan · baja
- check 0 de u8 · la pasada de humo no cuenta las consultas a UsageStatsRepository (no hay contador ni log); solo se garantiza por diseno una por decision · media
