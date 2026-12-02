package community.facility.medical.service;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import community.facility.medical.dto.MedicalDto;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;

import javax.annotation.PreDestroy;
import java.time.LocalDateTime;
import java.util.UUID;
import java.util.concurrent.ArrayBlockingQueue;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.RejectedExecutionException;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;

@Slf4j
@Service
public class MedicalImportJobService {
    private static final String REDIS_STATUS_KEY = "medical:import:job:status";
    private static final String REDIS_START_LOCK_KEY = "medical:import:job:start-lock";
    private static final long START_LOCK_TTL_MINUTES = 120L;
    private static final String PHASE_DISTRIBUTED_BACKFILL = "BACKFILL_DISTRIBUTED";
    private static final String MSG_IDLE = "아직 의료기관 가져오기 작업이 시작되지 않았습니다.";
    private static final String MSG_WAITING_LOCK = "다른 서버에서 의료기관 가져오기 시작 잠금을 보유하고 있습니다.";
    private static final String MSG_START_REJECTED = "의료기관 가져오기 작업 대기열이 가득 찼습니다. 잠시 후 다시 시도해 주세요.";
    private static final String MSG_STARTED = "의료기관 CSV 가져오기를 시작했습니다.";
    private static final String MSG_DISTRIBUTED_BACKFILL_IN_PROGRESS = "분산 좌표 보강 작업을 진행하는 중입니다.";
    private static final String MSG_DISTRIBUTED_BACKFILL_COMPLETED = "분산 좌표 보강 작업이 완료되었습니다.";
    private static final String MSG_FULL_IMPORT_COMPLETED = "의료기관 전체 가져오기 단계가 완료되었습니다.";
    private static final String MSG_SWITCHING_TO_BACKFILL = "전체 가져오기가 완료되어 분산 좌표 보강 단계로 전환합니다.";
    private static final String MSG_IMPORT_FAILED = "의료기관 가져오기에 실패했습니다. 서버 로그를 확인해 주세요.";

    private final MedicalService medicalService;
    private final RedisTemplate<String, String> redisTemplate;
    private final ObjectMapper objectMapper;
    private final int distributedChunkSize;
    private final int distributedLeaseSeconds;
    private final String workerId = "node-" + UUID.randomUUID();
    private final ExecutorService executor = new ThreadPoolExecutor(
            1,
            1,
            0L,
            TimeUnit.MILLISECONDS,
            new ArrayBlockingQueue<>(1),
            r -> {
                Thread t = new Thread(r, "medical-import-worker");
                t.setDaemon(true);
                return t;
            },
            new ThreadPoolExecutor.AbortPolicy()
    );
    private final AtomicReference<MedicalDto.ImportJobResponse> current = new AtomicReference<>(
            MedicalDto.ImportJobResponse.builder()
                    .status("IDLE")
                    .message(MSG_IDLE)
                    .build()
    );

    public MedicalImportJobService(MedicalService medicalService,
                                   RedisTemplate<String, String> redisTemplate,
                                   ObjectMapper objectMapper,
                                   @Value("${medical.csv.distributed.chunk-size:200}") int distributedChunkSize,
                                   @Value("${medical.csv.distributed.lease-seconds:120}") int distributedLeaseSeconds) {
        this.medicalService = medicalService;
        this.redisTemplate = redisTemplate;
        this.objectMapper = objectMapper;
        this.distributedChunkSize = Math.max(1, distributedChunkSize);
        this.distributedLeaseSeconds = Math.max(30, distributedLeaseSeconds);
    }

