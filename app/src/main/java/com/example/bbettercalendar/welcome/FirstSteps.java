package com.example.bbettercalendar.welcome;

import androidx.annotation.NonNull;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.TimeUnit;

/** «Primeros pasos» de Inicio. Puro: qué puntos hay, cuáles están hechos y hasta cuándo se ven. */
public final class FirstSteps {

    static final long VISIBLE_MILLIS = TimeUnit.DAYS.toMillis(7);

    public enum Kind { GOAL, SESSION, PLAN, LIMIT, FRIENDS, CALENDAR }

    public static final class Item {
        public final Kind kind;
        public final boolean done;
        /** Aún no se puede hacer: planear la siguiente antes de completar la primera. */
        public final boolean locked;

        Item(Kind kind, boolean done, boolean locked) {
            this.kind = kind;
            this.done = done;
            this.locked = locked;
        }
    }

    /** Lo que ya ha hecho la persona. */
    public static final class Progress {
        public boolean goal;
        public boolean session;
        public boolean planned;
        public boolean limit;
        public boolean friends;
        public boolean calendar;
    }

    private FirstSteps() { }

    /** @param accounts con cuentas en esta versión, el último punto son los amigos; si no, el calendario */
    @NonNull
    public static List<Item> items(@NonNull Progress p, WelcomeGoal goal, boolean accounts) {
        List<Item> out = new ArrayList<>();
        out.add(new Item(Kind.GOAL, p.goal, false));
        Item limit = new Item(Kind.LIMIT, p.limit, false);
        if (goal == WelcomeGoal.PHONE) out.add(limit);
        out.add(new Item(Kind.SESSION, p.session, false));
        out.add(new Item(Kind.PLAN, p.planned, !p.session && !p.planned));
        if (goal != WelcomeGoal.PHONE) out.add(limit);
        out.add(accounts ? new Item(Kind.FRIENDS, p.friends, false) : new Item(Kind.CALENDAR, p.calendar, false));
        return Collections.unmodifiableList(out);
    }

    public static int done(@NonNull List<Item> items) {
        int n = 0;
        for (Item item : items) if (item.done) n++;
        return n;
    }

    /** @param finishedAt cuándo acabó la bienvenida; 0 = no ha pasado por ella (ya usaba la app) */
    public static boolean visible(@NonNull List<Item> items, long finishedAt, boolean closed, long nowMillis) {
        return finishedAt > 0L && !closed && nowMillis - finishedAt < VISIBLE_MILLIS && done(items) < items.size();
    }
}
