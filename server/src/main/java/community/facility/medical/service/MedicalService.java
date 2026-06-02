package community.facility.medical.service;

import community.common.csv.CsvValueParser;
import community.common.location.GeoSearchCandidateWindow;
import community.common.location.GeoSearchBounds;
import community.common.location.service.AddressCoordinateService;
import community.exception.BusinessLogicException;
import community.exception.ExceptionCode;
import community.facility.medical.dto.MedicalDto;
import community.facility.medical.entity.MedicalEquipment;
import community.facility.medical.entity.MedicalGeocodeCache;
import community.facility.medical.entity.MedicalGeocodeQueue;
import community.facility.medical.entity.MedicalLot;
import community.facility.medical.repository.MedicalGeocodeCacheRepository;
import community.facility.medical.repository.MedicalGeocodeQueueRepository;
import community.facility.medical.repository.MedicalEquipmentRepository;
import community.facility.medical.repository.MedicalLotRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.apache.commons.csv.CSVFormat;
import org.apache.commons.csv.CSVParser;
import org.apache.commons.csv.CSVRecord;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import javax.annotation.PostConstruct;
import java.io.BufferedReader;
import java.io.IOException;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.text.Normalizer;
import java.nio.charset.Charset;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;

@Slf4j
@Service
@RequiredArgsConstructor
public class MedicalService {
    private static final String FALLBACK_NAME_KEY_PREFIX = "NAME#";
    private static final String QUEUE_STATUS_PENDING = "PENDING";
    private static final String QUEUE_STATUS_DONE = "DONE";
    private static final String QUEUE_STATUS_FAILED = "FAILED";
    private static final String QUEUE_STATUS_SKIPPED = "SKIPPED";
    private static final String QUEUE_STATUS_PROCESSING = "PROCESSING";
    private static final String CACHE_STATUS_SUCCESS = "SUCCESS";
    private static final String CACHE_STATUS_FAILED = "FAILED";
    private static final int ORACLE_SAFE_IN_CLAUSE_CHUNK_SIZE = 900;
    private static final int EQUIPMENT_DETAIL_ITEM_LIMIT = 100;
    private static final String MSG_CSV_PARSING = "의료기관 CSV를 분석하는 중입니다.";
    private static final String MSG_RESOLVING_COORDINATES = "의료기관 좌표를 확인하는 중입니다.";
    private static final String MSG_CLEARING_DATA = "기존 의료기관 데이터를 정리하는 중입니다.";
    private static final String MSG_SAVING_LOTS = "의료기관 기본 정보를 저장하는 중입니다.";
    private static final String MSG_SAVING_EQUIPMENT = "의료기관 장비 정보를 저장하는 중입니다.";
    private static final String MSG_SAVING_EQUIPMENT_WITH_FALLBACK = "일부 장비 행을 건너뛰고 의료기관 장비 정보를 저장하는 중입니다.";
    private static final String MSG_BACKFILL_COORDINATES = "의료기관 좌표 보강 작업을 진행하는 중입니다.";
    private static final String MSG_SAVING_GEOCODE_QUEUE = "의료기관 좌표 보강 진행 상태를 저장하는 중입니다.";
    private static final String MSG_RESETTING_GEOCODE_QUEUE = "의료기관 좌표 보강 대기열을 초기화하는 중입니다.";
    private static final String MSG_SEEDING_GEOCODE_QUEUE = "좌표가 없는 의료기관을 보강 대기열에 등록하는 중입니다.";
    private static final String ERR_GEOCODE_API_CAP_DEFERRED = "좌표 API 호출 한도에 도달해 다음 라운드에서 다시 처리합니다.";
    private static final String ERR_COORDINATE_NOT_RESOLVED = "좌표를 확인하지 못했습니다.";
    private static final String ERR_COORDINATE_NOT_RESOLVED_RETRY = "좌표를 확인하지 못해 다시 시도할 예정입니다.";
    private static final String ERR_PROCESSING_LEASE_EXPIRED = "처리 임대 시간이 만료되어 다시 대기 상태로 전환했습니다.";
    private static final String[] COL_INSTITUTION_CODE = {"암호화된 요양기호", "암호화된요양기호"};
    private static final String[] COL_INSTITUTION_NAME = {"요양기관명"};
    private static final String[] COL_INSTITUTION_TYPE = {"요양종별"};
    private static final String[] COL_SIDO_NAME = {"시도명"};
    private static final String[] COL_SIGUNGU_NAME = {"시군구명"};
    private static final String[] COL_EQUIPMENT_CATEGORY_NAME = {"장비대분류명"};
    private static final String[] COL_EQUIPMENT_CATEGORY_CODE = {"장비대분류코드"};
    private static final String[] COL_EQUIPMENT_TYPE_NAME = {"장비세분류명"};
    private static final String[] COL_EQUIPMENT_TYPE_CODE = {"장비세분류코드"};
    private static final String[] COL_MODEL_NAME = {"모델명"};
    private static final String[] COL_PERMIT_NO = {"장비허가번호"};
    private static final String[] COL_EQUIPMENT_COUNT = {"장비수"};
    private static final String[] COL_ROAD_ADDRESS = {"도로명주소"};
    private static final String[] COL_DEPARTMENT_NAME = {"표시과목명"};
    private static final String[] COL_OPENED_AT = {"개설일자"};

    private final MedicalLotRepository medicalLotRepository;
    private final MedicalEquipmentRepository medicalEquipmentRepository;
    private final MedicalGeocodeCacheRepository medicalGeocodeCacheRepository;
    private final MedicalGeocodeQueueRepository medicalGeocodeQueueRepository;
    private final AddressCoordinateService addressCoordinateService;
    private final MedicalImportBatchWriter medicalImportBatchWriter;

    @Value("${medical.csv.path}")
    private String medicalCsvPath;

    @Value("${medical.location-csv.path:}")
    private String medicalLocationCsvPath;

    @Value("${medical.csv.auto-import-on-startup:false}")
    private boolean autoImportOnStartup;

    @Value("${medical.geocode.max-api-calls-per-import:20000}")
    private int maxGeocodeCallsPerImport;

    @Value("${medical.geocode.max-attempts-per-lot:3}")
    private int maxGeocodeAttemptsPerLot;

    @Value("${medical.csv.batch.lot-commit-size:2000}")
    private int lotCommitBatchSize;

    @Value("${medical.csv.batch.equipment-commit-size:5000}")
    private int equipmentCommitBatchSize;

    @PostConstruct
    public void autoImportIfEnabled() {
        if (!autoImportOnStartup || !StringUtils.hasText(medicalCsvPath)) {
            return;
        }
        Path equipmentPath = Path.of(medicalCsvPath);
        if (!Files.exists(equipmentPath)) {
            log.warn("Medical CSV import skipped: file not found at {}", equipmentPath);
            return;
        }
        try {
            ImportResult result = importFromCsv(medicalCsvPath, medicalLocationCsvPath);
            log.info("Medical CSV auto import completed. count={}, geocodedAddressCount={}, equipmentRows={}",
                    result.getImportedCount(), result.getGeocodedAddressCount(), result.getImportedEquipmentRowCount());
        } catch (Exception e) {
            log.error("Medical CSV auto import failed. path={}", equipmentPath, e);
        }
    }

    public ImportResult importFromCsv(String equipmentCsvPath) throws IOException {
        return importFromCsv(equipmentCsvPath, medicalLocationCsvPath, null);
    }

    public ImportResult importFromCsv(String equipmentCsvPath, String locationCsvPath) throws IOException {
        return importFromCsv(equipmentCsvPath, locationCsvPath, null);
    }

