package com.enzodscp.valowidget;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.net.HttpURLConnection;
import java.net.URL;

// Tous les appels réseau de l'appli
public final class ValoApi {

    private static final String BASE = "https://api.henrikdev.xyz/valorant";
    private static final String JOUEUR = "eu/pc/Enzodscp/4377";

    private ValoApi() {}

    public static JSONObject mmr() throws Exception {
        return new JSONObject(appeler(BASE + "/v3/mmr/" + JOUEUR)).getJSONObject("data");
    }

    public static JSONArray matchs(int taille, int debut) throws Exception {
        String adresse = BASE + "/v4/matches/" + JOUEUR
                + "?mode=competitive&size=" + taille + "&start=" + debut;
        return new JSONObject(appeler(adresse)).getJSONArray("data");
    }

    public static JSONArray historique() throws Exception {
        return new JSONObject(appeler(BASE + "/v2/mmr-history/" + JOUEUR))
                .getJSONObject("data")
                .getJSONArray("history");
    }

    // Appel à l'API d'Henrik (avec la clé)
    private static String appeler(String adresse) throws Exception {
        return requete(adresse, true);
    }

    // Appel à une API publique, sans clé (ex : valorant-api.com)
    public static String telechargerPublic(String adresse) throws Exception {
        return requete(adresse, false);
    }

    private static String requete(String adresse, boolean avecCle) throws Exception {
        HttpURLConnection conn = (HttpURLConnection) new URL(adresse).openConnection();
        if (avecCle) {
            // La clé Henrik ne part que vers l'API d'Henrik
            conn.setRequestProperty("Authorization", BuildConfig.HENRIK_API_KEY);
        }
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
            // IOException : le Worker saura qu'il faut réessayer plus tard
            throw new IOException("Erreur " + code + " : " + reponse);
        }
        return reponse.toString();
    }
}