    public synchronized MedicalDto.ImportJobResponse start(String csvPath, String locationCsvPath) {
        MedicalDto.ImportJobResponse snapshot = loadStatus();
        if ("RUNNING".equals(snapshot.getStatus())) {
            return saveStatus(snapshot);
        }

        LocalDateTime startedAt = LocalDateTime.now();
        String lockToken = UUID.randomUUID().toString();
        Boolean acquired = redisTemplate.opsForValue().setIfAbsent(
                REDIS_START_LOCK_KEY,
                lockToken,
                START_LOCK_TTL_MINUTES,
                TimeUnit.MINUTES
        );
        if (!Boolean.TRUE.equals(acquired)) {
            MedicalDto.ImportJobResponse busySnapshot = loadStatus();
            if ("RUNNING".equals(busySnapshot.getStatus())) {
                return saveStatus(busySnapshot);
            }
            return saveStatus(MedicalDto.ImportJobResponse.builder()
                    .status("IDLE")
                    .phase("WAITING_LOCK")
                    .csvPath(csvPath)
                    .locationCsvPath(locationCsvPath)
                    .message(MSG_WAITING_LOCK)
                    .build());
        }

        MedicalDto.ImportJobResponse started = MedicalDto.ImportJobResponse.builder()
                .status("RUNNING")
                .phase("STARTING")
                .csvPath(csvPath)
                .locationCsvPath(locationCsvPath)
                .message(MSG_STARTED)
                .startedAt(startedAt)
                .build();
        saveStatus(started);
        try {
            executor.execute(() -> runFullImport(csvPath, locationCsvPath, startedAt, lockToken));
        } catch (RejectedExecutionException e) {
            releaseStartLock(lockToken);
            log.warn("Medical import worker queue rejected start request. csvPath={}, locationCsvPath={}",
                    csvPath, locationCsvPath);
            return saveStatus(MedicalDto.ImportJobResponse.builder()
                    .status("FAILED")
                    .phase("REJECTED")
                    .csvPath(csvPath)
                    .locationCsvPath(locationCsvPath)
                    .message(MSG_START_REJECTED)
                    .startedAt(startedAt)
                    .finishedAt(LocalDateTime.now())
                    .build());
        }
        return started;
    }

    public MedicalDto.ImportJobResponse getStatus() {
        return loadStatus();
    }

    @PreDestroy
    public void shutdownExecutor() {
        executor.shutdownNow();
    }

    @Scheduled(fixedDelayString = "${medical.csv.distributed.worker-delay-ms:1500}")
    public void runDistributedBackfillTick() {
        MedicalDto.ImportJobResponse status = loadStatus();
        if (!"RUNNING".equals(status.getStatus())) {
            return;
        }
        if (!PHASE_DISTRIBUTED_BACKFILL.equals(status.getPhase())) {
            return;
        }

        try {
            MedicalService.DistributedBackfillChunkResult chunk = medicalService.processDistributedBackfillChunk(
                    distributedChunkSize,
                    workerId,
                    distributedLeaseSeconds
            );

            if (chunk.getClaimedCount() == 0) {
                if (chunk.getClaimableRemaining() == 0 && chunk.getActiveLeaseCount() == 0) {
                    finalizeAsSucceeded(status, MSG_DISTRIBUTED_BACKFILL_COMPLETED);
                }
                return;
            }

            MedicalService.CoordinateCoverage coverage = medicalService.getCoordinateCoverage();
            int previousGeocoded = status.getGeocodedAddressCount() == null ? 0 : status.getGeocodedAddressCount();
            int previousApiCalls = status.getGeocodeApiCallCount() == null ? 0 : status.getGeocodeApiCallCount();
            int previousProcessed = status.getProgressProcessedLots() == null ? 0 : status.getProgressProcessedLots();

            saveStatus(MedicalDto.ImportJobResponse.builder()
                    .status("RUNNING")
                    .phase(PHASE_DISTRIBUTED_BACKFILL)
                    .csvPath(status.getCsvPath())
                    .locationCsvPath(status.getLocationCsvPath())
                    .round(status.getRound())
                    .importedCount(status.getImportedCount())
                    .importedEquipmentRowCount(status.getImportedEquipmentRowCount())
                    .geocodedAddressCount(previousGeocoded + chunk.getSavedLotCount())
                    .geocodeApiCallCount(previousApiCalls + chunk.getGeocodeApiCallCount())
                    .progressTotalLots(safeInt(coverage.getJoinableLots()))
                    .progressProcessedLots(previousProcessed + chunk.getProcessedCount())
                    .progressSavedLots(safeInt(coverage.getJoinableLotsWithCoordinate()))
                    .progressTotalEquipmentRows(status.getProgressTotalEquipmentRows())
                    .progressSavedEquipmentRows(status.getProgressSavedEquipmentRows())
                    .totalLots(coverage.getTotalLots())
                    .joinableLots(coverage.getJoinableLots())
                    .joinableLotsWithCoordinate(coverage.getJoinableLotsWithCoordinate())
                    .unresolvedByLocationCsv(coverage.getUnresolvedByLocationCsv())
                    .joinableMissingCoordinate(coverage.getJoinableMissingCoordinate())
                    .message(MSG_DISTRIBUTED_BACKFILL_IN_PROGRESS)
                    .startedAt(status.getStartedAt())
                    .build());

            if (coverage.getJoinableMissingCoordinate() == 0L
                    && chunk.getClaimableRemaining() == 0L
                    && chunk.getActiveLeaseCount() == 0L) {
                finalizeAsSucceeded(loadStatus(), MSG_DISTRIBUTED_BACKFILL_COMPLETED);
            }
        } catch (Exception e) {
            log.error("Distributed medical backfill tick failed. workerId={}", workerId, e);
            MedicalDto.ImportJobResponse prev = loadStatus();
            saveStatus(MedicalDto.ImportJobResponse.builder()
                    .status("FAILED")
                    .phase("FAILED")
                    .csvPath(prev.getCsvPath())
                    .locationCsvPath(prev.getLocationCsvPath())
                    .round(prev.getRound())
                    .importedCount(prev.getImportedCount())
                    .geocodedAddressCount(prev.getGeocodedAddressCount())
                    .geocodeApiCallCount(prev.getGeocodeApiCallCount())
                    .importedEquipmentRowCount(prev.getImportedEquipmentRowCount())
                    .progressTotalLots(prev.getProgressTotalLots())
                    .progressProcessedLots(prev.getProgressProcessedLots())
                    .progressSavedLots(prev.getProgressSavedLots())
                    .progressTotalEquipmentRows(prev.getProgressTotalEquipmentRows())
                    .progressSavedEquipmentRows(prev.getProgressSavedEquipmentRows())
                    .totalLots(prev.getTotalLots())
                    .joinableLots(prev.getJoinableLots())
                    .joinableLotsWithCoordinate(prev.getJoinableLotsWithCoordinate())
                    .unresolvedByLocationCsv(prev.getUnresolvedByLocationCsv())
                    .joinableMissingCoordinate(prev.getJoinableMissingCoordinate())
                    .message(buildRootCauseMessage(e))
                    .startedAt(prev.getStartedAt())
                    .finishedAt(LocalDateTime.now())
                    .build());
        }
    }

