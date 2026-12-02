package community.game.tabletop.service;

import community.game.support.BoardGameBotProfile;

import java.util.Objects;
import java.util.ArrayList;
import java.util.List;

final class TabletopBotProfile {
    final int seatNo;
    final String name;
    final String archetype;
    final String styleSummary;
    final double riskTolerance;
    final double patience;
    final double opportunism;
    final double disruption;

    private TabletopBotProfile(int seatNo,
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

    static TabletopBotProfile forSeat(String game, int seatNo) {
        BoardGameBotProfile profile = BoardGameBotProfile.forSeat(game, seatNo);
        return new TabletopBotProfile(
                profile.seatNo,
                profile.name,
                profile.archetype,
                profile.styleSummary,
                profile.riskTolerance,
                profile.patience,
                profile.opportunism,
                profile.disruption
        );
    }

    static List<Snapshot> snapshotsFor(String game, List<Integer> seatNos) {
        if (seatNos == null || seatNos.isEmpty()) {
            return new ArrayList<>();
        }
        List<Snapshot> snapshots = new ArrayList<>();
        for (Integer seatNo : seatNos) {
            if (seatNo == null || seatNo <= 0) {
                continue;
            }
            snapshots.add(forSeat(game, seatNo).snapshot());
        }
        return snapshots;
    }

    static List<Snapshot> copySnapshots(List<Snapshot> source, String game, List<Integer> fallbackSeatNos) {
        if (source == null || source.isEmpty()) {
            return snapshotsFor(game, fallbackSeatNos);
        }
        List<Snapshot> snapshots = new ArrayList<>();
        for (Snapshot snapshot : source) {
            if (snapshot != null) {
                snapshots.add(new Snapshot(snapshot));
            }
        }
        return snapshots;
    }

    Snapshot snapshot() {
        return new Snapshot(this);
    }

    double noise(String context, int turnNo, int salt) {
        int hash = Objects.hash(seatNo, context, turnNo, salt);
        return Math.floorMod(hash, 10_000) / 10_000.0;
    }

    static final class Snapshot {
        public int seatNo;
        public String name;
        public String archetype;
        public String styleSummary;
        public double riskTolerance;
        public double patience;
        public double opportunism;
        public double disruption;

        public Snapshot() {
        }

        private Snapshot(TabletopBotProfile profile) {
            this.seatNo = profile.seatNo;
            this.name = profile.name;
            this.archetype = profile.archetype;
            this.styleSummary = profile.styleSummary;
            this.riskTolerance = profile.riskTolerance;
            this.patience = profile.patience;
            this.opportunism = profile.opportunism;
            this.disruption = profile.disruption;
        }

        private Snapshot(Snapshot source) {
            this.seatNo = source.seatNo;
            this.name = source.name;
            this.archetype = source.archetype;
            this.styleSummary = source.styleSummary;
            this.riskTolerance = source.riskTolerance;
            this.patience = source.patience;
            this.opportunism = source.opportunism;
            this.disruption = source.disruption;
        }
    }
}
