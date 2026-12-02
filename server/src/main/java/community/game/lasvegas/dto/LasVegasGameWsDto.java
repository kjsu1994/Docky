package community.game.lasvegas.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.util.List;
import java.util.Map;

public class LasVegasGameWsDto {

    @Getter
    @Setter
    @NoArgsConstructor
    @AllArgsConstructor
    public static class ActionRequest {
        private String actionType;
        private Long memberId;
        private Integer casinoNo;
    }

    @Getter
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class PlayerState {
        private Long memberId;
        private String nickname;
        private String profileUrl;
        private Integer level;
        private String rewardTier;
        private String frameCode;
        private Integer seatNo;
        private Boolean ready;
        private Boolean bot;
        private Integer totalMoney;
        private Integer remainingDice;
    }

    @Getter
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class CasinoState {
        private Integer casinoNo;
        private List<Integer> moneyCards;
        private Integer totalMoney;
        private Map<Long, Integer> diceByPlayer;
    }

    @Getter
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class PayoutItem {
        private Long memberId;
        private String nickname;
        private Integer seatNo;
        private Integer diceCount;
        private Integer amount;
        private Integer rank;
    }

    @Getter
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class CasinoSettlementItem {
        private Integer casinoNo;
        private Boolean soloSweep;
        private List<Long> cancelledMemberIds;
        private List<PayoutItem> payouts;
    }

    @Getter
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class RoundSettlementSummary {
        private Integer roundNo;
        private List<CasinoSettlementItem> casinos;
    }

    @Getter
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class StatePayload {
        private String eventType;
        private String eventId;
        private String serverSentAt;
        private Long roomId;
        private String roomCode;
        private String roomStatus;
        private String phase;
        private Integer roundNo;
        private Integer roundCount;
        private Long turnMemberId;
        private String turnDeadlineAt;
        private Long chatRoomId;
        private Long winnerMemberId;
        private String message;
        private List<Integer> currentRoll;
        private Long lastPlacedMemberId;
        private Integer lastPlacedCasinoNo;
        private Integer lastPlacedDiceCount;
        private String lastPlacedAt;
        private List<PlayerState> players;
        private List<CasinoState> casinos;
        private RoundSettlementSummary lastRoundSettlement;
    }
}
