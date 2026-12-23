package com.enzodscp.valowidget;

import android.os.Bundle;
import android.util.Log;
import android.widget.TextView;

import androidx.appcompat.app.AppCompatActivity;
import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowCompat;
import androidx.core.view.WindowInsetsCompat;

import org.json.JSONObject;

import java.util.ArrayList;
import java.util.List;
import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.net.HttpURLConnection;
import java.net.URL;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import org.json.JSONArray;
import java.io.File;
import java.io.FileWriter;
import androidx.fragment.app.Fragment;
import com.google.android.material.bottomnavigation.BottomNavigationView;

public class MainActivity extends AppCompatActivity {

    private static final String BASE = "https://api.henrikdev.xyz/valorant";
    private static final String JOUEUR = "eu/pc/Enzodscp/4377";

    private final ExecutorService executor = Executors.newSingleThreadExecutor();
    private TextView textStats;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        WindowCompat.enableEdgeToEdge(getWindow());
        setContentView(R.layout.activity_main);
        ViewCompat.setOnApplyWindowInsetsListener(findViewById(R.id.main), (v, insets) -> {
            Insets systemBars = insets.getInsets(WindowInsetsCompat.Type.systemBars());
            // Pas de marge en bas : la barre de navigation la gère elle-même
            v.setPadding(systemBars.left, systemBars.top, systemBars.right, 0);
            return insets;
        });

        BottomNavigationView nav = findViewById(R.id.bottomNav);
        nav.setOnItemSelectedListener(item -> {
            int id = item.getItemId();
            if (id == R.id.nav_games) {
                afficherFragment(new GamesFragment());
            } else if (id == R.id.nav_accueil) {
                afficherFragment(new AccueilFragment());
            } else if (id == R.id.nav_stats) {
                afficherFragment(new StatsFragment());
            }
            return true;
        });

        // Au premier lancement, on ouvre l'onglet Accueil
        if (savedInstanceState == null) {
            nav.setSelectedItemId(R.id.nav_accueil);
        }
        Synchronisation.planifier(this);
    }

    // Remplace l'écran affiché dans la zone centrale
    private void afficherFragment(Fragment fragment) {
        getSupportFragmentManager()
                .beginTransaction()
                .replace(R.id.fragmentContainer, fragment)
                .commit();
    }

    // Fait une requête GET vers l'API et renvoie la réponse brute
    private String appelerApi(String adresse) throws Exception {
        HttpURLConnection conn = (HttpURLConnection) new URL(adresse).openConnection();
        conn.setRequestProperty("Authorization", BuildConfig.HENRIK_API_KEY);
        conn.setConnectTimeout(15000);
        conn.setReadTimeout(30000);

        int code = conn.getResponseCode();
        BufferedReader reader = new BufferedReader(new InputStreamReader(
                code < 400 ? conn.getInputStream() : conn.getErrorStream()));
        StringBuilder reponse = new StringBuilder();
        String ligne;
        while ((ligne = reader.readLine()) != null) {
            reponse.append(ligne);
        }
        reader.close();
        conn.disconnect();

        if (code != 200) {
            throw new Exception("Erreur " + code + " : " + reponse);
        }
        return reponse.toString();
    }
    private void chargerTout() {
        try {
            // 1. Rang, pseudo et puuid
            JSONObject mmr = new JSONObject(appelerApi(BASE + "/v3/mmr/" + JOUEUR)).getJSONObject("data");
            JSONObject compte = mmr.getJSONObject("account");
            String puuid = compte.getString("puuid");
            JSONObject current = mmr.getJSONObject("current");
            int dernier = current.getInt("last_change");

            // 2. Les 10 dernières games classées
            JSONArray matchs = new JSONObject(
                    appelerApi(BASE + "/v4/matches/" + JOUEUR + "?mode=competitive&size=10"))
                    .getJSONArray("data");
            List<GameStats> games = new ArrayList<>();
            for (int i = 0; i < matchs.length(); i++) {
                games.add(GameStats.depuisJson(matchs.getJSONObject(i), puuid));
            }

            // 3. Historique de RR, pour l'estimation du MMR
            JSONArray historique = new JSONObject(appelerApi(BASE + "/v2/mmr-history/" + JOUEUR))
                    .getJSONObject("data")
                    .getJSONArray("history");

            StatsCalculateur calc = new StatsCalculateur(games);

            StringBuilder texte = new StringBuilder();
            texte.append(compte.getString("name")).append("#").append(compte.getString("tag"));
            if (!games.isEmpty()) {
                texte.append(" - niveau ").append(games.get(0).niveauCompte);
            }
            texte.append("\n").append(current.getJSONObject("tier").getString("name"))
                    .append(" - ").append(current.getInt("rr")).append(" RR (")
                    .append(dernier >= 0 ? "+" : "").append(dernier).append(")");
            texte.append("\n\n").append(calc.estimationMmr(historique));
            texte.append("\n\n").append(calc.resume());
            texte.append("\n\n--- Détail des games ---");
            for (GameStats g : games) {
                texte.append("\n\n").append(g.resume());
            }

            afficher(texte.toString());
        } catch (Exception e) {
            afficher("Erreur : " + e.getMessage());
            Log.e("API", "Erreur", e);
        }
    }
    private void chargerRang() {
        try {
            String json = appelerApi(BASE + "/v3/mmr/" + JOUEUR);
            JSONObject current = new JSONObject(json)
                    .getJSONObject("data")
                    .getJSONObject("current");
            String rang = current.getJSONObject("tier").getString("name");
            int rr = current.getInt("rr");
            int dernier = current.getInt("last_change");

            afficher(rang + "\n" + rr + " RR\nDernière game : "
                    + (dernier >= 0 ? "+" : "") + dernier + " RR");
        } catch (Exception e) {
            afficher("Erreur : " + e.getMessage());
        }
    }

    // Récupère ta dernière game classée et écrit le JSON brut dans Logcat
    private void chargerMatchs() {
        try {
            String json = appelerApi(BASE + "/v4/matches/" + JOUEUR + "?mode=competitive&size=1");
            JSONObject racine = new JSONObject(json);

            // 1. Le JSON complet dans un fichier
            File fichier = new File(getExternalFilesDir(null), "match.json");
            try (FileWriter writer = new FileWriter(fichier)) {
                writer.write(racine.toString(2));
            }
            Log.d("API", "JSON complet enregistré : " + fichier.getAbsolutePath());

            // 2. Seulement l'essentiel dans Logcat
            JSONObject match = racine.getJSONArray("data").getJSONObject(0);

            Log.d("API", "===== METADATA =====");
            logLignes(match.getJSONObject("metadata").toString(2));

            Log.d("API", "===== MON JOUEUR =====");
            JSONArray joueurs = match.getJSONArray("players");
            for (int i = 0; i < joueurs.length(); i++) {
                JSONObject joueur = joueurs.getJSONObject(i);
                if (joueur.getString("name").equalsIgnoreCase("Enzodscp")) {
                    logLignes(joueur.toString(2));
                }
            }

            Log.d("API", "===== TEAMS =====");
            logLignes(match.getJSONArray("teams").toString(2));
        } catch (Exception e) {
            Log.e("API", "Erreur matchs : " + e.getMessage());
        }
    }

    // Écrit un texte long ligne par ligne, pour que Logcat ne coupe rien
    private void logLignes(String texte) {
        for (String ligne : texte.split("\n")) {
            Log.d("API", ligne);
        }
    }

    private void afficher(String texte) {
        runOnUiThread(() -> textStats.setText(texte));
    }
}