    public ImportResult importFromCsv(String equipmentCsvPath,
                                      String locationCsvPath,
                                      ImportProgressListener progressListener) throws IOException {
        Path equipmentPath = resolveImportPath(
                equipmentCsvPath,
                "의료기관 CSV 파일을 찾을 수 없습니다. Docker 런타임에서는 /data/csv_data/Medical_Dataset.csv 경로를 사용해주세요."
        );
        Path locationPath = resolveLocationPath(equipmentPath, locationCsvPath);

        publishProgress(progressListener, ImportProgressSnapshot.builder()
                .phase("AGGREGATING")
                .message(MSG_CSV_PARSING)
                .build());

        AggregationBundle bundle;
        try {
            bundle = aggregate(equipmentPath, locationPath, StandardCharsets.UTF_8);
        } catch (IOException | IllegalStateException e) {
            log.warn("Medical CSV UTF-8 parse failed. retrying with MS949. equipmentPath={}, locationPath={}", equipmentPath, locationPath, e);
            bundle = aggregate(equipmentPath, locationPath, Charset.forName("MS949"));
        }

        GeocodeCounter geocodeCounter = new GeocodeCounter(maxGeocodeCallsPerImport);
        Map<String, AddressCoordinateService.Coordinate> existingCoordinateByInstitutionCode =
                loadExistingCoordinatesByInstitutionCode(bundle.accumulatorByInstitutionCode.keySet());

        publishProgress(progressListener, ImportProgressSnapshot.builder()
                .phase("GEOCODING")
                .message(MSG_RESOLVING_COORDINATES)
                .totalLots(bundle.accumulatorByInstitutionCode.size())
                .build());
        List<MedicalLot> lots = buildLots(bundle, geocodeCounter, existingCoordinateByInstitutionCode, progressListener);

        publishProgress(progressListener, ImportProgressSnapshot.builder()
                .phase("CLEARING")
                .message(MSG_CLEARING_DATA)
                .totalLots(lots.size())
                .geocodeApiCallCount(geocodeCounter.apiCallCount)
                .geocodedAddressCount(geocodeCounter.successCount)
                .build());
        medicalImportBatchWriter.clearAll();

        int savedLotCount = 0;
        Map<String, MedicalLot> lotByInstitutionCode = new HashMap<>();
        int normalizedLotChunkSize = Math.max(1, lotCommitBatchSize);
        for (int start = 0; start < lots.size(); start += normalizedLotChunkSize) {
            int end = Math.min(start + normalizedLotChunkSize, lots.size());
            List<MedicalLot> chunk = lots.subList(start, end);
            List<MedicalLot> savedChunk = medicalImportBatchWriter.saveLotsChunk(chunk);
            for (MedicalLot savedLot : savedChunk) {
                lotByInstitutionCode.put(savedLot.getInstitutionCode(), savedLot);
            }
            savedLotCount += savedChunk.size();
            publishProgress(progressListener, ImportProgressSnapshot.builder()
                    .phase("SAVING_LOTS")
                    .message(MSG_SAVING_LOTS)
                    .totalLots(lots.size())
                    .savedLots(savedLotCount)
                    .geocodeApiCallCount(geocodeCounter.apiCallCount)
                    .geocodedAddressCount(geocodeCounter.successCount)
                    .build());
        }

        rebuildGeocodeQueue(progressListener);

        List<MedicalEquipment> equipments = buildEquipmentRows(bundle, lotByInstitutionCode);
        int savedEquipmentRowCount = 0;
        int skippedEquipmentRowCount = 0;
        int normalizedEquipmentChunkSize = Math.max(1, equipmentCommitBatchSize);
        for (int start = 0; start < equipments.size(); start += normalizedEquipmentChunkSize) {
            int end = Math.min(start + normalizedEquipmentChunkSize, equipments.size());
            List<MedicalEquipment> chunk = equipments.subList(start, end);
            String progressMessage = MSG_SAVING_EQUIPMENT;
            try {
                medicalImportBatchWriter.saveEquipmentChunk(chunk);
                savedEquipmentRowCount += chunk.size();
            } catch (RuntimeException batchEx) {
                // KR/EN: 배치 저장 실패 시 row 단위로 재시도해 단일 불량 데이터로 전체 import 중단을 방지한다.
                // KR/EN: When batch write fails, retry row-by-row so one bad row does not fail the whole import.
                int rowSavedInFallback = 0;
                int rowSkippedInFallback = 0;
                for (int i = 0; i < chunk.size(); i++) {
                    MedicalEquipment row = chunk.get(i);
                    try {
                        medicalImportBatchWriter.saveEquipmentSingle(row);
                        rowSavedInFallback++;
                    } catch (RuntimeException rowEx) {
                        rowSkippedInFallback++;
                        log.error("Medical equipment row skipped after batch failure. chunkStart={}, offset={}, institutionCode={}, lotId={}",
                                start, i, row.getInstitutionCode(), row.getMedicalLot() == null ? null : row.getMedicalLot().getMedicalLotId(), rowEx);
                    }
                }
                if (rowSavedInFallback == 0) {
                    throw batchEx;
                }
                savedEquipmentRowCount += rowSavedInFallback;
                skippedEquipmentRowCount += rowSkippedInFallback;
                progressMessage = MSG_SAVING_EQUIPMENT_WITH_FALLBACK + " 건너뛴 행: " + skippedEquipmentRowCount;
                log.warn("Medical equipment batch fallback applied. chunkStart={}, chunkSize={}, fallbackSaved={}, fallbackSkipped={}",
                        start, chunk.size(), rowSavedInFallback, rowSkippedInFallback, batchEx);
            }
            publishProgress(progressListener, ImportProgressSnapshot.builder()
                    .phase("SAVING_EQUIPMENTS")
                    .message(progressMessage)
                    .totalLots(lots.size())
                    .savedLots(savedLotCount)
                    .totalEquipmentRows(equipments.size())
                    .savedEquipmentRows(savedEquipmentRowCount)
                    .geocodeApiCallCount(geocodeCounter.apiCallCount)
                    .geocodedAddressCount(geocodeCounter.successCount)
                    .build());
        }

        if (skippedEquipmentRowCount > 0) {
            log.warn("Medical equipment import completed with skipped rows. skipped={}, saved={}", skippedEquipmentRowCount, savedEquipmentRowCount);
        }

        return new ImportResult(
                equipmentPath.toString(),
                locationPath.toString(),
                savedLotCount,
                geocodeCounter.successCount,
                savedEquipmentRowCount,
                geocodeCounter.apiCallCount
        );
    }

    public ImportResult backfillMissingCoordinates(ImportProgressListener progressListener) {
        long pendingCandidates = medicalGeocodeQueueRepository.countByStatus(QUEUE_STATUS_PENDING);
        long retryableFailedCandidates = medicalGeocodeQueueRepository.countRetryableByStatus(
                QUEUE_STATUS_FAILED,
                Math.max(1, maxGeocodeAttemptsPerLot)
        );
        int totalCandidates = (int) Math.min(Integer.MAX_VALUE, pendingCandidates + retryableFailedCandidates);
        GeocodeCounter geocodeCounter = new GeocodeCounter(maxGeocodeCallsPerImport);
        Map<String, AddressCoordinateService.Coordinate> coordinateCache = new HashMap<>();
        int savedUpdatedCount = 0;
        int processed = 0;

        publishProgress(progressListener, ImportProgressSnapshot.builder()
                .phase("BACKFILL_GEOCODING")
                .message(MSG_BACKFILL_COORDINATES)
                .totalLots(totalCandidates)
                .processedLots(0)
                .build());

        while (true) {
            List<MedicalGeocodeQueue> pendingChunk = medicalGeocodeQueueRepository.findByStatus(
                    QUEUE_STATUS_PENDING,
                    PageRequest.of(0, Math.max(1, lotCommitBatchSize))
            );
            if (pendingChunk.isEmpty()) {
                pendingChunk = medicalGeocodeQueueRepository.findRetryableByStatus(
                        QUEUE_STATUS_FAILED,
                        Math.max(1, maxGeocodeAttemptsPerLot),
                        PageRequest.of(0, Math.max(1, lotCommitBatchSize))
                );
            }
            if (pendingChunk.isEmpty()) {
                break;
            }

            QueueBatchResult chunkResult = processQueueChunk(pendingChunk, coordinateCache, geocodeCounter);
            processed += chunkResult.processedCount;
            savedUpdatedCount += chunkResult.savedLotCount;

            publishProgress(progressListener, ImportProgressSnapshot.builder()
                    .phase("BACKFILL_SAVING")
                    .message(MSG_SAVING_GEOCODE_QUEUE)
                    .totalLots(totalCandidates)
                    .processedLots(processed)
                    .savedLots(savedUpdatedCount)
                    .geocodeApiCallCount(geocodeCounter.apiCallCount)
                    .geocodedAddressCount(geocodeCounter.successCount)
                    .build());

            if (geocodeCounter.apiCallCount >= geocodeCounter.maxApiCalls) {
                break;
            }
        }

        long lotCount = medicalLotRepository.countAllLots();
        long equipmentCount = medicalEquipmentRepository.count();
        return new ImportResult(
                medicalCsvPath,
                medicalLocationCsvPath,
                (int) Math.min(Integer.MAX_VALUE, lotCount),
                geocodeCounter.successCount,
                (int) Math.min(Integer.MAX_VALUE, equipmentCount),
                geocodeCounter.apiCallCount
        );
    }

