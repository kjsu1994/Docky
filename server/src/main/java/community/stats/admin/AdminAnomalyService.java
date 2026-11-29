package community.stats.admin;

import community.admin.notification.service.AdminNotificationService;
import community.exception.BusinessLogicException;
import community.exception.ExceptionCode;
import community.stats.entity.AnomalyActionLog;
import community.stats.entity.AnomalyIncident;
import community.stats.entity.AnomalyRule;
import community.stats.repository.AnomalyActionLogRepository;
import community.stats.repository.AnomalyIncidentRepository;
import community.stats.repository.AnomalyRuleRepository;
import lombok.Getter;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Duration;
import java.time.LocalDateTime;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.TimeUnit;
import java.util.stream.Collectors;

@Slf4j
@Service
@RequiredArgsConstructor
@Transactional
public class AdminAnomalyService {

    private static final String QUEUE_BLOCK_PREFIX = "queue:block:user:";
    private static final String MEMBER_WARNING_PREFIX = "member:warning:";
    private static final int INCIDENT_PAGE_SIZE_MAX = 50;
    private static final int DETAIL_ACTION_LOG_LIMIT = 100;
    private static final int EXPORT_ROW_LIMIT = 5000;
    private static final int KPI_RESOLVE_WINDOW_SAMPLE_LIMIT = 5000;
    private static final int WINDOW_DAYS_MIN = 1;
    private static final int WINDOW_DAYS_MAX = 365;

    private final AnomalyIncidentRepository anomalyIncidentRepository;
    private final AnomalyRuleRepository anomalyRuleRepository;
    private final AnomalyActionLogRepository anomalyActionLogRepository;
    private final RedisTemplate<String, Object> redisTemplate;
    private final AdminNotificationService adminNotificationService;
    // 매 대기열 폴링/좋아요 평가마다 Oracle anomaly_rule_tb를 반복 조회하지 않도록 30초 단기 캐시를 유지한다.
    private static final long RULE_CACHE_TTL_MILLIS = 30_000L;
    private final Map<String, CachedAnomalyRule> ruleCache = new ConcurrentHashMap<>();

    public void registerIncident(String metric,
                                 String actorId,
                                 long eventCount,
                                 double zScore,
                                 long hardLimitPerMinute,
                                 boolean limitExceeded,
                                 boolean zScoreExceeded) {
        AnomalyIncident incident = new AnomalyIncident();
        incident.setMetric(metric);
        incident.setActorId(actorId);
        incident.setEventCount(eventCount);
        incident.setZScore(zScore);
        incident.setHardLimitPerMinute(hardLimitPerMinute);
        incident.setLimitExceeded(limitExceeded);
        incident.setZScoreExceeded(zScoreExceeded);
        incident.setIncidentStatus(AnomalyIncident.IncidentStatus.NEW);
        AnomalyIncident saved = anomalyIncidentRepository.save(incident);

        adminNotificationService.createNotification(
                "ANOMALY_INCIDENT_CREATED",
                "HIGH",
                "이상탐지 사건이 등록되었습니다",
                "metric=" + metric + ", actorId=" + actorId + ", incidentId=" + saved.getIncidentId(),
                "/app/admin/anomalies",
                "{\"incidentId\":" + saved.getIncidentId() + "}"
        );
    }

    @Transactional(readOnly = true)
    public AdminAnomalyDto.IncidentListResponse getIncidents(String status, int page, int size) {
        Pageable pageable = pageRequest(page, size);
        Page<AnomalyIncident> incidentPage;

        if (status == null || status.isBlank() || "ALL".equalsIgnoreCase(status)) {
            incidentPage = anomalyIncidentRepository.findAllByOrderByCreatedAtDescIncidentIdDesc(pageable);
        } else {
            AnomalyIncident.IncidentStatus parsed = AnomalyIncident.IncidentStatus.valueOf(status.toUpperCase());
            incidentPage = anomalyIncidentRepository.findByIncidentStatusOrderByCreatedAtDescIncidentIdDesc(parsed, pageable);
        }

        List<AdminAnomalyDto.IncidentResponse> items = incidentPage.getContent().stream()
                .map(this::toIncidentResponse)
                .collect(Collectors.toList());

        return new AdminAnomalyDto.IncidentListResponse(
                items,
                pageable.getPageNumber() + 1,
                pageable.getPageSize(),
                incidentPage.getTotalElements(),
                incidentPage.getTotalPages()
        );
    }

