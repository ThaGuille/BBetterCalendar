package com.example.bbettercalendar.limits.data;

import com.example.bbettercalendar.database.AppDatabase;

import dagger.Module;
import dagger.Provides;
import dagger.hilt.InstallIn;
import dagger.hilt.components.SingletonComponent;

@Module
@InstallIn(SingletonComponent.class)
public class LimitsDataModule {
    @Provides
    public static LimitRulesDao provideLimitRulesDao(AppDatabase database) {
        return database.limitRulesDao();
    }
}
