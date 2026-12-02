package community.game.support;

import java.util.Objects;

public final class BoardGameBotProfile {
    private static final String[] NAMES = {
            "AI Hank", "AI Mina", "AI Rook", "AI Sia", "AI Kian", "AI Noel",
            "AI Juno", "AI Vera", "AI Theo", "AI Lina", "AI Pax", "AI Sol"
    };

    private static final String[] ARCHETYPES = {
            "Tempo Gambler",
            "Planner",
            "Opportunist",
            "Disruptor",
            "Sprinter",
            "Balancer"
    };

    private static final String[] STYLE_SUMMARIES = {
            "pushes tempo and accepts short-term risk",
            "waits for stable value and avoids avoidable losses",
            "chases swing turns when the table leaves openings",
            "pressures leaders and blocks obvious routes",
            "spends early to force the table to react",
            "keeps flexible options and follows efficient lines"
    };

    private static final double[][] DEFAULT_TRAITS = {
            {0.72, 0.34, 0.76, 0.52},
            {0.38, 0.78, 0.48, 0.30},
            {0.58, 0.54, 0.68, 0.66},
            {0.45, 0.66, 0.56, 0.72},
            {0.82, 0.28, 0.62, 0.44},
            {0.52, 0.58, 0.72, 0.38}
    };

    private static final double[][] LAS_VEGAS_TRAITS = {
            {0.78, 0.34, 0.72, 0.42},
            {0.34, 0.82, 0.44, 0.30},
            {0.58, 0.56, 0.76, 0.58},
            {0.46, 0.68, 0.54, 0.78},
            {0.86, 0.26, 0.64, 0.38},
            {0.52, 0.60, 0.62, 0.50}
    };

    private static final double[][] NO_THANKS_TRAITS = {
            {0.74, 0.32, 0.70, 0.42},
            {0.36, 0.80, 0.46, 0.28},
            {0.58, 0.56, 0.72, 0.58},
            {0.46, 0.66, 0.55, 0.76},
            {0.82, 0.28, 0.66, 0.40},
            {0.52, 0.58, 0.64, 0.48}
    };

    private static final double[][] SIX_NIMMT_TRAITS = {
            {0.68, 0.42, 0.72, 0.56},
            {0.28, 0.86, 0.42, 0.34},
            {0.54, 0.64, 0.76, 0.62},
            {0.42, 0.72, 0.52, 0.82},
            {0.80, 0.32, 0.64, 0.50},
            {0.48, 0.66, 0.68, 0.54}
    };

    public final int seatNo;
    public final String name;
    public final String archetype;
    public final String styleSummary;
    public final double riskTolerance;
    public final double patience;
    public final double opportunism;
    public final double disruption;

    private BoardGameBotProfile(int seatNo,
                                String name,
                                String archetype,
                                String styleSummary,
                                double riskTolerance,
                                double patience,
                                double opportunism,
                                double disruption) {
        this.seatNo = seatNo;
        this.name = name;
        this.archetype = archetype;
        this.styleSummary = styleSummary;
        this.riskTolerance = riskTolerance;
        this.patience = patience;
        this.opportunism = opportunism;
        this.disruption = disruption;
    }

    public static BoardGameBotProfile forSeat(String game, int seatNo) {
        String gameKey = game == null || game.isBlank() ? "BOARD_GAME" : game.trim().toUpperCase();
        int bucket = Math.floorMod(Objects.hash(gameKey, seatNo), ARCHETYPES.length);
        String name = NAMES[Math.floorMod(seatNo - 1, NAMES.length)];
        double[] traits = traitsFor(gameKey, bucket);
        return new BoardGameBotProfile(
                seatNo,
                name,
                ARCHETYPES[bucket],
                STYLE_SUMMARIES[bucket],
                traits[0],
                traits[1],
                traits[2],
                traits[3]
        );
    }

    public double noise(String context, int turnNo, int salt) {
        int hash = Objects.hash(seatNo, context, turnNo, salt);
        return Math.floorMod(hash, 10_000) / 10_000.0;
    }

    private static double[] traitsFor(String gameKey, int bucket) {
        if ("LAS_VEGAS".equals(gameKey)) {
            return LAS_VEGAS_TRAITS[bucket];
        }
        if ("NO_THANKS".equals(gameKey)) {
            return NO_THANKS_TRAITS[bucket];
        }
        if ("SIX_NIMMT".equals(gameKey)) {
            return SIX_NIMMT_TRAITS[bucket];
        }
        return DEFAULT_TRAITS[bucket];
    }
}
