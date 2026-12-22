package com.enzodscp.valowidget;

import android.content.Context;

import androidx.room.Database;
import androidx.room.Room;
import androidx.room.RoomDatabase;
import androidx.room.TypeConverters;

@Database(entities = {GameStats.class}, version = 3, exportSchema = false)
@TypeConverters(Convertisseurs.class)
public abstract class ValoDatabase extends RoomDatabase {

    public abstract GameDao gameDao();

    private static volatile ValoDatabase instance;

    // Une seule instance de la base pour toute l'appli (singleton)
    public static ValoDatabase get(Context context) {
        if (instance == null) {
            synchronized (ValoDatabase.class) {
                if (instance == null) {
                    instance = Room.databaseBuilder(
                                    context.getApplicationContext(),
                                    ValoDatabase.class,
                                    "valo.db")
                            .fallbackToDestructiveMigration(true)
                            .build();
                }
            }
        }
        return instance;
    }
}