package community.stats.admin;

import community.admin.notification.service.AdminNotificationService;
import community.exception.BusinessLogicException;
import community.exception.ExceptionCode;
import community.stats.entity.AnomalyActionLog;
import community.stats.entity.AnomalyIncident;
import community.stats.repository.AnomalyActionLogRepository;
import community.stats.repository.AnomalyIncidentRepository;
import community.stats.repository.AnomalyRuleRepository;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.data.domain.Pageable;
import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.test.util.ReflectionTestUtils;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@SuppressWarnings("unchecked")
class AdminAnomalyServiceTest {

    @Test
    void kpiUsesAggregatedAndBoundedRepositoryQueriesInsteadOfLoadingAllIncidents() {
        AnomalyIncidentRepository incidentRepository = mock(AnomalyIncidentRepository.class);
        AdminAnomalyService service = new AdminAnomalyService(
                incidentRepository,
                mock(AnomalyRuleRepository.class),
                mock(AnomalyActionLogRepository.class),
                mock(RedisTemplate.class),
                mock(AdminNotificationService.class)
        );

        LocalDateTime created = LocalDateTime.now().minusMinutes(50);
        when(incidentRepository.countByStatusSince(any(LocalDateTime.class))).thenReturn(List.<Object[]>of(
                new Object[]{AnomalyIncident.IncidentStatus.NEW, 2L},
                new Object[]{AnomalyIncident.IncidentStatus.REVIEWING, 1L},
                new Object[]{AnomalyIncident.IncidentStatus.RESOLVED, 1L}
        ));
        when(incidentRepository.findResolveWindowsSince(any(LocalDateTime.class), any(Pageable.class))).thenReturn(List.<Object[]>of(
                new Object[]{created, created.plusMinutes(20)}
        ));
        when(incidentRepository.countDistinctActorsSince(any(LocalDateTime.class))).thenReturn(2L);
        when(incidentRepository.countRepeatedActorsSince(any(LocalDateTime.class))).thenReturn(1L);

        AdminAnomalyDto.KpiResponse response = service.getKpi(7);

        assertThat(response.getTotalIncidents()).isEqualTo(4);
        assertThat(response.getNewCount()).isEqualTo(2);
        assertThat(response.getReviewingCount()).isEqualTo(1);
        assertThat(response.getResolvedCount()).isEqualTo(1);
        assertThat(response.getFalsePositiveCount()).isZero();
        assertThat(response.getAvgResolveMinutes()).isEqualTo(20.0);
        assertThat(response.getRecurrenceRate()).isEqualTo(50.0);
        ArgumentCaptor<Pageable> resolvePageableCaptor = ArgumentCaptor.forClass(Pageable.class);
        verify(incidentRepository).findResolveWindowsSince(any(LocalDateTime.class), resolvePageableCaptor.capture());
        assertThat(resolvePageableCaptor.getValue().getPageNumber()).isZero();
        assertThat(resolvePageableCaptor.getValue().getPageSize()).isEqualTo(5000);
        verify(incidentRepository, never()).findByCreatedAtAfterOrderByCreatedAtDescIncidentIdDesc(any(LocalDateTime.class), any(Pageable.class));
    }

    @Test
    void kpiReturnsZeroRecurrenceRateWhenNoActorsWereDetected() {
        AnomalyIncidentRepository incidentRepository = mock(AnomalyIncidentRepository.class);
        AdminAnomalyService service = new AdminAnomalyService(
                incidentRepository,
                mock(AnomalyRuleRepository.class),
                mock(AnomalyActionLogRepository.class),
                mock(RedisTemplate.class),
                mock(AdminNotificationService.class)
        );
        when(incidentRepository.countByStatusSince(any(LocalDateTime.class))).thenReturn(List.of());
        when(incidentRepository.findResolveWindowsSince(any(LocalDateTime.class), any(Pageable.class))).thenReturn(List.of());
        when(incidentRepository.countDistinctActorsSince(any(LocalDateTime.class))).thenReturn(0L);

        AdminAnomalyDto.KpiResponse response = service.getKpi(7);

        assertThat(response.getRecurrenceRate()).isZero();
        verify(incidentRepository, never()).countRepeatedActorsSince(any(LocalDateTime.class));
    }

    @Test
    void exportCsvFetchesOnlyBoundedRecentRows() {
        AnomalyIncidentRepository incidentRepository = mock(AnomalyIncidentRepository.class);
        AdminAnomalyService service = new AdminAnomalyService(
                incidentRepository,
                mock(AnomalyRuleRepository.class),
                mock(AnomalyActionLogRepository.class),
                mock(RedisTemplate.class),
                mock(AdminNotificationService.class)
        );
        when(incidentRepository.findByCreatedAtAfterOrderByCreatedAtDescIncidentIdDesc(any(LocalDateTime.class), any(Pageable.class)))
                .thenReturn(List.of(
                        incident("login.attempt", "member-1", AnomalyIncident.IncidentStatus.NEW, null),
                        incident("queue.wait", "member-2", AnomalyIncident.IncidentStatus.RESOLVED, LocalDateTime.now())
                ));

        String csv = service.exportCsv(7);

        assertThat(csv).contains("incidentId,metric,actorId");
        assertThat(csv).contains("\"login.attempt\"");
        assertThat(csv).contains("\"queue.wait\"");
        ArgumentCaptor<Pageable> pageableCaptor = ArgumentCaptor.forClass(Pageable.class);
        verify(incidentRepository).findByCreatedAtAfterOrderByCreatedAtDescIncidentIdDesc(any(LocalDateTime.class), pageableCaptor.capture());
        assertThat(pageableCaptor.getValue().getPageNumber()).isZero();
        assertThat(pageableCaptor.getValue().getPageSize()).isEqualTo(5001);
    }