    @Transactional
    public DistributedBackfillChunkResult processDistributedBackfillChunk(int batchSize,
                                                                          String workerId,
                                                                          int leaseSeconds) {
        int safeBatchSize = Math.max(1, batchSize);
        int safeLeaseSeconds = Math.max(15, leaseSeconds);
        List<MedicalGeocodeQueue> claimedChunk = medicalGeocodeQueueRepository.claimForDistributedProcessing(
                safeBatchSize,
                Math.max(1, maxGeocodeAttemptsPerLot),
                workerId,
                LocalDateTime.now().plusSeconds(safeLeaseSeconds)
        );
        if (claimedChunk.isEmpty()) {
            long claimableRemaining = medicalGeocodeQueueRepository.countClaimableForDistributed(Math.max(1, maxGeocodeAttemptsPerLot));
            long activeLeaseCount = medicalGeocodeQueueRepository.countActiveProcessingLease();
            return new DistributedBackfillChunkResult(0, 0, 0, 0, claimableRemaining, activeLeaseCount);
        }

        GeocodeCounter geocodeCounter = new GeocodeCounter(maxGeocodeCallsPerImport);
        QueueBatchResult batchResult = processQueueChunk(claimedChunk, new HashMap<>(), geocodeCounter);
        long claimableRemaining = medicalGeocodeQueueRepository.countClaimableForDistributed(Math.max(1, maxGeocodeAttemptsPerLot));
        long activeLeaseCount = medicalGeocodeQueueRepository.countActiveProcessingLease();
        return new DistributedBackfillChunkResult(
                claimedChunk.size(),
                batchResult.processedCount,
                batchResult.savedLotCount,
                geocodeCounter.apiCallCount,
                claimableRemaining,
                activeLeaseCount
        );
    }

    private void rebuildGeocodeQueue(ImportProgressListener progressListener) {
        publishProgress(progressListener, ImportProgressSnapshot.builder()
                .phase("QUEUE_RESET")
                .message(MSG_RESETTING_GEOCODE_QUEUE)
                .build());
        medicalImportBatchWriter.clearGeocodeQueue();

        int totalCandidates = (int) Math.min(Integer.MAX_VALUE, medicalLotRepository.countJoinableLotsMissingCoordinate());
        int seeded = 0;
        int processed = 0;
        int skippedNoAddress = 0;
        int normalizedChunkSize = Math.max(1, lotCommitBatchSize);
        long lastId = 0L;

        while (true) {
            List<MedicalLot> candidates = medicalLotRepository.findJoinableLotsMissingCoordinateAfter(
                    lastId,
                    PageRequest.of(0, normalizedChunkSize)
            );
            if (candidates.isEmpty()) {
                break;
            }

            List<MedicalGeocodeQueue> queueRows = new ArrayList<>(candidates.size());
            for (MedicalLot lot : candidates) {
                if (lot.getMedicalLotId() != null) {
                    lastId = lot.getMedicalLotId();
                }
                processed++;

                String seedAddress = addressCoordinateService.choosePrimaryAddress(lot.getRoadAddress(), lot.getRegionAddress());
                if (!StringUtils.hasText(seedAddress)) {
                    skippedNoAddress++;
                    continue;
                }
                MedicalGeocodeQueue queue = new MedicalGeocodeQueue();
                queue.setMedicalLot(lot);
                queue.setSeedAddress(seedAddress);
                queue.setStatus(QUEUE_STATUS_PENDING);
                queue.setAttemptCount(0);
                queueRows.add(queue);
            }

            if (!queueRows.isEmpty()) {
                List<MedicalGeocodeQueue> savedChunk = medicalImportBatchWriter.saveGeocodeQueueChunk(queueRows);
                seeded += savedChunk.size();
            }

            publishProgress(progressListener, ImportProgressSnapshot.builder()
                    .phase("QUEUE_SEEDING")
                    .message(MSG_SEEDING_GEOCODE_QUEUE)
                    .totalLots(totalCandidates)
                    .processedLots(Math.min(totalCandidates, processed))
                    .savedLots(seeded)
                    .build());
        }

        log.info("Medical geocode queue rebuilt. targetLots={}, queued={}, skippedNoAddress={}",
                totalCandidates, seeded, skippedNoAddress);
    }

    private QueueBatchResult processQueueChunk(List<MedicalGeocodeQueue> queueChunk,
                                               Map<String, AddressCoordinateService.Coordinate> coordinateCache,
                                               GeocodeCounter geocodeCounter) {
        Map<Long, MedicalLot> lotById = findLotsByIdOracleSafe(queueChunk);

        List<MedicalLot> lotsToUpdate = new ArrayList<>();
        LocalDateTime now = LocalDateTime.now();
        int processed = 0;

        for (MedicalGeocodeQueue queue : queueChunk) {
            MedicalLot lot = lotById.get(queue.getMedicalLot().getMedicalLotId());
            processed++;
            if (lot == null) {
                queue.setStatus(QUEUE_STATUS_SKIPPED);
                queue.setLastError("의료기관 데이터를 찾을 수 없습니다.");
                queue.setLastTriedAt(now);
                continue;
            }
            if (lot.getLatitude() != null && lot.getLongitude() != null) {
                queue.setStatus(QUEUE_STATUS_DONE);
                queue.setLastError(null);
                queue.setLastTriedAt(now);
                continue;
            }

            // KR/EN: API cap 소진 시 이번 라운드에서는 FAILED로 확정하지 않고 PENDING으로 유예한다.
            // KR/EN: When API cap is exhausted, defer remaining rows as PENDING instead of hard-failing.
            if (geocodeCounter.apiCallCount >= geocodeCounter.maxApiCalls) {
                queue.setStatus(QUEUE_STATUS_PENDING);
                queue.setLastError(ERR_GEOCODE_API_CAP_DEFERRED);
                queue.setLastTriedAt(now);
                continue;
            }

            AddressCoordinateService.Coordinate coordinate = resolveCoordinate(
                    lot.getRoadAddress(),
                    lot.getRegionAddress(),
                    coordinateCache,
                    geocodeCounter
            );
            queue.setAttemptCount((queue.getAttemptCount() == null ? 0 : queue.getAttemptCount()) + 1);
            queue.setLastTriedAt(now);
            if (coordinate != null) {
                lot.setLatitude(coordinate.getLatitude());
                lot.setLongitude(coordinate.getLongitude());
                lotsToUpdate.add(lot);
                queue.setStatus(QUEUE_STATUS_DONE);
                queue.setLastError(null);
            } else {
                int attempts = queue.getAttemptCount() == null ? 0 : queue.getAttemptCount();
                if (attempts >= Math.max(1, maxGeocodeAttemptsPerLot)) {
                    queue.setStatus(QUEUE_STATUS_FAILED);
                    queue.setLastError(ERR_COORDINATE_NOT_RESOLVED);
                } else {
                    queue.setStatus(QUEUE_STATUS_PENDING);
                    queue.setLastError(ERR_COORDINATE_NOT_RESOLVED_RETRY);
                }
            }
            queue.setLeasedBy(null);
            queue.setLeasedUntil(null);
        }

        for (MedicalGeocodeQueue queue : queueChunk) {
            if (QUEUE_STATUS_PROCESSING.equals(queue.getStatus())) {
                queue.setStatus(QUEUE_STATUS_PENDING);
                queue.setLastError(ERR_PROCESSING_LEASE_EXPIRED);
            }
            queue.setLeasedBy(null);
            queue.setLeasedUntil(null);
        }

        if (!lotsToUpdate.isEmpty()) {
            medicalImportBatchWriter.saveLotsChunk(lotsToUpdate);
        }
        medicalImportBatchWriter.saveGeocodeQueueChunk(queueChunk);
        return new QueueBatchResult(processed, lotsToUpdate.size());
    }

