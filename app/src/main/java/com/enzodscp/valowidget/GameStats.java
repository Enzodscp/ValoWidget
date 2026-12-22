package com.enzodscp.valowidget;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.util.HashMap;
import java.util.Locale;
import java.util.Map;

import androidx.annotation.NonNull;
import androidx.room.Entity;
import androidx.room.PrimaryKey;

// Les stats d'UNE game, pour un joueur donné
@Entity(tableName = "games")
public class GameStats {

    // Capacités de Chamber : l'API ne leur donne pas de nom, seulement un id.
    // Déduits de ta game sur Haven, à confirmer sur une autre game.
    private static final String ID_HEADHUNTER = "856d9a7e-4b06-dc37-15dc-9d809c37cb90";
    private static final String ID_TOUR_DE_FORCE = "39099fb5-4293-def4-1e09-2e9080ce7456";

    // Délai max pour qu'une mort compte comme "tradée" dans le KAST
    private static final long FENETRE_TRADE_MS = 5000;

    public double tierMoyenAdversaires;
    @PrimaryKey
    @NonNull
    public String matchId = "";
    public String map, agent, date;
    public int niveauCompte;
    public int tier;
    public String tierNom;
    public String saison;
    public boolean victoire;
    public int rounds, roundsGagnes, roundsPerdus;
    public int score, kills, morts, assists;
    public int headshots, bodyshots, legshots;
    public int degatsInfliges, degatsRecus;
    public int roundsKast;
    public Map<String, Integer> killsParArme = new HashMap<>();

    // Construit un GameStats à partir d'un match du JSON
    public static GameStats depuisJson(JSONObject match, String monPuuid) throws JSONException {
        GameStats g = new GameStats();

        JSONObject metadata = match.getJSONObject("metadata");
        g.matchId = metadata.getString("match_id");
        g.map = metadata.getJSONObject("map").getString("name");
        g.mapId = metadata.getJSONObject("map").getString("id");
        g.date = metadata.getString("started_at");
        g.saison = metadata.getJSONObject("season").optString("short", "");

        // Mon bloc dans "players"
        JSONObject moi = trouverJoueur(match.getJSONArray("players"), monPuuid);
        if (moi == null) {
            throw new JSONException("Joueur introuvable dans la game " + g.matchId);
        }
        g.agent = moi.getJSONObject("agent").getString("name");
        g.agentId = moi.getJSONObject("agent").getString("id");
        JSONObject tierJson = moi.getJSONObject("tier");
        g.tier = tierJson.getInt("id");
        g.tierNom = tierJson.optString("name", "");
        g.carteId = moi.getJSONObject("customization").optString("card", "");
        g.niveauCompte = moi.getInt("account_level");

        JSONObject stats = moi.getJSONObject("stats");
        g.score = stats.getInt("score");
        g.kills = stats.getInt("kills");
        g.morts = stats.getInt("deaths");
        g.assists = stats.getInt("assists");
        g.headshots = stats.getInt("headshots");
        g.bodyshots = stats.getInt("bodyshots");
        g.legshots = stats.getInt("legshots");
        g.degatsInfliges = stats.getJSONObject("damage").getInt("dealt");
        g.degatsRecus = stats.getJSONObject("damage").getInt("received");

        // Victoire et score des rounds, via mon équipe dans "teams"
        String monEquipe = moi.getString("team_id");
        // Rang moyen de l'équipe adverse (pour estimer le MMR caché)
        JSONArray joueurs = match.getJSONArray("players");
        double sommeTiers = 0;
        int nbAdversaires = 0;
        for (int i = 0; i < joueurs.length(); i++) {
            JSONObject j = joueurs.getJSONObject(i);
            int tier = j.getJSONObject("tier").getInt("id");
            if (!j.getString("team_id").equals(monEquipe) && tier >= 3) {
                sommeTiers += tier;
                nbAdversaires++;
            }
        }
        g.tierMoyenAdversaires = nbAdversaires == 0 ? 0 : sommeTiers / nbAdversaires;
        JSONArray teams = match.getJSONArray("teams");
        for (int i = 0; i < teams.length(); i++) {
            JSONObject team = teams.getJSONObject(i);
            if (team.getString("team_id").equals(monEquipe)) {
                g.victoire = team.getBoolean("won");
                g.roundsGagnes = team.getJSONObject("rounds").getInt("won");
                g.roundsPerdus = team.getJSONObject("rounds").getInt("lost");
            }
        }
        g.rounds = match.getJSONArray("rounds").length();

        JSONArray killsJson = match.getJSONArray("kills");
        g.compterKillsParArme(killsJson, monPuuid);
        g.roundsKast = compterKast(killsJson, monPuuid, g.rounds);
        return g;
    }

