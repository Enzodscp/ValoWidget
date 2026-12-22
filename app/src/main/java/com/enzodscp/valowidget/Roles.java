package com.enzodscp.valowidget;

import android.content.Context;
import android.content.SharedPreferences;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.HashMap;
import java.util.Iterator;
import java.util.Map;

// Associe chaque agent (par son id) à son rôle : Duelliste, Sentinelle...
public final class Roles {

    private static final String URL_AGENTS =
            "https://valorant-api.com/v1/agents?isPlayableCharacter=true&language=fr-FR";
    private static final String PREFS = "valo_prefs";
    private static final String CLE_CACHE = "roles_agents";

    private static Map<String, String> roles;

    private Roles() {}

    // À appeler hors du thread principal : peut faire une requête réseau la première fois
    public static synchronized Map<String, String> get(Context context) throws Exception {
        if (roles != null) return roles;

        SharedPreferences prefs = context.getApplicationContext()
                .getSharedPreferences(PREFS, Context.MODE_PRIVATE);
        String cache = prefs.getString(CLE_CACHE, null);

        if (cache == null) {
            JSONArray agents = new JSONObject(ValoApi.telechargerPublic(URL_AGENTS)).getJSONArray("data");
            JSONObject correspondance = new JSONObject();
            for (int i = 0; i < agents.length(); i++) {
                JSONObject agent = agents.getJSONObject(i);
                JSONObject role = agent.optJSONObject("role");
                if (role != null) {
                    correspondance.put(agent.getString("uuid").toLowerCase(), role.getString("displayName"));
                }
            }
            cache = correspondance.toString();
            prefs.edit().putString(CLE_CACHE, cache).apply();
        }

        Map<String, String> map = new HashMap<>();
        JSONObject json = new JSONObject(cache);
        Iterator<String> cles = json.keys();
        while (cles.hasNext()) {
            String cle = cles.next();
            map.put(cle, json.getString(cle));
        }
        roles = map;
        return roles;
    }

    public static String role(Map<String, String> roles, String agentId) {
        if (agentId == null) return "Autre";
        String role = roles.get(agentId.toLowerCase());
        return role != null ? role : "Autre";
    }
}