package community.member.service;

import community.member.dto.LevelDto;
import community.member.entity.Level;
import community.member.entity.LevelExperienceLedger;
import community.member.entity.Member;
import community.member.repository.LevelExperienceLedgerRepository;
import community.member.repository.LevelRepository;
import community.member.support.ProfileUrlNormalizer;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Duration;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;
import java.util.stream.Collectors;

@RequiredArgsConstructor
@Transactional
@Service
public class LevelService {
    private static final long LEVEL_RANKS_CACHE_TTL_MILLIS = 30_000L;
    private static final int LEVEL_RANKS_CACHE_MAX_KEYS = 32;
    private static final int LEVEL_CAP = 100;
    private static final int LEVEL_ONE_REQUIRED_EXP = 100;
    private static final int BOARD_CREATE_EXP = 18;
    private static final int COMMENT_CREATE_EXP = 8;
    private static final int SELF_BOARD_COMMENT_PENALTY = 4;
    private static final int BOARD_LIKE_RECEIVED_EXP = 6;
    private static final int COMMENT_LIKE_RECEIVED_EXP = 3;
    private static final int GAME_WIN_EXP = 50;
    private static final int GAME_DRAW_EXP = 38;
    private static final int GAME_LOSS_EXP = 24;
    private static final int GAME_COMPLETE_EXP = 22;

    private final LevelRepository levelRepository;
    private final LevelExperienceLedgerRepository levelExperienceLedgerRepository;
    private final Map<String, CachedRankPage> levelRanksCache = new ConcurrentHashMap<>();

    public Level memberlevel(Member member) {
        Level level = ensureLevel(member);
        if (!String.valueOf(level.getUserName()).equals(member.getName())) {
            level.setUserName(member.getName());
        }
        // 일반 조회마다 전체 XP 원장을 SUM 집계하지 않고, 과거 카운트 기반 미동기화 계정에 한해서만 보정한다.
        if (needsLegacyXpSync(member, level)) {
            refreshLevelFromLedger(member, level);
        }
        return level;
    }

    private boolean needsLegacyXpSync(Member member, Level level) {
        return level.getTotalExp() == 0
                && (member.getBoardCount() > 0 || member.getCommentCount() > 0);
    }

    public Level grantBoardCreationExp(Member member, long boardId) {
        return grantExperience(
                member,
                LevelExperienceLedger.ExperienceEventType.BOARD_CREATE,
                "BOARD_CREATE:" + boardId,
                "BOARD",
                String.valueOf(boardId),
                BOARD_CREATE_EXP,
                0,
                "게시글 작성 보상 / board creation reward",
                null
        );
    }

    public Level grantCommentCreationExp(Member member, long commentId, boolean selfBoardComment) {
        // 자기 글 반복 댓글은 보상을 낮춰 경험치 악용을 줄인다.
        int extraPenalty = selfBoardComment ? SELF_BOARD_COMMENT_PENALTY : 0;
        return grantExperience(
                member,
                LevelExperienceLedger.ExperienceEventType.COMMENT_CREATE,
                "COMMENT_CREATE:" + commentId,
                "COMMENT",
                String.valueOf(commentId),
                COMMENT_CREATE_EXP,
                extraPenalty,
                selfBoardComment
                        ? "자기 게시글 댓글 보상(감산) / self-board comment reward (reduced)"
                        : "댓글 작성 보상 / comment creation reward",
                null
        );
    }

    public Level grantBoardLikeReceivedExp(Member boardAuthor, long boardId, long likerMemberId, boolean liked) {
        if (boardAuthor == null || boardAuthor.getMemberId() == likerMemberId) {
            return boardAuthor == null ? null : memberlevel(boardAuthor);
        }
        return grantExperience(
                boardAuthor,
                LevelExperienceLedger.ExperienceEventType.BOARD_LIKE_RECEIVED,
                null,
                "BOARD_LIKE",
                boardId + ":" + likerMemberId,
                liked ? BOARD_LIKE_RECEIVED_EXP : -BOARD_LIKE_RECEIVED_EXP,
                0,
                liked ? "게시글 좋아요 보상 / board like reward" : "게시글 좋아요 취소 반영 / board like reversal",
                null,
                false
        );
    }

