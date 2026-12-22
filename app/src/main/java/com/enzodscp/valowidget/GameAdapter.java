package com.enzodscp.valowidget;

import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageView;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.core.content.ContextCompat;
import androidx.recyclerview.widget.RecyclerView;

import com.bumptech.glide.Glide;

import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Locale;

// Fait le lien entre la liste des games et les lignes du RecyclerView
public class GameAdapter extends RecyclerView.Adapter<GameAdapter.GameViewHolder> {

    private static final DateTimeFormatter FORMAT_DATE =
            DateTimeFormatter.ofPattern("dd/MM/yy · HH:mm", Locale.FRANCE);

    private final List<GameStats> games;

    public GameAdapter(List<GameStats> games) {
        this.games = games;
    }

    // Garde les références vers les éléments d'une ligne
    static class GameViewHolder extends RecyclerView.ViewHolder {
        final ImageView imgMap, imgAgent, imgRangGame;
        final View bandeResultat;
        final TextView textMapAgent, textLigneStats, textScore, textDate;

        GameViewHolder(View v) {
            super(v);
            imgMap = v.findViewById(R.id.imgMap);
            imgAgent = v.findViewById(R.id.imgAgent);
            imgRangGame = v.findViewById(R.id.imgRangGame);
            bandeResultat = v.findViewById(R.id.bandeResultat);
            textMapAgent = v.findViewById(R.id.textMapAgent);
            textLigneStats = v.findViewById(R.id.textLigneStats);
            textScore = v.findViewById(R.id.textScore);
            textDate = v.findViewById(R.id.textDate);
        }
    }

    // Appelée seulement quand il faut créer une nouvelle ligne (une dizaine de fois)
    @NonNull
    @Override
    public GameViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        View v = LayoutInflater.from(parent.getContext()).inflate(R.layout.item_game, parent, false);
        return new GameViewHolder(v);
    }

    // Appelée à chaque fois qu'une ligne doit afficher une game (création ou recyclage)
    @Override
    public void onBindViewHolder(@NonNull GameViewHolder h, int position) {
        GameStats g = games.get(position);
        int couleur = ContextCompat.getColor(h.itemView.getContext(),
                g.victoire ? R.color.valo_vert : R.color.valo_defaite);

        Glide.with(h.itemView).load(Images.mapSplash(g.mapId)).into(h.imgMap);
        Glide.with(h.itemView).load(Images.agent(g.agentId)).into(h.imgAgent);
        // Rang au moment de la game (tier < 3 = non classé, en placement)
        if (g.tier >= 3) {
            h.imgRangGame.setVisibility(View.VISIBLE);
            h.imgRangGame.setContentDescription(g.tierNom);
            Glide.with(h.itemView).load(Images.rang(g.tier)).into(h.imgRangGame);
        } else {
            h.imgRangGame.setVisibility(View.INVISIBLE);
        }

        h.bandeResultat.setBackgroundColor(couleur);
        h.textMapAgent.setText(g.map + " · " + g.agent);
        h.textLigneStats.setText(String.format(Locale.FRANCE, "%d/%d/%d · ACS %.0f · HS %.0f%%",
                g.kills, g.morts, g.assists, g.acs(), g.hsPourcent()));
        h.textScore.setText(g.roundsGagnes + " - " + g.roundsPerdus);
        h.textScore.setTextColor(couleur);
        h.textDate.setText(formaterDate(g.date));
    }

    @Override
    public int getItemCount() {
        return games.size();
    }

    // "2026-12-17T23:23:51.448Z" -> "18/12/26 · 00:23" (à l'heure de ton téléphone)
    private static String formaterDate(String iso) {
        try {
            return Instant.parse(iso).atZone(ZoneId.systemDefault()).format(FORMAT_DATE);
        } catch (Exception e) {
            return "";
        }
    }
}