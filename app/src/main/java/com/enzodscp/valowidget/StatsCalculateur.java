package com.enzodscp.valowidget;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.function.ToIntFunction;
import java.util.LinkedHashMap;
import java.util.function.Function;

// Les moyennes sur plusieurs games
public class StatsCalculateur {

    private final List<GameStats> games;

    public StatsCalculateur(List<GameStats> games) {
        this.games = games;
    }

    // Additionne un champ sur toutes les games, ex : somme(g -> g.kills)
    private int somme(ToIntFunction<GameStats> champ) {
        int total = 0;
        for (GameStats g : games) {
            total += champ.applyAsInt(g);
        }
        return total;
    }

    // Division qui ne plante pas si le diviseur vaut 0
    private static double diviser(double a, double b) {
        return b == 0 ? 0 : a / b;
    }

    // ---------- Totaux ----------
    public int nbGames()   { return games.size(); }
    public int victoires() { return somme(g -> g.victoire ? 1 : 0); }
    public int rounds()    { return somme(g -> g.rounds); }
    public int kills()     { return somme(g -> g.kills); }
    public int morts()     { return somme(g -> g.morts); }
    public int assists()   { return somme(g -> g.assists); }
    public int headshots() { return somme(g -> g.headshots); }
    public int bodyshots() { return somme(g -> g.bodyshots); }
    public int legshots()  { return somme(g -> g.legshots); }
    private int hitsTotal() { return headshots() + bodyshots() + legshots(); }

    // ---------- Moyennes ----------
    public double winPourcent()   { return diviser(100.0 * victoires(), nbGames()); }
    public double kd()            { return diviser(kills(), morts()); }
    public double kda()           { return diviser(kills() + assists(), morts()); }
    public double hsPourcent()    { return diviser(100.0 * headshots(), hitsTotal()); }
    public double bodyPourcent()  { return diviser(100.0 * bodyshots(), hitsTotal()); }
    public double legPourcent()   { return diviser(100.0 * legshots(), hitsTotal()); }
    public double acs()           { return diviser(somme(g -> g.score), rounds()); }
    public double scoreMoyen()    { return diviser(somme(g -> g.score), nbGames()); }
    public double killsParRound() { return diviser(kills(), rounds()); }
    public double kastPourcent()  { return diviser(100.0 * somme(g -> g.roundsKast), rounds()); }
    public double deltaDegatsParRound() {
        return diviser(somme(g -> g.degatsInfliges) - somme(g -> g.degatsRecus), rounds());
    }

    // Kills par arme sur toutes les games, triés du plus grand au plus petit
    public List<Map.Entry<String, Integer>> killsParArme() {
        Map<String, Integer> total = new HashMap<>();
        for (GameStats g : games) {
            for (Map.Entry<String, Integer> e : g.killsParArme.entrySet()) {
                total.merge(e.getKey(), e.getValue(), Integer::sum);
            }
        }
        List<Map.Entry<String, Integer>> liste = new ArrayList<>(total.entrySet());
        liste.sort((a, b) -> b.getValue() - a.getValue());
        return liste;
    }

    // ---------- Estimation du MMR caché ----------
    // Compare le gain moyen en victoire à la perte moyenne en défaite,
    // et regarde le rang moyen des adversaires.
    public String estimationMmr(JSONArray historique) throws JSONException {
        int gains = 0, nbGains = 0, pertes = 0, nbPertes = 0;
        int n = Math.min(historique.length(), 20);
        for (int i = 0; i < n; i++) {
            JSONObject h = historique.getJSONObject(i);
            if (h.optBoolean("is_placement_match", false)) continue;
            int variation = h.getInt("last_change");
            if (variation > 0) { gains += variation; nbGains++; }
            if (variation < 0) { pertes -= variation; nbPertes++; }
        }
        double gainMoyen = diviser(gains, nbGains);
        double perteMoyenne = diviser(pertes, nbPertes);

        double tierLobby = 0;
        for (GameStats g : games) tierLobby += g.tierMoyenAdversaires;
        tierLobby = diviser(tierLobby, nbGames());

        String tendance;
        if (gainMoyen - perteMoyenne >= 4) tendance = "au-dessus de ton rang";
        else if (perteMoyenne - gainMoyen >= 4) tendance = "en dessous de ton rang";
        else tendance = "proche de ton rang";

        return String.format(Locale.FRANCE,
                "MMR estimé : %s\nGain moyen +%.0f / perte moyenne -%.0f (%d games)\nAdversaires : %s en moyenne",
                tendance, gainMoyen, perteMoyenne, nbGains + nbPertes, nomTier(tierLobby));
    }

