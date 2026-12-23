package com.enzodscp.valowidget;

import android.content.Context;
import android.content.SharedPreferences;
import android.graphics.Matrix;
import android.graphics.drawable.Drawable;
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
import com.bumptech.glide.request.target.CustomTarget;
import com.bumptech.glide.request.transition.Transition;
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

    // Réglages de l'agent en grand : à ajuster à l'oeil
    private static final float AGENT_ZOOM = 1.51f;
    private static final float AGENT_CENTRE_X = 0.69f;
    private static final float AGENT_HAUT = -0.13f;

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
        swipe.setOnRefreshListener(() -> executor.execute(() -> rafraichir(view, app)));

        // 1. Affichage immédiat avec les données du téléphone
        executor.execute(() -> afficherDepuisCache(view, app));

        // 2. Mise à jour réseau si la dernière est trop ancienne, ou si le MMR n'a pas encore été calculé
        SharedPreferences prefs = RangSauvegarde.prefs(app);
        long derniereMaj = prefs.getLong(RangSauvegarde.DERNIERE_MAJ, 0);
        if (System.currentTimeMillis() - derniereMaj > DELAI_RAFRAICHISSEMENT_MS
                || !prefs.contains(RangSauvegarde.MMR_GAIN)) {
            swipe.setRefreshing(true);
            executor.execute(() -> rafraichir(view, app));
        }

        Synchronisation.lancer(requireContext());
    }

    // ---------- Chargement ----------

    // Lit les données stockées sur le téléphone et les affiche (aucun appel à l'API)
    private void afficherDepuisCache(View view, Context app) {
        SharedPreferences prefs = RangSauvegarde.prefs(app);
        if (prefs.getInt(RangSauvegarde.TIER, 0) == 0) return; // tout premier lancement

        GameDao dao = ValoDatabase.get(app).gameDao();
        List<GameStats> games = dao.dernieres(10);
        String topAgentId = dao.topAgentId();
        StatsCalculateur calc = new StatsCalculateur(games);

        surEcran(() -> {
            afficherCompte(view, prefs, games);
            afficherStats(view, calc);
            afficherAgent(view, topAgentId);
            afficherRang(view, prefs);
            afficherMmr(view, prefs);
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

            StatsCalculateur.EstimationMmr estimation =
                    new StatsCalculateur(dao.dernieres(10)).estimationMmr(ValoApi.historique());
            RangSauvegarde.prefs(app).edit()
                    .putFloat(RangSauvegarde.MMR_GAIN, (float) estimation.gain)
                    .putFloat(RangSauvegarde.MMR_PERTE, (float) estimation.perte)
                    .putInt(RangSauvegarde.MMR_TIER_ADVERSE, estimation.tierAdverse)
                    .putLong(RangSauvegarde.DERNIERE_MAJ, System.currentTimeMillis())
                    .apply();

            ValoWidgetProvider.mettreAJour(app);
            afficherDepuisCache(view, app);
        } catch (Exception e) {
            Log.e("API", "Rafraîchissement impossible", e);
            surEcran(() -> Toast.makeText(requireContext(),
                    "Mise à jour impossible : dernières données connues", Toast.LENGTH_LONG).show());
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

    // ---------- Affichage ----------

    private void afficherCompte(View view, SharedPreferences prefs, List<GameStats> games) {
        texte(view, R.id.textPseudo, prefs.getString(RangSauvegarde.PSEUDO, ""));
        if (games.isEmpty()) return;
        GameStats derniere = games.get(0);
        texte(view, R.id.textNiveau, "Niveau " + derniere.niveauCompte);
        Glide.with(this).load(Images.carteLarge(derniere.carteId))
                .into((ImageView) view.findViewById(R.id.imgBanniere));
    }

    private void afficherStats(View view, StatsCalculateur calc) {
        remplirStat(view, R.id.statKd, R.drawable.ic_kd, "KD", fmt("%.2f", calc.kd()));
        remplirStat(view, R.id.statHs, R.drawable.ic_hs, "HS %", fmt("%.0f %%", calc.hsPourcent()));
        remplirStat(view, R.id.statWin, R.drawable.ic_win, "Win %", fmt("%.0f %%", calc.winPourcent()));
        remplirStat(view, R.id.statAcs, R.drawable.ic_acs, "ACS", fmt("%.0f", calc.acs()));
    }

    // Charge le portrait en grand, puis le place une fois l'image connue
    private void afficherAgent(View view, String agentId) {
        if (agentId == null) return;
        ImageView img = view.findViewById(R.id.imgTopAgent);
        Glide.with(this).load(Images.agentPortrait(agentId)).override(2048)
                .into(new CustomTarget<Drawable>() {
                    @Override
                    public void onResourceReady(@NonNull Drawable image,
                                                @Nullable Transition<? super Drawable> transition) {
                        img.setImageDrawable(image);
                        img.post(() -> placerAgent(img, image)); // post : attend que la vue ait une taille
                    }

                    @Override
                    public void onLoadCleared(@Nullable Drawable placeholder) {
                        img.setImageDrawable(null);
                    }
                });
    }

    private void placerAgent(ImageView img, Drawable image) {
        float echelle = img.getHeight() * AGENT_ZOOM / image.getIntrinsicHeight();
        float x = img.getWidth() * AGENT_CENTRE_X - image.getIntrinsicWidth() * echelle / 2f;
        float y = img.getHeight() * AGENT_HAUT;
        Matrix matrice = new Matrix();
        matrice.setScale(echelle, echelle);
        matrice.postTranslate(x, y);
        img.setImageMatrix(matrice);
    }

    private void afficherRang(View view, SharedPreferences prefs) {
        int rr = prefs.getInt(RangSauvegarde.RR, 0);
        int variation = prefs.getInt(RangSauvegarde.VARIATION, 0);

        Glide.with(this).load(Images.rang(prefs.getInt(RangSauvegarde.TIER, 0)))
                .into((ImageView) view.findViewById(R.id.imgRang));
        texte(view, R.id.textRang, prefs.getString(RangSauvegarde.NOM, ""));
        ((LinearProgressIndicator) view.findViewById(R.id.progressRR)).setProgress(rr);
        texte(view, R.id.textRR, rr + " / 100 RR");

        TextView textVariation = view.findViewById(R.id.textVariation);
        textVariation.setText(fmt("%+d", variation));
        textVariation.setTextColor(couleur(variation >= 0 ? R.color.valo_vert : R.color.valo_defaite));
    }

    private void afficherMmr(View view, SharedPreferences prefs) {
        float gain = prefs.getFloat(RangSauvegarde.MMR_GAIN, 0);
        float perte = prefs.getFloat(RangSauvegarde.MMR_PERTE, 0);
        boolean connu = gain > 0 || perte > 0;
        view.findViewById(R.id.blocMmr).setVisibility(connu ? View.VISIBLE : View.GONE);
        if (!connu) return;

        int tendance = StatsCalculateur.tendanceMmr(gain, perte);
        String libelle = tendance > 0 ? "MMR haut" : tendance < 0 ? "MMR bas" : "MMR équivalent";
        int teinte = couleur(tendance > 0 ? R.color.valo_vert
                : tendance < 0 ? R.color.valo_defaite : R.color.valo_jaune);

        texte(view, R.id.textPerte, fmt("-%.0f", perte));
        texte(view, R.id.textGain, fmt("+%.0f", gain));
        TextView textTendance = view.findViewById(R.id.textTendance);
        textTendance.setText(libelle);
        textTendance.setTextColor(teinte);
        ((BarreMmr) view.findViewById(R.id.barreMmr)).setValeurs(gain, perte, teinte);

        int tierAdverse = prefs.getInt(RangSauvegarde.MMR_TIER_ADVERSE, 0);
        if (tierAdverse >= 3) {
            ImageView img = view.findViewById(R.id.imgRangAdverse);
            img.setContentDescription("Rang moyen des adversaires : " + StatsCalculateur.nomTier(tierAdverse));
            Glide.with(this).load(Images.rang(tierAdverse)).into(img);
        }
    }

    // ---------- Petits utilitaires ----------

    private void remplirStat(View racine, int idStat, int icone, String label, String valeur) {
        View stat = racine.findViewById(idStat);
        ((ImageView) stat.findViewById(R.id.statIcone)).setImageResource(icone);
        texte(stat, R.id.statLabel, label);
        texte(stat, R.id.statValeur, valeur);
    }

    private static void texte(View racine, int id, String valeur) {
        ((TextView) racine.findViewById(id)).setText(valeur);
    }

    private int couleur(int idCouleur) {
        return ContextCompat.getColor(requireContext(), idCouleur);
    }

    private static String fmt(String format, Object... valeurs) {
        return String.format(Locale.FRANCE, format, valeurs);
    }
}