    private void runFullImport(String csvPath, String locationCsvPath, LocalDateTime startedAt, String lockToken) {
        try {
            MedicalService.ImportResult firstRoundResult = medicalService.importFromCsv(csvPath, locationCsvPath, snapshot -> {
                refreshStartLock(lockToken);
                MedicalDto.ImportJobResponse prev = loadStatus();
                saveStatus(MedicalDto.ImportJobResponse.builder()
                        .status("RUNNING")
                        .phase(snapshot.getPhase())
                        .csvPath(csvPath)
                        .locationCsvPath(locationCsvPath)
                        .round(1)
                        .importedCount(snapshot.getSavedLots())
                        .geocodedAddressCount(snapshot.getGeocodedAddressCount())
                        .geocodeApiCallCount(snapshot.getGeocodeApiCallCount())
                        .importedEquipmentRowCount(snapshot.getSavedEquipmentRows())
                        .progressTotalLots(snapshot.getTotalLots())
                        .progressProcessedLots(snapshot.getProcessedLots())
                        .progressSavedLots(snapshot.getSavedLots())
                        .progressTotalEquipmentRows(snapshot.getTotalEquipmentRows())
                        .progressSavedEquipmentRows(snapshot.getSavedEquipmentRows())
                        .message(snapshot.getMessage())
                        .startedAt(prev != null ? prev.getStartedAt() : startedAt)
                        .build());
            });

            MedicalService.CoordinateCoverage coverage = medicalService.getCoordinateCoverage();
            if (coverage.getJoinableMissingCoordinate() == 0L) {
                saveStatus(MedicalDto.ImportJobResponse.builder()
                        .status("SUCCEEDED")
                        .phase("COMPLETED")
                        .csvPath(firstRoundResult.getCsvPath())
                        .locationCsvPath(firstRoundResult.getLocationCsvPath())
                        .round(1)
                        .importedCount(firstRoundResult.getImportedCount())
                        .geocodedAddressCount(firstRoundResult.getGeocodedAddressCount())
                        .geocodeApiCallCount(firstRoundResult.getGeocodeApiCallCount())
                        .importedEquipmentRowCount(firstRoundResult.getImportedEquipmentRowCount())
                        .progressTotalLots(safeInt(coverage.getJoinableLots()))
                        .progressProcessedLots(safeInt(coverage.getJoinableLots()))
                        .progressSavedLots(safeInt(coverage.getJoinableLotsWithCoordinate()))
                        .progressTotalEquipmentRows(firstRoundResult.getImportedEquipmentRowCount())
                        .progressSavedEquipmentRows(firstRoundResult.getImportedEquipmentRowCount())
                        .totalLots(coverage.getTotalLots())
                        .joinableLots(coverage.getJoinableLots())
                        .joinableLotsWithCoordinate(coverage.getJoinableLotsWithCoordinate())
                        .unresolvedByLocationCsv(coverage.getUnresolvedByLocationCsv())
                        .joinableMissingCoordinate(coverage.getJoinableMissingCoordinate())
                        .message(MSG_FULL_IMPORT_COMPLETED)
                        .startedAt(startedAt)
                        .finishedAt(LocalDateTime.now())
                        .build());
                return;
            }

            saveStatus(MedicalDto.ImportJobResponse.builder()
                    .status("RUNNING")
                    .phase(PHASE_DISTRIBUTED_BACKFILL)
                    .csvPath(firstRoundResult.getCsvPath())
                    .locationCsvPath(firstRoundResult.getLocationCsvPath())
                    .round(2)
                    .importedCount(firstRoundResult.getImportedCount())
                    .geocodedAddressCount(firstRoundResult.getGeocodedAddressCount())
                    .geocodeApiCallCount(firstRoundResult.getGeocodeApiCallCount())
                    .importedEquipmentRowCount(firstRoundResult.getImportedEquipmentRowCount())
                    .progressTotalLots(safeInt(coverage.getJoinableLots()))
                    .progressProcessedLots(0)
                    .progressSavedLots(safeInt(coverage.getJoinableLotsWithCoordinate()))
                    .progressTotalEquipmentRows(firstRoundResult.getImportedEquipmentRowCount())
                    .progressSavedEquipmentRows(firstRoundResult.getImportedEquipmentRowCount())
                    .totalLots(coverage.getTotalLots())
                    .joinableLots(coverage.getJoinableLots())
                    .joinableLotsWithCoordinate(coverage.getJoinableLotsWithCoordinate())
                    .unresolvedByLocationCsv(coverage.getUnresolvedByLocationCsv())
                    .joinableMissingCoordinate(coverage.getJoinableMissingCoordinate())
                    .message(MSG_SWITCHING_TO_BACKFILL)
                    .startedAt(startedAt)
                    .build());
        } catch (Exception e) {
            log.error("Medical full import failed. csvPath={}, locationCsvPath={}", csvPath, locationCsvPath, e);
            MedicalDto.ImportJobResponse prev = loadStatus();
            saveStatus(MedicalDto.ImportJobResponse.builder()
                    .status("FAILED")
                    .phase("FAILED")
                    .csvPath(csvPath)
                    .locationCsvPath(locationCsvPath)
                    .round(prev == null ? 0 : prev.getRound())
                    .importedCount(prev == null ? null : prev.getImportedCount())
                    .geocodedAddressCount(prev == null ? null : prev.getGeocodedAddressCount())
                    .geocodeApiCallCount(prev == null ? null : prev.getGeocodeApiCallCount())
                    .importedEquipmentRowCount(prev == null ? null : prev.getImportedEquipmentRowCount())
                    .progressTotalLots(prev == null ? null : prev.getProgressTotalLots())
                    .progressProcessedLots(prev == null ? null : prev.getProgressProcessedLots())
                    .progressSavedLots(prev == null ? null : prev.getProgressSavedLots())
                    .progressTotalEquipmentRows(prev == null ? null : prev.getProgressTotalEquipmentRows())
                    .progressSavedEquipmentRows(prev == null ? null : prev.getProgressSavedEquipmentRows())
                    .totalLots(prev == null ? null : prev.getTotalLots())
                    .joinableLots(prev == null ? null : prev.getJoinableLots())
                    .joinableLotsWithCoordinate(prev == null ? null : prev.getJoinableLotsWithCoordinate())
                    .unresolvedByLocationCsv(prev == null ? null : prev.getUnresolvedByLocationCsv())
                    .joinableMissingCoordinate(prev == null ? null : prev.getJoinableMissingCoordinate())
                    .message(buildRootCauseMessage(e))
                    .startedAt(prev == null ? startedAt : prev.getStartedAt())
                    .finishedAt(LocalDateTime.now())
                    .build());
        } finally {
            releaseStartLock(lockToken);
        }
    }