    private Map<Long, MedicalLot> findLotsByIdOracleSafe(List<MedicalGeocodeQueue> queueChunk) {
        List<Long> lotIds = queueChunk.stream()
                .map(MedicalGeocodeQueue::getMedicalLot)
                .filter(Objects::nonNull)
                .map(MedicalLot::getMedicalLotId)
                .filter(Objects::nonNull)
                .distinct()
                .collect(Collectors.toList());

        Map<Long, MedicalLot> lotById = new HashMap<>();
        // KR/EN: Oracle IN( ... )는 1000 제한이 있어 900 단위로 분할 조회한다.
        // KR/EN: Oracle limits IN-list size to 1000, so fetch lots in <=900-sized chunks.
        for (int start = 0; start < lotIds.size(); start += ORACLE_SAFE_IN_CLAUSE_CHUNK_SIZE) {
            int end = Math.min(start + ORACLE_SAFE_IN_CLAUSE_CHUNK_SIZE, lotIds.size());
            List<Long> idChunk = lotIds.subList(start, end);
            medicalLotRepository.findAllById(idChunk)
                    .forEach(lot -> lotById.put(lot.getMedicalLotId(), lot));
        }
        return lotById;
    }

    @Transactional(readOnly = true)
    public MedicalDto.SearchResponse searchLots(double latitude,
                                                double longitude,
                                                double radiusKm,
                                                int limit) {
        GeoSearchBounds bounds = GeoSearchBounds.from(latitude, longitude, radiusKm);
        int responseLimit = GeoSearchCandidateWindow.responseLimit(limit);

        List<MedicalLot> candidates = medicalLotRepository.searchInRadius(
                latitude,
                longitude,
                bounds.getMinLatitude(),
                bounds.getMaxLatitude(),
                bounds.getMinLongitude(),
                bounds.getMaxLongitude(),
                PageRequest.of(0, GeoSearchCandidateWindow.candidateLimit(responseLimit))
        );

        Comparator<MedicalDto.LotResponse> comparator = Comparator.comparing(
                item -> item.getDistanceKm() == null ? Double.MAX_VALUE : item.getDistanceKm());

        List<MedicalDto.LotResponse> items = candidates.stream()
                .map(lot -> toLotResponse(lot, latitude, longitude))
                .filter(item -> item.getDistanceKm() != null && item.getDistanceKm() <= radiusKm)
                .sorted(comparator)
                .limit(responseLimit)
                .collect(Collectors.toList());

        return MedicalDto.SearchResponse.builder()
                .totalCount(items.size())
                .items(items)
                .build();
    }

    @Transactional(readOnly = true)
    public MedicalDto.LotDetailResponse getLotDetail(Long medicalLotId) {
        MedicalLot lot = medicalLotRepository.findById(medicalLotId)
                .orElseThrow(() -> new BusinessLogicException(ExceptionCode.INVALID_INPUT_VALUE, "의료기관 데이터를 찾을 수 없습니다."));

        long equipmentTotalCount = medicalEquipmentRepository.countByMedicalLotMedicalLotId(medicalLotId);
        List<MedicalDto.EquipmentItem> equipmentItems = medicalEquipmentRepository.findByMedicalLotId(
                        medicalLotId,
                        PageRequest.of(0, EQUIPMENT_DETAIL_ITEM_LIMIT)
                )
                .stream()
                .map(this::toEquipmentItem)
                .collect(Collectors.toList());

        return MedicalDto.LotDetailResponse.builder()
                .lot(toLotResponse(lot, null, null))
                .equipmentTotalCount((int) Math.min(Integer.MAX_VALUE, equipmentTotalCount))
                .equipmentItems(equipmentItems)
                .build();
    }

    @Transactional(readOnly = true)
    public CoordinateCoverage getCoordinateCoverage() {
        long totalLots = medicalLotRepository.countAllLots();
        long joinableLots = medicalLotRepository.countLotsJoinableByLocationCsv();
        long joinableLotsWithCoordinate = medicalLotRepository.countJoinableLotsWithCoordinate();
        long unresolvedByLocationCsv = Math.max(0L, totalLots - joinableLots);
        long joinableMissingCoordinate = Math.max(0L, joinableLots - joinableLotsWithCoordinate);
        return new CoordinateCoverage(
                totalLots,
                joinableLots,
                joinableLotsWithCoordinate,
                unresolvedByLocationCsv,
                joinableMissingCoordinate
        );
    }

    private AggregationBundle aggregate(Path equipmentPath, Path locationPath, Charset charset) throws IOException {
        Map<String, MedicalLocationInfo> locationByInstitutionCode = parseLocationCsv(locationPath, charset);
        Map<String, MedicalAccumulator> accumulatorByInstitutionCode = parseEquipmentCsv(equipmentPath, charset);
        return new AggregationBundle(locationByInstitutionCode, accumulatorByInstitutionCode);
    }

    private Map<String, MedicalLocationInfo> parseLocationCsv(Path locationPath, Charset charset) throws IOException {
        Map<String, MedicalLocationInfo> result = new HashMap<>();
        int totalRows = 0;
        int skippedRows = 0;
        try (BufferedReader reader = Files.newBufferedReader(locationPath, charset);
             CSVParser parser = CSVFormat.DEFAULT.builder()
                     .setHeader()
                     .setSkipHeaderRecord(true)
                     .setTrim(true)
                     .build()
                     .parse(reader)) {
            validateLocationHeaders(parser);
            for (CSVRecord row : parser) {
                totalRows++;
                String institutionCode = getString(row, COL_INSTITUTION_CODE);
                String institutionName = getString(row, COL_INSTITUTION_NAME);
                String institutionKey = buildInstitutionKey(institutionCode, institutionName);
                if (!StringUtils.hasText(institutionKey)) {
                    skippedRows++;
                    continue;
                }

                MedicalLocationInfo current = result.computeIfAbsent(institutionKey, key -> new MedicalLocationInfo());
                String roadAddress = getString(row, COL_ROAD_ADDRESS);
                if (!StringUtils.hasText(current.roadAddress) && StringUtils.hasText(roadAddress)) {
                    current.roadAddress = normalizeText(roadAddress);
                }
                if (!StringUtils.hasText(current.departmentName)) {
                    current.departmentName = normalizeText(getString(row, COL_DEPARTMENT_NAME));
                }
                if (current.openedAt == null) {
                    current.openedAt = getDate(row, COL_OPENED_AT);
                }
                if (!StringUtils.hasText(current.sidoName)) {
                    current.sidoName = normalizeText(getString(row, COL_SIDO_NAME));
                }
                if (!StringUtils.hasText(current.sigunguName)) {
                    current.sigunguName = normalizeText(getString(row, COL_SIGUNGU_NAME));
                }
            }
        }
        log.info("Medical location aggregation done. totalRows={}, uniqueInstitutions={}, skippedRows={}",
                totalRows, result.size(), skippedRows);
        return result;
    }

