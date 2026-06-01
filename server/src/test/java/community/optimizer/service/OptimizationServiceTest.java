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
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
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
        when(client.searchNearbyHubs(anyDouble(), anyDouble(), anyString())).thenAnswer(invocation -> {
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
}
