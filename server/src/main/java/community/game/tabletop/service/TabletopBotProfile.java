package community.game.tabletop.service;

import java.util.Objects;

final class TabletopBotProfile {
    final int seatNo;
    final double riskTolerance;
    final double patience;
    final double opportunism;
    final double disruption;

    private TabletopBotProfile(int seatNo,
                               double riskTolerance,
                               double patience,
                               double opportunism,
                               double disruption) {
        this.seatNo = seatNo;
        this.riskTolerance = riskTolerance;
        this.patience = patience;
        this.opportunism = opportunism;
        this.disruption = disruption;
    }

    static TabletopBotProfile forSeat(String game, int seatNo) {
        int bucket = Math.floorMod(Objects.hash(game, seatNo), 6);
        if (bucket == 0) {
            return new TabletopBotProfile(seatNo, 0.72, 0.34, 0.76, 0.52);
        }
        if (bucket == 1) {
            return new TabletopBotProfile(seatNo, 0.38, 0.78, 0.48, 0.30);
        }
        if (bucket == 2) {
            return new TabletopBotProfile(seatNo, 0.58, 0.54, 0.68, 0.66);
        }
        if (bucket == 3) {
            return new TabletopBotProfile(seatNo, 0.45, 0.66, 0.56, 0.72);
        }
        if (bucket == 4) {
            return new TabletopBotProfile(seatNo, 0.82, 0.28, 0.62, 0.44);
        }
        return new TabletopBotProfile(seatNo, 0.52, 0.58, 0.72, 0.38);
    }

    double noise(String context, int turnNo, int salt) {
        int hash = Objects.hash(seatNo, context, turnNo, salt);
        return Math.floorMod(hash, 10_000) / 10_000.0;
    }
}