    private Map<String, MedicalAccumulator> parseEquipmentCsv(Path equipmentPath, Charset charset) throws IOException {
        Map<String, MedicalAccumulator> result = new LinkedHashMap<>();
        int totalRows = 0;
        int skippedRows = 0;
        try (BufferedReader reader = Files.newBufferedReader(equipmentPath, charset);
             CSVParser parser = CSVFormat.DEFAULT.builder()
                     .setHeader()
                     .setSkipHeaderRecord(true)
                     .setTrim(true)
                     .build()
                     .parse(reader)) {
            validateEquipmentHeaders(parser);
            for (CSVRecord row : parser) {
                totalRows++;
                String institutionCode = getString(row, COL_INSTITUTION_CODE);
                String institutionName = getString(row, COL_INSTITUTION_NAME);
                String institutionKey = buildInstitutionKey(institutionCode, institutionName);
                if (!StringUtils.hasText(institutionKey) || !StringUtils.hasText(institutionName)) {
                    skippedRows++;
                    continue;
                }
                MedicalAccumulator accumulator = result.computeIfAbsent(institutionKey, MedicalAccumulator::new);
                accumulator.absorb(row);
            }
        }
        log.info("Medical equipment aggregation done. totalRows={}, uniqueInstitutions={}, skippedRows={}",
                totalRows, result.size(), skippedRows);
        return result;
    }

    private List<MedicalLot> buildLots(AggregationBundle bundle,
                                       GeocodeCounter geocodeCounter,
                                       Map<String, AddressCoordinateService.Coordinate> existingCoordinateByInstitutionCode,
                                       ImportProgressListener progressListener) {
        Map<String, AddressCoordinateService.Coordinate> coordinateCache = new HashMap<>();
        List<MedicalLot> lots = new ArrayList<>(bundle.accumulatorByInstitutionCode.size());
        int processed = 0;
        int total = bundle.accumulatorByInstitutionCode.size();

        for (MedicalAccumulator accumulator : bundle.accumulatorByInstitutionCode.values()) {
            MedicalLocationInfo locationInfo = bundle.locationByInstitutionCode.get(accumulator.institutionCode);
            String roadAddress = locationInfo == null ? null : locationInfo.roadAddress;
            String regionAddress = buildRegionAddress(
                    locationInfo != null && StringUtils.hasText(locationInfo.sidoName) ? locationInfo.sidoName : accumulator.sidoName,
                    locationInfo != null && StringUtils.hasText(locationInfo.sigunguName) ? locationInfo.sigunguName : accumulator.sigunguName
            );

            MedicalLot lot = new MedicalLot();
            lot.setInstitutionCode(accumulator.institutionCode);
            lot.setInstitutionName(accumulator.institutionName);
            lot.setInstitutionType(accumulator.institutionType);
            lot.setSidoName(normalizeText(locationInfo == null ? accumulator.sidoName : locationInfo.sidoName));
            lot.setSigunguName(normalizeText(locationInfo == null ? accumulator.sigunguName : locationInfo.sigunguName));
            lot.setRegionAddress(regionAddress);
            lot.setRoadAddress(roadAddress);
            lot.setDepartmentName(locationInfo == null ? null : locationInfo.departmentName);
            lot.setOpenedAt(locationInfo == null ? null : locationInfo.openedAt);
            lot.setPrimaryEquipmentCategory(accumulator.resolvePrimaryCategoryName());
            lot.setPrimaryEquipmentCategoryCode(accumulator.resolvePrimaryCategoryCode());
            lot.setEquipmentTypeCount(accumulator.equipmentTypeNames.size());
            lot.setModelCount(accumulator.modelNames.size());
            lot.setTotalEquipmentCount(accumulator.totalEquipmentCount);

            AddressCoordinateService.Coordinate coordinate = existingCoordinateByInstitutionCode.get(accumulator.institutionCode);
            if (coordinate == null) {
                coordinate = resolveCoordinate(roadAddress, regionAddress, coordinateCache, geocodeCounter);
            }
            if (coordinate != null) {
                lot.setLatitude(coordinate.getLatitude());
                lot.setLongitude(coordinate.getLongitude());
            }
            lots.add(lot);
            processed++;
            if (processed % 500 == 0 || processed == total) {
                publishProgress(progressListener, ImportProgressSnapshot.builder()
                        .phase("GEOCODING")
                        .message(MSG_RESOLVING_COORDINATES)
                        .totalLots(total)
                        .processedLots(processed)
                        .geocodeApiCallCount(geocodeCounter.apiCallCount)
                        .geocodedAddressCount(geocodeCounter.successCount)
                        .build());
            }
        }

        return lots;
    }

    private Map<String, AddressCoordinateService.Coordinate> loadExistingCoordinatesByInstitutionCode(Set<String> institutionCodes) {
        if (institutionCodes == null || institutionCodes.isEmpty()) {
            return Map.of();
        }

        List<String> lookupCodes = institutionCodes.stream()
                .filter(StringUtils::hasText)
                .collect(Collectors.toList());
        Map<String, AddressCoordinateService.Coordinate> coordinates = new HashMap<>();
        for (int start = 0; start < lookupCodes.size(); start += ORACLE_SAFE_IN_CLAUSE_CHUNK_SIZE) {
            int end = Math.min(start + ORACLE_SAFE_IN_CLAUSE_CHUNK_SIZE, lookupCodes.size());
            medicalLotRepository.findExistingCoordinatesByInstitutionCodeIn(lookupCodes.subList(start, end)).forEach(row -> {
                String key = canonicalInstitutionKey(row.getInstitutionCode());
                if (StringUtils.hasText(key)) {
                    coordinates.putIfAbsent(key, new AddressCoordinateService.Coordinate(row.getLatitude(), row.getLongitude()));
                }
            });
        }
        return coordinates;
    }

    private List<MedicalEquipment> buildEquipmentRows(AggregationBundle bundle, Map<String, MedicalLot> lotByInstitutionCode) {
        List<MedicalEquipment> rows = new ArrayList<>();
        for (MedicalAccumulator accumulator : bundle.accumulatorByInstitutionCode.values()) {
            MedicalLot lot = lotByInstitutionCode.get(accumulator.institutionCode);
            if (lot == null) {
                continue;
            }
            for (EquipmentRow row : accumulator.equipmentRows) {
                MedicalEquipment entity = new MedicalEquipment();
                entity.setMedicalLot(lot);
                entity.setInstitutionCode(accumulator.institutionCode);
                entity.setEquipmentCategoryName(row.equipmentCategoryName);
                entity.setEquipmentCategoryCode(row.equipmentCategoryCode);
                entity.setEquipmentTypeName(row.equipmentTypeName);
                entity.setEquipmentTypeCode(row.equipmentTypeCode);
                entity.setModelName(row.modelName);
                entity.setPermitNo(row.permitNo);
                entity.setEquipmentCount(row.equipmentCount);
                rows.add(entity);
            }
        }
        return rows;
    }

    private AddressCoordinateService.Coordinate resolveCoordinate(String roadAddress,
                                                                  String regionAddress,
                                                                  Map<String, AddressCoordinateService.Coordinate> coordinateCache,
                                                                  GeocodeCounter counter) {
        AddressCoordinateService.Coordinate roadCoordinate = resolveRoadAddressWithNormalization(roadAddress, coordinateCache, counter);
        if (roadCoordinate != null) {
            return roadCoordinate;
        }
        return resolveAddressCached(regionAddress, coordinateCache, counter);
    }

    private AddressCoordinateService.Coordinate resolveRoadAddressWithNormalization(String roadAddress,
                                                                                    Map<String, AddressCoordinateService.Coordinate> coordinateCache,
                                                                                    GeocodeCounter counter) {
        AddressCoordinateService.Coordinate rawCoordinate = resolveAddressCached(roadAddress, coordinateCache, counter);
        if (rawCoordinate != null) {
            return rawCoordinate;
        }

        String withoutFloorAndUnit = stripFloorAndUnitDetail(roadAddress);
        if (!StringUtils.hasText(withoutFloorAndUnit) || withoutFloorAndUnit.equals(normalizeText(roadAddress))) {
            return null;
        }
        return resolveAddressCached(withoutFloorAndUnit, coordinateCache, counter);
    }