    // ---------- Stats calculées pour cette game ----------

    public double acs() {
        return rounds == 0 ? 0 : (double) score / rounds;
    }

    public String mapId, agentId, carteId;

    public double hsPourcent() {
        int total = headshots + bodyshots + legshots;
        return total == 0 ? 0 : 100.0 * headshots / total;
    }

    public double kastPourcent() {
        return rounds == 0 ? 0 : 100.0 * roundsKast / rounds;
    }

    public String resume() {
        return String.format(Locale.FRANCE,
                "%s - %s - %s %d-%d\n%d/%d/%d - ACS %.0f - HS %.0f%% - KAST %.0f%%",
                map, agent, victoire ? "V" : "D", roundsGagnes, roundsPerdus,
                kills, morts, assists, acs(), hsPourcent(), kastPourcent());
    }

    // ---------- Méthodes internes ----------

    private static JSONObject trouverJoueur(JSONArray joueurs, String puuid) throws JSONException {
        for (int i = 0; i < joueurs.length(); i++) {
            JSONObject j = joueurs.getJSONObject(i);
            if (j.getString("puuid").equals(puuid)) {
                return j;
            }
        }
        return null;
    }

    // Renvoie le puuid du tueur ou de la victime d'un kill (null si absent)
    private static String puuid(JSONObject kill, String champ) {
        JSONObject joueur = kill.optJSONObject(champ);
        return joueur == null ? null : joueur.optString("puuid", null);
    }

    private static String nomArme(JSONObject kill) {
        JSONObject arme = kill.optJSONObject("weapon");
        if (arme == null) return "Inconnue";
        String id = arme.optString("id", "");
        if (id.equals(ID_HEADHUNTER)) return "Headhunter";
        if (id.equals(ID_TOUR_DE_FORCE)) return "Tour de Force";
        if (arme.isNull("name")) return "Capacité";
        return arme.optString("name", "Inconnue");
    }

    private void compterKillsParArme(JSONArray killsJson, String monPuuid) throws JSONException {
        for (int i = 0; i < killsJson.length(); i++) {
            JSONObject k = killsJson.getJSONObject(i);
            if (monPuuid.equals(puuid(k, "killer"))) {
                String arme = nomArme(k);
                Integer actuel = killsParArme.get(arme);
                killsParArme.put(arme, actuel == null ? 1 : actuel + 1);
            }
        }
    }

    // KAST : rounds où j'ai fait un Kill, une Assist, Survécu, ou été Tradé
    private static int compterKast(JSONArray killsJson, String moi, int nbRounds) throws JSONException {
        int total = 0;
        for (int r = 0; r < nbRounds; r++) {
            boolean kill = false, assist = false, mort = false, trade = false;
            long heureMort = 0;
            String monTueur = null;

            for (int i = 0; i < killsJson.length(); i++) {
                JSONObject k = killsJson.getJSONObject(i);
                if (k.getInt("round") != r) continue;

                if (moi.equals(puuid(k, "killer"))) kill = true;
                if (moi.equals(puuid(k, "victim"))) {
                    mort = true;
                    heureMort = k.getLong("time_in_round_in_ms");
                    monTueur = puuid(k, "killer");
                }
                JSONArray assistants = k.optJSONArray("assistants");
                if (assistants != null) {
                    for (int a = 0; a < assistants.length(); a++) {
                        if (moi.equals(assistants.getJSONObject(a).optString("puuid"))) {
                            assist = true;
                        }
                    }
                }
            }

            // Tradé : mon tueur meurt dans les 5 secondes après moi
            if (mort && monTueur != null) {
                for (int i = 0; i < killsJson.length(); i++) {
                    JSONObject k = killsJson.getJSONObject(i);
                    if (k.getInt("round") != r) continue;
                    long ecart = k.getLong("time_in_round_in_ms") - heureMort;
                    if (monTueur.equals(puuid(k, "victim")) && ecart >= 0 && ecart <= FENETRE_TRADE_MS) {
                        trade = true;
                    }
                }
            }

            if (kill || assist || !mort || trade) total++;
        }
        return total;
    }
}