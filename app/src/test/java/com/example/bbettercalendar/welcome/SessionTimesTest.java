package com.example.bbettercalendar.welcome;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.util.Calendar;
import java.util.TimeZone;

public class SessionTimesTest {

    private static final TimeZone MADRID = TimeZone.getTimeZone("Europe/Madrid");

    private static long at(int year, int month, int day, int hour, int minute) {
        Calendar c = Calendar.getInstance(MADRID);
        c.clear();
        c.set(year, month - 1, day, hour, minute);
        return c.getTimeInMillis();
    }

    @Test
    public void laProximaVez_esHoySiFalta_yMananaSiYaPaso() {
        long morning = at(2026, 12, 28, 10, 0);
        long evening = at(2026, 12, 28, 19, 0);
        assertEquals(at(2026, 12, 28, 18, 0), SessionTimes.nextAt(SessionTimes.AFTERNOON, morning, MADRID));
        assertEquals(at(2026, 12, 29, 18, 0), SessionTimes.nextAt(SessionTimes.AFTERNOON, evening, MADRID));
    }

    @Test
    public void aPuntoDeLlegar_yaEsManana() {
        long now = at(2026, 12, 28, 17, 57);
        assertEquals(at(2026, 12, 29, 18, 0), SessionTimes.nextAt(SessionTimes.AFTERNOON, now, MADRID));
    }

    @Test
    public void medianocheEnPunto_unMinutoDespues() {
        assertEquals(1, SessionTimes.picked(0));
        assertEquals(SessionTimes.MORNING, SessionTimes.picked(SessionTimes.MORNING));
    }

    @Test
    public void manana_conservaLaHoraEnElCambioDeHora() {
        long before = at(2027, 3, 27, 20, 0); // esa noche se adelanta el reloj
        assertEquals(at(2027, 3, 28, 9, 0), SessionTimes.tomorrowAt(SessionTimes.MORNING, before, MADRID));
    }

    @Test
    public void esHoy_comparaDias() {
        long now = at(2026, 12, 28, 23, 0);
        assertTrue(SessionTimes.isToday(at(2026, 12, 28, 1, 0), now, MADRID));
        assertFalse(SessionTimes.isToday(at(2026, 12, 29, 0, 0), now, MADRID));
    }

    @Test
    public void laHora_seQuedaEnUnRatoRazonable() {
        assertEquals(6 * 60, SessionTimes.clamp(0));
        assertEquals(23 * 60 + 30, SessionTimes.clamp(24 * 60));
        assertEquals(600, SessionTimes.clamp(600));
    }
}