    private AddressCoordinateService.Coordinate resolveAddressCached(String address,
                                                                     Map<String, AddressCoordinateService.Coordinate> coordinateCache,
                                                                     GeocodeCounter counter) {
        String normalizedAddress = normalizeText(address);
        if (!StringUtils.hasText(normalizedAddress)) {
            return null;
        }
        if (coordinateCache.containsKey(normalizedAddress)) {
            return coordinateCache.get(normalizedAddress);
        }

        String addressHash = sha256Hex(normalizedAddress.toLowerCase(Locale.ROOT));
        AddressCoordinateService.Coordinate persistentCached = loadFromPersistentGeocodeCache(addressHash);
        if (persistentCached != null || hasPersistentFailedCache(addressHash)) {
            coordinateCache.put(normalizedAddress, persistentCached);
            return persistentCached;
        }

        if (counter.apiCallCount >= counter.maxApiCalls) {
            coordinateCache.put(normalizedAddress, null);
            return null;
        }

        // 도로명주소 geocode는 호출량이 크므로 API cap을 넘기면 중단한다.
        // To protect upstream quota, stop new geocode calls after configured cap.
        AddressCoordinateService.Coordinate resolved = addressCoordinateService.resolve(normalizedAddress, null);
        counter.apiCallCount++;
        if (resolved != null) {
            counter.successCount++;
        }
        coordinateCache.put(normalizedAddress, resolved);
        savePersistentGeocodeCache(addressHash, normalizedAddress, resolved);
        return resolved;
    }

    private MedicalDto.LotResponse toLotResponse(MedicalLot lot, Double baseLat, Double baseLng) {
        Double distance = null;
        if (baseLat != null && baseLng != null) {
            distance = calculateDistanceKm(baseLat, baseLng, lot.getLatitude(), lot.getLongitude());
        }
        return MedicalDto.LotResponse.builder()
                .medicalLotId(lot.getMedicalLotId())
                .institutionCode(lot.getInstitutionCode())
                .institutionName(lot.getInstitutionName())
                .institutionType(lot.getInstitutionType())
                .sidoName(lot.getSidoName())
                .sigunguName(lot.getSigunguName())
                .regionAddress(lot.getRegionAddress())
                .roadAddress(lot.getRoadAddress())
                .departmentName(lot.getDepartmentName())
                .openedAt(lot.getOpenedAt())
                .primaryEquipmentCategory(lot.getPrimaryEquipmentCategory())
                .primaryEquipmentCategoryCode(lot.getPrimaryEquipmentCategoryCode())
                .equipmentTypeCount(lot.getEquipmentTypeCount())
                .modelCount(lot.getModelCount())
                .totalEquipmentCount(lot.getTotalEquipmentCount())
                .latitude(lot.getLatitude())
                .longitude(lot.getLongitude())
                .distanceKm(distance)
                .build();
    }

    private MedicalDto.EquipmentItem toEquipmentItem(MedicalEquipment equipment) {
        return MedicalDto.EquipmentItem.builder()
                .medicalEquipmentId(equipment.getMedicalEquipmentId())
                .equipmentCategoryName(equipment.getEquipmentCategoryName())
                .equipmentCategoryCode(equipment.getEquipmentCategoryCode())
                .equipmentTypeName(equipment.getEquipmentTypeName())
                .equipmentTypeCode(equipment.getEquipmentTypeCode())
                .modelName(equipment.getModelName())
                .permitNo(equipment.getPermitNo())
                .equipmentCount(equipment.getEquipmentCount())
                .build();
    }

    private void validateEquipmentHeaders(CSVParser parser) {
        if (parser.getHeaderMap() == null
                || !hasAnyHeader(parser, COL_INSTITUTION_NAME)
                || !hasAnyHeader(parser, COL_EQUIPMENT_TYPE_NAME)) {
            throw new IllegalStateException("필수 의료장비 CSV 헤더를 찾을 수 없습니다.");
        }
    }

    private void validateLocationHeaders(CSVParser parser) {
        if (parser.getHeaderMap() == null
                || (!hasAnyHeader(parser, COL_INSTITUTION_CODE) && !hasAnyHeader(parser, COL_INSTITUTION_NAME))
                || !hasAnyHeader(parser, COL_ROAD_ADDRESS)) {
            throw new IllegalStateException("필수 의료기관 위치 CSV 헤더를 찾을 수 없습니다.");
        }
    }

    private boolean hasAnyHeader(CSVParser parser, String[] names) {
        for (String name : names) {
            if (parser.getHeaderMap().containsKey(name)) {
                return true;
            }
        }
        return false;
    }

    private Path resolveLocationPath(Path equipmentPath, String locationCsvPath) {
        if (StringUtils.hasText(locationCsvPath)) {
            return resolveImportPath(
                    locationCsvPath,
                    "의료기관 위치 CSV 파일을 찾을 수 없습니다. Docker 런타임에서는 /data/csv_data/Medical_Location_Dataset.csv 경로를 사용해주세요."
            );
        }

        String equipmentFileName = equipmentPath.getFileName().toString();
        String derivedName = equipmentFileName.replace("Medical_Dataset.csv", "Medical_Location_Dataset.csv");
        Path derivedPath = equipmentPath.resolveSibling(derivedName);
        if (Files.exists(derivedPath)) {
            return derivedPath;
        }

        Path fallback = equipmentPath.resolveSibling("Medical_Location_Dataset.csv");
        if (Files.exists(fallback)) {
            return fallback;
        }

        throw new BusinessLogicException(
                ExceptionCode.INVALID_INPUT_VALUE,
                "의료기관 위치 CSV 파일을 찾을 수 없습니다. MEDICAL_LOCATION_CSV_PATH를 지정하거나 같은 폴더에 Medical_Location_Dataset.csv를 배치해주세요."
        );
    }

    private Path resolveImportPath(String csvPath, String notFoundMessage) {
        Path requestedPath = Path.of(csvPath);
        if (Files.exists(requestedPath)) {
            return requestedPath;
        }

        String normalized = csvPath.replace('\\', '/');
        String composePrefix = "C:/compose/minio-data/csv_data/";
        if (normalized.startsWith(composePrefix)) {
            String fileName = normalized.substring(composePrefix.length());
            Path containerPath = Path.of("/data/csv_data", fileName);
            if (Files.exists(containerPath)) {
                log.info("Medical CSV path fallback applied. requestedPath={}, containerPath={}", requestedPath, containerPath);
                return containerPath;
            }
        }

        throw new BusinessLogicException(ExceptionCode.INVALID_INPUT_VALUE, notFoundMessage);
    }

    private String getString(CSVRecord row, String[] candidateColumns) {
        for (String column : candidateColumns) {
            String value = CsvValueParser.getString(row, column);
            if (StringUtils.hasText(value)) {
                return value;
            }
        }
        return null;
    }

    private Integer getInt(CSVRecord row, String[] candidateColumns) {
        for (String column : candidateColumns) {
            Integer value = CsvValueParser.getInt(row, column);
            if (value != null) {
                return value;
            }
        }
        return null;
    }

    private LocalDate getDate(CSVRecord row, String[] candidateColumns) {
        for (String column : candidateColumns) {
            LocalDate value = CsvValueParser.getDate(row, column);
            if (value != null) {
                return value;
            }
        }
        return null;
    }

    private String normalizeText(String value) {
        if (!StringUtils.hasText(value)) {
            return null;
        }
        return value.trim().replaceAll("\\s+", " ");
    }