    @Transactional(readOnly = true)
    public AdminAnomalyDto.IncidentDetailResponse getIncidentDetail(long incidentId) {
        AnomalyIncident incident = getIncidentOrThrow(incidentId);
        List<AdminAnomalyDto.ActionLogResponse> actions = anomalyActionLogRepository
                .findByIncidentIncidentIdOrderByCreatedAtDescActionLogIdDesc(
                        incidentId,
                        PageRequest.of(0, DETAIL_ACTION_LOG_LIMIT)
                )
                .stream()
                .map(this::toActionLogResponse)
                .collect(Collectors.toList());
        return new AdminAnomalyDto.IncidentDetailResponse(toIncidentResponse(incident), actions);
    }

    public AdminAnomalyDto.IncidentResponse updateIncident(long incidentId,
                                                           AdminAnomalyDto.IncidentUpdateRequest request,
                                                           String adminActor) {
        AnomalyIncident incident = getIncidentOrThrow(incidentId);

        if (request.getIncidentStatus() != null && !request.getIncidentStatus().isBlank()) {
            AnomalyIncident.IncidentStatus nextStatus = AnomalyIncident.IncidentStatus.valueOf(request.getIncidentStatus().toUpperCase());
            incident.setIncidentStatus(nextStatus);
            if (nextStatus == AnomalyIncident.IncidentStatus.RESOLVED || nextStatus == AnomalyIncident.IncidentStatus.FALSE_POSITIVE) {
                if (incident.getResolvedAt() == null) {
                    incident.setResolvedAt(LocalDateTime.now());
                }
            }
        }

        if (request.getAssignee() != null) {
            incident.setAssignee(request.getAssignee());
        }

        if (request.getNote() != null) {
            incident.setNote(request.getNote());
        }

        AnomalyIncident saved = anomalyIncidentRepository.save(incident);
        writeActionLog(saved, "INCIDENT_UPDATE", adminActor, "사건 상태/담당자/메모가 수정되었습니다.");
        return toIncidentResponse(saved);
    }

    public AdminAnomalyDto.IncidentResponse applyAction(long incidentId,
                                                        AdminAnomalyDto.IncidentActionRequest request,
                                                        String adminActor) {
        AnomalyIncident incident = getIncidentOrThrow(incidentId);
        String actionType = request.getActionType().toUpperCase(Locale.ROOT);

        if ("BLOCK_QUEUE_USER".equals(actionType)) {
            int minutes = request.getBlockMinutes() == null ? 30 : request.getBlockMinutes();
            // 대기열 차단은 Redis TTL 키로 관리해 운영 중 즉시 반영한다.
            redisTemplate.opsForValue().set(QUEUE_BLOCK_PREFIX + incident.getActorId(), "true", minutes, TimeUnit.MINUTES);
            incident.setActionTaken("BLOCK_QUEUE_USER(" + minutes + "m)");
            writeActionLog(incident, actionType, adminActor, safeDescription(request.getDescription(), "대기열 임시 차단 적용"));
        } else if ("WARN_MEMBER".equals(actionType)) {
            redisTemplate.opsForValue().set(MEMBER_WARNING_PREFIX + incident.getActorId(), LocalDateTime.now().toString(), 30, TimeUnit.DAYS);
            incident.setActionTaken("WARN_MEMBER");
            writeActionLog(incident, actionType, adminActor, safeDescription(request.getDescription(), "회원 경고 플래그 적용"));
        } else if ("CLEAR_QUEUE_BLOCK".equals(actionType)) {
            redisTemplate.delete(QUEUE_BLOCK_PREFIX + incident.getActorId());
            incident.setActionTaken("CLEAR_QUEUE_BLOCK");
            writeActionLog(incident, actionType, adminActor, safeDescription(request.getDescription(), "대기열 차단 해제"));
        } else {
            throw new IllegalArgumentException("지원하지 않는 actionType 입니다: " + actionType);
        }

        if (incident.getIncidentStatus() == AnomalyIncident.IncidentStatus.NEW) {
            incident.setIncidentStatus(AnomalyIncident.IncidentStatus.REVIEWING);
        }

        AnomalyIncident saved = anomalyIncidentRepository.save(incident);
        adminNotificationService.createNotification(
                "ANOMALY_INCIDENT_ACTION",
                "MEDIUM",
                "이상탐지 사건 조치가 실행되었습니다",
                "incidentId=" + saved.getIncidentId() + ", action=" + actionType,
                "/app/admin/anomalies",
                "{\"incidentId\":" + saved.getIncidentId() + "}"
        );

        return toIncidentResponse(saved);
    }

