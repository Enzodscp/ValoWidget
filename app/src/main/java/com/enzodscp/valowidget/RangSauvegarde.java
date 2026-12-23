package com.enzodscp.valowidget;

import android.content.Context;
import android.content.SharedPreferences;

import org.json.JSONException;
import org.json.JSONObject;

// Garde le dernier rang connu, pour que le widget puisse l'afficher sans appeler l'API
public final class RangSauvegarde {

    private static final String PREFS = "valo_prefs";
    public static final String TIER = "rang_tier";
    public static final String NOM = "rang_nom";
    public static final String RR = "rang_rr";
    public static final String VARIATION = "rang_variation";
    public static final String PSEUDO = "rang_pseudo";
    public static final String MMR_GAIN = "mmr_gain";
    public static final String MMR_PERTE = "mmr_perte";
    public static final String MMR_TIER_ADVERSE = "mmr_tier_adverse";
    public static final String DERNIERE_MAJ = "accueil_derniere_maj";

    private RangSauvegarde() {}

    public static SharedPreferences prefs(Context context) {
        return context.getApplicationContext().getSharedPreferences(PREFS, Context.MODE_PRIVATE);
    }

    // mmr = l'objet "data" renvoyé par ValoApi.mmr()
    public static void enregistrer(Context context, JSONObject mmr) throws JSONException {
        JSONObject compte = mmr.getJSONObject("account");
        JSONObject current = mmr.getJSONObject("current");
        prefs(context).edit()
                .putString(PSEUDO, compte.getString("name") + "#" + compte.getString("tag"))
                .putInt(TIER, current.getJSONObject("tier").getInt("id"))
                .putString(NOM, current.getJSONObject("tier").getString("name"))
                .putInt(RR, current.getInt("rr"))
                .putInt(VARIATION, current.getInt("last_change"))
                .apply();
    }
}