    public Level grantCommentLikeReceivedExp(Member commentAuthor, long commentId, long likerMemberId, boolean liked) {
        if (commentAuthor == null || commentAuthor.getMemberId() == likerMemberId) {
            return commentAuthor == null ? null : memberlevel(commentAuthor);
        }
        return grantExperience(
                commentAuthor,
                LevelExperienceLedger.ExperienceEventType.COMMENT_LIKE_RECEIVED,
                null,
                "COMMENT_LIKE",
                commentId + ":" + likerMemberId,
                liked ? COMMENT_LIKE_RECEIVED_EXP : -COMMENT_LIKE_RECEIVED_EXP,
                0,
                liked ? "댓글 좋아요 보상 / comment like reward" : "댓글 좋아요 취소 반영 / comment like reversal",
                null,
                false
        );
    }

    public Level grantGameWinExp(Member member, String gameKey) {
        return grantGameResultExp(
                member,
                LevelExperienceLedger.ExperienceEventType.GAME_WIN,
                gameKey,
                GAME_WIN_EXP,
                "게임 승리 보상 / game win reward"
        );
    }

    public Level grantGameLossExp(Member member, String gameKey) {
        return grantGameResultExp(
                member,
                LevelExperienceLedger.ExperienceEventType.GAME_LOSS,
                gameKey,
                GAME_LOSS_EXP,
                "게임 패배 완료 보상 / game loss completion reward"
        );
    }

    public Level grantGameDrawExp(Member member, String gameKey) {
        return grantGameResultExp(
                member,
                LevelExperienceLedger.ExperienceEventType.GAME_DRAW,
                gameKey,
                GAME_DRAW_EXP,
                "게임 무승부 보상 / game draw reward"
        );
    }

    public Level grantGameCompleteExp(Member member, String gameKey) {
        return grantGameResultExp(
                member,
                LevelExperienceLedger.ExperienceEventType.GAME_COMPLETE,
                gameKey,
                GAME_COMPLETE_EXP,
                "게임 완료 보상 / game completion reward"
        );
    }

    public Level grantManualAdjustment(Member member, int deltaExp, String reason, String sourceIp) {
        return grantExperience(
                member,
                LevelExperienceLedger.ExperienceEventType.MANUAL_ADJUST,
                null,
                "ADMIN_ADJUST",
                String.valueOf(member.getMemberId()),
                deltaExp,
                0,
                reason == null || reason.isBlank() ? "운영자 수동 보정 / admin manual adjustment" : reason,
                sourceIp,
                false
        );
    }

    public LevelDto toLevelDto(Level level) {
        LevelDto dto = new LevelDto();
        Member member = level.getMember();
        dto.setLevelId(level.getLevelId());
        dto.setMemberId(member == null ? null : member.getMemberId());
        dto.setUserName(level.getUserName());
        dto.setProfileUrl(member == null ? null : ProfileUrlNormalizer.normalize(member.getProfileUrl()));
        dto.setLevel(level.getLevel());
        dto.setLevelExp(level.getLevelExp());
        dto.setTotalExp(level.getTotalExp());
        dto.setRequiredExp(level.getRequiredExp());

        int required = Math.max(level.getRequiredExp(), 1);
        int previousThreshold = Math.max(required - requiredExpDeltaForNextLevel(level.getLevel()), 0);
        int currentExp = Math.max(level.getTotalExp() - previousThreshold, 0);
        int nextLevelExp = Math.max(required - previousThreshold, 1);
        int remainingExp = Math.max(required - level.getTotalExp(), 0);

        dto.setCurrentExp(currentExp);
        dto.setNextLevelExp(nextLevelExp);
        dto.setRemainingExp(remainingExp);
        dto.setProgressPercent(Math.max(0, Math.min(100, level.getLevelExp())));
        TierMeta tier = resolveTier(level.getLevel());
        dto.setRewardTier(tier.code);
        dto.setTierName(tier.name);
        dto.setTierMinLevel(tier.minLevel);
        dto.setTierMaxLevel(tier.maxLevel);
        dto.setFrameCode("FRAME_" + tier.code);
        dto.setFrameLabel(tier.name + " 프레임");
        dto.setBadgeCode("BADGE_" + tier.code);
        return dto;
    }

    @Transactional(readOnly = true)
    public Page<LevelDto.HistoryResponse> getMyHistory(long memberId, Pageable pageable) {
        Page<LevelExperienceLedger> page = levelExperienceLedgerRepository
                .findByMemberMemberIdOrderByCreatedAtDescLedgerIdDesc(memberId, pageable);
        return page.map(this::toHistoryDto);
    }

