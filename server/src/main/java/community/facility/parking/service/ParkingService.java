package community.facility.parking.service;

import community.common.csv.CsvValueParser;
import community.common.csv.CsvImportPathResolver;
import community.common.location.GeoSearchCandidateWindow;
import community.common.location.GeoSearchBounds;
import community.facility.parking.dto.ParkingDto;
import community.facility.parking.entity.ParkingLot;
import community.facility.parking.repository.ParkingLotRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.apache.commons.csv.CSVFormat;
import org.apache.commons.csv.CSVParser;
import org.apache.commons.csv.CSVRecord;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import javax.annotation.PostConstruct;
import java.io.BufferedReader;
import java.io.IOException;
import java.nio.charset.Charset;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.stream.Collectors;

@Slf4j
@Service
@RequiredArgsConstructor
public class ParkingService {
    static final int LOT_KEYWORD_MAX_LENGTH = 60;

    private final ParkingLotRepository parkingLotRepository;
    private final ParkingCoordinateBackfillService parkingCoordinateBackfillService;

    @Value("${parking.csv.path}")
    private String parkingCsvPath;

    @Value("${parking.csv.auto-import-on-startup:true}")
    private boolean autoImportOnStartup;

    @PostConstruct
    public void autoImportIfEnabled() {
        if (!autoImportOnStartup) {
            return;
        }
        Path path = Path.of(parkingCsvPath);
        if (!Files.exists(path)) {
            log.warn("Parking CSV import skipped: file not found at {}", path);
            return;
        }
        try {
            ImportResult result = importFromCsv(path.toString());
            log.info("Parking CSV auto import completed. count={}, geocodeJobStarted={}, estimatedTargetCount={}, path={}",
                    result.getImportedCount(), result.isGeocodeJobStarted(), result.getEstimatedTargetCount(), path);
        } catch (Exception e) {
            log.error("Parking CSV auto import failed. path={}", path, e);
        }
    }

    @Transactional
    public ImportResult importFromCsv(String csvPath) throws IOException {
        Path path = CsvImportPathResolver.resolveExistingCsv(
                csvPath,
                "주차장 CSV 파일을 찾을 수 없습니다. Docker 환경에서는 /data/csv_data/Parking_Dataset.csv 경로를 사용해주세요.",
                parkingCsvPath
        );
        List<ParkingLot> buffer;
        try {
            buffer = parseParkingCsv(path, StandardCharsets.UTF_8);
        } catch (IOException | IllegalStateException e) {
            // CSV 인코딩이 CP949인 파일을 고려하여 UTF-8 파싱 실패 시 MS949로 재시도.
            // Fallback for Korean public-data CSVs that are often CP949-encoded.
            log.warn("Parking CSV UTF-8 parse failed. retrying with MS949. path={}", path, e);
            buffer = parseParkingCsv(path, Charset.forName("MS949"));
        }

        parkingLotRepository.deleteAllInBatch();
        parkingLotRepository.saveAll(buffer);
        ParkingCoordinateBackfillService.TriggerResult triggerResult = parkingCoordinateBackfillService.triggerAfterImport(path.toString());
        return new ImportResult(buffer.size(), triggerResult.isGeocodeJobStarted(), triggerResult.getEstimatedTargetCount());
    }

