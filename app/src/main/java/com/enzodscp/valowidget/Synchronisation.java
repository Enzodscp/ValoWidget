package com.enzodscp.valowidget;

import android.content.Context;
import android.content.SharedPreferences;
import android.os.Handler;
import android.os.Looper;
import android.util.Log;
import android.widget.Toast;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.IOException;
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
import java.util.concurrent.atomic.AtomicBoolean;

// Récupère l'historique des games depuis l'API et le stocke dans la base
public final class Synchronisation {

    private static final int TAILLE_PAGE = 10;
    private static final int PAGES_MAX = 300;              // sécurité : 3000 games maximum
    private static final long PAUSE_MS = 3000;            // 3 s entre deux pages = 20 requêtes/min max
    private static final long DELAI_SYNCHRO_MS = 10 * 60 * 1000; // pas plus d'une synchro toutes les 10 min

    private static final String PREFS = "valo_prefs";
    private static final String CLE_IMPORT_FAIT = "import_complet_fait_v6";
    private static final String CLE_DERNIERE_SYNCHRO = "derniere_synchro";

    // Date de la game la plus récente au-delà de laquelle l'historique est garanti sans trou
    private static final String CLE_REPERE = "synchro_repere";
    // Sans repère (première synchro après la mise à jour) : on revérifie les 100 dernières games
    private static final int GAMES_A_REVERIFIER = 100;

    private static final ExecutorService executor = Executors.newSingleThreadExecutor();

    // Verrou : compareAndSet(false, true) teste ET modifie en une seule opération indivisible.
    // Avec un simple boolean, deux threads pouvaient lire "false" en même temps et démarrer tous les deux.
    private static final AtomicBoolean enCours = new AtomicBoolean(false);

    private Synchronisation() {}

    // Version asynchrone, pour les écrans
    public static void lancer(Context context) {
        Context app = context.getApplicationContext();
        SharedPreferences prefs = app.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
        long derniere = prefs.getLong(CLE_DERNIERE_SYNCHRO, 0);

        // Synchro rapide faite il y a moins de 10 min : inutile de rappeler l'API
        if (prefs.getBoolean(CLE_IMPORT_FAIT, false)
                && System.currentTimeMillis() - derniere < DELAI_SYNCHRO_MS) return;

        executor.execute(() -> {
            try {
                executerMaintenant(app);
            } catch (Exception e) {
                Log.e("SYNC", "Erreur de synchronisation", e);
            }
        });
    }

    // Version directe, pour le Worker (qui tourne déjà en arrière-plan)
    public static void executerMaintenant(Context context) throws Exception {
        if (!enCours.compareAndSet(false, true)) return; // une synchro tourne déjà
        Context app = context.getApplicationContext();
        try {
            SharedPreferences prefs = app.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
            boolean complet = !prefs.getBoolean(CLE_IMPORT_FAIT, false);
            int ajoutees = synchroniser(app, prefs, complet);
            // Atteint seulement si aucune exception n'a interrompu la synchro
            prefs.edit()
                    .putBoolean(CLE_IMPORT_FAIT, true)
                    .putLong(CLE_DERNIERE_SYNCHRO, System.currentTimeMillis())
                    .apply();
            int total = ValoDatabase.get(app).gameDao().nombre();
            Log.d("SYNC", "Terminé : " + ajoutees + " nouvelles games, " + total + " en base");
            if (complet) {
                message(app, "Historique importé : " + total + " games");
            }
        } finally {
            enCours.set(false);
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
    // Parcourt l'historique de la game la plus récente à la plus ancienne.
    // Import complet : jusqu'à la fin de l'historique. Synchro rapide : jusqu'au repère.
    // On ne s'arrête pas à la première page déjà connue : l'accueil (ou une synchro coupée en route)
    // a pu enregistrer les games les plus récentes sans celles qui les précèdent.
    private static int synchroniser(Context app, SharedPreferences prefs, boolean complet) throws Exception {
        GameDao dao = ValoDatabase.get(app).gameDao();
        JSONObject mmr = ValoApi.mmr();
        RangSauvegarde.enregistrer(app, mmr);
        String puuid = mmr.getJSONObject("account").getString("puuid");
        int ajoutees = 0;

        String repere = prefs.getString(CLE_REPERE, null);
        int premierePage = 0;
        if (complet) {
            // Repère déjà posé : un import a été interrompu, on reprend à peu près là où la base s'arrête
            // (les doublons sont ignorés)
            if (repere != null) premierePage = Math.max(0, dao.nombre() / TAILLE_PAGE - 1);
        } else if (repere == null) {
            repere = dao.dateDeLaGame(GAMES_A_REVERIFIER);
        }

        String plusRecente = null; // future valeur du repère
        for (int page = premierePage; page < PAGES_MAX; page++) {
            Thread.sleep(PAUSE_MS);

            JSONArray matchs;
            try {
                matchs = ValoApi.matchs(TAILLE_PAGE, page * TAILLE_PAGE);
            } catch (IOException e) {
                if (String.valueOf(e.getMessage()).startsWith("Erreur 429")) {
                    // Limite de requêtes atteinte : on attend 1 min et on retente la même page
                    Log.w("SYNC", "Limite atteinte, pause d'une minute");
                    Thread.sleep(60000);
                    page--;
                    continue;
                }
                // Réseau coupé ou erreur du serveur : ce n'est jamais la fin de l'historique (l'API répond
                // alors une liste vide). On abandonne sans marquer la synchro comme terminée.
                Log.w("SYNC", "Synchro interrompue à la page " + page + " : " + e.getMessage());
                throw e;
            }

            Log.d("SYNC", "Page " + page + " : " + matchs.length() + " games reçues");
            if (matchs.length() == 0) break; // fin de l'historique

            List<GameStats> nouvelles = new ArrayList<>();
            boolean repereAtteint = false;
            for (int i = 0; i < matchs.length(); i++) {
                try {
                    GameStats g = GameStats.depuisJson(matchs.getJSONObject(i), puuid);
                    // Dates ISO en UTC, toutes au même format : l'ordre alphabétique est l'ordre chronologique
                    if (plusRecente == null || g.date.compareTo(plusRecente) > 0) plusRecente = g.date;
                    if (repere != null && g.date.compareTo(repere) <= 0) repereAtteint = true;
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

            // Import complet : repère posé dès la première page. Les games jouées ensuite, même pendant
            // une interruption, seront récupérées par la synchro rapide.
            if (complet && page == 0 && plusRecente != null) {
                prefs.edit().putString(CLE_REPERE, plusRecente).apply();
            }

            if (!complet && repereAtteint) break;
            // Page incomplète : c'était la dernière
            if (matchs.length() < TAILLE_PAGE) break;
        }

        // Synchro rapide allée au bout : tout est en base jusqu'à la game la plus récente
        if (!complet && plusRecente != null) {
            prefs.edit().putString(CLE_REPERE, plusRecente).apply();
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