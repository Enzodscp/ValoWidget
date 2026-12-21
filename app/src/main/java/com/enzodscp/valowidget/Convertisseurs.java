package com.enzodscp.valowidget;

import androidx.room.TypeConverter;

import org.json.JSONException;
import org.json.JSONObject;

import java.util.HashMap;
import java.util.Iterator;
import java.util.Map;

// Convertit les types que SQLite ne connaît pas
public class Convertisseurs {

    // Map -> texte JSON, pour l'enregistrer
    @TypeConverter
    public static String depuisMap(Map<String, Integer> map) {
        return map == null ? "{}" : new JSONObject(map).toString();
    }

    // Texte JSON -> Map, pour le relire
    @TypeConverter
    public static Map<String, Integer> versMap(String json) {
        Map<String, Integer> map = new HashMap<>();
        if (json == null) return map;
        try {
            JSONObject objet = new JSONObject(json);
            Iterator<String> cles = objet.keys();
            while (cles.hasNext()) {
                String cle = cles.next();
                map.put(cle, objet.getInt(cle));
            }
        } catch (JSONException e) {
            // JSON illisible : on renvoie une map vide
        }
        return map;
    }
}