    private List<ParkingLot> parseParkingCsv(Path path, Charset charset) throws IOException {
        List<ParkingLot> buffer = new ArrayList<>();
        Set<String> seenManagementNos = new HashSet<>();
        try (BufferedReader reader = Files.newBufferedReader(path, charset);
             CSVParser parser = CSVFormat.DEFAULT.builder()
                     .setHeader()
                     .setSkipHeaderRecord(true)
                     .setTrim(true)
                     .build()
                     .parse(reader)) {
            validateRequiredHeaders(parser);

            for (CSVRecord row : parser) {
                ParkingLot lot = new ParkingLot();
                lot.setManagementNo(getString(row, "주차장관리번호"));
                lot.setParkingName(getString(row, "주차장명"));
                lot.setParkingCategory(getString(row, "주차장구분"));
                lot.setParkingType(getString(row, "주차장유형"));
                lot.setRoadAddress(getString(row, "소재지도로명주소"));
                lot.setLotAddress(getString(row, "소재지지번주소"));
                lot.setParkingSpaces(getInt(row, "주차구획수"));
                lot.setOperationDays(getString(row, "운영요일"));
                lot.setWeekdayStart(getString(row, "평일운영시작시각"));
                lot.setWeekdayEnd(getString(row, "평일운영종료시각"));
                lot.setSaturdayStart(getString(row, "토요일운영시작시각"));
                lot.setSaturdayEnd(getString(row, "토요일운영종료시각"));
                lot.setHolidayStart(getString(row, "공휴일운영시작시각"));
                lot.setHolidayEnd(getString(row, "공휴일운영종료시각"));
                lot.setFeeInfo(getString(row, "요금정보"));
                lot.setBaseTimeMinutes(getInt(row, "주차기본시간"));
                lot.setBaseFee(getInt(row, "주차기본요금"));
                lot.setExtraTimeMinutes(getInt(row, "추가단위시간"));
                lot.setExtraFee(getInt(row, "추가단위요금"));
                lot.setDayTicketTimeMinutes(getInt(row, "1일주차권요금적용시간"));
                lot.setDayTicketFee(getInt(row, "1일주차권요금"));
                lot.setMonthlyFee(getInt(row, "월정기권요금"));
                lot.setPaymentMethod(getString(row, "결제방법"));
                lot.setPhoneNumber(getString(row, "전화번호"));
                lot.setLatitude(getDouble(row, "위도"));
                lot.setLongitude(getDouble(row, "경도"));
                lot.setAccessibleYn(normalizeYn(getString(row, "장애인전용주차구역보유여부")));
                lot.setDataBaseDate(getDate(row, "데이터기준일자"));
                lot.setProviderCode(getString(row, "제공기관코드"));
                lot.setProviderName(getString(row, "제공기관명"));

                if (!StringUtils.hasText(lot.getManagementNo()) || !StringUtils.hasText(lot.getParkingName())) {
                    continue;
                }
                // CSV 원본 중복 관리번호 방지 / guard against duplicate management numbers in source CSV.
                if (!seenManagementNos.add(lot.getManagementNo())) {
                    continue;
                }
                buffer.add(lot);
            }
        }
        return buffer;
    }

    private void validateRequiredHeaders(CSVParser parser) {
        if (parser.getHeaderMap() == null
                || !parser.getHeaderMap().containsKey("주차장관리번호")
                || !parser.getHeaderMap().containsKey("주차장명")
                || !parser.getHeaderMap().containsKey("위도")
                || !parser.getHeaderMap().containsKey("경도")) {
            throw new IllegalStateException("필수 주차장 CSV 헤더를 찾을 수 없습니다.");
        }
    }

    @Transactional(readOnly = true)
    public ParkingDto.SearchResponse searchLots(double latitude,
                                                double longitude,
                                                double radiusKm,
                                                boolean paidOnly,
                                                String keyword,
                                                String sort,
                                                int limit) {
        GeoSearchBounds bounds = GeoSearchBounds.from(latitude, longitude, radiusKm);
        int responseLimit = GeoSearchCandidateWindow.responseLimit(limit);

        List<ParkingLot> candidates = parkingLotRepository.searchInRadius(
                normalizeKeyword(keyword),
                paidOnly,
                latitude,
                longitude,
                bounds.getMinLatitude(),
                bounds.getMaxLatitude(),
                bounds.getMinLongitude(),
                bounds.getMaxLongitude(),
                PageRequest.of(0, GeoSearchCandidateWindow.candidateLimit(responseLimit))
        );

        Comparator<ParkingDto.LotResponse> comparator;
        if ("base_fee".equalsIgnoreCase(sort)) {
            comparator = Comparator.<ParkingDto.LotResponse, Integer>comparing(
                            item -> item.getBaseFee() == null ? Integer.MAX_VALUE : item.getBaseFee())
                    .thenComparing(
                            item -> item.getDistanceKm() == null ? Double.MAX_VALUE : item.getDistanceKm());
        } else {
            comparator = Comparator.comparing(
                    item -> item.getDistanceKm() == null ? Double.MAX_VALUE : item.getDistanceKm());
        }

        List<ParkingDto.LotResponse> items = candidates.stream()
                .map(lot -> toResponse(lot, latitude, longitude))
                .filter(item -> item.getDistanceKm() != null && item.getDistanceKm() <= radiusKm)
                .sorted(comparator)
                .limit(responseLimit)
                .collect(Collectors.toList());

        return ParkingDto.SearchResponse.builder()
                .totalCount(items.size())
                .items(items)
                .build();
    }

