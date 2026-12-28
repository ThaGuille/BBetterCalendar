package com.example.bbettercalendar.limits.data;

import androidx.annotation.NonNull;
import androidx.room.ColumnInfo;
import androidx.room.Entity;
import androidx.room.PrimaryKey;

/**
 * Fila de limit_pause: una pausa (limite agotado) de un ambito hasta releaseAtMillis, o hasta
 * endedAtMillis si el usuario la corto antes cambiando la regla. Las cortadas no se purgan: son el
 * registro de cuando se salta un bloqueo y cuanto le quedaba.
 */
@Entity(tableName = "limit_pause")
public class LimitPauseEntity {
    /** Acabo (o acabara) a su hora. */
    public static final int END_ON_TIME = 0;
    public static final int END_RULE_REMOVED = 1;
    public static final int END_RULE_EDITED = 2;
    public static final int END_RULE_OFF = 3;

    @PrimaryKey(autoGenerate = true)
    public int id;
    @NonNull
    public String target = "";
    public int minutes;
    public int periodHours;
    public long startedAtMillis;
    public long releaseAtMillis;
    /** Instante en que el usuario la corto; 0 si no la corto. */
    @ColumnInfo(defaultValue = "0")
    public long endedAtMillis;
    /** Una de las constantes END_*. */
    @ColumnInfo(defaultValue = "0")
    public int endReason;
}