    @Test
    void exportCsvNeutralizesSpreadsheetFormulaCells() {
        AnomalyIncidentRepository incidentRepository = mock(AnomalyIncidentRepository.class);
        AdminAnomalyService service = new AdminAnomalyService(
                incidentRepository,
                mock(AnomalyRuleRepository.class),
                mock(AnomalyActionLogRepository.class),
                mock(RedisTemplate.class),
                mock(AdminNotificationService.class)
        );
        AnomalyIncident incident = incident("=metric", " +actor", AnomalyIncident.IncidentStatus.NEW, null);
        incident.setAssignee("@admin");
        when(incidentRepository.findByCreatedAtAfterOrderByCreatedAtDescIncidentIdDesc(any(LocalDateTime.class), any(Pageable.class)))
                .thenReturn(List.of(incident));

        String csv = service.exportCsv(7);

        assertThat(csv).contains("\"'=metric\"");
        assertThat(csv).contains("\"' +actor\"");
        assertThat(csv).contains("\"'@admin\"");
    }

    @Test
    void kpiRejectsOutOfRangeDaysBeforeRepositoryLookup() {
        AnomalyIncidentRepository incidentRepository = mock(AnomalyIncidentRepository.class);
        AdminAnomalyService service = new AdminAnomalyService(
                incidentRepository,
                mock(AnomalyRuleRepository.class),
                mock(AnomalyActionLogRepository.class),
                mock(RedisTemplate.class),
                mock(AdminNotificationService.class)
        );

        assertThatThrownBy(() -> service.getKpi(366))
                .isInstanceOf(BusinessLogicException.class)
                .extracting("exceptionCode")
                .isEqualTo(ExceptionCode.INVALID_INPUT_VALUE);
        verifyNoInteractions(incidentRepository);
    }

    @Test
    void exportCsvRejectsOutOfRangeDaysBeforeRepositoryLookup() {
        AnomalyIncidentRepository incidentRepository = mock(AnomalyIncidentRepository.class);
        AdminAnomalyService service = new AdminAnomalyService(
                incidentRepository,
                mock(AnomalyRuleRepository.class),
                mock(AnomalyActionLogRepository.class),
                mock(RedisTemplate.class),
                mock(AdminNotificationService.class)
        );

        assertThatThrownBy(() -> service.exportCsv(0))
                .isInstanceOf(BusinessLogicException.class)
                .extracting("exceptionCode")
                .isEqualTo(ExceptionCode.INVALID_INPUT_VALUE);
        verifyNoInteractions(incidentRepository);
    }

    @Test
    void incidentDetailFetchesOnlyRecentActionLogs() {
        AnomalyIncidentRepository incidentRepository = mock(AnomalyIncidentRepository.class);
        AnomalyActionLogRepository actionLogRepository = mock(AnomalyActionLogRepository.class);
        AdminAnomalyService service = new AdminAnomalyService(
                incidentRepository,
                mock(AnomalyRuleRepository.class),
                actionLogRepository,
                mock(RedisTemplate.class),
                mock(AdminNotificationService.class)
        );
        AnomalyIncident incident = incident("login.attempt", "member-1", AnomalyIncident.IncidentStatus.REVIEWING, null);
        incident.setIncidentId(77L);
        AnomalyActionLog actionLog = actionLog(501L, incident, "WARN_MEMBER", LocalDateTime.now());
        when(incidentRepository.findById(77L)).thenReturn(Optional.of(incident));
        when(actionLogRepository.findByIncidentIncidentIdOrderByCreatedAtDescActionLogIdDesc(any(Long.class), any(Pageable.class)))
                .thenReturn(List.of(actionLog));

        AdminAnomalyDto.IncidentDetailResponse response = service.getIncidentDetail(77L);

        assertThat(response.getActions()).extracting(AdminAnomalyDto.ActionLogResponse::getActionLogId)
                .containsExactly(501L);
        ArgumentCaptor<Pageable> pageableCaptor = ArgumentCaptor.forClass(Pageable.class);
        verify(actionLogRepository).findByIncidentIncidentIdOrderByCreatedAtDescActionLogIdDesc(any(Long.class), pageableCaptor.capture());
        assertThat(pageableCaptor.getValue().getPageNumber()).isZero();
        assertThat(pageableCaptor.getValue().getPageSize()).isEqualTo(100);
    }

    private AnomalyIncident incident(String metric,
                                     String actorId,
                                     AnomalyIncident.IncidentStatus status,
                                     LocalDateTime resolvedAt) {
        AnomalyIncident incident = new AnomalyIncident();
        incident.setMetric(metric);
        incident.setActorId(actorId);
        incident.setEventCount(10);
        incident.setZScore(2.0);
        incident.setHardLimitPerMinute(100);
        incident.setLimitExceeded(false);
        incident.setZScoreExceeded(true);
        incident.setIncidentStatus(status);
        incident.setResolvedAt(resolvedAt);
        ReflectionTestUtils.setField(incident, "createdAt", LocalDateTime.now());
        ReflectionTestUtils.setField(incident, "modifiedAt", LocalDateTime.now());
        return incident;
    }

    private AnomalyActionLog actionLog(Long id,
                                       AnomalyIncident incident,
                                       String actionType,
                                       LocalDateTime createdAt) {
        AnomalyActionLog actionLog = new AnomalyActionLog();
        actionLog.setActionLogId(id);
        actionLog.setIncident(incident);
        actionLog.setActionType(actionType);
        actionLog.setActor("admin@test.com");
        actionLog.setDescription("조치 로그 조회 제한 검증");
        actionLog.setCreatedAt(createdAt);
        return actionLog;
    }
}