    private String canonicalInstitutionKey(String rawValue) {
        if (!StringUtils.hasText(rawValue)) {
            return null;
        }
        String normalized = normalizeText(rawValue);
        if (!StringUtils.hasText(normalized)) {
            return null;
        }
        if (normalized.startsWith(FALLBACK_NAME_KEY_PREFIX)) {
            return normalized;
        }
        return normalizeInstitutionCode(normalized);
    }

    private String normalizeInstitutionCode(String rawValue) {
        if (!StringUtils.hasText(rawValue)) {
            return null;
        }
        String normalized = Normalizer.normalize(rawValue, Normalizer.Form.NFKC);
        normalized = normalized.replaceAll("\\s+", "");
        return StringUtils.hasText(normalized) ? normalized : null;
    }

    private String buildInstitutionKey(String rawInstitutionCode, String rawInstitutionName) {
        String normalizedCode = normalizeInstitutionCode(rawInstitutionCode);
        if (StringUtils.hasText(normalizedCode)) {
            return normalizedCode;
        }
        String normalizedName = normalizeText(rawInstitutionName);
        if (!StringUtils.hasText(normalizedName)) {
            return null;
        }
        return FALLBACK_NAME_KEY_PREFIX + sha256Hex(normalizedName.toLowerCase(Locale.ROOT)).substring(0, 24);
    }

