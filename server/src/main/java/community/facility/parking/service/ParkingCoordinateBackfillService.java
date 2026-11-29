package community.facility.parking.service;

import community.common.location.service.AddressCoordinateService;
import community.facility.parking.entity.ParkingLot;
import community.facility.parking.repository.ParkingLotRepository;
import community.facility.support.FacilityCoordinateBackfillRunner;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.util.concurrent.Executor;
import java.util.concurrent.atomic.AtomicBoolean;

@Service
@RequiredArgsConstructor
public class ParkingCoordinateBackfillService {
    private final ParkingLotRepository parkingLotRepository;
    private final AddressCoordinateService addressCoordinateService;

    @Qualifier("parkingGeocodeExecutor")
    private final Executor parkingGeocodeExecutor;

    @Value("${parking.geocode.enabled:true}")
    private boolean geocodeEnabled;

    @Value("${parking.geocode.batch-size:500}")
    private int batchSize;

    @Value("${parking.geocode.throttle-ms:120}")
    private long throttleMs;

    @Value("${parking.geocode.max-api-calls-per-run:25000}")
    private int maxApiCallsPerRun;

    private final AtomicBoolean running = new AtomicBoolean(false);

    public TriggerResult triggerAfterImport(String csvPath) {
        FacilityCoordinateBackfillRunner runner = new FacilityCoordinateBackfillRunner(addressCoordinateService);
        FacilityCoordinateBackfillRunner.BackfillSpec<ParkingLot> spec =
                FacilityCoordinateBackfillRunner.BackfillSpec.<ParkingLot>builder()
                        .facilityName("Parking")
                        .executor(parkingGeocodeExecutor)
                        .running(running)
                        .geocodeEnabled(geocodeEnabled)
                        .batchSize(batchSize)
                        .throttleMs(throttleMs)
                        .maxApiCallsPerRun(maxApiCallsPerRun)
                        .countMissingRows(parkingLotRepository::countMissingCoordinateRows)
                        .findMissingIdsAfter(parkingLotRepository::findMissingCoordinateIdsAfter)
                        .findAllByIds(parkingLotRepository::findAllById)
                        .saveAll(parkingLotRepository::saveAll)
                        .hasCoordinates(lot -> lot.getLatitude() != null && lot.getLongitude() != null)
                        .primaryAddressExtractor(ParkingLot::getRoadAddress)
                        .secondaryAddressExtractor(ParkingLot::getLotAddress)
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