    private ParkingDto.LotResponse toResponse(ParkingLot lot, double lat, double lng) {
        Double distance = calculateDistanceKm(lat, lng, lot.getLatitude(), lot.getLongitude());
        return ParkingDto.LotResponse.builder()
                .parkingLotId(lot.getParkingLotId())
                .managementNo(lot.getManagementNo())
                .parkingName(lot.getParkingName())
                .parkingCategory(lot.getParkingCategory())
                .parkingType(lot.getParkingType())
                .roadAddress(lot.getRoadAddress())
                .lotAddress(lot.getLotAddress())
                .parkingSpaces(lot.getParkingSpaces())
                .feeInfo(lot.getFeeInfo())
                .baseTimeMinutes(lot.getBaseTimeMinutes())
                .baseFee(lot.getBaseFee())
                .extraTimeMinutes(lot.getExtraTimeMinutes())
                .extraFee(lot.getExtraFee())
                .dayTicketFee(lot.getDayTicketFee())
                .monthlyFee(lot.getMonthlyFee())
                .operationDays(lot.getOperationDays())
                .weekdayStart(lot.getWeekdayStart())
                .weekdayEnd(lot.getWeekdayEnd())
                .saturdayStart(lot.getSaturdayStart())
                .saturdayEnd(lot.getSaturdayEnd())
                .holidayStart(lot.getHolidayStart())
                .holidayEnd(lot.getHolidayEnd())
                .paymentMethod(lot.getPaymentMethod())
                .phoneNumber(lot.getPhoneNumber())
                .latitude(lot.getLatitude())
                .longitude(lot.getLongitude())
                .accessibleYn(lot.getAccessibleYn())
                .distanceKm(distance)
                .build();
    }

    static String normalizeKeyword(String keyword) {
        if (!StringUtils.hasText(keyword)) {
            return null;
        }
        String normalized = keyword.trim().replaceAll("\\s+", " ");
        if (normalized.length() > LOT_KEYWORD_MAX_LENGTH) {
            normalized = normalized.substring(0, LOT_KEYWORD_MAX_LENGTH);
        }
        return normalized.toLowerCase(Locale.ROOT);
    }

    private String getString(CSVRecord row, String column) {
        return CsvValueParser.getString(row, column);
    }

    private Integer getInt(CSVRecord row, String column) {
        return CsvValueParser.getInt(row, column);
    }

    private Double getDouble(CSVRecord row, String column) {
        return CsvValueParser.getDouble(row, column);
    }

    private java.time.LocalDate getDate(CSVRecord row, String column) {
        return CsvValueParser.getDate(row, column);
    }

    private String normalizeYn(String yn) {
        return CsvValueParser.normalizeYn(yn);
    }

    private Double calculateDistanceKm(double lat1, double lng1, Double lat2, Double lng2) {
        if (lat2 == null || lng2 == null) {
            return null;
        }
        double earthRadiusKm = 6371.0d;
        double dLat = Math.toRadians(lat2 - lat1);
        double dLng = Math.toRadians(lng2 - lng1);
        double a = Math.sin(dLat / 2) * Math.sin(dLat / 2)
                + Math.cos(Math.toRadians(lat1)) * Math.cos(Math.toRadians(lat2))
                * Math.sin(dLng / 2) * Math.sin(dLng / 2);
        double c = 2 * Math.atan2(Math.sqrt(a), Math.sqrt(1 - a));
        return Math.round((earthRadiusKm * c) * 1000d) / 1000d;
    }

    public static class ImportResult {
        private final int importedCount;
        private final boolean geocodeJobStarted;
        private final long estimatedTargetCount;

        public ImportResult(int importedCount, boolean geocodeJobStarted, long estimatedTargetCount) {
            this.importedCount = importedCount;
            this.geocodeJobStarted = geocodeJobStarted;
            this.estimatedTargetCount = estimatedTargetCount;
        }

        public int getImportedCount() {
            return importedCount;
        }

        public boolean isGeocodeJobStarted() {
            return geocodeJobStarted;
        }

        public long getEstimatedTargetCount() {
            return estimatedTargetCount;
        }
    }
}
