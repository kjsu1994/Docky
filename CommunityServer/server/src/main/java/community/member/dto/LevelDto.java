package community.member.dto;

import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.LocalDateTime;

@Getter
@Setter
@NoArgsConstructor
public class LevelDto {
    private Long levelId;
    private Long memberId;
    private String userName;
    private String profileUrl;
    private int level;
    private int levelExp;
    private int totalExp;
    private int requiredExp;
    private int currentExp;
    private int nextLevelExp;
    private int remainingExp;
    private int progressPercent;
    private String rewardTier;
    private String tierName;
    private int tierMinLevel;
    private int tierMaxLevel;
    private String frameCode;
    private String frameLabel;
    private String badgeCode;

    @Getter
    @Setter
    @NoArgsConstructor
    public static class HistoryResponse {
        private Long ledgerId;
        private String eventType;
        private int baseExp;
        private int penaltyExp;
        private int grantedExp;
        private String reason;
        private String referenceType;
        private String referenceId;
        private LocalDateTime createdAt;
    }
}
