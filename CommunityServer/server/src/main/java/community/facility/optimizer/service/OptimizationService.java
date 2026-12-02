package community.facility.optimizer.service;

import community.facility.optimizer.client.NaverMapClient;
import community.facility.optimizer.dto.LocationDto;
import community.facility.optimizer.dto.OptimizationResponseDto;
import community.exception.BusinessLogicException;
import community.exception.ExceptionCode;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.stream.Collectors;

/**
 * Optimizer for practical meeting points based on road travel time.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class OptimizationService {

    private static final int CANDIDATE_LIMIT = 3;
    private static final int CANDIDATE_EVALUATION_LIMIT = 8;
    private static final int MIN_PARTICIPANT_COUNT = 2;
    private static final int MAX_PARTICIPANT_COUNT = 8;
    private static final int ADDRESS_MAX_LENGTH = 120;
    private static final long TRAVEL_TIME_CACHE_TTL_MILLIS = 10 * 60 * 1000L;
    private static final int TRAVEL_TIME_CACHE_MAX_SIZE = 2_000;
    private static final List<String> HUB_KEYWORDS = List.of("역", "시청", "터미널", "환승센터", "광장");
    private static final ExecutorService NAVER_FANOUT_EXECUTOR = Executors.newFixedThreadPool(6, runnable -> {
        Thread thread = new Thread(runnable, "optimizer-naver-io");
        thread.setDaemon(true);
        return thread;
    });

    private final NaverMapClient naverMapClient;
    private final Map<String, CachedTravelTime> travelTimeCache = new ConcurrentHashMap<>();

    public OptimizationResponseDto optimize(List<String> addresses) {
        List<String> normalizedAddresses = normalizeAddresses(addresses);
        if (normalizedAddresses.size() < MIN_PARTICIPANT_COUNT) {
            throw new BusinessLogicException(ExceptionCode.INVALID_INPUT_VALUE, "주소는 최소 2개 이상 입력해주세요.");
        }

        // 최대 8명 출발지 지오코딩을 제한 병렬로 실행해 순차 대기를 줄인다.
        List<CompletableFuture<LocationDto>> geocodeFutures = normalizedAddresses.stream()
                .map(addr -> CompletableFuture.supplyAsync(() -> naverMapClient.getCoordinates(addr), NAVER_FANOUT_EXECUTOR))
                .collect(Collectors.toList());
        List<LocationDto> userLocations = geocodeFutures.stream()
                .map(CompletableFuture::join)
                .filter(Objects::nonNull)
                .collect(Collectors.toList());

        if (userLocations.size() < 2) {
            throw new BusinessLogicException(ExceptionCode.INVALID_INPUT_VALUE, "유효한 주소는 최소 2개 이상 필요합니다.");
        }

        double centerLat = userLocations.stream().mapToDouble(LocationDto::getLatitude).average().orElse(0);
        double centerLon = userLocations.stream().mapToDouble(LocationDto::getLongitude).average().orElse(0);

        List<LocationDto> candidatePool = buildCandidatePool(userLocations, centerLat, centerLon);

        // 최대 8후보 x 8참가자 길찾기를 제한 병렬로 평가해 응답 지연을 크게 줄인다.
        List<CompletableFuture<CandidateEvaluation>> evaluationFutures = candidatePool.stream()
                .map(candidate -> CompletableFuture.supplyAsync(
                        () -> evaluateCandidate(candidate, userLocations),
                        NAVER_FANOUT_EXECUTOR
                ))
                .collect(Collectors.toList());

        List<CandidateEvaluation> ranked = evaluationFutures.stream()
                .map(CompletableFuture::join)
                .filter(Objects::nonNull)
                .sorted(Comparator.comparingDouble(CandidateEvaluation::score))
                .limit(CANDIDATE_LIMIT)
                .collect(Collectors.toList());

        if (ranked.isEmpty()) {
            throw new BusinessLogicException(ExceptionCode.UPSTREAM_API_ERROR, "중간 지점을 계산할 수 없습니다. 잠시 후 다시 시도해주세요.");
        }

        CandidateEvaluation best = ranked.get(0);
        List<LocationDto> topCandidates = ranked.stream()
                .map(CandidateEvaluation::candidate)
                .collect(Collectors.toList());

        return buildResponse(topCandidates, best, userLocations);
    }

    private List<String> normalizeAddresses(List<String> addresses) {
        if (addresses == null || addresses.size() < MIN_PARTICIPANT_COUNT) {
            return List.of();
        }
        if (addresses.size() > MAX_PARTICIPANT_COUNT) {
            throw new BusinessLogicException(ExceptionCode.INVALID_INPUT_VALUE, "주소는 최대 8개까지 입력할 수 있습니다.");
        }

        Map<String, String> dedup = new LinkedHashMap<>();
        for (String address : addresses) {
            String normalized = normalizeAddress(address);
            if (normalized == null) {
                continue;
            }
            if (normalized.length() > ADDRESS_MAX_LENGTH) {
                throw new BusinessLogicException(ExceptionCode.INVALID_INPUT_VALUE, "주소는 120자 이하로 입력해주세요.");
            }
            dedup.putIfAbsent(normalized.toLowerCase(Locale.ROOT), normalized);
        }
        return new ArrayList<>(dedup.values());
    }

    private String normalizeAddress(String value) {
        if (value == null) {
            return null;
        }
        String normalized = value.trim().replaceAll("\\s+", " ");
        return normalized.isBlank() ? null : normalized;
    }

    private List<LocationDto> buildCandidatePool(List<LocationDto> userLocations, double centerLat, double centerLon) {
        Map<String, LocationDto> dedup = new LinkedHashMap<>();

        // KR+EN: 중심 좌표는 기준점(anchor)으로 유지하고, 실제 후보는 도로/장소 기반으로 확장한다.
        String centerAddress = naverMapClient.reverseGeocode(centerLat, centerLon);
        addCandidate(dedup, LocationDto.builder()
                .name("중심 기준점")
                .address(centerAddress)
                .latitude(centerLat)
                .longitude(centerLon)
                .build());

        for (String keyword : HUB_KEYWORDS) {
            int remainingCandidateSlots = CANDIDATE_EVALUATION_LIMIT - dedup.size();
            if (remainingCandidateSlots <= 0) {
                break;
            }
            List<LocationDto> hubs = naverMapClient.searchNearbyHubs(centerLat, centerLon, keyword, remainingCandidateSlots);
            for (LocationDto hub : hubs) {
                if (hub.getName() == null || hub.getName().isBlank()) {
                    hub.setName(keyword + " 후보지");
                }
                addCandidate(dedup, hub);
                if (dedup.size() >= CANDIDATE_EVALUATION_LIMIT) {
                    break;
                }
            }
            if (dedup.size() >= CANDIDATE_EVALUATION_LIMIT) {
                break;
            }
        }

        // Fallback candidates from participant origins (always reachable points).
        for (int i = 0; i < userLocations.size(); i++) {
            LocationDto user = userLocations.get(i);
            addCandidate(dedup, LocationDto.builder()
                    .name("참여자 " + (i + 1) + " 출발지")
                    .address(user.getAddress())
                    .latitude(user.getLatitude())
                    .longitude(user.getLongitude())
                    .build());
            if (dedup.size() >= CANDIDATE_EVALUATION_LIMIT) {
                break;
            }
        }

        return new ArrayList<>(dedup.values());
    }

    private void addCandidate(Map<String, LocationDto> dedup, LocationDto candidate) {
        if (candidate == null || candidate.getLatitude() == null || candidate.getLongitude() == null) {
            return;
        }
        if (dedup.size() >= CANDIDATE_EVALUATION_LIMIT) {
            return;
        }
        String key = String.format("%.6f,%.6f", candidate.getLatitude(), candidate.getLongitude());
        dedup.putIfAbsent(key, candidate);
    }

    private CandidateEvaluation evaluateCandidate(LocationDto candidate, List<LocationDto> userLocations) {
        List<Integer> travelTimes = new ArrayList<>();

        for (LocationDto user : userLocations) {
            Integer time = resolveTravelTimeCached(
                    user.getLatitude(),
                    user.getLongitude(),
                    candidate.getLatitude(),
                    candidate.getLongitude()
            );

            // KR+EN: external routing fail 시 hard-fail 대신 직선거리 근사치로 degrade.
            if (time == null) {
                double fallbackMinutes = calculateDistanceKm(
                        user.getLatitude(),
                        user.getLongitude(),
                        candidate.getLatitude(),
                        candidate.getLongitude()
                ) * 2;
                time = (int) Math.round(fallbackMinutes);
            }
            travelTimes.add(Math.max(time, 1));
        }

        if (travelTimes.isEmpty()) {
            return null;
        }

        double avg = travelTimes.stream().mapToInt(Integer::intValue).average().orElse(0);
        double stdDev = calculateStdDev(travelTimes, avg);
        int max = travelTimes.stream().mapToInt(Integer::intValue).max().orElse(0);

        // Fairness-first score: 낮을수록 좋음.
        double score = (max * 0.6) + (avg * 0.3) + (stdDev * 0.1);

        return new CandidateEvaluation(candidate, travelTimes, avg, stdDev, max, score);
    }

    private Integer resolveTravelTimeCached(double startLat, double startLon, double goalLat, double goalLon) {
        String key = String.format(Locale.ROOT, "%.5f,%.5f->%.5f,%.5f", startLat, startLon, goalLat, goalLon);
        long now = System.currentTimeMillis();
        CachedTravelTime cached = travelTimeCache.get(key);
        if (cached != null && cached.expiresAtMillis > now) {
            return cached.minutes;
        }
        Integer minutes = naverMapClient.getTravelTimeMinutes(startLat, startLon, goalLat, goalLon);
        if (minutes != null) {
            if (travelTimeCache.size() >= TRAVEL_TIME_CACHE_MAX_SIZE) {
                travelTimeCache.entrySet().removeIf(entry -> entry.getValue().expiresAtMillis <= now);
                if (travelTimeCache.size() >= TRAVEL_TIME_CACHE_MAX_SIZE) {
                    travelTimeCache.clear();
                }
            }
            travelTimeCache.put(key, new CachedTravelTime(minutes, now + TRAVEL_TIME_CACHE_TTL_MILLIS));
        }
        return minutes;
    }

    private static class CachedTravelTime {
        private final Integer minutes;
        private final long expiresAtMillis;

        private CachedTravelTime(Integer minutes, long expiresAtMillis) {
            this.minutes = minutes;
            this.expiresAtMillis = expiresAtMillis;
        }
    }

    private OptimizationResponseDto buildResponse(
            List<LocationDto> topCandidates,
            CandidateEvaluation best,
            List<LocationDto> userLocations
    ) {
        String reason = String.format(
                "후보 %d개 중 실제 도로 이동시간 기준으로 가장 공정한 지점을 선택했습니다. (최대 %d분, 표준편차 %.1f분)",
                topCandidates.size(),
                best.maxTravelTime(),
                best.stdDev()
        );

        List<OptimizationResponseDto.UserTravelInfo> userResults = new ArrayList<>();
        for (int i = 0; i < userLocations.size(); i++) {
            userResults.add(OptimizationResponseDto.UserTravelInfo.builder()
                    .name("참여자 " + (i + 1))
                    .travelTime(best.travelTimes().get(i))
                    .summary("출발지: " + userLocations.get(i).getAddress())
                    .build());
        }

        return OptimizationResponseDto.builder()
                .candidates(topCandidates)
                .avgTravelTime(best.avg())
                .travelTimeStdDev(best.stdDev())
                .recommendedReason(reason)
                .userResults(userResults)
                .build();
    }

    private double calculateDistanceKm(double lat1, double lon1, double lat2, double lon2) {
        return Math.sqrt(Math.pow(lat1 - lat2, 2) + Math.pow(lon1 - lon2, 2)) * 111;
    }

    private double calculateStdDev(List<Integer> times, double avg) {
        double variance = times.stream()
                .mapToDouble(t -> Math.pow(t - avg, 2))
                .average()
                .orElse(0);
        return Math.sqrt(variance);
    }

    private static final class CandidateEvaluation {
        private final LocationDto candidate;
        private final List<Integer> travelTimes;
        private final double avg;
        private final double stdDev;
        private final int maxTravelTime;
        private final double score;

        private CandidateEvaluation(
                LocationDto candidate,
                List<Integer> travelTimes,
                double avg,
                double stdDev,
                int maxTravelTime,
                double score
        ) {
            this.candidate = candidate;
            this.travelTimes = travelTimes;
            this.avg = avg;
            this.stdDev = stdDev;
            this.maxTravelTime = maxTravelTime;
            this.score = score;
        }

        public LocationDto candidate() {
            return candidate;
        }

        public List<Integer> travelTimes() {
            return travelTimes;
        }

        public double avg() {
            return avg;
        }

        public double stdDev() {
            return stdDev;
        }

        public int maxTravelTime() {
            return maxTravelTime;
        }

        public double score() {
            return score;
        }
    }
}
