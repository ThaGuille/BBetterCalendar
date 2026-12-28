package com.example.bbettercalendar.notifications;

/** Por qué se pide el permiso de avisos: decide el texto de la hoja que lo explica. */
public enum AskReason {
    /** Ha empezado una sesión de Focus: avisar al acabar. */
    FOCUS_END,
    /** Se ha guardado algo que avisa a una hora (recordatorio, aviso de empezar o fecha límite). */
    REMINDER,
    /** Se ha guardado un límite de uso: avisar antes de llegar. */
    LIMIT,
    /** Acaba de pedir que le avisen a la hora de su siguiente sesión: no espera a los 7 o 14 días. */
    NEXT_SESSION
}
