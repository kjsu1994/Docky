package community.facility.library.service;

import community.common.location.service.AddressCoordinateService;
import community.facility.library.entity.LibraryLot;
import community.facility.library.repository.LibraryLotRepository;
import community.facility.support.FacilityCoordinateBackfillRunner;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.util.concurrent.Executor;
import java.util.concurrent.atomic.AtomicBoolean;

@Service
@RequiredArgsConstructor
public class LibraryCoordinateBackfillService {
    private final LibraryLotRepository libraryLotRepository;
    private final AddressCoordinateService addressCoordinateService;

    @Qualifier("libraryGeocodeExecutor")
    private final Executor libraryGeocodeExecutor;

    @Value("${library.geocode.enabled:true}")
    private boolean geocodeEnabled;

    @Value("${library.geocode.batch-size:500}")
    private int batchSize;

    @Value("${library.geocode.throttle-ms:120}")
    private long throttleMs;

    @Value("${library.geocode.max-api-calls-per-run:25000}")
    private int maxApiCallsPerRun;

    private final AtomicBoolean running = new AtomicBoolean(false);

    public TriggerResult triggerAfterImport(String csvPath) {
        FacilityCoordinateBackfillRunner runner = new FacilityCoordinateBackfillRunner(addressCoordinateService);
        FacilityCoordinateBackfillRunner.BackfillSpec<LibraryLot> spec =
                FacilityCoordinateBackfillRunner.BackfillSpec.<LibraryLot>builder()
                        .facilityName("Library")
                        .executor(libraryGeocodeExecutor)
                        .running(running)
                        .geocodeEnabled(geocodeEnabled)
                        .batchSize(batchSize)
                        .throttleMs(throttleMs)
                        .maxApiCallsPerRun(maxApiCallsPerRun)
                        .countMissingRows(libraryLotRepository::countMissingCoordinateRows)
                        .findMissingIdsAfter(libraryLotRepository::findMissingCoordinateIdsAfter)
                        .findAllByIds(libraryLotRepository::findAllById)
                        .saveAll(libraryLotRepository::saveAll)
                        .hasCoordinates(lot -> lot.getLatitude() != null && lot.getLongitude() != null)
                        .primaryAddressExtractor(LibraryLot::getRoadAddress)
                        .secondaryAddressExtractor(null)
                        .coordinateApplier((lot, coord) -> {
                            lot.setLatitude(coord.getLatitude());
                            lot.setLongitude(coord.getLongitude());
                        })
                        .build();
        FacilityCoordinateBackfillRunner.RunTriggerResult result = runner.triggerAfterImport(spec, csvPath);
        return new TriggerResult(result.isGeocodeJobStarted(), result.getEstimatedTargetCount());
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
