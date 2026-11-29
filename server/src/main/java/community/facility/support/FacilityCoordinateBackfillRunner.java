package community.facility.support;

import community.common.location.service.AddressCoordinateService;
import lombok.Builder;
import lombok.Getter;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.util.StringUtils;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.Executor;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.BiConsumer;
import java.util.function.BiFunction;
import java.util.function.Consumer;
import java.util.function.Function;
import java.util.function.LongSupplier;
import java.util.function.Predicate;

/**
 * 시설 4종(주차장·화장실·도서관·대피소)의 좌표 누락 백필 공통 실행기.
 */
@Slf4j
@RequiredArgsConstructor
public class FacilityCoordinateBackfillRunner {
    private final AddressCoordinateService addressCoordinateService;

    public <T> RunTriggerResult triggerAfterImport(BackfillSpec<T> spec, String csvPath) {
        long estimatedTargetCount = spec.getCountMissingRows().getAsLong();
        if (!spec.isGeocodeEnabled()) {
            log.info("{} coordinate backfill disabled. csvPath={}", spec.getFacilityName(), csvPath);
            return new RunTriggerResult(false, estimatedTargetCount);
        }
        if (estimatedTargetCount <= 0) {
            log.info("{} coordinate backfill skipped: no missing rows. csvPath={}", spec.getFacilityName(), csvPath);
            return new RunTriggerResult(false, 0);
        }
        if (!spec.getRunning().compareAndSet(false, true)) {
            log.info("{} coordinate backfill already running. csvPath={}", spec.getFacilityName(), csvPath);
            return new RunTriggerResult(false, estimatedTargetCount);
        }

        spec.getExecutor().execute(() -> {
            try {
                runBackfill(spec, csvPath);
            } finally {
                spec.getRunning().set(false);
            }
        });
        return new RunTriggerResult(true, estimatedTargetCount);
    }

    private <T> void runBackfill(BackfillSpec<T> spec, String csvPath) {
        long targetRows = spec.getCountMissingRows().getAsLong();
        if (targetRows <= 0) {
            log.info("{} coordinate backfill skipped: no missing rows. csvPath={}", spec.getFacilityName(), csvPath);
            return;
        }

        int effectiveBatchSize = Math.max(1, spec.getBatchSize());
        int maxApiCalls = spec.getMaxApiCallsPerRun();
        int apiCalls = 0;
        int success = 0;
        int failure = 0;
        int skippedNoAddress = 0;
        long lastSeenId = 0L;
        Map<String, AddressCoordinateService.Coordinate> coordinateCache = new HashMap<>();
        Map<String, Boolean> failureCache = new HashMap<>();

        log.info("{} coordinate backfill started. targetRows={}, csvPath={}", spec.getFacilityName(), targetRows, csvPath);

        while (apiCalls < maxApiCalls) {
            List<Long> chunkIds = spec.getFindMissingIdsAfter().apply(lastSeenId, PageRequest.of(0, effectiveBatchSize));
            if (chunkIds.isEmpty()) {
                break;
            }
            lastSeenId = chunkIds.get(chunkIds.size() - 1);
            List<T> chunkEntities = spec.getFindAllByIds().apply(chunkIds);
            List<T> toUpdate = new ArrayList<>();

            for (T entity : chunkEntities) {
                if (spec.getHasCoordinates().test(entity)) {
                    continue;
                }

                String primaryAddress = spec.getPrimaryAddressExtractor().apply(entity);
                String secondaryAddress = spec.getSecondaryAddressExtractor() == null
                        ? null
                        : spec.getSecondaryAddressExtractor().apply(entity);
                String chosenAddress = addressCoordinateService.choosePrimaryAddress(primaryAddress, secondaryAddress);
                if (!StringUtils.hasText(chosenAddress)) {
                    skippedNoAddress++;
                    continue;
                }

                AddressCoordinateService.Coordinate resolved = coordinateCache.get(chosenAddress);
                if (resolved == null && !Boolean.TRUE.equals(failureCache.get(chosenAddress))) {
                    if (apiCalls >= maxApiCalls) {
                        log.warn("{} coordinate backfill reached API call cap. cap={}", spec.getFacilityName(), maxApiCalls);
                        break;
                    }

                    resolved = addressCoordinateService.resolve(primaryAddress, secondaryAddress);
                    apiCalls++;
                    if (resolved == null) {
                        failureCache.put(chosenAddress, true);
                    } else {
                        coordinateCache.put(chosenAddress, resolved);
                    }
                    sleepThrottle(spec.getFacilityName(), spec.getThrottleMs());
                }

                if (resolved != null) {
                    spec.getCoordinateApplier().accept(entity, resolved);
                    toUpdate.add(entity);
                    success++;
                } else {
                    failure++;
                }
            }

            if (!toUpdate.isEmpty()) {
                spec.getSaveAll().accept(toUpdate);
            }

            if (apiCalls >= maxApiCalls) {
                break;
            }
        }

        log.info("{} coordinate backfill completed. targetRows={}, success={}, failure={}, skippedNoAddress={}, apiCalls={}, csvPath={}",
                spec.getFacilityName(), targetRows, success, failure, skippedNoAddress, apiCalls, csvPath);
    }

    private void sleepThrottle(String facilityName, long throttleMs) {
        if (throttleMs <= 0) {
            return;
        }
        try {
            Thread.sleep(throttleMs);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            log.warn("{} coordinate backfill interrupted during throttle sleep", facilityName);
        }
    }

    @Getter
    @Builder
    public static class BackfillSpec<T> {
        private final String facilityName;
        private final Executor executor;
        private final AtomicBoolean running;
        private final boolean geocodeEnabled;
        private final int batchSize;
        private final long throttleMs;
        private final int maxApiCallsPerRun;
        private final LongSupplier countMissingRows;
        private final BiFunction<Long, Pageable, List<Long>> findMissingIdsAfter;
        private final Function<List<Long>, List<T>> findAllByIds;
        private final Consumer<List<T>> saveAll;
        private final Predicate<T> hasCoordinates;
        private final Function<T, String> primaryAddressExtractor;
        private final Function<T, String> secondaryAddressExtractor;
        private final BiConsumer<T, AddressCoordinateService.Coordinate> coordinateApplier;
    }

    @Getter
    @RequiredArgsConstructor
    public static class RunTriggerResult {
        private final boolean geocodeJobStarted;
        private final long estimatedTargetCount;
    }
}
