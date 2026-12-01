package com.example.bbettercalendar.limits;

import java.util.ArrayList;
import java.util.List;

/** Pasos del selector de limite: minutos (5 en 5 hasta 60, 15 en 15 despues) y periodo. */
public final class LimitSteps {

    /** Sin otro limite que saltar. */
    public static final int NO_OTHER_PERIOD = 0;

    private LimitSteps() {
    }

    /** Minutos seleccionables de un periodo: de 5 al tramo menos 5. */
    public static List<Integer> minuteSteps(int periodHours) {
        int max = RuleValidator.maxMinutes(periodHours);
        List<Integer> steps = new ArrayList<>();
        for (int m = 5; m <= max; m += (m < 60 ? 5 : 15)) {
            steps.add(m);
        }
        // El maximo del tramo siempre se puede elegir, aunque no caiga en un paso de 15.
        if (steps.isEmpty() || steps.get(steps.size() - 1) < max) {
            steps.add(max);
        }
        return steps;
    }

    /** Siguiente valor de minutos; el ultimo si ya esta al final. */
    public static int nextMinutes(int current, int periodHours) {
        List<Integer> steps = minuteSteps(periodHours);
        for (int s : steps) {
            if (s > current) return s;
        }
        return steps.get(steps.size() - 1);
    }

    /** Valor de minutos anterior; el primero (5) si ya esta al principio. */
    public static int previousMinutes(int current, int periodHours) {
        List<Integer> steps = minuteSteps(periodHours);
        for (int i = steps.size() - 1; i >= 0; i--) {
            if (steps.get(i) < current) return steps.get(i);
        }
        return steps.get(0);
    }

    /** Ajusta unos minutos al rango de un periodo (al cambiar de periodo). */
    public static int clampMinutes(int minutes, int periodHours) {
        int max = RuleValidator.maxMinutes(periodHours);
        return Math.max(RuleValidator.MIN_MINUTES, Math.min(max, minutes));
    }

    /** Periodo siguiente saltando el que usa el otro limite; el mismo si no hay mas. */
    public static int nextPeriod(int current, int otherPeriod) {
        for (int p : Tramo.PERIODS) {
            if (p > current && p != otherPeriod) return p;
        }
        return current;
    }

    /** Periodo anterior saltando el que usa el otro limite; el mismo si no hay mas. */
    public static int previousPeriod(int current, int otherPeriod) {
        for (int i = Tramo.PERIODS.length - 1; i >= 0; i--) {
            int p = Tramo.PERIODS[i];
            if (p < current && p != otherPeriod) return p;
        }
        return current;
    }
}
