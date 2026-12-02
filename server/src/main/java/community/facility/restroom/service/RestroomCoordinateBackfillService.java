package community.facility.restroom.service;

import community.common.location.service.AddressCoordinateService;
import community.facility.restroom.entity.RestroomLot;
import community.facility.restroom.repository.RestroomLotRepository;
import community.facility.support.FacilityCoordinateBackfillRunner;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.util.concurrent.Executor;
import java.util.concurrent.atomic.AtomicBoolean;

@Service
@RequiredArgsConstructor
public class RestroomCoordinateBackfillService {
    private final RestroomLotRepository restroomLotRepository;
    private final AddressCoordinateService addressCoordinateService;

    @Qualifier("restroomGeocodeExecutor")
    private final Executor restroomGeocodeExecutor;

    @Value("${restroom.geocode.enabled:true}")
    private boolean geocodeEnabled;

    @Value("${restroom.geocode.batch-size:500}")
    private int batchSize;

    @Value("${restroom.geocode.throttle-ms:120}")
    private long throttleMs;

    @Value("${restroom.geocode.max-api-calls-per-run:25000}")
    private int maxApiCallsPerRun;

    private final AtomicBoolean running = new AtomicBoolean(false);

    public TriggerResult triggerAfterImport(String csvPath) {
        FacilityCoordinateBackfillRunner runner = new FacilityCoordinateBackfillRunner(addressCoordinateService);
        FacilityCoordinateBackfillRunner.BackfillSpec<RestroomLot> spec =
                FacilityCoordinateBackfillRunner.BackfillSpec.<RestroomLot>builder()
                        .facilityName("Restroom")
                        .executor(restroomGeocodeExecutor)
                        .running(running)
                        .geocodeEnabled(geocodeEnabled)
                        .batchSize(batchSize)
                        .throttleMs(throttleMs)
                        .maxApiCallsPerRun(maxApiCallsPerRun)
                        .countMissingRows(restroomLotRepository::countMissingCoordinateRows)
                        .findMissingIdsAfter(restroomLotRepository::findMissingCoordinateIdsAfter)
                        .findAllByIds(restroomLotRepository::findAllById)
                        .saveAll(restroomLotRepository::saveAll)
                        .hasCoordinates(lot -> lot.getLatitude() != null && lot.getLongitude() != null)
                        .primaryAddressExtractor(RestroomLot::getRoadAddress)
                        .secondaryAddressExtractor(RestroomLot::getLotAddress)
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
