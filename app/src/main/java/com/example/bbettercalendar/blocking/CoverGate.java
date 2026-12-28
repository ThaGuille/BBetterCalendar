package com.example.bbettercalendar.blocking;

// La portada es TYPE_ACCESSIBILITY_OVERLAY, que se dibuja POR ENCIMA de la pantalla de bloqueo: nunca
// se engancha con el móvil bloqueado ni con la pantalla apagada (taparía el bloqueo / el PIN).
final class CoverGate {

    private CoverGate() { }

    static boolean mayShowCover(boolean keyguardLocked, boolean interactive) {
        return !keyguardLocked && interactive;
    }
}
