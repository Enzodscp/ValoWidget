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

    // Date de la n-ième game la plus récente (null s'il y en a moins que n)
    @Query("SELECT date FROM games ORDER BY date DESC LIMIT 1 OFFSET :n - 1")
    String dateDeLaGame(int n);

    @Query("SELECT COUNT(*) FROM games")
    int nombre();

    @Query("SELECT COUNT(*) FROM games WHERE matchId = :id")
    int existe(String id);
    // Toutes les games d'une saison (ou toutes les saisons si saison = null)
    @Query("SELECT * FROM games WHERE (:saison IS NULL OR saison = :saison) ORDER BY date DESC")
    List<GameStats> parSaison(String saison);

    // La liste des saisons présentes en base, de la plus récente à la plus ancienne
    @Query("SELECT saison FROM games GROUP BY saison ORDER BY MAX(date) DESC")
    List<String> saisons();
    @Query("SELECT agentId FROM games GROUP BY agentId ORDER BY COUNT(*) DESC LIMIT 1")
    String topAgentId();
}