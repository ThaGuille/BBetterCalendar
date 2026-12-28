package com.example.bbettercalendar.welcome;

import static org.junit.Assert.assertEquals;

import org.junit.Test;

import com.example.bbettercalendar.welcome.FollowUp.Next;

/** Orden que pidió el usuario: al acabar la sesión, la cuenta; y solo si la completó, la siguiente. */
public class FollowUpTest {

    @Test
    public void sinAcabarUnaSesion_nada() {
        assertEquals(Next.NONE, FollowUp.next(false, false, true, false, false));
        assertEquals(Next.NONE, FollowUp.next(false, true, true, false, false)); // en su descanso
    }

    @Test
    public void completada_primeroLaCuentaYLuegoLaSiguiente() {
        assertEquals(Next.ACCOUNT, FollowUp.next(true, true, true, false, false));
        assertEquals(Next.PLAN, FollowUp.next(true, true, true, true, false));
        assertEquals(Next.NONE, FollowUp.next(true, true, true, true, true));
    }

    @Test
    public void cortada_laCuentaSi_laSiguienteNo() {
        assertEquals(Next.ACCOUNT, FollowUp.next(true, false, true, false, false));
        assertEquals(Next.NONE, FollowUp.next(true, false, true, true, false));
    }

    @Test
    public void sinCuentasOYaDentro_soloLaSiguiente() {
        assertEquals(Next.PLAN, FollowUp.next(true, true, false, false, false));
        assertEquals(Next.NONE, FollowUp.next(true, false, false, false, false));
    }
}
