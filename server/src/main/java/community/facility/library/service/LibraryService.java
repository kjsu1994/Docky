package community.facility.library.service;

import community.common.csv.CsvValueParser;
import community.common.csv.CsvImportPathResolver;
import community.common.location.GeoSearchCandidateWindow;
import community.common.location.GeoSearchBounds;
import community.facility.library.dto.LibraryDto;
import community.facility.library.entity.LibraryLot;
import community.facility.library.repository.LibraryLotRepository;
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
import java.util.Set;
import java.util.stream.Collectors;

@Slf4j
@Service
@RequiredArgsConstructor
public class LibraryService {
    private final LibraryLotRepository libraryLotRepository;
    private final LibraryCoordinateBackfillService libraryCoordinateBackfillService;

    @Value("${library.csv.path}")
    private String libraryCsvPath;

    @Value("${library.csv.auto-import-on-startup:true}")
    private boolean autoImportOnStartup;

    @PostConstruct
    public void autoImportIfEnabled() {
        if (!autoImportOnStartup) {
            return;
        }
        Path path = Path.of(libraryCsvPath);
        if (!Files.exists(path)) {
            log.warn("Library CSV import skipped: file not found at {}", path);
            return;
        }
        try {
            ImportResult result = importFromCsv(path.toString());
            log.info("Library CSV auto import completed. count={}, geocodeJobStarted={}, estimatedTargetCount={}, path={}",
                    result.getImportedCount(), result.isGeocodeJobStarted(), result.getEstimatedTargetCount(), path);
        } catch (Exception e) {
            log.error("Library CSV auto import failed. path={}", path, e);
        }
    }

    @Transactional
    public ImportResult importFromCsv(String csvPath) throws IOException {
        Path path = CsvImportPathResolver.resolveExistingCsv(
                csvPath,
                "도서관 CSV 파일을 찾을 수 없습니다. Docker 환경에서는 /data/csv_data/Library_Dataset.csv 경로를 사용해주세요.",
                libraryCsvPath
        );
        List<LibraryLot> buffer;
        try {
            buffer = parseLibraryCsv(path, StandardCharsets.UTF_8);
        } catch (IOException | IllegalStateException e) {
            log.warn("Library CSV UTF-8 parse failed. retrying with MS949. path={}", path, e);
            buffer = parseLibraryCsv(path, Charset.forName("MS949"));
        }

        libraryLotRepository.deleteAllInBatch();
        libraryLotRepository.saveAll(buffer);
        LibraryCoordinateBackfillService.TriggerResult triggerResult = libraryCoordinateBackfillService.triggerAfterImport(path.toString());
        return new ImportResult(buffer.size(), triggerResult.isGeocodeJobStarted(), triggerResult.getEstimatedTargetCount());
    }

    private List<LibraryLot> parseLibraryCsv(Path path, Charset charset) throws IOException {
        List<LibraryLot> buffer = new ArrayList<>();
        Set<String> seenKeys = new HashSet<>();
        try (BufferedReader reader = Files.newBufferedReader(path, charset);
             CSVParser parser = CSVFormat.DEFAULT.builder()
                     .setHeader()
                     .setSkipHeaderRecord(true)
                     .setTrim(true)
                     .build()
                     .parse(reader)) {
            validateRequiredHeaders(parser);

            for (CSVRecord row : parser) {
                LibraryLot lot = new LibraryLot();
                lot.setLibraryName(getString(row, "도서관명"));
                lot.setSidoName(getString(row, "시도명"));
                lot.setSigunguName(getString(row, "시군구명"));
                lot.setLibraryType(getString(row, "도서관유형"));
                lot.setClosedDay(getString(row, "휴관일"));
                lot.setWeekdayStart(getString(row, "평일운영시작시각"));
                lot.setWeekdayEnd(getString(row, "평일운영종료시각"));
                lot.setSaturdayStart(getString(row, "토요일운영시작시각"));
                lot.setSaturdayEnd(getString(row, "토요일운영종료시각"));
                lot.setHolidayStart(getString(row, "공휴일운영시작시각"));
                lot.setHolidayEnd(getString(row, "공휴일운영종료시각"));
                lot.setReadingSeatCount(getInt(row, "열람좌석수"));
                lot.setBookCount(getInt(row, "자료수(도서)"));
                lot.setSerialCount(getInt(row, "자료수(연속간행물)"));
                lot.setNonBookCount(getInt(row, "자료수(비도서)"));
                lot.setLendableCount(getInt(row, "대출가능권수"));
                lot.setLendableDays(getInt(row, "대출가능일수"));
                lot.setRoadAddress(getString(row, "소재지도로명주소"));
                lot.setOperatorName(getString(row, "운영기관명"));
                lot.setPhoneNumber(getString(row, "도서관전화번호"));
                lot.setSiteArea(getDouble(row, "부지면적"));
                lot.setBuildingArea(getDouble(row, "건물면적"));
                lot.setHomepageUrl(getString(row, "홈페이지주소"));
                lot.setLatitude(getDouble(row, "위도"));
                lot.setLongitude(getDouble(row, "경도"));
                lot.setDataBaseDate(getDate(row, "데이터기준일자"));
                lot.setProviderCode(getString(row, "제공기관코드"));
                lot.setProviderName(getString(row, "제공기관명"));

                if (!StringUtils.hasText(lot.getLibraryName())) {
                    continue;
                }
                String duplicateKey = String.join("|",
                        emptySafe(lot.getLibraryName()),
                        emptySafe(lot.getRoadAddress()),
                        emptySafe(lot.getProviderCode()));
                if (!seenKeys.add(duplicateKey)) {
                    continue;
                }
                buffer.add(lot);
            }
        }
        return buffer;
    }

