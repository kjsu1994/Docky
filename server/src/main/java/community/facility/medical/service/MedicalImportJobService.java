package community.facility.medical.service;

import community.facility.medical.dto.MedicalDto;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicReference;

@Slf4j
@Service
public class MedicalImportJobService {
    private final MedicalService medicalService;
    private final int maxAutoRounds;
    private final ExecutorService executor = Executors.newSingleThreadExecutor(r -> {
        Thread t = new Thread(r, "medical-import-worker");
        t.setDaemon(true);
        return t;
    });
    private final AtomicReference<MedicalDto.ImportJobResponse> current = new AtomicReference<>(
            MedicalDto.ImportJobResponse.builder()
                    .status("IDLE")
                    .message("No medical import job has been started.")
                    .build()
    );

    public MedicalImportJobService(MedicalService medicalService,
                                   @Value("${medical.csv.auto-repeat.max-rounds:30}") int maxAutoRounds) {
        this.medicalService = medicalService;
        this.maxAutoRounds = Math.max(1, maxAutoRounds);
    }

    public synchronized MedicalDto.ImportJobResponse start(String csvPath, String locationCsvPath) {
        MedicalDto.ImportJobResponse snapshot = current.get();
        if ("RUNNING".equals(snapshot.getStatus())) {
            return snapshot;
        }

        LocalDateTime startedAt = LocalDateTime.now();
        MedicalDto.ImportJobResponse started = MedicalDto.ImportJobResponse.builder()
                .status("RUNNING")
                .phase("STARTING")
                .csvPath(csvPath)
                .locationCsvPath(locationCsvPath)
                .message("Medical CSV import started.")
                .startedAt(startedAt)
                .build();
        current.set(started);

        executor.submit(() -> runImportLoop(csvPath, locationCsvPath, startedAt));
        return started;
    }

    public MedicalDto.ImportJobResponse getStatus() {
        return current.get();
    }

