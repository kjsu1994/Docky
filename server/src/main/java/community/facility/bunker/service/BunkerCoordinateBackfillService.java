package community.facility.bunker.service;

import community.common.location.service.AddressCoordinateService;
import community.facility.bunker.entity.BunkerLot;
import community.facility.bunker.repository.BunkerLotRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.Executor;
import java.util.concurrent.atomic.AtomicBoolean;

@Slf4j
@Service
@RequiredArgsConstructor
public class BunkerCoordinateBackfillService {
    private final BunkerLotRepository bunkerLotRepository;
    private final AddressCoordinateService addressCoordinateService;

    @Qualifier("bunkerGeocodeExecutor")
    private final Executor bunkerGeocodeExecutor;

    @Value("${bunker.geocode.enabled:true}")
    private boolean geocodeEnabled;

    @Value("${bunker.geocode.batch-size:500}")
    private int batchSize;

    @Value("${bunker.geocode.throttle-ms:120}")
    private long throttleMs;

    @Value("${bunker.geocode.max-api-calls-per-run:25000}")
    private int maxApiCallsPerRun;

    private final AtomicBoolean running = new AtomicBoolean(false);

    public TriggerResult triggerAfterImport(String csvPath) {
        long estimatedTargetCount = bunkerLotRepository.countMissingCoordinateRows();
        if (!geocodeEnabled) {
            log.info("Bunker coordinate backfill disabled. csvPath={}", csvPath);
            return new TriggerResult(false, estimatedTargetCount);
        }
        if (estimatedTargetCount <= 0) {
            log.info("Bunker coordinate backfill skipped: no missing rows. csvPath={}", csvPath);
            return new TriggerResult(false, 0);
        }
        if (!running.compareAndSet(false, true)) {
            log.info("Bunker coordinate backfill already running. csvPath={}", csvPath);
            return new TriggerResult(false, estimatedTargetCount);
        }

        bunkerGeocodeExecutor.execute(() -> {
            try {
                runBackfill(csvPath);
            } finally {
                running.set(false);
            }
        });
        return new TriggerResult(true, estimatedTargetCount);
    }

    private void runBackfill(String csvPath) {
        long targetRows = bunkerLotRepository.countMissingCoordinateRows();
        if (targetRows <= 0) {
            log.info("Bunker coordinate backfill skipped: no missing rows. csvPath={}", csvPath);
            return;
        }

        int effectiveBatchSize = Math.max(1, batchSize);
        int apiCalls = 0;
        int success = 0;
        int failure = 0;
        int skippedNoAddress = 0;
        long lastSeenId = 0L;
        Map<String, AddressCoordinateService.Coordinate> coordinateCache = new HashMap<>();
        Map<String, Boolean> failureCache = new HashMap<>();

        log.info("Bunker coordinate backfill started. targetRows={}, csvPath={}", targetRows, csvPath);

        while (apiCalls < maxApiCallsPerRun) {
            List<Long> chunkIds = bunkerLotRepository.findMissingCoordinateIdsAfter(
                    lastSeenId,
                    PageRequest.of(0, effectiveBatchSize)
            );
            if (chunkIds.isEmpty()) {
                break;
            }
            lastSeenId = chunkIds.get(chunkIds.size() - 1);
            List<BunkerLot> chunkLots = bunkerLotRepository.findAllById(chunkIds);
            List<BunkerLot> toUpdate = new ArrayList<>();

            for (BunkerLot lot : chunkLots) {
                if (lot.getLatitude() != null && lot.getLongitude() != null) {
                    continue;
                }

                String chosenAddress = addressCoordinateService.choosePrimaryAddress(lot.getRoadAddress(), lot.getFullAddress());
                if (!StringUtils.hasText(chosenAddress)) {
                    skippedNoAddress++;
                    continue;
                }

                AddressCoordinateService.Coordinate resolved = coordinateCache.get(chosenAddress);
                if (resolved == null && !Boolean.TRUE.equals(failureCache.get(chosenAddress))) {
                    if (apiCalls >= maxApiCallsPerRun) {
                        log.warn("Bunker coordinate backfill reached API call cap. cap={}", maxApiCallsPerRun);
                        break;
                    }

                    resolved = addressCoordinateService.resolve(lot.getRoadAddress(), lot.getFullAddress());
                    apiCalls++;
                    if (resolved == null) {
                        failureCache.put(chosenAddress, true);
                    } else {
                        coordinateCache.put(chosenAddress, resolved);
                    }
                    sleepThrottle();
                }

                if (resolved != null) {
                    lot.setLatitude(resolved.getLatitude());
                    lot.setLongitude(resolved.getLongitude());
                    toUpdate.add(lot);
                    success++;
                } else {
                    failure++;
                }
            }

            if (!toUpdate.isEmpty()) {
                bunkerLotRepository.saveAll(toUpdate);
            }

            if (apiCalls >= maxApiCallsPerRun) {
                break;
            }
        }

        log.info("Bunker coordinate backfill completed. targetRows={}, success={}, failure={}, skippedNoAddress={}, apiCalls={}, csvPath={}",
                targetRows, success, failure, skippedNoAddress, apiCalls, csvPath);
    }

    private void sleepThrottle() {
        if (throttleMs <= 0) {
            return;
        }
        try {
            Thread.sleep(throttleMs);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            log.warn("Bunker coordinate backfill interrupted during throttle sleep");
        }
    }

    public static class TriggerResult {
        private final boolean geocodeJobStarted;
        private final long estimatedTargetCount;

        public TriggerResult(boolean geocodeJobStarted, long estimatedTargetCount) {
            this.geocodeJobStarted = geocodeJobStarted;
            this.estimatedTargetCount = estimatedTargetCount;
        }

        public boolean isGeocodeJobStarted() {
            return geocodeJobStarted;
        }

        public long getEstimatedTargetCount() {
            return estimatedTargetCount;
        }
    }
}