    private void validateRequiredHeaders(CSVParser parser) {
        if (parser.getHeaderMap() == null
                || !parser.getHeaderMap().containsKey("도서관명")
                || !parser.getHeaderMap().containsKey("소재지도로명주소")
                || !parser.getHeaderMap().containsKey("위도")
                || !parser.getHeaderMap().containsKey("경도")) {
            throw new IllegalStateException("필수 도서관 CSV 헤더를 찾을 수 없습니다.");
        }
    }

    @Transactional(readOnly = true)
    public LibraryDto.SearchResponse searchLots(double latitude,
                                                double longitude,
                                                double radiusKm,
                                                int limit) {
        GeoSearchBounds bounds = GeoSearchBounds.from(latitude, longitude, radiusKm);
        int responseLimit = GeoSearchCandidateWindow.responseLimit(limit);

        List<LibraryLot> candidates = libraryLotRepository.searchInRadius(
                latitude,
                longitude,
                bounds.getMinLatitude(),
                bounds.getMaxLatitude(),
                bounds.getMinLongitude(),
                bounds.getMaxLongitude(),
                PageRequest.of(0, GeoSearchCandidateWindow.candidateLimit(responseLimit))
        );

        Comparator<LibraryDto.LotResponse> comparator = Comparator.comparing(
                item -> item.getDistanceKm() == null ? Double.MAX_VALUE : item.getDistanceKm());

        List<LibraryDto.LotResponse> items = candidates.stream()
                .map(lot -> toResponse(lot, latitude, longitude))
                .filter(item -> item.getDistanceKm() != null && item.getDistanceKm() <= radiusKm)
                .sorted(comparator)
                .limit(responseLimit)
                .collect(Collectors.toList());

        return LibraryDto.SearchResponse.builder()
                .totalCount(items.size())
                .items(items)
                .build();
    }

    private LibraryDto.LotResponse toResponse(LibraryLot lot, double lat, double lng) {
        Double distance = calculateDistanceKm(lat, lng, lot.getLatitude(), lot.getLongitude());
        return LibraryDto.LotResponse.builder()
                .libraryLotId(lot.getLibraryLotId())
                .libraryName(lot.getLibraryName())
                .sidoName(lot.getSidoName())
                .sigunguName(lot.getSigunguName())
                .libraryType(lot.getLibraryType())
                .closedDay(lot.getClosedDay())
                .weekdayStart(lot.getWeekdayStart())
                .weekdayEnd(lot.getWeekdayEnd())
                .saturdayStart(lot.getSaturdayStart())
                .saturdayEnd(lot.getSaturdayEnd())
                .holidayStart(lot.getHolidayStart())
                .holidayEnd(lot.getHolidayEnd())
                .readingSeatCount(lot.getReadingSeatCount())
                .bookCount(lot.getBookCount())
                .serialCount(lot.getSerialCount())
                .nonBookCount(lot.getNonBookCount())
                .lendableCount(lot.getLendableCount())
                .lendableDays(lot.getLendableDays())
                .roadAddress(lot.getRoadAddress())
                .operatorName(lot.getOperatorName())
                .phoneNumber(lot.getPhoneNumber())
                .siteArea(lot.getSiteArea())
                .buildingArea(lot.getBuildingArea())
                .homepageUrl(lot.getHomepageUrl())
                .latitude(lot.getLatitude())
                .longitude(lot.getLongitude())
                .distanceKm(distance)
                .build();
    }

    private String emptySafe(String value) {
        return value == null ? "" : value.trim();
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
