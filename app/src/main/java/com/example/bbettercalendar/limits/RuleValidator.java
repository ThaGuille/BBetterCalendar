package com.example.bbettercalendar.limits;

import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;
import java.util.Set;

/** Validacion de los limites de una regla: errores que impiden guardar y avisos que no. */
public final class RuleValidator {

    public static final int MAX_LIMITS = 2;
    public static final int MIN_MINUTES = 5;

    public enum Error {
        NO_LIMITS,
        TOO_MANY_LIMITS,
        INVALID_PERIOD,
        DUPLICATE_PERIOD,
        MINUTES_TOO_LOW,
        MINUTES_TOO_HIGH
    }

    public enum Warning {
        /** El limite del periodo largo no permite mas minutos que el del corto. */
        LONG_LIMIT_NOT_MORE_THAN_SHORT
    }

    public static final class Result {
        private final Set<Error> errors;
        private final Set<Warning> warnings;

        Result(Set<Error> errors, Set<Warning> warnings) {
            this.errors = errors;
            this.warnings = warnings;
        }

        public boolean isValid() {
            return errors.isEmpty();
        }

        public Set<Error> errors() {
            return errors;
        }

        public Set<Warning> warnings() {
            return warnings;
        }
    }

    private RuleValidator() {
    }

    /** Maximo de minutos de un limite para su periodo: el tramo menos 5. */
    public static int maxMinutes(int periodHours) {
        return periodHours * 60 - 5;
    }

    public static Result validate(List<LimitSpec> limits) {
        Set<Error> errors = EnumSet.noneOf(Error.class);
        Set<Warning> warnings = EnumSet.noneOf(Warning.class);
        if (limits == null || limits.isEmpty()) {
            errors.add(Error.NO_LIMITS);
            return new Result(errors, warnings);
        }
        if (limits.size() > MAX_LIMITS) errors.add(Error.TOO_MANY_LIMITS);

        List<Integer> seen = new ArrayList<>();
        boolean allPeriodsValid = true;
        for (LimitSpec l : limits) {
            if (!Tramo.isValidPeriod(l.periodHours())) {
                errors.add(Error.INVALID_PERIOD);
                allPeriodsValid = false;
                continue;
            }
            if (seen.contains(l.periodHours())) errors.add(Error.DUPLICATE_PERIOD);
            seen.add(l.periodHours());
            if (l.minutes() < MIN_MINUTES) errors.add(Error.MINUTES_TOO_LOW);
            if (l.minutes() > maxMinutes(l.periodHours())) errors.add(Error.MINUTES_TOO_HIGH);
        }
        if (allPeriodsValid && limits.size() == 2 && errors.isEmpty()) {
            LimitSpec a = limits.get(0);
            LimitSpec b = limits.get(1);
            LimitSpec shortL = a.periodHours() < b.periodHours() ? a : b;
            LimitSpec longL = shortL == a ? b : a;
            if (longL.minutes() <= shortL.minutes()) {
                warnings.add(Warning.LONG_LIMIT_NOT_MORE_THAN_SHORT);
            }
        }
        return new Result(errors, warnings);
    }
}
