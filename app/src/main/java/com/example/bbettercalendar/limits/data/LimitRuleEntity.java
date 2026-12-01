package com.example.bbettercalendar.limits.data;

import androidx.annotation.NonNull;
import androidx.room.Entity;
import androidx.room.PrimaryKey;

/** Fila de limit_rule: una regla por ambito (paquete o "@phone"). Solo se toca por LimitRulesRepository. */
@Entity(tableName = "limit_rule")
public class LimitRuleEntity {
    @PrimaryKey
    @NonNull
    public String target = "";
    public boolean enabled;
    public int warnBeforeMinutes;
    public int daysMask;
    public int startMinute;
    public int endMinute;
    public long createdAtMillis;
}
