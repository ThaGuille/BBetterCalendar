package com.example.bbettercalendar.limits;

/** Un limite: minutos de uso permitidos por tramo de periodHours horas. */
public final class LimitSpec {
    private final int minutes;
    private final int periodHours;

    public LimitSpec(int minutes, int periodHours) {
        this.minutes = minutes;
        this.periodHours = periodHours;
    }

    public int minutes() {
        return minutes;
    }

    public int periodHours() {
        return periodHours;
    }

    @Override
    public boolean equals(Object o) {
        if (!(o instanceof LimitSpec)) return false;
        LimitSpec l = (LimitSpec) o;
        return minutes == l.minutes && periodHours == l.periodHours;
    }

    @Override
    public int hashCode() {
        return minutes * 31 + periodHours;
    }

    @Override
    public String toString() {
        return minutes + "min/" + periodHours + "h";
    }
}