    @Transactional(readOnly = true)
    public AdminAnomalyDto.KpiResponse getKpi(int days) {
        int normalizedDays = normalizeWindowDays(days);
        LocalDateTime from = LocalDateTime.now().minusDays(normalizedDays);
        Map<AnomalyIncident.IncidentStatus, Long> statusCounts = countByStatusSince(from);

        long newCount = statusCounts.getOrDefault(AnomalyIncident.IncidentStatus.NEW, 0L);
        long reviewingCount = statusCounts.getOrDefault(AnomalyIncident.IncidentStatus.REVIEWING, 0L);
        long resolvedCount = statusCounts.getOrDefault(AnomalyIncident.IncidentStatus.RESOLVED, 0L);
        long falsePositiveCount = statusCounts.getOrDefault(AnomalyIncident.IncidentStatus.FALSE_POSITIVE, 0L);
        long total = statusCounts.values().stream().mapToLong(Long::longValue).sum();

        double avgResolveMinutes = averageResolveMinutes(from);
        double recurrenceRate = recurrenceRate(from);

        return new AdminAnomalyDto.KpiResponse(
                total,
                newCount,
                reviewingCount,
                resolvedCount,
                falsePositiveCount,
                round2(avgResolveMinutes),
                round2(recurrenceRate),
                normalizedDays
        );
    }

    private Map<AnomalyIncident.IncidentStatus, Long> countByStatusSince(LocalDateTime from) {
        Map<AnomalyIncident.IncidentStatus, Long> result = new EnumMap<>(AnomalyIncident.IncidentStatus.class);
        for (Object[] row : anomalyIncidentRepository.countByStatusSince(from)) {
            if (row == null || row.length < 2 || row[0] == null || row[1] == null) {
                continue;
            }
            result.put((AnomalyIncident.IncidentStatus) row[0], ((Number) row[1]).longValue());
        }
        return result;
    }

    private double averageResolveMinutes(LocalDateTime from) {
        List<Object[]> windows = anomalyIncidentRepository.findResolveWindowsSince(
                from,
                PageRequest.of(0, KPI_RESOLVE_WINDOW_SAMPLE_LIMIT)
        );
        if (windows.isEmpty()) {
            return 0.0;
        }
        return windows.stream()
                .filter(row -> row != null && row.length >= 2 && row[0] instanceof LocalDateTime && row[1] instanceof LocalDateTime)
                .mapToLong(row -> Math.max(0, Duration.between((LocalDateTime) row[0], (LocalDateTime) row[1]).toMinutes()))
                .average()
                .orElse(0.0);
    }

    private double recurrenceRate(LocalDateTime from) {
        long actorCount = anomalyIncidentRepository.countDistinctActorsSince(from);
        if (actorCount == 0) {
            return 0.0;
        }
        long repeatedActorCount = anomalyIncidentRepository.countRepeatedActorsSince(from);
        return repeatedActorCount * 100.0 / actorCount;
    }

    @Transactional(readOnly = true)
    public List<AdminAnomalyDto.RuleResponse> getRules() {
        return anomalyRuleRepository.findAllByOrderByMetricAsc().stream()
                .map(this::toRuleResponse)
                .collect(Collectors.toList());
    }

