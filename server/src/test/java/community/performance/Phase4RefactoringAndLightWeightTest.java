package community.performance;

import com.fasterxml.jackson.databind.ObjectMapper;
import community.ai.config.OllamaProperties;
import community.ai.dto.AiChatDto;
import community.ai.service.OllamaChatService;
import community.common.location.service.AddressCoordinateService;
import community.common.support.AdminAuthorityUtils;
import community.common.support.GeoDistanceUtils;
import community.common.support.HashUtils;
import community.exception.BusinessLogicException;
import community.exception.ExceptionCode;
import community.facility.parking.entity.ParkingLot;
import community.facility.support.FacilityCoordinateBackfillRunner;
import community.member.entity.Member;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

import java.util.ArrayList;
import java.util.Base64;
import java.util.List;
import java.util.concurrent.atomic.AtomicBoolean;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class Phase4RefactoringAndLightWeightTest {

    @Test
    void geoDistanceUtilsCalculatesAccurateHaversineAndHandlesNulls() {
        Double nullSafe = GeoDistanceUtils.roundedDistanceKm(37.5665, 126.9780, null, 127.0276);
        assertThat(nullSafe).isNull();

        Double seoulToGangnam = GeoDistanceUtils.roundedDistanceKm(37.5665, 126.9780, 37.4979, 127.0276);
        assertThat(seoulToGangnam).isBetween(8.0, 9.5);
    }

    @Test
    void hashUtilsProducesStandardLowercaseSha256Hex() {
        assertThat(HashUtils.sha256Hex("abc"))
                .isEqualTo("ba7816bf8f01cfea414140de5dae2223b00361a396177a9cb410ff61f20015ad");
        assertThat(HashUtils.sha256Hex("")).hasSize(64);
    }

    @Test
    void adminAuthorityUtilsRecognizesAdminAndMasterRoles() {
        Member admin = new Member();
        admin.setRoles(List.of("ROLE_USER", "ROLE_ADMIN"));
        Member master = new Member();
        master.setRoles(List.of("MASTER"));
        Member user = new Member();
        user.setRoles(List.of("ROLE_USER"));

        assertThat(AdminAuthorityUtils.isAdminOrMaster(admin)).isTrue();
        assertThat(AdminAuthorityUtils.isAdminOrMaster(master)).isTrue();
        assertThat(AdminAuthorityUtils.isAdminOrMaster(user)).isFalse();
        assertThat(AdminAuthorityUtils.isAdminOrMaster((Member) null)).isFalse();
    }

    @Test
    void facilityCoordinateBackfillRunnerDeduplicatesAddressesAndSavesResolvedRows() {
        AddressCoordinateService coordinateService = mock(AddressCoordinateService.class);
        when(coordinateService.choosePrimaryAddress("서울 중구 세종대로 110", null)).thenReturn("서울 중구 세종대로 110");
        when(coordinateService.resolve("서울 중구 세종대로 110", null))
                .thenReturn(new AddressCoordinateService.Coordinate(37.5665, 126.9780));

        ParkingLot lot1 = new ParkingLot();
        lot1.setRoadAddress("서울 중구 세종대로 110");
        ParkingLot lot2 = new ParkingLot();
        lot2.setRoadAddress("서울 중구 세종대로 110");
        List<ParkingLot> saved = new ArrayList<>();
        AtomicBoolean running = new AtomicBoolean(false);
        AtomicBoolean queriedOnce = new AtomicBoolean(false);

        FacilityCoordinateBackfillRunner runner = new FacilityCoordinateBackfillRunner(coordinateService);
        FacilityCoordinateBackfillRunner.BackfillSpec<ParkingLot> spec =
                FacilityCoordinateBackfillRunner.BackfillSpec.<ParkingLot>builder()
                        .facilityName("Parking")
                        .executor(Runnable::run)
                        .running(running)
                        .geocodeEnabled(true)
                        .batchSize(10)
                        .throttleMs(0L)
                        .maxApiCallsPerRun(10)
                        .countMissingRows(() -> 2L)
                        .findMissingIdsAfter((lastId, pageable) -> queriedOnce.compareAndSet(false, true) ? List.of(1L, 2L) : List.of())
                        .findAllByIds(ids -> List.of(lot1, lot2))
                        .saveAll(saved::addAll)
                        .hasCoordinates(lot -> lot.getLatitude() != null && lot.getLongitude() != null)
                        .primaryAddressExtractor(ParkingLot::getRoadAddress)
                        .secondaryAddressExtractor(ParkingLot::getLotAddress)
                        .coordinateApplier((lot, coord) -> {
                            lot.setLatitude(coord.getLatitude());
                            lot.setLongitude(coord.getLongitude());
                        })
                        .build();

        FacilityCoordinateBackfillRunner.RunTriggerResult result = runner.triggerAfterImport(spec, "test.csv");

        assertThat(result.isGeocodeJobStarted()).isTrue();
        assertThat(result.getEstimatedTargetCount()).isEqualTo(2L);
        assertThat(running.get()).isFalse();
        assertThat(saved).hasSize(2);
        assertThat(lot1.getLatitude()).isEqualTo(37.5665);
        assertThat(lot2.getLongitude()).isEqualTo(126.9780);
        verify(coordinateService, times(1)).resolve("서울 중구 세종대로 110", null);
    }

    @Test
    void ollamaStreamingBase64ValidatorRejectsInvalidAndOversizedWithoutDecodingCopy() {
        OllamaProperties properties = new OllamaProperties();
        properties.setEnabled(true);
        properties.setBaseUrl("http://localhost:11434");
        properties.setMaxImageBytes(4);
        OllamaChatService service = new OllamaChatService(properties, new ObjectMapper());

        String validFourBytes = Base64.getEncoder().encodeToString(new byte[]{1, 2, 3, 4});
        ReflectionTestUtils.invokeMethod(service, "validateBase64Image", "data:image/png;base64," + validFourBytes);

        String fiveBytes = Base64.getEncoder().encodeToString(new byte[]{1, 2, 3, 4, 5});
        assertThatThrownBy(() -> ReflectionTestUtils.invokeMethod(service, "validateBase64Image", fiveBytes))
                .isInstanceOfSatisfying(BusinessLogicException.class, ex ->
                        assertThat(ex.getExceptionCode()).isEqualTo(ExceptionCode.AI_IMAGE_TOO_LARGE));

        assertThatThrownBy(() -> ReflectionTestUtils.invokeMethod(service, "validateBase64Image", "not!base64"))
                .isInstanceOfSatisfying(BusinessLogicException.class, ex ->
                        assertThat(ex.getExceptionCode()).isEqualTo(ExceptionCode.AI_INVALID_MESSAGE));
    }
}
