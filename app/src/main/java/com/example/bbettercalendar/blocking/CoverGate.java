package com.example.bbettercalendar.blocking;

// La portada es TYPE_ACCESSIBILITY_OVERLAY, que se dibuja POR ENCIMA de la pantalla de bloqueo: nunca
// se engancha con el móvil bloqueado ni con la pantalla apagada (taparía el bloqueo / el PIN).
final class CoverGate {

    /** Lo que hay que preguntar al sistema para saber si una ventana secundaria es de la app de delante. */
    interface FrontApp {
        /** La última app que pasó a primer plano, o null si no se sabe (sin acceso al uso). */
        String lastResumedPackage();

        boolean isLaunchable(String packageName);
    }

    private CoverGate() { }

    /**
     * ¿El aviso de ventana de {@code pkg} significa que el usuario ha cambiado de app? Una Activity,
     * siempre. Otra ventana (un diálogo, un widget) solo si {@code pkg} es de verdad la última app abierta:
     * una app que abre con un diálogo encima puede no avisar nunca de su Activity, y se quedaba sin tapar.
     * Las que no salen en el lanzador (permisos, instalador) no cuentan.
     */
    static boolean isAppChange(boolean activityWindow, String pkg, String appliedPackage, FrontApp front) {
        if (activityWindow) return true;
        return !pkg.equals(appliedPackage) && pkg.equals(front.lastResumedPackage())
                && front.isLaunchable(pkg);
    }

    static boolean mayShowCover(boolean keyguardLocked, boolean interactive) {
        return !keyguardLocked && interactive;
    }
}