    public AdminAnomalyDto.RuleResponse upsertRule(AdminAnomalyDto.RuleUpsertRequest request, String adminActor) {
        AnomalyRule rule = anomalyRuleRepository.findByMetric(request.getMetric())
                .orElseGet(AnomalyRule::new);

        rule.setMetric(request.getMetric());
        rule.setHardLimitPerMinute(request.getHardLimitPerMinute());
        rule.setZScoreThreshold(request.getZScoreThreshold());
        rule.setEnabled(request.isEnabled());
        rule.setUpdatedBy(adminActor);
        rule.setUpdatedAt(LocalDateTime.now());

        AnomalyRule saved = anomalyRuleRepository.save(rule);
        ruleCache.remove(request.getMetric());
        return toRuleResponse(saved);
    }

    @Transactional(readOnly = true)
    public String exportCsv(int days) {
        int normalizedDays = normalizeWindowDays(days);
        LocalDateTime from = LocalDateTime.now().minusDays(normalizedDays);
        List<AnomalyIncident> incidents = anomalyIncidentRepository.findByCreatedAtAfterOrderByCreatedAtDescIncidentIdDesc(
                from,
                PageRequest.of(0, EXPORT_ROW_LIMIT + 1)
        );
        if (incidents.size() > EXPORT_ROW_LIMIT) {
            incidents = incidents.subList(0, EXPORT_ROW_LIMIT);
        }

        StringBuilder csv = new StringBuilder();
        csv.append("incidentId,metric,actorId,eventCount,zScore,hardLimitPerMinute,limitExceeded,zScoreExceeded,status,assignee,resolvedAt,createdAt\n");
        for (AnomalyIncident incident : incidents) {
            csv.append(incident.getIncidentId()).append(',')
                    .append(safeCsv(incident.getMetric())).append(',')
                    .append(safeCsv(incident.getActorId())).append(',')
                    .append(incident.getEventCount()).append(',')
                    .append(round2(incident.getZScore())).append(',')
                    .append(incident.getHardLimitPerMinute()).append(',')
                    .append(incident.isLimitExceeded()).append(',')
                    .append(incident.isZScoreExceeded()).append(',')
                    .append(incident.getIncidentStatus()).append(',')
                    .append(safeCsv(incident.getAssignee())).append(',')
                    .append(incident.getResolvedAt() == null ? "" : incident.getResolvedAt()).append(',')
                    .append(incident.getCreatedAt())
                    .append('\n');
        }
        return csv.toString();
    }

    @Transactional(readOnly = true)
    public RuleDecision resolveRule(String metric, long defaultHardLimit, double defaultZThreshold) {
        long now = System.currentTimeMillis();
        CachedAnomalyRule cached = metric == null ? null : ruleCache.get(metric);
        if (cached == null || cached.expiresAtMillis <= now) {
            Optional<AnomalyRule> optionalRule = anomalyRuleRepository.findByMetric(metric);
            cached = optionalRule.map(rule -> new CachedAnomalyRule(
                            true,
                            rule.isEnabled(),
                            rule.getHardLimitPerMinute(),
                            rule.getZScoreThreshold(),
                            now + RULE_CACHE_TTL_MILLIS
                    ))
                    .orElseGet(() -> new CachedAnomalyRule(false, true, 0L, 0.0, now + RULE_CACHE_TTL_MILLIS));
            if (metric != null) {
                ruleCache.put(metric, cached);
            }
        }

        if (!cached.present) {
            return new RuleDecision(defaultHardLimit, defaultZThreshold, true);
        }
        if (!cached.enabled) {
            return new RuleDecision(defaultHardLimit, defaultZThreshold, false);
        }
        return new RuleDecision(cached.hardLimitPerMinute, cached.zScoreThreshold, true);
    }

    private static class CachedAnomalyRule {
        private final boolean present;
        private final boolean enabled;
        private final long hardLimitPerMinute;
        private final double zScoreThreshold;
        private final long expiresAtMillis;

        private CachedAnomalyRule(boolean present,
                                  boolean enabled,
                                  long hardLimitPerMinute,
                                  double zScoreThreshold,
                                  long expiresAtMillis) {
            this.present = present;
            this.enabled = enabled;
            this.hardLimitPerMinute = hardLimitPerMinute;
            this.zScoreThreshold = zScoreThreshold;
            this.expiresAtMillis = expiresAtMillis;
        }
    }