    @Transactional(readOnly = true)
    public Level findLevel(long memberId) {
        return levelRepository.findByMemberMemberId(memberId);
    }

    @Transactional(readOnly = true)
    public Page<Level> levelRanks(Pageable pageable) {
        Pageable rankPageable = levelRankPageable(pageable);
        return levelRepository.findAll(rankPageable);
    }

    @Transactional(readOnly = true)
    public List<LevelDto> levelRankDtos(Pageable pageable) {
        Pageable rankPageable = levelRankPageable(pageable);
        String cacheKey = rankPageable.getPageNumber() + ":" + rankPageable.getPageSize();
        long now = System.currentTimeMillis();
        CachedRankPage cached = levelRanksCache.get(cacheKey);
        if (cached != null && cached.expiresAtMillis > now) {
            return cached.items;
        }

        Page<LevelRepository.LevelRankProjection> page = levelRepository.findRankRows(rankPageable);
        List<LevelDto> items = page.getContent().stream()
                .map(this::toLevelDto)
                .collect(Collectors.toList());
        if (levelRanksCache.size() >= LEVEL_RANKS_CACHE_MAX_KEYS) {
            levelRanksCache.entrySet().removeIf(entry -> entry.getValue().expiresAtMillis <= now);
            if (levelRanksCache.size() >= LEVEL_RANKS_CACHE_MAX_KEYS) {
                levelRanksCache.clear();
            }
        }
        levelRanksCache.put(cacheKey, new CachedRankPage(List.copyOf(items), now + LEVEL_RANKS_CACHE_TTL_MILLIS));
        return items;
    }

    public void clearLevelRanksCache() {
        levelRanksCache.clear();
    }

    private Pageable levelRankPageable(Pageable pageable) {
        return PageRequest.of(
                pageable.getPageNumber(),
                pageable.getPageSize(),
                Sort.by(
                        Sort.Order.desc("totalExp"),
                        Sort.Order.desc("level"),
                        Sort.Order.desc("levelId")
                )
        );
    }

    private LevelDto toLevelDto(LevelRepository.LevelRankProjection row) {
        LevelDto dto = new LevelDto();
        dto.setLevelId(row.getLevelId());
        dto.setMemberId(row.getMemberId());
        dto.setUserName(row.getUserName());
        dto.setProfileUrl(ProfileUrlNormalizer.normalize(row.getProfileUrl()));
        dto.setLevel(row.getLevel());
        dto.setLevelExp(row.getLevelExp());
        dto.setTotalExp(row.getTotalExp());
        dto.setRequiredExp(row.getRequiredExp());

        int required = Math.max(row.getRequiredExp(), 1);
        int previousThreshold = Math.max(required - requiredExpDeltaForNextLevel(row.getLevel()), 0);
        int currentExp = Math.max(row.getTotalExp() - previousThreshold, 0);
        int nextLevelExp = Math.max(required - previousThreshold, 1);
        int remainingExp = Math.max(required - row.getTotalExp(), 0);

        dto.setCurrentExp(currentExp);
        dto.setNextLevelExp(nextLevelExp);
        dto.setRemainingExp(remainingExp);
        dto.setProgressPercent(Math.max(0, Math.min(100, row.getLevelExp())));
        TierMeta tier = resolveTier(row.getLevel());
        dto.setRewardTier(tier.code);
        dto.setTierName(tier.name);
        dto.setTierMinLevel(tier.minLevel);
        dto.setTierMaxLevel(tier.maxLevel);
        dto.setFrameCode("FRAME_" + tier.code);
        dto.setFrameLabel(tier.name + " 프레임");
        dto.setBadgeCode("BADGE_" + tier.code);
        return dto;
    }

    private static class CachedRankPage {
        private final List<LevelDto> items;
        private final long expiresAtMillis;

        private CachedRankPage(List<LevelDto> items, long expiresAtMillis) {
            this.items = items;
            this.expiresAtMillis = expiresAtMillis;
        }
    }

