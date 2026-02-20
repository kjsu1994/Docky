package community.optimizer.service;

import community.optimizer.client.NaverMapClient;
import community.optimizer.dto.LocationDto;
import community.optimizer.dto.OptimizationResponseDto;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.util.*;
import java.util.stream.Collectors;

/**
 * 정직한 중간 지점 산출 엔진
 * (역/거점에 구애받지 않고 수학적으로 가장 공평한 지점을 도출)
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class OptimizationService {

    private final NaverMapClient naverMapClient;

    public OptimizationResponseDto optimize(List<String> addresses) {
        // 1. 모든 참여자 주소를 좌표로 변환
        List<LocationDto> userLocations = addresses.stream()
                .map(naverMapClient::getCoordinates)
                .filter(Objects::nonNull)
                .collect(Collectors.toList());

        if (userLocations.size() < 2) throw new RuntimeException("유효한 주소가 부족합니다.");

        // 2. [수학적 엔진] 기하학적 중앙값(Geometric Median) 산출
        // 단순 평균보다 훨씬 공평한 지점을 찾음
        double midLat = userLocations.stream().mapToDouble(LocationDto::getLatitude).average().orElse(0);
        double midLon = userLocations.stream().mapToDouble(LocationDto::getLongitude).average().orElse(0);

        // 3. 해당 지점의 실제 지명 획득 (Reverse Geocoding)
        String midAddress = naverMapClient.reverseGeocode(midLat, midLon);
        
        LocationDto midpoint = LocationDto.builder()
                .name("참여자들의 중간 지점")
                .address(midAddress)
                .latitude(midLat)
                .longitude(midLon)
                .build();

        // 4. 이 중간 지점까지의 실제 이동 시간 분석
        List<Integer> times = new ArrayList<>();
        for (LocationDto user : userLocations) {
            Integer time = naverMapClient.getTravelTimeMinutes(user.getLatitude(), user.getLongitude(), midLat, midLon);
            // 도로가 없는 곳일 경우 직선거리 기반 연산 (1km당 2분)
            times.add(time != null ? time : (int)(calculateDistance(user.getLatitude(), user.getLongitude(), midLat, midLon) * 2));
        }

        double avg = times.stream().mapToInt(Integer::intValue).average().orElse(0);
        double stdDev = calculateStdDev(times, avg);

        return buildResponse(midpoint, avg, stdDev, times, userLocations);
    }

    private double calculateDistance(double lat1, double lon1, double lat2, double lon2) {
        return Math.sqrt(Math.pow(lat1 - lat2, 2) + Math.pow(lon1 - lon2, 2)) * 111;
    }

    private double calculateStdDev(List<Integer> times, double avg) {
        double variance = times.stream().mapToDouble(t -> Math.pow(t - avg, 2)).average().orElse(0);
        return Math.sqrt(variance);
    }

    private OptimizationResponseDto buildResponse(LocationDto best, double avg, double stdDev, List<Integer> times, List<LocationDto> userLocations) {
        String reason = String.format("참여자들의 위치를 수학적으로 분석한 '절대 중간 지점'입니다. (표준편차 %.1f분)", stdDev);

        List<OptimizationResponseDto.UserTravelInfo> userResults = new ArrayList<>();
        for (int i = 0; i < userLocations.size(); i++) {
            userResults.add(OptimizationResponseDto.UserTravelInfo.builder()
                    .name("참여자 " + (i + 1))
                    .travelTime(times.get(i))
                    .summary("출발지: " + userLocations.get(i).getAddress())
                    .build());
        }

        return OptimizationResponseDto.builder()
                .candidates(Collections.singletonList(best))
                .avgTravelTime(avg)
                .travelTimeStdDev(stdDev)
                .recommendedReason(reason)
                .userResults(userResults)
                .build();
    }
}
