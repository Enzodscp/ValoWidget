package com.enzodscp.valowidget;

import android.content.Context;
import android.graphics.Color;
import android.os.Bundle;
import android.util.Log;
import android.view.View;
import android.widget.AdapterView;
import android.widget.ArrayAdapter;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.Spinner;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.core.content.ContextCompat;
import androidx.fragment.app.Fragment;

import com.bumptech.glide.Glide;
import com.github.mikephil.charting.charts.BarChart;
import com.github.mikephil.charting.charts.LineChart;
import com.github.mikephil.charting.charts.PieChart;
import com.github.mikephil.charting.components.YAxis;
import com.github.mikephil.charting.data.BarData;
import com.github.mikephil.charting.data.BarDataSet;
import com.github.mikephil.charting.data.BarEntry;
import com.github.mikephil.charting.data.Entry;
import com.github.mikephil.charting.data.LineData;
import com.github.mikephil.charting.data.LineDataSet;
import com.github.mikephil.charting.data.PieData;
import com.github.mikephil.charting.data.PieDataSet;
import com.github.mikephil.charting.data.PieEntry;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public class StatsFragment extends Fragment {

    private final ExecutorService executor = Executors.newSingleThreadExecutor();

    public StatsFragment() {
        super(R.layout.fragment_stats);
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        super.onViewCreated(view, savedInstanceState);
        Context app = requireContext().getApplicationContext();

        // 1. On récupère la liste des acts pour remplir le menu déroulant
        executor.execute(() -> {
            List<String> codes = ValoDatabase.get(app).gameDao().saisons();
            if (!isAdded()) return;
            requireActivity().runOnUiThread(() -> {
                if (!isAdded()) return;
                preparerSelecteur(view, codes);
            });
        });
    }

    // ---------- Sélecteur d'act ----------

    private void preparerSelecteur(View view, List<String> codes) {
        List<String> libelles = new ArrayList<>();
        List<String> valeurs = new ArrayList<>();
        libelles.add("Tous les acts");
        valeurs.add(null); // null = pas de filtre
        for (String code : codes) {
            if (code == null || code.isEmpty()) continue;
            libelles.add(nomSaison(code));
            valeurs.add(code);
        }

        Spinner spinner = view.findViewById(R.id.spinnerSaison);
        ArrayAdapter<String> adapter = new ArrayAdapter<>(requireContext(),
                android.R.layout.simple_spinner_item, libelles);
        adapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);
        spinner.setAdapter(adapter);

        // Appelé au démarrage (position 0) puis à chaque choix
        spinner.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener() {
            @Override
            public void onItemSelected(AdapterView<?> parent, View v, int position, long id) {
                charger(view, valeurs.get(position));
            }

            @Override
            public void onNothingSelected(AdapterView<?> parent) {
            }
        });
    }

    // "e11a6" -> "E11 · A6"
    // "e11a6" -> "V26 : A6" (depuis 2025, les épisodes sont nommés par année : épisode 10 = V25)
    private static String nomSaison(String code) {
        String c = code.toLowerCase(Locale.ROOT);
        int a = c.indexOf('a');
        if (!c.startsWith("e") || a < 2) return code.toUpperCase(Locale.ROOT);
        try {
            int episode = Integer.parseInt(c.substring(1, a));
            String acte = c.substring(a + 1);
            if (episode >= 10) {
                return "V" + (episode + 15) + " : A" + acte;
            }
            return "E" + episode + " : A" + acte;
        } catch (NumberFormatException e) {
            return code.toUpperCase(Locale.ROOT);
        }
    }

    // ---------- Chargement en arrière-plan ----------

    private void charger(View view, String saison) {
        Context app = requireContext().getApplicationContext();
        executor.execute(() -> {
            try {
                GameDao dao = ValoDatabase.get(app).gameDao();
                List<GameStats> games = dao.parSaison(saison);
                List<GameStats> derniere = dao.dernieres(1);
                int tierActuel = derniere.isEmpty() ? 0 : derniere.get(0).tier;

                Map<String, String> roles = Roles.get(app);
                StatsCalculateur calc = new StatsCalculateur(games);
                List<StatsCalculateur.Groupe> parAgent = calc.parGroupe(g -> g.agent);
                List<StatsCalculateur.Groupe> parRole = calc.parGroupe(g -> Roles.role(roles, g.agentId));

                if (!isAdded()) return;
                requireActivity().runOnUiThread(() -> {
                    if (!isAdded()) return;
                    afficher(view, games, calc, parAgent, parRole, tierActuel);
                });
            } catch (Exception e) {
                Log.e("STATS", "Erreur", e);
                if (!isAdded()) return;
                requireActivity().runOnUiThread(() ->
                        Toast.makeText(requireContext(), "Erreur : " + e.getMessage(), Toast.LENGTH_LONG).show());
            }
        });
    }

    // ---------- Affichage ----------

    private void afficher(View view, List<GameStats> games, StatsCalculateur calc,
                          List<StatsCalculateur.Groupe> parAgent,
                          List<StatsCalculateur.Groupe> parRole, int tierActuel) {
        ((TextView) view.findViewById(R.id.textNbGames)).setText(games.size() + " games");
        if (games.isEmpty()) return;

        // Top agent
        StatsCalculateur.Groupe top = parAgent.get(0);
        Glide.with(this).load(Images.agent(top.exemple.agentId))
                .into((ImageView) view.findViewById(R.id.imgTopAgent));
        ((TextView) view.findViewById(R.id.textTopAgent)).setText(top.nom);
        ((TextView) view.findViewById(R.id.textTopAgentStats)).setText(
                fmt("%d games · WR %.1f %% · KDA %.2f", top.games, top.winPourcent(), top.kda()));

        // Rôles : camembert + liste
        remplirCamembert(view.findViewById(R.id.pieRoles), parRole);
        LinearLayout listeRoles = view.findViewById(R.id.listeRoles);
        listeRoles.removeAllViews();
        for (StatsCalculateur.Groupe r : parRole) {
            ajouterLigne(listeRoles, r.nom,
                    r.victoires + " V · " + (r.games - r.victoires) + " D",
                    fmt("WR %.1f %%", r.winPourcent()),
                    fmt("KDA %.2f", r.kda()),
                    couleur(r.winPourcent() >= 50 ? R.color.valo_vert : R.color.valo_defaite));
        }

        // Précision : tête / corps / jambes + courbe
        LinearLayout precision = view.findViewById(R.id.listePrecision);
        precision.removeAllViews();
        ajouterLigne(precision, "Tête", null, fmt("%.1f %%", calc.hsPourcent()),
                calc.headshots() + " hits", couleur(R.color.valo_turquoise));
        ajouterLigne(precision, "Corps", null, fmt("%.1f %%", calc.bodyPourcent()),
                calc.bodyshots() + " hits", couleur(R.color.valo_texte));
        ajouterLigne(precision, "Jambes", null, fmt("%.1f %%", calc.legPourcent()),
                calc.legshots() + " hits", couleur(R.color.valo_texte));
        remplirCourbe(view.findViewById(R.id.courbeHs), calc.hsParGame());

        // Top 3 armes
        LinearLayout listeArmes = view.findViewById(R.id.listeArmes);
        listeArmes.removeAllViews();
        List<Map.Entry<String, Integer>> armes = calc.killsParArme();
        for (int i = 0; i < Math.min(3, armes.size()); i++) {
            Map.Entry<String, Integer> arme = armes.get(i);
            ajouterLigne(listeArmes, (i + 1) + ". " + arme.getKey(), null,
                    arme.getValue() + " kills",
                    fmt("%.1f %% des kills", 100.0 * arme.getValue() / Math.max(1, calc.kills())),
                    couleur(R.color.valo_texte));
        }

        // Distribution des rangs (sur ton rang actuel, quel que soit l'act choisi)
        String texteRang = tierActuel >= DistributionRangs.PREMIER_TIER
                ? StatsCalculateur.nomTier(tierActuel) + fmt(" · Top %.1f %%", DistributionRangs.top(tierActuel))
                : "Non classé";
        ((TextView) view.findViewById(R.id.textTopRang)).setText(texteRang);
        ((TextView) view.findViewById(R.id.textSourceRangs)).setText(DistributionRangs.SOURCE);
        remplirDistribution(view.findViewById(R.id.barresRangs), tierActuel);

        // Grille de stats
        remplirTuile(view, R.id.tuileKd, "KD", fmt("%.2f", calc.kd()));
        remplirTuile(view, R.id.tuileKda, "KDA", fmt("%.2f", calc.kda()));
        remplirTuile(view, R.id.tuileAcs, "ACS", fmt("%.0f", calc.acs()));
        remplirTuile(view, R.id.tuileScore, "Score moyen", fmt("%.0f", calc.scoreMoyen()));
        remplirTuile(view, R.id.tuileKast, "KAST", fmt("%.0f %%", calc.kastPourcent()));
        remplirTuile(view, R.id.tuileDelta, "Δ dégâts / round", fmt("%+.0f", calc.deltaDegatsParRound()));
        remplirTuile(view, R.id.tuileKRound, "Kills / round", fmt("%.2f", calc.killsParRound()));
        remplirTuile(view, R.id.tuileWin, "Win %", fmt("%.1f %%", calc.winPourcent()));
    }

    // ---------- Graphiques ----------

    private void remplirCamembert(PieChart pie, List<StatsCalculateur.Groupe> roles) {
        List<PieEntry> parts = new ArrayList<>();
        List<Integer> couleurs = new ArrayList<>();
        for (StatsCalculateur.Groupe r : roles) {
            parts.add(new PieEntry(r.games, r.nom));
            couleurs.add(couleurRole(r.nom));
        }
        PieDataSet set = new PieDataSet(parts, "");
        set.setColors(couleurs);
        set.setSliceSpace(2f);
        set.setDrawValues(false); // les chiffres sont dans la liste en dessous

        pie.setData(new PieData(set));
        pie.setDrawEntryLabels(false);
        pie.setHoleColor(Color.TRANSPARENT);
        pie.setHoleRadius(60f);
        pie.setTransparentCircleRadius(0f);
        pie.setCenterText(roles.get(0).nom);
        pie.setCenterTextColor(couleur(R.color.valo_texte));
        pie.setCenterTextSize(16f);
        pie.getDescription().setEnabled(false);
        pie.getLegend().setTextColor(couleur(R.color.valo_texte));
        pie.invalidate(); // redessine le graphique
    }

    private int couleurRole(String role) {
        switch (role) {
            case "Duelliste":  return couleur(R.color.role_duellist);
            case "Sentinelle": return couleur(R.color.role_sentinel);
            case "Initiateur": return couleur(R.color.role_initiateur);
            case "Contrôleur": return couleur(R.color.role_controleur);
            default:           return couleur(R.color.valo_texte);
        }
    }

    private void remplirCourbe(LineChart courbe, List<Float> valeurs) {
        List<Entry> points = new ArrayList<>();
        for (int i = 0; i < valeurs.size(); i++) {
            points.add(new Entry(i, valeurs.get(i)));
        }
        LineDataSet set = new LineDataSet(points, "HS %");
        set.setColor(couleur(R.color.valo_rouge));
        set.setLineWidth(1.2f);
        set.setDrawCircles(false);
        set.setDrawValues(false);
        set.setDrawFilled(true);
        set.setFillColor(couleur(R.color.valo_rouge));
        set.setFillAlpha(50);

        courbe.setData(new LineData(set));
        courbe.getDescription().setEnabled(false);
        courbe.getLegend().setEnabled(false);
        courbe.getXAxis().setEnabled(false);
        courbe.getAxisRight().setEnabled(false);
        YAxis axe = courbe.getAxisLeft();
        axe.setTextColor(couleur(R.color.valo_gris));
        axe.setGridColor(0x22FFFFFF);
        axe.setAxisMinimum(0f);
        courbe.invalidate();
    }

    private void remplirDistribution(BarChart barres, int monTier) {
        // Une couleur par division : Iron, Bronze, Silver, Gold, Platinum, Diamond, Ascendant, Immortal, Radiant
        int[] couleursDivisions = {0xFF4F514F, 0xFFA5855D, 0xFFC4C9CC, 0xFFEBC93F,
                0xFF3FB6B9, 0xFFB489C4, 0xFF2CA66B, 0xFFBD3944, 0xFFFFF4B8};

        List<BarEntry> entrees = new ArrayList<>();
        List<Integer> couleurs = new ArrayList<>();
        for (int i = 0; i < DistributionRangs.PARTS.length; i++) {
            entrees.add(new BarEntry(i, (float) DistributionRangs.PARTS[i]));
            int c = couleursDivisions[Math.min(i / 3, couleursDivisions.length - 1)];
            boolean monRang = (i + DistributionRangs.PREMIER_TIER) == monTier;
            // Ton rang en couleur pleine, les autres en transparence
            couleurs.add(monRang ? c : (c & 0x00FFFFFF) | 0x55000000);
        }
        BarDataSet set = new BarDataSet(entrees, "");
        set.setColors(couleurs);
        set.setDrawValues(false);
        BarData data = new BarData(set);
        data.setBarWidth(0.8f);

        barres.setData(data);
        barres.getDescription().setEnabled(false);
        barres.getLegend().setEnabled(false);
        barres.getXAxis().setEnabled(false);
        barres.getAxisLeft().setEnabled(false);
        barres.getAxisRight().setEnabled(false);
        barres.setTouchEnabled(false);
        barres.setFitBars(true);
        barres.invalidate();
    }

    // ---------- Petits utilitaires ----------

    private void ajouterLigne(LinearLayout parent, String titre, String sousTitre,
                              String valeur, String valeur2, int couleurValeur) {
        View ligne = getLayoutInflater().inflate(R.layout.item_ligne, parent, false);
        ((TextView) ligne.findViewById(R.id.ligneTitre)).setText(titre);
        TextView textSousTitre = ligne.findViewById(R.id.ligneSousTitre);
        if (sousTitre == null) {
            textSousTitre.setVisibility(View.GONE);
        } else {
            textSousTitre.setText(sousTitre);
        }
        TextView textValeur = ligne.findViewById(R.id.ligneValeur);
        textValeur.setText(valeur);
        textValeur.setTextColor(couleurValeur);
        ((TextView) ligne.findViewById(R.id.ligneValeur2)).setText(valeur2);
        parent.addView(ligne);
    }

    private void remplirTuile(View racine, int idTuile, String label, String valeur) {
        View tuile = racine.findViewById(idTuile);
        ((TextView) tuile.findViewById(R.id.tuileLabel)).setText(label);
        ((TextView) tuile.findViewById(R.id.tuileValeur)).setText(valeur);
    }

    private int couleur(int idCouleur) {
        return ContextCompat.getColor(requireContext(), idCouleur);
    }

    private static String fmt(String format, Object... valeurs) {
        return String.format(Locale.FRANCE, format, valeurs);
    }
}