    private Level grantExperience(
            Member member,
            LevelExperienceLedger.ExperienceEventType eventType,
            String eventKey,
            String referenceType,
            String referenceId,
            int baseExp,
            int extraPenalty,
            String reason,
            String sourceIp
    ) {
        return grantExperience(member, eventType, eventKey, referenceType, referenceId, baseExp, extraPenalty, reason, sourceIp, true);
    }

    private Level grantExperience(
            Member member,
            LevelExperienceLedger.ExperienceEventType eventType,
            String eventKey,
            String referenceType,
            String referenceId,
            int expDelta,
            int extraPenalty,
            String reason,
            String sourceIp,
            boolean applyRateLimitPenalty
    ) {
        Level level = ensureLevel(member);
        if (eventKey != null && !eventKey.isBlank()
                && levelExperienceLedgerRepository.existsByMemberMemberIdAndEventKey(member.getMemberId(), eventKey)) {
            // 중복 이벤트 재처리를 막아 경험치가 두 번 지급되지 않게 한다.
            refreshLevelFromLedger(member, level);
            return level;
        }

        int baseExp = Math.abs(expDelta);
        int penalty = expDelta > 0
                ? Math.max(extraPenalty, 0) + (applyRateLimitPenalty ? calculateRateLimitPenalty(member.getMemberId(), eventType, baseExp) : 0)
                : 0;
        int grantedExp = expDelta >= 0 ? Math.max(expDelta - penalty, 0) : -baseExp;

        LevelExperienceLedger ledger = new LevelExperienceLedger();
        ledger.setMember(member);
        ledger.setEventType(eventType);
        ledger.setEventKey(eventKey);
        ledger.setBaseExp(baseExp);
        ledger.setPenaltyExp(penalty);
        ledger.setGrantedExp(grantedExp);
        ledger.setReferenceType(referenceType);
        ledger.setReferenceId(referenceId);
        ledger.setReason(reason);
        ledger.setSourceIp(sourceIp);
        levelExperienceLedgerRepository.save(ledger);

        refreshLevelFromLedger(member, level);
        return level;
    }

    private int calculateRateLimitPenalty(long memberId, LevelExperienceLedger.ExperienceEventType eventType, int baseExp) {
        Optional<LevelExperienceLedger> latest = levelExperienceLedgerRepository
                .findFirstByMemberMemberIdAndEventTypeOrderByCreatedAtDescLedgerIdDesc(memberId, eventType);
        if (latest.isEmpty() || latest.get().getCreatedAt() == null) {
            return 0;
        }

        Duration duration = Duration.between(latest.get().getCreatedAt(), LocalDateTime.now());
        long seconds = Math.max(duration.getSeconds(), 0);
        if (seconds < 30) {
            return Math.max((int) Math.ceil(baseExp * 0.6), 1);
        }
        if (seconds < 180) {
            return Math.max((int) Math.ceil(baseExp * 0.3), 1);
        }
        return 0;
    }

    private void refreshLevelFromLedger(Member member, Level level) {
        int legacyFallbackExp = (member.getBoardCount() * BOARD_CREATE_EXP) + (member.getCommentCount() * COMMENT_CREATE_EXP);
        int ledgerExp = levelExperienceLedgerRepository.sumGrantedExpByMemberId(member.getMemberId());

        // 기존 카운트 기반 XP만 가진 사용자는 원장 기반 점수로 한 번 동기화한다.
        if (legacyFallbackExp > 0 && levelExperienceLedgerRepository.countByMemberMemberId(member.getMemberId()) == 0) {
            int delta = legacyFallbackExp;
            String syncEventKey = "LEGACY_SYNC:" + member.getMemberId() + ":" + legacyFallbackExp;
            if (!levelExperienceLedgerRepository.existsByMemberMemberIdAndEventKey(member.getMemberId(), syncEventKey)) {
                LevelExperienceLedger syncLedger = new LevelExperienceLedger();
                syncLedger.setMember(member);
                syncLedger.setEventType(LevelExperienceLedger.ExperienceEventType.MANUAL_ADJUST);
                syncLedger.setEventKey(syncEventKey);
                syncLedger.setBaseExp(delta);
                syncLedger.setPenaltyExp(0);
                syncLedger.setGrantedExp(delta);
                syncLedger.setReferenceType("LEGACY_SYNC");
                syncLedger.setReferenceId(String.valueOf(member.getMemberId()));
                syncLedger.setReason("기존 XP 동기화 / legacy xp sync");
                levelExperienceLedgerRepository.save(syncLedger);
                ledgerExp += delta;
            }
        }

        int totalExp = Math.max(ledgerExp, 0);

        int currentLevel = 1;
        int prevThreshold = 0;
        int nextThreshold = LEVEL_ONE_REQUIRED_EXP;

        // 누적 XP 기준으로 레벨을 재계산해 진행률을 항상 결정적으로 유지한다.
        while (currentLevel < LEVEL_CAP && totalExp >= nextThreshold) {
            prevThreshold = nextThreshold;
            currentLevel++;
            nextThreshold += requiredExpDeltaForNextLevel(currentLevel);
        }

        level.setLevel(currentLevel);
        level.setTotalExp(totalExp);
        level.setRequiredExp(nextThreshold);

        if (currentLevel >= LEVEL_CAP) {
            level.setLevelExp(100);
            return;
        }

        int currentInLevel = Math.max(totalExp - prevThreshold, 0);
        int neededInLevel = Math.max(nextThreshold - prevThreshold, 1);
        int progressPercent = (int) Math.floor((currentInLevel * 100.0d) / neededInLevel);
        level.setLevelExp(Math.max(0, Math.min(100, progressPercent)));
        levelRanksCache.clear();
    }

