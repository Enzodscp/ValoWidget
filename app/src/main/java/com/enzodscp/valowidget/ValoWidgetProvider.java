package com.enzodscp.valowidget;

import android.app.PendingIntent;
import android.appwidget.AppWidgetManager;
import android.appwidget.AppWidgetProvider;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.graphics.Bitmap;
import android.util.Log;
import android.widget.RemoteViews;

import androidx.core.content.ContextCompat;

import com.bumptech.glide.Glide;

import java.util.List;
import java.util.Locale;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public class ValoWidgetProvider extends AppWidgetProvider {

    private static final ExecutorService executor = Executors.newSingleThreadExecutor();

    // Appelée par Android quand le widget est ajouté ou doit être redessiné
    @Override
    public void onUpdate(Context context, AppWidgetManager manager, int[] ids) {
        // goAsync : on demande au système un délai pour finir le travail en arrière-plan
        PendingResult resultat = goAsync();
        Context app = context.getApplicationContext();
        executor.execute(() -> {
            try {
                manager.updateAppWidget(ids, construireVues(app));
            } catch (Exception e) {
                Log.e("WIDGET", "Erreur de mise à jour", e);
            } finally {
                resultat.finish();
            }
        });
    }

    // À appeler depuis l'appli ou la synchro pour rafraîchir tous les widgets placés
    public static void mettreAJour(Context context) {
        Context app = context.getApplicationContext();
        AppWidgetManager manager = AppWidgetManager.getInstance(app);
        int[] ids = manager.getAppWidgetIds(new ComponentName(app, ValoWidgetProvider.class));
        if (ids.length == 0) return; // aucun widget sur l'écran d'accueil
        executor.execute(() -> {
            try {
                manager.updateAppWidget(ids, construireVues(app));
            } catch (Exception e) {
                Log.e("WIDGET", "Erreur de mise à jour", e);
            }
        });
    }

    // Prépare le contenu du widget (jamais sur le thread principal)
    private static RemoteViews construireVues(Context app) {
        RemoteViews vues = new RemoteViews(app.getPackageName(), R.layout.widget_valo);

        // Rang : depuis les préférences
        SharedPreferences prefs = RangSauvegarde.prefs(app);
        int tier = prefs.getInt(RangSauvegarde.TIER, 0);
        if (tier > 0) {
            int rr = prefs.getInt(RangSauvegarde.RR, 0);
            int variation = prefs.getInt(RangSauvegarde.VARIATION, 0);
            vues.setTextViewText(R.id.widgetRang, prefs.getString(RangSauvegarde.NOM, ""));
            vues.setProgressBar(R.id.widgetProgress, 100, rr, false);
            vues.setTextViewText(R.id.widgetRR, rr + " / 100 RR");
            vues.setTextViewText(R.id.widgetVariation, (variation >= 0 ? "+" : "") + variation);
            vues.setTextColor(R.id.widgetVariation, ContextCompat.getColor(app,
                    variation >= 0 ? R.color.valo_vert : R.color.valo_defaite));

            // Icône du rang : Glide la télécharge (ou la prend en cache) sous forme de Bitmap
            try {
                Bitmap icone = Glide.with(app).asBitmap().load(Images.rang(tier)).submit(128, 128).get();
                vues.setImageViewBitmap(R.id.widgetImgRang, icone);
            } catch (Exception e) {
                Log.w("WIDGET", "Icône de rang indisponible : " + e.getMessage());
            }
        }

        // Dernière game : depuis la base
        List<GameStats> derniere = ValoDatabase.get(app).gameDao().dernieres(1);
        if (!derniere.isEmpty()) {
            GameStats g = derniere.get(0);
            vues.setTextViewText(R.id.widgetDerniereGame, String.format(Locale.FRANCE,
                    "%s · %s · %s %d-%d · %d/%d/%d",
                    g.map, g.agent, g.victoire ? "V" : "D",
                    g.roundsGagnes, g.roundsPerdus, g.kills, g.morts, g.assists));
        }

        // Un tap sur le widget ouvre l'appli
        Intent intent = new Intent(app, MainActivity.class);
        PendingIntent ouvrir = PendingIntent.getActivity(app, 0, intent,
                PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT);
        vues.setOnClickPendingIntent(R.id.widgetRacine, ouvrir);

        return vues;
    }
    @Override
    public void onEnabled(Context context) {
        Synchronisation.planifier(context);
    }
}