    private String sha256Hex(String value) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            byte[] bytes = digest.digest(value.getBytes(StandardCharsets.UTF_8));
            StringBuilder sb = new StringBuilder(bytes.length * 2);
            for (byte b : bytes) {
                sb.append(String.format("%02x", b));
            }
            return sb.toString();
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("SHA-256 algorithm unavailable", e);
        }
    }

    private AddressCoordinateService.Coordinate loadFromPersistentGeocodeCache(String addressHash) {
        return medicalGeocodeCacheRepository.findByAddressHash(addressHash)
                .filter(cache -> CACHE_STATUS_SUCCESS.equals(cache.getStatus()))
                .filter(cache -> cache.getLatitude() != null && cache.getLongitude() != null)
                .map(cache -> new AddressCoordinateService.Coordinate(cache.getLatitude(), cache.getLongitude()))
                .orElse(null);
    }

    private boolean hasPersistentFailedCache(String addressHash) {
        return medicalGeocodeCacheRepository.findByAddressHash(addressHash)
                .map(cache -> CACHE_STATUS_FAILED.equals(cache.getStatus()))
                .orElse(false);
    }

    private void savePersistentGeocodeCache(String addressHash,
                                            String normalizedAddress,
                                            AddressCoordinateService.Coordinate resolved) {
        MedicalGeocodeCache cache = medicalGeocodeCacheRepository.findByAddressHash(addressHash)
                .orElseGet(MedicalGeocodeCache::new);
        cache.setAddressHash(addressHash);
        cache.setNormalizedAddress(normalizedAddress);
        cache.setAttemptCount((cache.getAttemptCount() == null ? 0 : cache.getAttemptCount()) + 1);
        cache.setLastTriedAt(LocalDateTime.now());
        if (resolved != null) {
            cache.setStatus(CACHE_STATUS_SUCCESS);
            cache.setLatitude(resolved.getLatitude());
            cache.setLongitude(resolved.getLongitude());
            cache.setLastError(null);
        } else {
            cache.setStatus(CACHE_STATUS_FAILED);
            cache.setLastError(ERR_COORDINATE_NOT_RESOLVED);
        }
        medicalGeocodeCacheRepository.save(cache);
    }

    private void publishProgress(ImportProgressListener listener, ImportProgressSnapshot snapshot) {
        if (listener == null || snapshot == null) {
            return;
        }
        listener.onProgress(snapshot);
    }

    private String buildRegionAddress(String sidoName, String sigunguName) {
        String sido = normalizeText(sidoName);
        String sigungu = normalizeText(sigunguName);
        if (!StringUtils.hasText(sido) && !StringUtils.hasText(sigungu)) {
            return null;
        }
        if (!StringUtils.hasText(sigungu)) {
            return sido;
        }
        if (!StringUtils.hasText(sido)) {
            return sigungu;
        }
        return (sido + " " + sigungu).trim();
    }

    private String stripFloorAndUnitDetail(String address) {
        String normalized = normalizeText(address);
        if (!StringUtils.hasText(normalized)) {
            return null;
        }

        // Geocode precision fallback: remove floor/unit suffixes like "3층", "5층일부", "7~11층", "B1~B2층", "101호".
        // Geocode 보정: 층/호 상세를 제거해 도로명주소 본체 기준으로 재시도한다.
        String compact = normalized
                .replaceAll("\\([^)]*\\)", " ")
                .replaceAll("\\b(?:지하\\s*\\d+\\s*~\\s*지하\\s*\\d+|지하\\s*\\d+|B\\s*\\d+\\s*~\\s*B\\s*\\d+|B\\s*\\d+|\\d+\\s*~\\s*\\d+|\\d+)\\s*층(?:일부)?\\b", " ")
                .replaceAll("\\b\\d+\\s*호\\b", " ")
                .replaceAll("\\s+", " ")
                .trim();
        return StringUtils.hasText(compact) ? compact : normalized;
    }

    private Double calculateDistanceKm(double lat1, double lng1, Double lat2, Double lng2) {
        if (lat2 == null || lng2 == null) {
            return null;
        }
        double earthRadiusKm = 6371.0d;
        double dLat = Math.toRadians(lat2 - lat1);
        double dLng = Math.toRadians(lng2 - lng1);
        double a = Math.sin(dLat / 2) * Math.sin(dLat / 2)
                + Math.cos(Math.toRadians(lat1)) * Math.cos(Math.toRadians(lat2))
                * Math.sin(dLng / 2) * Math.sin(dLng / 2);
        double c = 2 * Math.atan2(Math.sqrt(a), Math.sqrt(1 - a));
        return Math.round((earthRadiusKm * c) * 1000d) / 1000d;
    }

    private static class MedicalLocationInfo {
        private String roadAddress;
        private String departmentName;
        private LocalDate openedAt;
        private String sidoName;
        private String sigunguName;
    }

    private class MedicalAccumulator {
        private final String institutionCode;
        private String institutionName;
        private String institutionType;
        private String sidoName;
        private String sigunguName;
        private int totalEquipmentCount;
        private final Set<String> equipmentTypeNames = new HashSet<>();
        private final Set<String> modelNames = new HashSet<>();
        private final Map<String, Integer> categoryWeightedCount = new HashMap<>();
        private final List<EquipmentRow> equipmentRows = new ArrayList<>();

        private MedicalAccumulator(String institutionCode) {
            this.institutionCode = institutionCode;
        }

        private void absorb(CSVRecord row) {
            if (!StringUtils.hasText(institutionName)) {
                institutionName = normalizeText(getString(row, COL_INSTITUTION_NAME));
            }
            if (!StringUtils.hasText(institutionType)) {
                institutionType = normalizeText(getString(row, COL_INSTITUTION_TYPE));
            }
            if (!StringUtils.hasText(sidoName)) {
                sidoName = normalizeText(getString(row, COL_SIDO_NAME));
            }
            if (!StringUtils.hasText(sigunguName)) {
                sigunguName = normalizeText(getString(row, COL_SIGUNGU_NAME));
            }

            String equipmentTypeName = normalizeText(getString(row, COL_EQUIPMENT_TYPE_NAME));
            String modelName = normalizeText(getString(row, COL_MODEL_NAME));
            Integer equipmentCount = getInt(row, COL_EQUIPMENT_COUNT);

            if (StringUtils.hasText(equipmentTypeName)) {
                equipmentTypeNames.add(equipmentTypeName);
            }
            if (StringUtils.hasText(modelName)) {
                modelNames.add(modelName);
            }
            totalEquipmentCount += Math.max(0, equipmentCount == null ? 0 : equipmentCount);

            String categoryName = normalizeText(getString(row, COL_EQUIPMENT_CATEGORY_NAME));
            String categoryCode = normalizeText(getString(row, COL_EQUIPMENT_CATEGORY_CODE));
            if (StringUtils.hasText(categoryName) || StringUtils.hasText(categoryCode)) {
                String key = (categoryName == null ? "" : categoryName) + "|" + (categoryCode == null ? "" : categoryCode);
                categoryWeightedCount.merge(key, Math.max(1, equipmentCount == null ? 0 : equipmentCount), Integer::sum);
            }

            equipmentRows.add(EquipmentRow.builder()
                    .equipmentCategoryName(categoryName)
                    .equipmentCategoryCode(categoryCode)
                    .equipmentTypeName(equipmentTypeName)
                    .equipmentTypeCode(normalizeText(getString(row, COL_EQUIPMENT_TYPE_CODE)))
                    .modelName(modelName)
                    .permitNo(normalizeText(getString(row, COL_PERMIT_NO)))
                    .equipmentCount(Math.max(0, equipmentCount == null ? 0 : equipmentCount))
                    .build());
        }

        private String resolvePrimaryCategoryName() {
            if (categoryWeightedCount.isEmpty()) {
                return null;
            }
            return categoryWeightedCount.entrySet().stream()
                    .max(Map.Entry.comparingByValue())
                    .map(entry -> splitCategory(entry.getKey())[0])
                    .orElse(null);
        }

        private String resolvePrimaryCategoryCode() {
            if (categoryWeightedCount.isEmpty()) {
                return null;
            }
            return categoryWeightedCount.entrySet().stream()
                    .max(Map.Entry.comparingByValue())
                    .map(entry -> splitCategory(entry.getKey())[1])
                    .orElse(null);
        }

        private String[] splitCategory(String key) {
            String[] tokens = key.split("\\|", -1);
            String name = tokens.length > 0 && StringUtils.hasText(tokens[0]) ? tokens[0] : null;
            String code = tokens.length > 1 && StringUtils.hasText(tokens[1]) ? tokens[1] : null;
            return new String[]{name, code};
        }
    }

    @lombok.Builder
    private static class EquipmentRow {
        private String equipmentCategoryName;
        private String equipmentCategoryCode;
        private String equipmentTypeName;
        private String equipmentTypeCode;
        private String modelName;
        private String permitNo;
        private Integer equipmentCount;
    }

    private static class AggregationBundle {
        private final Map<String, MedicalLocationInfo> locationByInstitutionCode;
        private final Map<String, MedicalAccumulator> accumulatorByInstitutionCode;

        private AggregationBundle(Map<String, MedicalLocationInfo> locationByInstitutionCode,
                                  Map<String, MedicalAccumulator> accumulatorByInstitutionCode) {
            this.locationByInstitutionCode = locationByInstitutionCode;
            this.accumulatorByInstitutionCode = accumulatorByInstitutionCode;
        }
    }

    private static class GeocodeCounter {
        private final int maxApiCalls;
        private int apiCallCount;
        private int successCount;

        private GeocodeCounter(int maxApiCalls) {
            this.maxApiCalls = Math.max(1, maxApiCalls);
        }
    }

    private static class QueueBatchResult {
        private final int processedCount;
        private final int savedLotCount;

        private QueueBatchResult(int processedCount, int savedLotCount) {
            this.processedCount = processedCount;
            this.savedLotCount = savedLotCount;
        }
    }

    public static class DistributedBackfillChunkResult {
        private final int claimedCount;
        private final int processedCount;
        private final int savedLotCount;
        private final int geocodeApiCallCount;
        private final long claimableRemaining;
        private final long activeLeaseCount;

        public DistributedBackfillChunkResult(int claimedCount,
                                              int processedCount,
                                              int savedLotCount,
                                              int geocodeApiCallCount,
                                              long claimableRemaining,
                                              long activeLeaseCount) {
            this.claimedCount = claimedCount;
            this.processedCount = processedCount;
            this.savedLotCount = savedLotCount;
            this.geocodeApiCallCount = geocodeApiCallCount;
            this.claimableRemaining = claimableRemaining;
            this.activeLeaseCount = activeLeaseCount;
        }

        public int getClaimedCount() {
            return claimedCount;
        }

        public int getProcessedCount() {
            return processedCount;
        }

        public int getSavedLotCount() {
            return savedLotCount;
        }

        public int getGeocodeApiCallCount() {
            return geocodeApiCallCount;
        }

        public long getClaimableRemaining() {
            return claimableRemaining;
        }

        public long getActiveLeaseCount() {
            return activeLeaseCount;
        }
    }

    public static class ImportResult {
        private final String csvPath;
        private final String locationCsvPath;
        private final int importedCount;
        private final int geocodedAddressCount;
        private final int importedEquipmentRowCount;
        private final int geocodeApiCallCount;

        public ImportResult(String csvPath,
                            String locationCsvPath,
                            int importedCount,
                            int geocodedAddressCount,
                            int importedEquipmentRowCount,
                            int geocodeApiCallCount) {
            this.csvPath = csvPath;
            this.locationCsvPath = locationCsvPath;
            this.importedCount = importedCount;
            this.geocodedAddressCount = geocodedAddressCount;
            this.importedEquipmentRowCount = importedEquipmentRowCount;
            this.geocodeApiCallCount = geocodeApiCallCount;
        }

        public String getCsvPath() {
            return csvPath;
        }

        public String getLocationCsvPath() {
            return locationCsvPath;
        }

        public int getImportedCount() {
            return importedCount;
        }

        public int getGeocodedAddressCount() {
            return geocodedAddressCount;
        }

        public int getImportedEquipmentRowCount() {
            return importedEquipmentRowCount;
        }

        public int getGeocodeApiCallCount() {
            return geocodeApiCallCount;
        }
    }

    @lombok.Builder
    public static class ImportProgressSnapshot {
        private String phase;
        private String message;
        private Integer totalLots;
        private Integer processedLots;
        private Integer savedLots;
        private Integer totalEquipmentRows;
        private Integer savedEquipmentRows;
        private Integer geocodeApiCallCount;
        private Integer geocodedAddressCount;

        public String getPhase() {
            return phase;
        }

        public String getMessage() {
            return message;
        }

        public Integer getTotalLots() {
            return totalLots;
        }

        public Integer getProcessedLots() {
            return processedLots;
        }

        public Integer getSavedLots() {
            return savedLots;
        }

        public Integer getTotalEquipmentRows() {
            return totalEquipmentRows;
        }

        public Integer getSavedEquipmentRows() {
            return savedEquipmentRows;
        }

        public Integer getGeocodeApiCallCount() {
            return geocodeApiCallCount;
        }

        public Integer getGeocodedAddressCount() {
            return geocodedAddressCount;
        }
    }

    @FunctionalInterface
    public interface ImportProgressListener {
        void onProgress(ImportProgressSnapshot snapshot);
    }

    public static class CoordinateCoverage {
        private final long totalLots;
        private final long joinableLots;
        private final long joinableLotsWithCoordinate;
        private final long unresolvedByLocationCsv;
        private final long joinableMissingCoordinate;

        public CoordinateCoverage(long totalLots,
                                  long joinableLots,
                                  long joinableLotsWithCoordinate,
                                  long unresolvedByLocationCsv,
                                  long joinableMissingCoordinate) {
            this.totalLots = totalLots;
            this.joinableLots = joinableLots;
            this.joinableLotsWithCoordinate = joinableLotsWithCoordinate;
            this.unresolvedByLocationCsv = unresolvedByLocationCsv;
            this.joinableMissingCoordinate = joinableMissingCoordinate;
        }

        public long getTotalLots() {
            return totalLots;
        }

        public long getJoinableLots() {
            return joinableLots;
        }

        public long getJoinableLotsWithCoordinate() {
            return joinableLotsWithCoordinate;
        }

        public long getUnresolvedByLocationCsv() {
            return unresolvedByLocationCsv;
        }

        public long getJoinableMissingCoordinate() {
            return joinableMissingCoordinate;
        }
    }
}
