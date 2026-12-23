package com.enzodscp.valowidget;

import android.os.Bundle;
import android.util.Log;
import android.view.View;
import android.widget.ImageView;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.core.content.ContextCompat;
import androidx.fragment.app.Fragment;

import com.bumptech.glide.Glide;
import com.google.android.material.progressindicator.LinearProgressIndicator;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public class AccueilFragment extends Fragment {

    private final ExecutorService executor = Executors.newSingleThreadExecutor();

    public AccueilFragment() {
        super(R.layout.fragment_accueil);
    }

    // Appelée quand le layout du fragment est prêt
    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        super.onViewCreated(view, savedInstanceState);
        executor.execute(() -> charger(view));
        Synchronisation.lancer(requireContext());
    }

    // En arrière-plan : appels à l'API et calculs
    private void charger(View view) {
        try {
            JSONObject mmr = ValoApi.mmr();
            RangSauvegarde.enregistrer(requireContext(), mmr);
            JSONArray matchs = ValoApi.matchs(10, 0);
            JSONArray historique = ValoApi.historique();

            JSONObject compte = mmr.getJSONObject("account");
            JSONObject current = mmr.getJSONObject("current");
            String puuid = compte.getString("puuid");

            String pseudo = compte.getString("name") + "#" + compte.getString("tag");
            int tier = current.getJSONObject("tier").getInt("id");
            String rang = current.getJSONObject("tier").getString("name");
            int rr = current.getInt("rr");
            int variation = current.getInt("last_change");

            // 1. On transforme les games reçues de l'API
            List<GameStats> nouvelles = new ArrayList<>();
            for (int i = 0; i < matchs.length(); i++) {
                nouvelles.add(GameStats.depuisJson(matchs.getJSONObject(i), puuid));
            }

// 2. On les enregistre (les doublons sont ignorés)
            GameDao dao = ValoDatabase.get(requireContext()).gameDao();
            dao.inserer(nouvelles);
            ValoWidgetProvider.mettreAJour(requireContext());

// 3. On relit les 10 dernières depuis la base
            List<GameStats> games = dao.dernieres(10);
            Log.d("API", "Games en base : " + dao.nombre());
            StatsCalculateur calc = new StatsCalculateur(games);
            String texteMmr = calc.estimationMmr(historique);

            // Retour sur le thread principal pour modifier l'écran
            if (!isAdded()) return;
            requireActivity().runOnUiThread(() -> {
                if (!isAdded()) return;
                afficherCompteEtRang(view, pseudo, games, tier, rang, rr, variation, texteMmr);
                afficherTuiles(view, calc);
                if (!games.isEmpty()) {
                    afficherDerniereGame(view, games.get(0));
                }
            });
        } catch (Exception e) {
            Log.e("API", "Erreur accueil", e);
            if (!isAdded()) return;
            requireActivity().runOnUiThread(() ->
                    Toast.makeText(requireContext(), "Erreur : " + e.getMessage(), Toast.LENGTH_LONG).show());
        }
    }

    private void afficherCompteEtRang(View view, String pseudo, List<GameStats> games,
                                      int tier, String rang, int rr, int variation, String texteMmr) {
        ((TextView) view.findViewById(R.id.textPseudo)).setText(pseudo);
        if (!games.isEmpty()) {
            GameStats derniere = games.get(0);
            ((TextView) view.findViewById(R.id.textNiveau)).setText("Niveau " + derniere.niveauCompte);
            Glide.with(this).load(Images.carteLarge(derniere.carteId))
                    .into((ImageView) view.findViewById(R.id.imgBanniere));
        }

        Glide.with(this).load(Images.rang(tier)).into((ImageView) view.findViewById(R.id.imgRang));
        ((TextView) view.findViewById(R.id.textRang)).setText(rang);

        LinearProgressIndicator progress = view.findViewById(R.id.progressRR);
        progress.setProgress(rr);
        ((TextView) view.findViewById(R.id.textRR)).setText(rr + " / 100 RR");

        TextView textVariation = view.findViewById(R.id.textVariation);
        textVariation.setText((variation >= 0 ? "+" : "") + variation);
        textVariation.setTextColor(couleur(variation >= 0 ? R.color.valo_vert : R.color.valo_defaite));

        ((TextView) view.findViewById(R.id.textMmr)).setText(texteMmr);
    }

    private void afficherTuiles(View view, StatsCalculateur calc) {
        remplirTuile(view, R.id.tuileKd, "KD", String.format(Locale.FRANCE, "%.2f", calc.kd()));
        remplirTuile(view, R.id.tuileHs, "HS %", String.format(Locale.FRANCE, "%.0f %%", calc.hsPourcent()));
        remplirTuile(view, R.id.tuileWin, "Win %", String.format(Locale.FRANCE, "%.0f %%", calc.winPourcent()));
        remplirTuile(view, R.id.tuileAcs, "ACS", String.format(Locale.FRANCE, "%.0f", calc.acs()));
    }

    private void afficherDerniereGame(View view, GameStats g) {
        Glide.with(this).load(Images.mapSplash(g.mapId)).into((ImageView) view.findViewById(R.id.imgMap));
        Glide.with(this).load(Images.agent(g.agentId)).into((ImageView) view.findViewById(R.id.imgAgent));

        ((TextView) view.findViewById(R.id.textMapAgent)).setText(g.map + " · " + g.agent);

        TextView textResultat = view.findViewById(R.id.textResultat);
        textResultat.setText((g.victoire ? "Victoire " : "Défaite ") + g.roundsGagnes + "-" + g.roundsPerdus);
        textResultat.setTextColor(couleur(g.victoire ? R.color.valo_vert : R.color.valo_defaite));

        ((TextView) view.findViewById(R.id.textLigneStats)).setText(String.format(Locale.FRANCE,
                "%d/%d/%d · ACS %.0f · HS %.0f%%", g.kills, g.morts, g.assists, g.acs(), g.hsPourcent()));
    }

    // Remplit une tuile incluse via <include> : on cherche la tuile, puis ses deux textes
    private void remplirTuile(View racine, int idTuile, String label, String valeur) {
        View tuile = racine.findViewById(idTuile);
        ((TextView) tuile.findViewById(R.id.tuileLabel)).setText(label);
        ((TextView) tuile.findViewById(R.id.tuileValeur)).setText(valeur);
    }

    private int couleur(int idCouleur) {
        return ContextCompat.getColor(requireContext(), idCouleur);
    }
}