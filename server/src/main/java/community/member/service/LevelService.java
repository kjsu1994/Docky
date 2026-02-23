package community.member.service;

import community.member.dto.LevelDto;
import community.member.entity.Level;
import community.member.entity.LevelExperienceLedger;
import community.member.entity.Member;
import community.member.repository.LevelExperienceLedgerRepository;
import community.member.repository.LevelRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;

import javax.transaction.Transactional;
import java.time.Duration;
import java.time.LocalDateTime;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;

@RequiredArgsConstructor
@Transactional
@Service
public class LevelService {
    private static final int LEVEL_CAP = 50;
    private static final int LEVEL_ONE_REQUIRED_EXP = 100;
    private static final int BOARD_CREATE_EXP = 10;
    private static final int COMMENT_CREATE_EXP = 3;

    private final LevelRepository levelRepository;
    private final LevelExperienceLedgerRepository levelExperienceLedgerRepository;

    public Level memberlevel(Member member) {
        Level level = ensureLevel(member);
        if (!String.valueOf(level.getUserName()).equals(member.getName())) {
            level.setUserName(member.getName());
        }
        refreshLevelFromLedger(member, level);
        return level;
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
        // 자기 글에 단시간 반복 댓글은 보상 하향 처리/self-board spam comment is down-weighted.
        int extraPenalty = selfBoardComment ? 1 : 0;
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

    public Level grantManualAdjustment(Member member, int deltaExp, String reason, String sourceIp) {
        int baseExp = Math.max(deltaExp, 0);
        int extraPenalty = deltaExp < 0 ? Math.abs(deltaExp) : 0;
        return grantExperience(
                member,
                LevelExperienceLedger.ExperienceEventType.MANUAL_ADJUST,
                null,
                "ADMIN_ADJUST",
                String.valueOf(member.getMemberId()),
                baseExp,
                extraPenalty,
                reason == null || reason.isBlank() ? "운영자 수동 보정 / admin manual adjustment" : reason,
                sourceIp
        );
    }

    public LevelDto toLevelDto(Level level) {
        LevelDto dto = new LevelDto();
        dto.setUserName(level.getUserName());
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
        dto.setRewardTier(resolveRewardTier(level.getLevel()));
        dto.setBadgeCode(resolveBadgeCode(level.getLevel()));
        return dto;
    }

    public Page<LevelDto.HistoryResponse> getMyHistory(long memberId, Pageable pageable) {
        Page<LevelExperienceLedger> page = levelExperienceLedgerRepository
                .findByMemberMemberIdOrderByCreatedAtDesc(memberId, pageable);
        return page.map(this::toHistoryDto);
    }

    public Level findLevel(long memberId) {
        return levelRepository.findByMemberMemberId(memberId);
    }

    public Page<Level> levelRanks(Pageable pageable) {
        List<Level> levels = levelRepository.findAll();
        levels.sort(
                Comparator.comparingInt(Level::getTotalExp).reversed()
                        .thenComparing(Comparator.comparingInt(Level::getLevel).reversed())
                        .thenComparing(Comparator.comparing(Level::getLevelId, Comparator.nullsLast(Comparator.reverseOrder())))
        );

        int start = (int) pageable.getOffset();
        int end = Math.min(start + pageable.getPageSize(), levels.size());
        if (start >= levels.size()) {
            return new PageImpl<>(Collections.emptyList(), pageable, levels.size());
        }
        return new PageImpl<>(levels.subList(start, end), pageable, levels.size());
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
        Level level = ensureLevel(member);
        if (eventKey != null && !eventKey.isBlank()
                && levelExperienceLedgerRepository.existsByMemberMemberIdAndEventKey(member.getMemberId(), eventKey)) {
            // 중복 이벤트 재처리 방지/idempotent write guard.
            refreshLevelFromLedger(member, level);
            return level;
        }

        int penalty = Math.max(extraPenalty, 0) + calculateRateLimitPenalty(member.getMemberId(), eventType, baseExp);
        int grantedExp = Math.max(baseExp - penalty, 0);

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
                .findFirstByMemberMemberIdAndEventTypeOrderByCreatedAtDesc(memberId, eventType);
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

        // 레거시 집계 기반으로만 XP가 오르던 사용자를 원장 기반으로 자동 동기화한다.
        // Keep ledger in sync for legacy users who still have count-based XP only.
        if (legacyFallbackExp > ledgerExp) {
            int delta = legacyFallbackExp - ledgerExp;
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
                syncLedger.setReason("레거시 XP 동기화 / legacy xp sync");
                levelExperienceLedgerRepository.save(syncLedger);
                ledgerExp += delta;
            }
        }

        int totalExp = ledgerExp;

        int currentLevel = 1;
        int prevThreshold = 0;
        int nextThreshold = LEVEL_ONE_REQUIRED_EXP;

        // 누적 XP 기반 재계산/recompute from cumulative XP to keep deterministic progression.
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

    private String resolveRewardTier(int level) {
        if (level >= 40) return "LEGEND";
        if (level >= 30) return "MASTER";
        if (level >= 20) return "ELITE";
        if (level >= 10) return "ADVANCED";
        return "ROOKIE";
    }

    private String resolveBadgeCode(int level) {
        if (level >= 40) return "BADGE_LEGEND";
        if (level >= 30) return "BADGE_MASTER";
        if (level >= 20) return "BADGE_ELITE";
        if (level >= 10) return "BADGE_ADVANCED";
        return "BADGE_ROOKIE";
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
}
