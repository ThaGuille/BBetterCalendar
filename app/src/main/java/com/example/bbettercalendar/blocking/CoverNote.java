package com.example.bbettercalendar.blocking;

import java.time.Instant;
import java.time.ZoneId;

// Nota de la portada por tramos (D-B05, sin cuenta atras): "Vuelve a las 17:00" o "Vuelve manana".
// Java puro; el servicio formatea la hora con el formato del usuario y elige el string.
final class CoverNote {

    private CoverNote() {
    }

    // True si la hora de vuelta cae en otro dia local que ahora: el tramo agotado acaba a
    // medianoche (el ultimo del dia o el limite de 24 horas), igual que el aviso "agotado"
    // (LimitWarnPlanner.Warning.returnsTomorrow). Sin hora de vuelta conocida, tambien manana.
    static boolean returnsTomorrow(long nowMillis, long releaseAtMillis, ZoneId zone) {
        if (releaseAtMillis <= 0L || zone == null) return true;
        return Instant.ofEpochMilli(releaseAtMillis).atZone(zone).toLocalDate()
                .isAfter(Instant.ofEpochMilli(nowMillis).atZone(zone).toLocalDate());
    }
}
