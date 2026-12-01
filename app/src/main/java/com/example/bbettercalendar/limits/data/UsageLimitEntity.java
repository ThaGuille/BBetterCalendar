package com.example.bbettercalendar.limits.data;

import androidx.annotation.NonNull;
import androidx.room.Entity;
import androidx.room.Index;
import androidx.room.PrimaryKey;

/** Fila de usage_limit: un limite (minutos por tramo de periodHours) de una regla. Unico por target+periodo. */
@Entity(tableName = "usage_limit",
        indices = {@Index(value = {"target", "periodHours"}, unique = true)})
public class UsageLimitEntity {
    @PrimaryKey(autoGenerate = true)
    public int id;
    @NonNull
    public String target = "";
    public int minutes;
    public int periodHours;
}
