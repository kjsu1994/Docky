package community.facility.bunker.service;

import community.common.location.service.AddressCoordinateService;
import community.facility.bunker.entity.BunkerLot;
import community.facility.bunker.repository.BunkerLotRepository;
import community.facility.support.FacilityCoordinateBackfillRunner;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.util.concurrent.Executor;
import java.util.concurrent.atomic.AtomicBoolean;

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
        FacilityCoordinateBackfillRunner runner = new FacilityCoordinateBackfillRunner(addressCoordinateService);
        FacilityCoordinateBackfillRunner.BackfillSpec<BunkerLot> spec =
                FacilityCoordinateBackfillRunner.BackfillSpec.<BunkerLot>builder()
                        .facilityName("Bunker")
                        .executor(bunkerGeocodeExecutor)
                        .running(running)
                        .geocodeEnabled(geocodeEnabled)
                        .batchSize(batchSize)
                        .throttleMs(throttleMs)
                        .maxApiCallsPerRun(maxApiCallsPerRun)
                        .countMissingRows(bunkerLotRepository::countMissingCoordinateRows)
                        .findMissingIdsAfter(bunkerLotRepository::findMissingCoordinateIdsAfter)
                        .findAllByIds(bunkerLotRepository::findAllById)
                        .saveAll(bunkerLotRepository::saveAll)
                        .hasCoordinates(lot -> lot.getLatitude() != null && lot.getLongitude() != null)
                        .primaryAddressExtractor(BunkerLot::getRoadAddress)
                        .secondaryAddressExtractor(BunkerLot::getFullAddress)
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