    private void finalizeAsSucceeded(MedicalDto.ImportJobResponse currentStatus, String message) {
        MedicalService.CoordinateCoverage coverage = medicalService.getCoordinateCoverage();
        saveStatus(MedicalDto.ImportJobResponse.builder()
                .status("SUCCEEDED")
                .phase("COMPLETED")
                .csvPath(currentStatus.getCsvPath())
                .locationCsvPath(currentStatus.getLocationCsvPath())
                .round(currentStatus.getRound())
                .importedCount(currentStatus.getImportedCount())
                .geocodedAddressCount(currentStatus.getGeocodedAddressCount())
                .geocodeApiCallCount(currentStatus.getGeocodeApiCallCount())
                .importedEquipmentRowCount(currentStatus.getImportedEquipmentRowCount())
                .progressTotalLots(safeInt(coverage.getJoinableLots()))
                .progressProcessedLots(safeInt(coverage.getJoinableLots()))
                .progressSavedLots(safeInt(coverage.getJoinableLotsWithCoordinate()))
                .progressTotalEquipmentRows(currentStatus.getProgressTotalEquipmentRows())
                .progressSavedEquipmentRows(currentStatus.getProgressSavedEquipmentRows())
                .totalLots(coverage.getTotalLots())
                .joinableLots(coverage.getJoinableLots())
                .joinableLotsWithCoordinate(coverage.getJoinableLotsWithCoordinate())
                .unresolvedByLocationCsv(coverage.getUnresolvedByLocationCsv())
                .joinableMissingCoordinate(coverage.getJoinableMissingCoordinate())
                .message(message)
                .startedAt(currentStatus.getStartedAt())
                .finishedAt(LocalDateTime.now())
                .build());
    }

