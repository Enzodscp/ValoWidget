package com.enzodscp.valowidget;

import androidx.room.Dao;
import androidx.room.Insert;
import androidx.room.OnConflictStrategy;
import androidx.room.Query;

import java.util.List;

@Dao
public interface GameDao {

    // Insère les games ; celles déjà présentes (même matchId) sont ignorées
    @Insert(onConflict = OnConflictStrategy.IGNORE)
    void inserer(List<GameStats> games);

    @Query("SELECT * FROM games ORDER BY date DESC LIMIT :nombre")
    List<GameStats> dernieres(int nombre);

    @Query("SELECT * FROM games ORDER BY date DESC")
    List<GameStats> toutes();

    @Query("SELECT COUNT(*) FROM games")
    int nombre();

    @Query("SELECT COUNT(*) FROM games WHERE matchId = :id")
    int existe(String id);
}