    private void runImportLoop(String csvPath, String locationCsvPath, LocalDateTime startedAt) {
        try {
            int round = 0;
            long previousJoinableWithCoordinate = -1L;
            MedicalService.ImportResult lastResult = null;
            MedicalService.ImportResult firstRoundImportResult = null;
            MedicalService.CoordinateCoverage lastCoverage = null;
            int cumulativeGeocodedAddressCount = 0;
            int cumulativeGeocodeApiCallCount = 0;

            while (round < maxAutoRounds) {
                round++;
                final int currentRound = round;
                final boolean fullImportRound = currentRound == 1;
                MedicalService.ImportResult roundResult = fullImportRound
                        ? medicalService.importFromCsv(csvPath, locationCsvPath, snapshot -> {
                    MedicalDto.ImportJobResponse prev = current.get();
                    Integer importedCount = fullImportRound
                            ? snapshot.getSavedLots()
                            : (prev == null ? null : prev.getImportedCount());
                    Integer importedEquipmentRowCount = fullImportRound
                            ? snapshot.getSavedEquipmentRows()
                            : (prev == null ? null : prev.getImportedEquipmentRowCount());
                    current.set(MedicalDto.ImportJobResponse.builder()
                            .status("RUNNING")
                            .phase(snapshot.getPhase())
                            .csvPath(csvPath)
                            .locationCsvPath(locationCsvPath)
                            .round(currentRound)
                            .importedCount(importedCount)
                            .geocodedAddressCount(snapshot.getGeocodedAddressCount())
                            .geocodeApiCallCount(snapshot.getGeocodeApiCallCount())
                            .importedEquipmentRowCount(importedEquipmentRowCount)
                            .progressTotalLots(snapshot.getTotalLots())
                            .progressProcessedLots(snapshot.getProcessedLots())
                            .progressSavedLots(snapshot.getSavedLots())
                            .progressTotalEquipmentRows(snapshot.getTotalEquipmentRows())
                            .progressSavedEquipmentRows(snapshot.getSavedEquipmentRows())
                            .message(snapshot.getMessage())
                            .startedAt(prev != null ? prev.getStartedAt() : startedAt)
                            .build());
                })
                        : medicalService.backfillMissingCoordinates(snapshot -> {
                    MedicalDto.ImportJobResponse prev = current.get();
                    current.set(MedicalDto.ImportJobResponse.builder()
                            .status("RUNNING")
                            .phase(snapshot.getPhase())
                            .csvPath(csvPath)
                            .locationCsvPath(locationCsvPath)
                            .round(currentRound)
                            .importedCount(prev == null ? null : prev.getImportedCount())
                            .geocodedAddressCount(snapshot.getGeocodedAddressCount())
                            .geocodeApiCallCount(snapshot.getGeocodeApiCallCount())
                            .importedEquipmentRowCount(prev == null ? null : prev.getImportedEquipmentRowCount())
                            .progressTotalLots(snapshot.getTotalLots())
                            .progressProcessedLots(snapshot.getProcessedLots())
                            .progressSavedLots(snapshot.getSavedLots())
                            .progressTotalEquipmentRows(snapshot.getTotalEquipmentRows())
                            .progressSavedEquipmentRows(snapshot.getSavedEquipmentRows())
                            .message(snapshot.getMessage())
                            .startedAt(prev != null ? prev.getStartedAt() : startedAt)
                            .build());
                });
                lastResult = roundResult;
                if (fullImportRound) {
                    firstRoundImportResult = roundResult;
                }
                cumulativeGeocodedAddressCount += (roundResult == null ? 0 : roundResult.getGeocodedAddressCount());
                cumulativeGeocodeApiCallCount += (roundResult == null ? 0 : roundResult.getGeocodeApiCallCount());
                lastCoverage = medicalService.getCoordinateCoverage();

                boolean allJoinableResolved = lastCoverage.getJoinableMissingCoordinate() == 0L;
                boolean noProgress = previousJoinableWithCoordinate >= 0L
                        && lastCoverage.getJoinableLotsWithCoordinate() <= previousJoinableWithCoordinate;

                if (allJoinableResolved || noProgress) {
                    break;
                }
                previousJoinableWithCoordinate = lastCoverage.getJoinableLotsWithCoordinate();
            }

            String message;
            if (lastCoverage == null) {
                message = "Medical CSV import completed.";
            } else if (lastCoverage.getJoinableMissingCoordinate() == 0L) {
                message = "Medical CSV auto-repeat stopped: all joinable hospitals are coordinate-resolved.";
            } else if (round >= maxAutoRounds) {
                message = "Medical CSV auto-repeat stopped: reached max rounds.";
            } else {
                message = "Medical CSV auto-repeat stopped: no further coordinate gain detected.";
            }

            MedicalDto.ImportJobResponse done = MedicalDto.ImportJobResponse.builder()
                    .status("SUCCEEDED")
                    .phase("COMPLETED")
                    .csvPath(lastResult == null ? csvPath : lastResult.getCsvPath())
                    .locationCsvPath(lastResult == null ? locationCsvPath : lastResult.getLocationCsvPath())
                    .round(round)
                    .importedCount(firstRoundImportResult == null ? (lastResult == null ? null : lastResult.getImportedCount()) : firstRoundImportResult.getImportedCount())
                    .geocodedAddressCount(cumulativeGeocodedAddressCount)
                    .geocodeApiCallCount(cumulativeGeocodeApiCallCount)
                    .importedEquipmentRowCount(firstRoundImportResult == null ? (lastResult == null ? null : lastResult.getImportedEquipmentRowCount()) : firstRoundImportResult.getImportedEquipmentRowCount())
                    .progressTotalLots(lastCoverage == null ? null : Math.toIntExact(Math.min(Integer.MAX_VALUE, lastCoverage.getJoinableLots())))
                    .progressProcessedLots(lastCoverage == null ? null : Math.toIntExact(Math.min(Integer.MAX_VALUE, lastCoverage.getJoinableLots())))
                    .progressSavedLots(lastCoverage == null ? null : Math.toIntExact(Math.min(Integer.MAX_VALUE, lastCoverage.getJoinableLotsWithCoordinate())))
                    .progressTotalEquipmentRows(firstRoundImportResult == null ? (lastResult == null ? null : lastResult.getImportedEquipmentRowCount()) : firstRoundImportResult.getImportedEquipmentRowCount())
                    .progressSavedEquipmentRows(firstRoundImportResult == null ? (lastResult == null ? null : lastResult.getImportedEquipmentRowCount()) : firstRoundImportResult.getImportedEquipmentRowCount())
                    .totalLots(lastCoverage == null ? null : lastCoverage.getTotalLots())
                    .joinableLots(lastCoverage == null ? null : lastCoverage.getJoinableLots())
                    .joinableLotsWithCoordinate(lastCoverage == null ? null : lastCoverage.getJoinableLotsWithCoordinate())
                    .unresolvedByLocationCsv(lastCoverage == null ? null : lastCoverage.getUnresolvedByLocationCsv())
                    .joinableMissingCoordinate(lastCoverage == null ? null : lastCoverage.getJoinableMissingCoordinate())
                    .message(message)
                    .startedAt(startedAt)
                    .finishedAt(LocalDateTime.now())
                    .build();
            current.set(done);

            log.info("Medical async import completed. round={}, importedCount={}, geocodedAddressCount={}, equipmentRows={}, joinableMissingCoordinate={}",
                    round,
                    lastResult == null ? null : lastResult.getImportedCount(),
                    lastResult == null ? null : lastResult.getGeocodedAddressCount(),
                    lastResult == null ? null : lastResult.getImportedEquipmentRowCount(),
                    lastCoverage == null ? null : lastCoverage.getJoinableMissingCoordinate());
        } catch (Exception e) {
            log.error("Medical async import failed. csvPath={}, locationCsvPath={}", csvPath, locationCsvPath, e);
            MedicalDto.ImportJobResponse prev = current.get();
            String rootCause = buildRootCauseMessage(e);
            MedicalDto.ImportJobResponse failed = MedicalDto.ImportJobResponse.builder()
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
                    .message(rootCause)
                    .startedAt(prev == null ? startedAt : prev.getStartedAt())
                    .finishedAt(LocalDateTime.now())
                    .build();
            current.set(failed);
        }
    }

    private String buildRootCauseMessage(Throwable throwable) {
        Throwable cursor = throwable;
        while (cursor.getCause() != null && cursor.getCause() != cursor) {
            cursor = cursor.getCause();
        }
        String base = throwable.getMessage();
        String root = cursor.getMessage();
        if (root == null || root.isBlank()) {
            return base == null ? "Medical import failed." : base;
        }
        if (base == null || base.isBlank() || root.equals(base)) {
            return root;
        }
        return base + " | root_cause: " + root;
    }
}