    private int safeInt(long value) {
        return (int) Math.min(Integer.MAX_VALUE, Math.max(0L, value));
    }

    private MedicalDto.ImportJobResponse loadStatus() {
        String raw = redisTemplate.opsForValue().get(REDIS_STATUS_KEY);
        if (raw == null || raw.isBlank()) {
            return current.get();
        }
        try {
            MedicalDto.ImportJobResponse parsed = objectMapper.readValue(raw, MedicalDto.ImportJobResponse.class);
            current.set(parsed);
            return parsed;
        } catch (JsonProcessingException e) {
            log.warn("Failed to deserialize medical import status from redis. fallback to local snapshot.", e);
            return current.get();
        }
    }

    private MedicalDto.ImportJobResponse saveStatus(MedicalDto.ImportJobResponse status) {
        current.set(status);
        try {
            redisTemplate.opsForValue().set(REDIS_STATUS_KEY, objectMapper.writeValueAsString(status));
        } catch (JsonProcessingException e) {
            log.warn("Failed to serialize medical import status to redis. local snapshot only.", e);
        }
        return status;
    }

    private void refreshStartLock(String lockToken) {
        String currentToken = redisTemplate.opsForValue().get(REDIS_START_LOCK_KEY);
        if (!lockToken.equals(currentToken)) {
            return;
        }
        redisTemplate.expire(REDIS_START_LOCK_KEY, START_LOCK_TTL_MINUTES, TimeUnit.MINUTES);
    }

    private void releaseStartLock(String lockToken) {
        String currentToken = redisTemplate.opsForValue().get(REDIS_START_LOCK_KEY);
        if (!lockToken.equals(currentToken)) {
            return;
        }
        redisTemplate.delete(REDIS_START_LOCK_KEY);
    }

    private String buildRootCauseMessage(Throwable throwable) {
        return MSG_IMPORT_FAILED;
    }
}