    private AnomalyIncident getIncidentOrThrow(long incidentId) {
        return anomalyIncidentRepository.findById(incidentId)
                .orElseThrow(() -> new IllegalArgumentException("이상징후 사건을 찾을 수 없습니다: " + incidentId));
    }

    private void writeActionLog(AnomalyIncident incident, String actionType, String actor, String description) {
        AnomalyActionLog actionLog = new AnomalyActionLog();
        actionLog.setIncident(incident);
        actionLog.setActionType(actionType);
        actionLog.setActor(actor);
        actionLog.setDescription(description);
        actionLog.setCreatedAt(LocalDateTime.now());
        anomalyActionLogRepository.save(actionLog);
    }

    private String safeDescription(String requested, String fallback) {
        if (requested == null || requested.isBlank()) {
            return fallback;
        }
        return requested;
    }

    private AdminAnomalyDto.IncidentResponse toIncidentResponse(AnomalyIncident incident) {
        return new AdminAnomalyDto.IncidentResponse(
                incident.getIncidentId(),
                incident.getMetric(),
                incident.getActorId(),
                incident.getEventCount(),
                round2(incident.getZScore()),
                incident.getHardLimitPerMinute(),
                incident.isLimitExceeded(),
                incident.isZScoreExceeded(),
                incident.getIncidentStatus().name(),
                incident.getAssignee(),
                incident.getNote(),
                incident.getActionTaken(),
                incident.getResolvedAt(),
                incident.getCreatedAt(),
                incident.getModifiedAt()
        );
    }

    private AdminAnomalyDto.ActionLogResponse toActionLogResponse(AnomalyActionLog actionLog) {
        return new AdminAnomalyDto.ActionLogResponse(
                actionLog.getActionLogId(),
                actionLog.getActionType(),
                actionLog.getActor(),
                actionLog.getDescription(),
                actionLog.getCreatedAt()
        );
    }

    private AdminAnomalyDto.RuleResponse toRuleResponse(AnomalyRule rule) {
        return new AdminAnomalyDto.RuleResponse(
                rule.getRuleId(),
                rule.getMetric(),
                rule.getHardLimitPerMinute(),
                round2(rule.getZScoreThreshold()),
                rule.isEnabled(),
                rule.getUpdatedBy(),
                rule.getUpdatedAt()
        );
    }

    private String safeCsv(String value) {
        if (value == null) {
            return "";
        }
        String normalized = value
                .replace('\r', ' ')
                .replace('\n', ' ');
        String neutralized = neutralizeCsvFormula(normalized);
        return '"' + neutralized.replace("\"", "\"\"") + '"';
    }

    private String neutralizeCsvFormula(String value) {
        if (value == null || value.isEmpty()) {
            return "";
        }
        int index = 0;
        while (index < value.length() && Character.isWhitespace(value.charAt(index))) {
            index++;
        }
        if (index < value.length()) {
            char firstVisible = value.charAt(index);
            if (firstVisible == '=' || firstVisible == '+' || firstVisible == '-' || firstVisible == '@') {
                return "'" + value;
            }
        }
        return value;
    }

    private double round2(double value) {
        return Math.round(value * 100.0) / 100.0;
    }

    private Pageable pageRequest(int page, int size) {
        int safePage = Math.max(1, page);
        int safeSize = Math.min(Math.max(1, size), INCIDENT_PAGE_SIZE_MAX);
        return PageRequest.of(safePage - 1, safeSize);
    }

    private int normalizeWindowDays(int days) {
        if (days < WINDOW_DAYS_MIN || days > WINDOW_DAYS_MAX) {
            throw new BusinessLogicException(ExceptionCode.INVALID_INPUT_VALUE);
        }
        return days;
    }

    @Getter
    @RequiredArgsConstructor
    public static class RuleDecision {
        private final long hardLimitPerMinute;
        private final double zScoreThreshold;
        private final boolean enabled;
    }
}