    // Convertit un id de rang (18) en nom (Diamond 1)
    public static String nomTier(double tier) {
        String[] rangs = {"Iron", "Bronze", "Silver", "Gold", "Platinum", "Diamond", "Ascendant", "Immortal"};
        int t = (int) Math.round(tier);
        if (t >= 27) return "Radiant";
        if (t < 3) return "Non classé";
        return rangs[(t - 3) / 3] + " " + ((t - 3) % 3 + 1);
    }
// ---------- Stats regroupées (par agent, par rôle, par map...) ----------

    public static class Groupe {
        public final String nom;
        public GameStats exemple; // une game du groupe (pour l'image de l'agent, par ex.)
        public int games, victoires, kills, morts, assists;

        Groupe(String nom) {
            this.nom = nom;
        }

        public double winPourcent() {
            return games == 0 ? 0 : 100.0 * victoires / games;
        }

        public double kda() {
            return morts == 0 ? kills + assists : (double) (kills + assists) / morts;
        }
    }

    // cle : la fonction qui dit dans quel groupe range une game, ex : g -> g.agent
    public List<Groupe> parGroupe(Function<GameStats, String> cle) {
        Map<String, Groupe> groupes = new LinkedHashMap<>();
        for (GameStats g : games) {
            String nom = cle.apply(g);
            Groupe groupe = groupes.get(nom);
            if (groupe == null) {
                groupe = new Groupe(nom);
                groupe.exemple = g;
                groupes.put(nom, groupe);
            }
            groupe.games++;
            if (g.victoire) groupe.victoires++;
            groupe.kills += g.kills;
            groupe.morts += g.morts;
            groupe.assists += g.assists;
        }
        List<Groupe> liste = new ArrayList<>(groupes.values());
        liste.sort((a, b) -> b.games - a.games); // le plus joué en premier
        return liste;
    }

    // HS % de chaque game, de la plus ancienne à la plus récente (pour la courbe)
    public List<Float> hsParGame() {
        List<Float> valeurs = new ArrayList<>();
        for (int i = games.size() - 1; i >= 0; i--) {
            valeurs.add((float) games.get(i).hsPourcent());
        }
        return valeurs;
    }
    // ---------- Résumé texte ----------
    public String resume() {
        StringBuilder s = new StringBuilder();
        s.append(String.format(Locale.FRANCE,
                "Sur %d games : %d V - %d D (%.0f%%)\n"
                        + "K/D/A : %d/%d/%d\n"
                        + "KD %.2f - KDA %.2f - K/round %.2f\n"
                        + "ACS %.0f - Score moyen %.0f\n"
                        + "Delta dégâts/round %+.0f - KAST %.0f%%\n"
                        + "Tête %.0f%% (%d) - Corps %.0f%% (%d) - Jambes %.0f%% (%d)\n"
                        + "Kills par arme :",
                nbGames(), victoires(), nbGames() - victoires(), winPourcent(),
                kills(), morts(), assists(),
                kd(), kda(), killsParRound(),
                acs(), scoreMoyen(),
                deltaDegatsParRound(), kastPourcent(),
                hsPourcent(), headshots(), bodyPourcent(), bodyshots(), legPourcent(), legshots()));
        for (Map.Entry<String, Integer> e : killsParArme()) {
            s.append("\n  ").append(e.getKey()).append(" : ").append(e.getValue());
        }
        return s.toString();
    }
}