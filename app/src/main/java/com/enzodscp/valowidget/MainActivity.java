package com.enzodscp.valowidget;

import android.os.Bundle;
import android.widget.TextView;

import androidx.appcompat.app.AppCompatActivity;
import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowCompat;
import androidx.core.view.WindowInsetsCompat;

import org.json.JSONObject;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.net.HttpURLConnection;
import java.net.URL;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public class MainActivity extends AppCompatActivity {

    // Un thread en arrière-plan pour les requêtes réseau
    private final ExecutorService executor = Executors.newSingleThreadExecutor();
    private TextView textStats;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        WindowCompat.enableEdgeToEdge(getWindow());
        setContentView(R.layout.activity_main);
        ViewCompat.setOnApplyWindowInsetsListener(findViewById(R.id.main), (v, insets) -> {
            Insets systemBars = insets.getInsets(WindowInsetsCompat.Type.systemBars());
            v.setPadding(systemBars.left, systemBars.top, systemBars.right, systemBars.bottom);
            return insets;
        });

        textStats = findViewById(R.id.textStats);
        textStats.setText("Chargement...");
        executor.execute(this::chargerRang);
    }

    private void chargerRang() {
        try {
            URL url = new URL("https://api.henrikdev.xyz/valorant/v3/mmr/eu/pc/Enzodscp/4377");
            HttpURLConnection conn = (HttpURLConnection) url.openConnection();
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
                afficher("Erreur " + code + "\n" + reponse);
                return;
            }

            // Lecture du JSON : data -> current -> tier.name, rr, last_change
            JSONObject current = new JSONObject(reponse.toString())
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

    // On ne peut modifier l'interface que depuis le thread principal
    private void afficher(String texte) {
        runOnUiThread(() -> textStats.setText(texte));
    }
}