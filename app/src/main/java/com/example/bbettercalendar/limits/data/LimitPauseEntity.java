package com.example.bbettercalendar.limits.data;

import androidx.annotation.NonNull;
import androidx.room.Entity;
import androidx.room.PrimaryKey;

/** Fila de limit_pause: una pausa (limite agotado) de un ambito hasta releaseAtMillis. */
@Entity(tableName = "limit_pause")
public class LimitPauseEntity {
    @PrimaryKey(autoGenerate = true)
    public int id;
    @NonNull
    public String target = "";
    public int minutes;
    public int periodHours;
    public long startedAtMillis;
    public long releaseAtMillis;
}