    private int requiredExpDeltaForNextLevel(int level) {
        return 120 + (level * 25);
    }

    private Level ensureLevel(Member member) {
        Level level = findLevel(member.getMemberId());
        if (level != null) {
            return level;
        }
        Level created = new Level();
        created.setMember(member);
        created.setUserName(member.getName());
        member.setLevel(created);
        return levelRepository.save(created);
    }

    public void bootstrapLegacyXpLedger(Member member) {
        Level level = ensureLevel(member);
        refreshLevelFromLedger(member, level);
    }

    private Level grantGameResultExp(
            Member member,
            LevelExperienceLedger.ExperienceEventType eventType,
            String gameKey,
            int exp,
            String reason
    ) {
        return grantExperience(
                member,
                eventType,
                null,
                "GAME",
                gameKey,
                exp,
                0,
                reason,
                null,
                false
        );
    }

    private TierMeta resolveTier(int level) {
        int safeLevel = Math.max(1, Math.min(LEVEL_CAP, level));
        if (safeLevel >= 90) return new TierMeta("CHALLENGER", "챌린저", 90, 100);
        if (safeLevel >= 80) return new TierMeta("GRANDMASTER", "그랜드마스터", 80, 89);
        if (safeLevel >= 70) return new TierMeta("MASTER", "마스터", 70, 79);
        if (safeLevel >= 60) return new TierMeta("DIAMOND", "다이아몬드", 60, 69);
        if (safeLevel >= 50) return new TierMeta("EMERALD", "에메랄드", 50, 59);
        if (safeLevel >= 40) return new TierMeta("PLATINUM", "플래티넘", 40, 49);
        if (safeLevel >= 30) return new TierMeta("GOLD", "골드", 30, 39);
        if (safeLevel >= 20) return new TierMeta("SILVER", "실버", 20, 29);
        if (safeLevel >= 10) return new TierMeta("BRONZE", "브론즈", 10, 19);
        return new TierMeta("IRON", "아이언", 1, 9);
    }

    private LevelDto.HistoryResponse toHistoryDto(LevelExperienceLedger ledger) {
        LevelDto.HistoryResponse dto = new LevelDto.HistoryResponse();
        dto.setLedgerId(ledger.getLedgerId());
        dto.setEventType(ledger.getEventType() != null ? ledger.getEventType().name() : "");
        dto.setBaseExp(ledger.getBaseExp());
        dto.setPenaltyExp(ledger.getPenaltyExp());
        dto.setGrantedExp(ledger.getGrantedExp());
        dto.setReason(ledger.getReason());
        dto.setReferenceType(ledger.getReferenceType());
        dto.setReferenceId(ledger.getReferenceId());
        dto.setCreatedAt(ledger.getCreatedAt());
        return dto;
    }

    private static final class TierMeta {
        private final String code;
        private final String name;
        private final int minLevel;
        private final int maxLevel;

        private TierMeta(String code, String name, int minLevel, int maxLevel) {
            this.code = code;
            this.name = name;
            this.minLevel = minLevel;
            this.maxLevel = maxLevel;
        }
    }
}
