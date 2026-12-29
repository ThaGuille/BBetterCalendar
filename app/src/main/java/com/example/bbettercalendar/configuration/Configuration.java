package com.example.bbettercalendar.configuration;

import androidx.room.Entity;
import androidx.room.PrimaryKey;

@Entity(tableName = "configuration")
public class Configuration {

    /** Rondas de un ciclo mientras el usuario no elija otras. */
    public static final int DEFAULT_ROUNDS = 4;

    @PrimaryKey(autoGenerate = true)
    private int id;

    private int homeTimerTime;
    private int homeRestTime;
    private int homeNumberOfCycles;
    private boolean homeIsRestEnabled;
    private boolean homeIsInfiniteCycleEnabled;
    private boolean homeIsAutoCycle;
    private boolean homeIsPauseEnabled;
    private boolean homeIsAlarmEnabled;
    private boolean homeIsVibrationEnabled;


    private String country;

    private int notificationPermissionAskCount;
    private long notificationPermissionLastAskedMillis;
    /** Clase contenedor para las configuraciones de la aplicación **/
    public Configuration(int homeTimerTime, int homeRestTime, int homeNumberOfCycles, boolean homeIsInfiniteCycleEnabled,
                         boolean homeIsRestEnabled, boolean homeIsAutoCycle, boolean homeIsPauseEnabled, boolean homeIsAlarmEnabled, boolean homeIsVibrationEnabled) {
        this.homeTimerTime = homeTimerTime;
        this.homeRestTime = homeRestTime;
        this.homeIsInfiniteCycleEnabled = homeIsInfiniteCycleEnabled;
        this.homeNumberOfCycles = homeNumberOfCycles;
        this.homeIsRestEnabled = homeIsRestEnabled;
        this.homeIsAutoCycle = homeIsAutoCycle;
        this.homeIsPauseEnabled = homeIsPauseEnabled;
        this.homeIsAlarmEnabled = homeIsAlarmEnabled;
        this.homeIsVibrationEnabled = homeIsVibrationEnabled;
    }

    public Configuration(){
        this.homeTimerTime = 20 * 60000;
        this.homeRestTime = 5 * 60000;
        this.homeNumberOfCycles = DEFAULT_ROUNDS;
        this.homeIsInfiniteCycleEnabled = false;
        this.homeIsRestEnabled = true;
        this.homeIsAutoCycle = false; // modo ciclos: se propone, no viene encendido
        this.homeIsPauseEnabled = true;
        this.homeIsAlarmEnabled = true;
        this.homeIsVibrationEnabled = true;
    }

    // Getters y Setters

    public int getId() {
        return id;
    }
    public void setId(int id) {
        this.id = id;
    }
    public int getHomeTimerTime() {
        return homeTimerTime;
    }
    public void setHomeTimerTime(int homeTimerTime) {
        this.homeTimerTime = homeTimerTime;
    }
    public int getHomeRestTime() {
        return homeRestTime;
    }
    public void setHomeRestTime(int homeRestTime) {
        this.homeRestTime = homeRestTime;
    }
    public int getHomeNumberOfCycles() {
        return homeNumberOfCycles;
    }
    public void setHomeNumberOfCycles(int homeNumberOfCycles) {this.homeNumberOfCycles = homeNumberOfCycles;}

    public boolean isHomeIsInfiniteCycleEnabled() {return homeIsInfiniteCycleEnabled;}
    public void setHomeIsInfiniteCycleEnabled(boolean homeIsInfiniteCycleEnabled) {
        this.homeIsInfiniteCycleEnabled = homeIsInfiniteCycleEnabled;
    }

    public boolean isHomeIsRestEnabled() {return homeIsRestEnabled;}
    public void setHomeIsRestEnabled(boolean homeIsRestEnabled) {
        this.homeIsRestEnabled = homeIsRestEnabled;
    }

    public boolean isHomeIsAutoCycle() {
        return homeIsAutoCycle;
    }
    public void setHomeIsAutoCycle(boolean homeIsAutoCycle) {
        this.homeIsAutoCycle = homeIsAutoCycle;
    }
    public boolean isHomeIsPauseEnabled() {
        return homeIsPauseEnabled;
    }
    public void setHomeIsPauseEnabled(boolean homeIsPauseEnabled) {
        this.homeIsPauseEnabled = homeIsPauseEnabled;
    }
    public boolean isHomeIsAlarmEnabled() {
        return homeIsAlarmEnabled;
    }
    public void setHomeIsAlarmEnabled(boolean homeIsAlarmEnabled) {
        this.homeIsAlarmEnabled = homeIsAlarmEnabled;
    }
    public boolean isHomeIsVibrationEnabled() {
        return homeIsVibrationEnabled;
    }
    public void setHomeIsVibrationEnabled(boolean homeIsVibrationEnabled) {
        this.homeIsVibrationEnabled = homeIsVibrationEnabled;
    }
    public String getCountry() {
        return country;
    }
    public void setCountry(String country) {
        this.country = country;
    }

    public int getNotificationPermissionAskCount() {
        return notificationPermissionAskCount;
    }
    public void setNotificationPermissionAskCount(int notificationPermissionAskCount) {
        this.notificationPermissionAskCount = notificationPermissionAskCount;
    }
    public long getNotificationPermissionLastAskedMillis() {
        return notificationPermissionLastAskedMillis;
    }
    public void setNotificationPermissionLastAskedMillis(long notificationPermissionLastAskedMillis) {
        this.notificationPermissionLastAskedMillis = notificationPermissionLastAskedMillis;
    }
}
