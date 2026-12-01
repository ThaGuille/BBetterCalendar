package com.example.bbettercalendar.blocking;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.time.LocalDateTime;
import java.time.ZoneId;

// Nota de la portada: "Vuelve a las HH:mm" salvo que el tramo agotado acabe a medianoche.
public class CoverNoteTest {

    private static final ZoneId MADRID = ZoneId.of("Europe/Madrid");

    @Test
    public void tramoDeUnaHora_vuelveALaHora() {
        assertFalse(CoverNote.returnsTomorrow(at(2, 16, 50), at(2, 17, 0), MADRID));
    }

    @Test
    public void tramoQueAcabaAntesDeMedianoche_vuelveALaHora() {
        assertFalse(CoverNote.returnsTomorrow(at(2, 20, 10), at(2, 23, 0), MADRID));
    }

    @Test
    public void limiteDelDia_vuelveManana() {
        assertTrue(CoverNote.returnsTomorrow(at(2, 16, 50), at(3, 0, 0), MADRID));
    }

    @Test
    public void ultimoTramoDelDia_vuelveManana() {
        assertTrue(CoverNote.returnsTomorrow(at(2, 23, 40), at(3, 0, 0), MADRID));
    }

    @Test
    public void sinHoraDeVuelta_vuelveManana() {
        assertTrue(CoverNote.returnsTomorrow(at(2, 16, 50), 0L, MADRID));
    }

    @Test
    public void laZonaDelRelojDecideElDia() {
        // 23:30 en Madrid es ya el dia siguiente en Tokio: la medianoche de Madrid no es "manana" alli.
        long now = at(2, 23, 30);
        long release = at(3, 0, 0);
        assertTrue(CoverNote.returnsTomorrow(now, release, MADRID));
        assertFalse(CoverNote.returnsTomorrow(now, release, ZoneId.of("Asia/Tokyo")));
    }

    private static long at(int day, int hour, int minute) {
        return LocalDateTime.of(2026, 12, day, hour, minute).atZone(MADRID).toInstant().toEpochMilli();
    }
}
