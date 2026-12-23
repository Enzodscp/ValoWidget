package com.enzodscp.valowidget;

import android.content.Context;
import android.content.SharedPreferences;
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
import androidx.swiperefreshlayout.widget.SwipeRefreshLayout;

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

    // Pas plus d'une mise à jour réseau automatique toutes les 5 minutes
    private static final long DELAI_RAFRAICHISSEMENT_MS = 5 * 60 * 1000;

    private final ExecutorService executor = Executors.newSingleThreadExecutor();

    public AccueilFragment() {
        super(R.layout.fragment_accueil);
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        super.onViewCreated(view, savedInstanceState);
        Context app = requireContext().getApplicationContext();

        SwipeRefreshLayout swipe = view.findViewById(R.id.swipeAccueil);
        swipe.setColorSchemeColors(couleur(R.color.valo_rouge));
        swipe.setProgressBackgroundColorSchemeColor(couleur(R.color.valo_carte));
        // Tirer vers le bas = forcer une mise à jour
        swipe.setOnRefreshListener(() -> executor.execute(() -> rafraichir(view, app)));

        // 1. Affichage immédiat avec les données du téléphone
        executor.execute(() -> afficherDepuisCache(view, app));

        // 2. Mise à jour réseau si la dernière date de plus de 5 minutes
        long derniereMaj = RangSauvegarde.prefs(app).getLong(RangSauvegarde.DERNIERE_MAJ, 0);
        if (System.currentTimeMillis() - derniereMaj > DELAI_RAFRAICHISSEMENT_MS) {
            swipe.setRefreshing(true);
            executor.execute(() -> rafraichir(view, app));
        }

        Synchronisation.lancer(requireContext());
    }

    // ---------- Chargement ----------

    // Lit les données stockées sur le téléphone et les affiche (aucun appel réseau)
    private void afficherDepuisCache(View view, Context app) {
        SharedPreferences prefs = RangSauvegarde.prefs(app);
        int tier = prefs.getInt(RangSauvegarde.TIER, 0);
        if (tier == 0) return; // rien en mémoire : tout premier lancement

        String pseudo = prefs.getString(RangSauvegarde.PSEUDO, "");
        String rang = prefs.getString(RangSauvegarde.NOM, "");
        int rr = prefs.getInt(RangSauvegarde.RR, 0);
        int variation = prefs.getInt(RangSauvegarde.VARIATION, 0);
        String texteMmr = prefs.getString(RangSauvegarde.MMR_TEXTE, "");

        List<GameStats> games = ValoDatabase.get(app).gameDao().dernieres(10);
        StatsCalculateur calc = new StatsCalculateur(games);

        surEcran(() -> {
            afficherCompteEtRang(view, pseudo, games, tier, rang, rr, variation, texteMmr);
            afficherTuiles(view, calc);
            if (!games.isEmpty()) {
                afficherDerniereGame(view, games.get(0));
            }
        });
    }

    // Interroge l'API, met à jour la base et les préférences, puis réaffiche
    private void rafraichir(View view, Context app) {
        try {
            JSONObject mmr = ValoApi.mmr();
            RangSauvegarde.enregistrer(app, mmr);
            String puuid = mmr.getJSONObject("account").getString("puuid");

            JSONArray matchs = ValoApi.matchs(10, 0);
            List<GameStats> nouvelles = new ArrayList<>();
            for (int i = 0; i < matchs.length(); i++) {
                nouvelles.add(GameStats.depuisJson(matchs.getJSONObject(i), puuid));
            }
            GameDao dao = ValoDatabase.get(app).gameDao();
            dao.inserer(nouvelles);

            String texteMmr = new StatsCalculateur(dao.dernieres(10)).estimationMmr(ValoApi.historique());
            RangSauvegarde.prefs(app).edit()
                    .putString(RangSauvegarde.MMR_TEXTE, texteMmr)
                    .putLong(RangSauvegarde.DERNIERE_MAJ, System.currentTimeMillis())
                    .apply();

            ValoWidgetProvider.mettreAJour(app);
            afficherDepuisCache(view, app);
        } catch (Exception e) {
            Log.e("API", "Rafraîchissement impossible", e);
            surEcran(() -> Toast.makeText(requireContext(),
                    "Hors ligne : affichage des dernières données connues", Toast.LENGTH_LONG).show());
        } finally {
            surEcran(() -> ((SwipeRefreshLayout) view.findViewById(R.id.swipeAccueil)).setRefreshing(false));
        }
    }

    // Exécute une action sur le thread principal, si le fragment est toujours affiché
    private void surEcran(Runnable action) {
        if (!isAdded()) return;
        requireActivity().runOnUiThread(() -> {
            if (isAdded()) action.run();
        });
    }

    // ---------- Affichage (inchangé) ----------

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

    private void remplirTuile(View racine, int idTuile, String label, String valeur) {
        View tuile = racine.findViewById(idTuile);
        ((TextView) tuile.findViewById(R.id.tuileLabel)).setText(label);
        ((TextView) tuile.findViewById(R.id.tuileValeur)).setText(valeur);
    }

    private int couleur(int idCouleur) {
        return ContextCompat.getColor(requireContext(), idCouleur);
    }
}