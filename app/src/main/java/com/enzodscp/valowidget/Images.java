package com.enzodscp.valowidget;

// Construit les adresses des images hébergées par valorant-api.com
public final class Images {

    private static final String BASE = "https://media.valorant-api.com";
    // Jeu d'icônes de rang (celui des exemples de valorant-api)
    private static final String SET_RANGS = "03621f52-342b-cf4e-4f86-9350a49c6d04";

    private Images() {}

    public static String rang(int tier) {
        return BASE + "/competitivetiers/" + SET_RANGS + "/" + tier + "/largeicon.png";
    }

    public static String mapSplash(String mapId) {
        return BASE + "/maps/" + mapId + "/splash.png";
    }

    public static String agent(String agentId) {
        return BASE + "/agents/" + agentId + "/displayicon.png";
    }

    public static String carteLarge(String cardId) {
        return BASE + "/playercards/" + cardId + "/wideart.png";
    }
    public static String agentPortrait(String agentId) {
        return BASE + "/agents/" + agentId + "/fullportrait.png";
    }
}