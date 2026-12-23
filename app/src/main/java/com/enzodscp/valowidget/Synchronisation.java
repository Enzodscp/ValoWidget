package com.enzodscp.valowidget;

import android.content.Context;
import android.content.SharedPreferences;
import android.os.Handler;
import android.os.Looper;
import android.util.Log;
import android.widget.Toast;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import androidx.work.Constraints;
import androidx.work.ExistingPeriodicWorkPolicy;
import androidx.work.NetworkType;
import androidx.work.PeriodicWorkRequest;
import androidx.work.WorkManager;

import java.util.concurrent.TimeUnit;

// Récupère l'historique des games depuis l'API et le stocke dans la base
public final class Synchronisation {

    private static final int TAILLE_PAGE = 10;
    private static final int PAGES_MAX = 300;              // sécurité : 3000 games maximum
    private static final long PAUSE_MS = 3000;            // 3 s entre deux pages = 20 requêtes/min max
    private static final long DELAI_SYNCHRO_MS = 10 * 60 * 1000; // pas plus d'une synchro toutes les 10 min

    private static final String PREFS = "valo_prefs";
    private static final String CLE_IMPORT_FAIT = "import_complet_fait_v6";
    private static final String CLE_DERNIERE_SYNCHRO = "derniere_synchro";

    // Un seul thread pour toute l'appli : deux synchros ne tournent jamais en même temps
    private static final ExecutorService executor = Executors.newSingleThreadExecutor();
    private static volatile boolean enCours = false;

    private Synchronisation() {}

    public static void lancer(Context context) {
        Context app = context.getApplicationContext();
        SharedPreferences prefs = app.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
        boolean complet = !prefs.getBoolean(CLE_IMPORT_FAIT, false);
        long derniere = prefs.getLong(CLE_DERNIERE_SYNCHRO, 0);

        // Synchro rapide faite il y a moins de 10 min : inutile de rappeler l'API
        if (!complet && System.currentTimeMillis() - derniere < DELAI_SYNCHRO_MS) return;
        if (enCours) return;
        enCours = true;

        executor.execute(() -> {
            try {
                int ajoutees = synchroniser(app, complet);
                prefs.edit()
                        .putBoolean(CLE_IMPORT_FAIT, true)
                        .putLong(CLE_DERNIERE_SYNCHRO, System.currentTimeMillis())
                        .apply();
                int total = ValoDatabase.get(app).gameDao().nombre();
                Log.d("SYNC", "Terminé : " + ajoutees + " nouvelles games, " + total + " en base");
                if (complet) {
                    message(app, "Historique importé : " + total + " games");
                }
            } catch (Exception e) {
                Log.e("SYNC", "Erreur de synchronisation", e);
            } finally {
                enCours = false;
            }
        });
    }
    // Version directe, pour le Worker (qui tourne déjà en arrière-plan)
    public static void executerMaintenant(Context context) throws Exception {
        if (enCours) return;
        enCours = true;
        Context app = context.getApplicationContext();
        try {
            SharedPreferences prefs = app.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
            boolean complet = !prefs.getBoolean(CLE_IMPORT_FAIT, false);
            int ajoutees = synchroniser(app, complet);
            prefs.edit()
                    .putBoolean(CLE_IMPORT_FAIT, true)
                    .putLong(CLE_DERNIERE_SYNCHRO, System.currentTimeMillis())
                    .apply();
            Log.d("SYNC", "Synchro auto : " + ajoutees + " nouvelles games");
        } finally {
            enCours = false;
        }
    }

    // Planifie la synchro automatique (sans effet si elle l'est déjà)
    public static void planifier(Context context) {
        Constraints contraintes = new Constraints.Builder()
                .setRequiredNetworkType(NetworkType.CONNECTED) // seulement avec Internet
                .build();
        PeriodicWorkRequest requete = new PeriodicWorkRequest.Builder(
                SynchroWorker.class, 30, TimeUnit.MINUTES)
                .setConstraints(contraintes)
                .build();
        WorkManager.getInstance(context.getApplicationContext()).enqueueUniquePeriodicWork(
                "synchro_valo", ExistingPeriodicWorkPolicy.KEEP, requete);
    }
    private static int synchroniser(Context app, boolean complet) throws Exception {
        GameDao dao = ValoDatabase.get(app).gameDao();
        JSONObject mmr = ValoApi.mmr();
        RangSauvegarde.enregistrer(app, mmr);
        String puuid = mmr.getJSONObject("account").getString("puuid");
        int ajoutees = 0;

        // Import complet : on reprend à peu près là où la base s'arrête (les doublons sont ignorés)
        int premierePage = complet ? Math.max(0, dao.nombre() / TAILLE_PAGE - 1) : 0;
        for (int page = premierePage; page < PAGES_MAX; page++) {
            Thread.sleep(PAUSE_MS);

            JSONArray matchs;
            try {
                matchs = ValoApi.matchs(TAILLE_PAGE, page * TAILLE_PAGE);
            } catch (java.io.IOException e) {
                // Problème réseau (pas d'Internet, hôte introuvable...) : ce n'est pas la fin de l'historique.
                // On interrompt la synchro sans la marquer comme terminée, elle reprendra au prochain lancement.
                Log.w("SYNC", "Problème réseau à la page " + page + " : " + e.getMessage());
                throw e;
            } catch (Exception e) {
                // ... le code existant (429 et fin d'historique) ne change pas
                String erreur = String.valueOf(e.getMessage());
                if (erreur.startsWith("Erreur 429")) {
                    // Limite de requêtes atteinte : on attend 1 min et on retente la même page
                    Log.w("SYNC", "Limite atteinte, pause d'une minute");
                    Thread.sleep(60000);
                    page--;
                    continue;
                }
                // Autre erreur (souvent : plus d'historique disponible) : on s'arrête là
                Log.w("SYNC", "Arrêt à la page " + page + " : " + erreur);
                break;
            }

            Log.d("SYNC", "Page " + page + " : " + matchs.length() + " games reçues");
            if (matchs.length() == 0) break;

            List<GameStats> nouvelles = new ArrayList<>();
            for (int i = 0; i < matchs.length(); i++) {
                try {
                    GameStats g = GameStats.depuisJson(matchs.getJSONObject(i), puuid);
                    if (dao.existe(g.matchId) == 0) {
                        nouvelles.add(g);
                    }
                } catch (Exception e) {
                    // Une game illisible ne doit pas bloquer tout l'import
                    Log.w("SYNC", "Game ignorée : " + e.getMessage());
                }
            }
            dao.inserer(nouvelles);
            ajoutees += nouvelles.size();

            // Synchro rapide : toute la page était déjà connue, la base est à jour
            if (!complet && nouvelles.isEmpty()) break;
            // Page incomplète : c'était la dernière
            if (matchs.length() < TAILLE_PAGE) break;
        }
        ValoWidgetProvider.mettreAJour(app);
        return ajoutees;
    }

    // Affiche un Toast depuis n'importe quel thread
    private static void message(Context app, String texte) {
        new Handler(Looper.getMainLooper()).post(() ->
                Toast.makeText(app, texte, Toast.LENGTH_LONG).show());
    }
}