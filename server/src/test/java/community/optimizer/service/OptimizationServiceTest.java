package community.optimizer.service;

import community.exception.BusinessLogicException;
import community.exception.ExceptionCode;
import community.facility.optimizer.client.NaverMapClient;
import community.facility.optimizer.dto.LocationDto;
import community.facility.optimizer.dto.OptimizationResponseDto;
import community.facility.optimizer.service.OptimizationService;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.Collections;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.anyDouble;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

class OptimizationServiceTest {

    @Test
    @DisplayName("optimize should return top 3 candidates ranked by travel-time score")
    void optimizeReturnsTopThreeCandidates() {
        NaverMapClient client = mock(NaverMapClient.class);
        OptimizationService service = new OptimizationService(client);

        LocationDto user1 = LocationDto.builder().address("A").latitude(37.5).longitude(127.0).build();
        LocationDto user2 = LocationDto.builder().address("B").latitude(37.51).longitude(127.01).build();
        LocationDto user3 = LocationDto.builder().address("C").latitude(37.52).longitude(127.02).build();

        when(client.getCoordinates("A")).thenReturn(user1);
        when(client.getCoordinates("B")).thenReturn(user2);
        when(client.getCoordinates("C")).thenReturn(user3);

        when(client.reverseGeocode(anyDouble(), anyDouble())).thenReturn("중심 주소");
        when(client.searchNearbyHubs(anyDouble(), anyDouble(), anyString(), anyInt())).thenAnswer(invocation -> {
            String keyword = invocation.getArgument(2, String.class);
            if (!"역".equals(keyword)) {
                return Collections.emptyList();
            }
            return List.of(
                    LocationDto.builder().name("후보A").address("주소A").latitude(37.5001).longitude(127.0001).build(),
                    LocationDto.builder().name("후보B").address("주소B").latitude(37.5101).longitude(127.0101).build(),
                    LocationDto.builder().name("후보C").address("주소C").latitude(37.5201).longitude(127.0201).build(),
                    LocationDto.builder().name("후보D").address("주소D").latitude(37.5301).longitude(127.0301).build()
            );
        });

        when(client.getTravelTimeMinutes(anyDouble(), anyDouble(), anyDouble(), anyDouble())).thenAnswer(invocation -> {
            double endLat = invocation.getArgument(2, Double.class);
            if (Math.abs(endLat - 37.5001) < 0.00001) {
                return 20;
            }
            if (Math.abs(endLat - 37.5101) < 0.00001) {
                return 25;
            }
            if (Math.abs(endLat - 37.5201) < 0.00001) {
                return 30;
            }
            return 40;
        });

        OptimizationResponseDto result = service.optimize(List.of("A", "B", "C"));

        assertThat(result.getCandidates()).hasSize(3);
        assertThat(result.getCandidates().get(0).getName()).isEqualTo("후보A");
        assertThat(result.getAvgTravelTime()).isNotNull();
        assertThat(result.getTravelTimeStdDev()).isNotNull();
        assertThat(result.getUserResults()).hasSize(3);
    }

    @Test
    @DisplayName("optimize should throw when valid geocoded addresses are less than 2")
    void optimizeThrowsWhenValidAddressCountIsInsufficient() {
        NaverMapClient client = mock(NaverMapClient.class);
        OptimizationService service = new OptimizationService(client);

        when(client.getCoordinates("A")).thenReturn(null);
        when(client.getCoordinates("B")).thenReturn(LocationDto.builder().address("B").latitude(37.5).longitude(127.0).build());

        assertThatThrownBy(() -> service.optimize(List.of("A", "B")))
                .isInstanceOf(BusinessLogicException.class)
                .hasMessageContaining("유효한 주소")
                .satisfies(exception -> assertThat(((BusinessLogicException) exception).getExceptionCode())
                        .isEqualTo(ExceptionCode.INVALID_INPUT_VALUE));
    }

    @Test
    @DisplayName("optimize should reject more than 8 participants before external calls")
    void optimizeRejectsTooManyParticipantsBeforeExternalCalls() {
        NaverMapClient client = mock(NaverMapClient.class);
        OptimizationService service = new OptimizationService(client);

        assertThatThrownBy(() -> service.optimize(List.of("A", "B", "C", "D", "E", "F", "G", "H", "I")))
                .isInstanceOf(BusinessLogicException.class)
                .hasMessageContaining("최대 8개");

        verifyNoInteractions(client);
    }

    @Test
    @DisplayName("optimize should bound candidate travel-time calls for 8 participants")
    void optimizeBoundsCandidateTravelTimeCalls() {
        NaverMapClient client = mock(NaverMapClient.class);
        OptimizationService service = new OptimizationService(client);
        List<String> addresses = List.of("A1", "A2", "A3", "A4", "A5", "A6", "A7", "A8");

        when(client.getCoordinates(anyString())).thenAnswer(invocation -> {
            String address = invocation.getArgument(0, String.class);
            int index = Integer.parseInt(address.substring(1));
            return LocationDto.builder()
                    .address(address)
                    .latitude(37.50 + (index * 0.001))
                    .longitude(127.00 + (index * 0.001))
                    .build();
        });
        when(client.reverseGeocode(anyDouble(), anyDouble())).thenReturn("중심 주소");
        when(client.searchNearbyHubs(anyDouble(), anyDouble(), anyString(), anyInt())).thenReturn(List.of(
                hub(1), hub(2), hub(3), hub(4), hub(5), hub(6), hub(7), hub(8), hub(9), hub(10)
        ));
        when(client.getTravelTimeMinutes(anyDouble(), anyDouble(), anyDouble(), anyDouble())).thenReturn(20);

        OptimizationResponseDto result = service.optimize(addresses);

        assertThat(result.getCandidates()).hasSize(3);
        verify(client, times(64)).getTravelTimeMinutes(anyDouble(), anyDouble(), anyDouble(), anyDouble());
        verify(client).searchNearbyHubs(anyDouble(), anyDouble(), eq("역"), eq(7));
    }

    private LocationDto hub(int index) {
        return LocationDto.builder()
                .name("후보" + index)
                .address("후보 주소 " + index)
                .latitude(37.60 + (index * 0.001))
                .longitude(127.10 + (index * 0.001))
                .build();
    }
}
