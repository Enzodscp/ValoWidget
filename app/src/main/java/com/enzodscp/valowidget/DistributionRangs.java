package com.enzodscp.valowidget;

// Répartition des joueurs par rang, recopiée depuis tracker.gg (à mettre à jour à chaque act)
public final class DistributionRangs {

    public static final String SOURCE = "Source : tracker.gg · V26 A6";
    public static final int PREMIER_TIER = 3; // Iron 1

    // Part des joueurs (%) pour chaque rang, de Iron 1 (tier 3) à Radiant (tier 27)
    public static final double[] PARTS = {
            0.63, 1.5, 2.9,    // Iron 1, 2, 3
            5.0, 5.4, 4.4,     // Bronze
            6.9, 6.4, 5.8,     // Silver
            9.0, 7.4, 5.9,     // Gold
            8.4, 6.2, 4.5,     // Platinum
            6.0, 4.0, 2.7,     // Diamond
            3.1, 1.7, 0.88,    // Ascendant
            1.00, 0.15, 0.11,  // Immortal
            0.03               // Radiant
    };

    private DistributionRangs() {}

    // "Top X %" : part des joueurs à ce rang ou au-dessus
    public static double top(int tier) {
        double total = 0;
        for (int i = Math.max(0, tier - PREMIER_TIER); i < PARTS.length; i++) {
            total += PARTS[i];
        }
        return total;
    }
}