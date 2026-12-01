package com.example.bbettercalendar.limits;

import java.time.ZoneId;

/** Fuente de la hora para toda la logica de limites: instante y zona. */
public interface LimitClock {
    /** Instante actual en milisegundos desde epoch. */
    long nowMillis();

    /** Zona horaria local con la que se alinean los tramos. */
    ZoneId zone();
}
