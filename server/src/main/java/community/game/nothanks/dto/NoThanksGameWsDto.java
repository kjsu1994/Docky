package community.game.nothanks.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.util.List;

public class NoThanksGameWsDto {

    @Getter
    @Setter
    @NoArgsConstructor
    @AllArgsConstructor
    public static class ActionRequest {
        private String actionType;
        private Long memberId;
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
        private Integer chips;
        private List<Integer> cards;
        private Integer score;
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
        private Long turnMemberId;
        private String turnDeadlineAt;
        private Long chatRoomId;
        private Integer currentCard;
        private Integer potChips;
        private Integer deckRemainingCount;
        private List<Integer> removedCards;
        private Long winnerMemberId;
        private String message;
        private List<PlayerState> players;
    }
}
