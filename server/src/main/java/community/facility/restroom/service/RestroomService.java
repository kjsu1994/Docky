package community.facility.restroom.service;

import community.common.csv.CsvValueParser;
import community.common.csv.CsvImportPathResolver;
import community.common.location.GeoSearchCandidateWindow;
import community.common.location.GeoSearchBounds;
import community.facility.restroom.dto.RestroomDto;
import community.facility.restroom.entity.RestroomLot;
import community.facility.restroom.repository.RestroomLotRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.apache.commons.csv.CSVFormat;
import org.apache.commons.csv.CSVParser;
import org.apache.commons.csv.CSVRecord;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import javax.annotation.PostConstruct;
import java.io.BufferedReader;
import java.io.IOException;
import java.nio.charset.Charset;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.*;
import java.util.stream.Collectors;

@Slf4j
@Service
@RequiredArgsConstructor
public class RestroomService {
    static final int LOT_KEYWORD_MAX_LENGTH = 60;

    private static final String RESTROOM_TYPE_PUBLIC = "공중화장실";
    private static final String RESTROOM_TYPE_OPEN = "개방화장실";

    private final RestroomLotRepository restroomLotRepository;
    private final RestroomCoordinateBackfillService restroomCoordinateBackfillService;

    @Value("${restroom.csv.path}")
    private String restroomCsvPath;

    @Value("${restroom.csv.auto-import-on-startup:true}")
    private boolean autoImportOnStartup;

    @PostConstruct
    public void autoImportIfEnabled() {
        if (!autoImportOnStartup) {
            return;
        }
        Path path = Path.of(restroomCsvPath);
        if (!Files.exists(path)) {
            log.warn("Restroom CSV import skipped: file not found at {}", path);
            return;
        }
        try {
            ImportResult result = importFromCsv(path.toString());
            log.info("Restroom CSV auto import completed. count={}, geocodeJobStarted={}, estimatedTargetCount={}, path={}",
                    result.getImportedCount(), result.isGeocodeJobStarted(), result.getEstimatedTargetCount(), path);
        } catch (Exception e) {
            log.error("Restroom CSV auto import failed. path={}", path, e);
        }
    }

    @Transactional
    public ImportResult importFromCsv(String csvPath) throws IOException {
        Path path = CsvImportPathResolver.resolveExistingCsv(
                csvPath,
                "화장실 CSV 파일을 찾을 수 없습니다. Docker 환경에서는 /data/csv_data/Restroom_Dataset.csv 경로를 사용해주세요.",
                restroomCsvPath
        );
        List<RestroomLot> buffer;
        try {
            buffer = parseRestroomCsv(path, StandardCharsets.UTF_8);
        } catch (IOException | IllegalStateException e) {
            // 한글 공공데이터 CSV 인코딩 편차(UTF-8/CP949)를 안전하게 수용 / robust fallback for public-data CSV.
            log.warn("Restroom CSV UTF-8 parse failed. retrying with MS949. path={}", path, e);
            buffer = parseRestroomCsv(path, Charset.forName("MS949"));
        }

        restroomLotRepository.deleteAllInBatch();
        restroomLotRepository.saveAll(buffer);
        long estimatedTargetCount = restroomLotRepository.countMissingCoordinateRows();

        // Commit 이후에 backfill을 시작해, import 트랜잭션 미커밋 상태와 경합하지 않도록 보장한다.
        // Trigger backfill strictly after commit to avoid race with uncommitted import rows.
        if (TransactionSynchronizationManager.isActualTransactionActive()) {
            TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                @Override
                public void afterCommit() {
                    restroomCoordinateBackfillService.triggerAfterImport(path.toString());
                }
            });
            return new ImportResult(buffer.size(), estimatedTargetCount > 0, estimatedTargetCount);
        }

        RestroomCoordinateBackfillService.TriggerResult triggerResult = restroomCoordinateBackfillService.triggerAfterImport(path.toString());
        return new ImportResult(buffer.size(), triggerResult.isGeocodeJobStarted(), triggerResult.getEstimatedTargetCount());
    }

    private List<RestroomLot> parseRestroomCsv(Path path, Charset charset) throws IOException {
        List<RestroomLot> buffer = new ArrayList<>();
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
                RestroomLot lot = new RestroomLot();
                lot.setManagementNo(getString(row, "관리번호"));
                lot.setRestroomType(getString(row, "구분명"));
                lot.setRestroomName(getString(row, "화장실명"));
                lot.setRoadAddress(getString(row, "소재지도로명주소"));
                lot.setLotAddress(getString(row, "소재지지번주소"));
                lot.setMaleToiletCount(getInt(row, "남성용-대변기수"));
                lot.setMaleUrinalCount(getInt(row, "남성용-소변기수"));
                lot.setMaleDisabledToiletCount(getInt(row, "남성용-장애인용대변기수"));
                lot.setFemaleToiletCount(getInt(row, "여성용-대변기수"));
                lot.setFemaleDisabledToiletCount(getInt(row, "여성용-장애인용대변기수"));
                lot.setManagerName(getString(row, "관리기관명"));
                lot.setPhoneNumber(getString(row, "전화번호"));
                lot.setOpeningTime(getString(row, "개방시간"));
                lot.setOpeningTimeDetail(getString(row, "개방시간상세"));
                lot.setLatitude(getDouble(row, "WGS84위도"));
                lot.setLongitude(getDouble(row, "WGS84경도"));
                lot.setOwnershipType(getString(row, "화장실소유구분명"));
                lot.setEmergencyBellYn(normalizeYn(getString(row, "비상벨설치여부")));
                lot.setEntranceCctvYn(normalizeYn(getString(row, "화장실입구CCTV설치유무")));
                lot.setDiaperChangeYn(normalizeYn(getString(row, "기저귀교환대유무")));
                lot.setDataBaseDate(getDate(row, "데이터기준일자"));

                if (!StringUtils.hasText(lot.getManagementNo()) || !StringUtils.hasText(lot.getRestroomName())) {
                    continue;
                }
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
                || !parser.getHeaderMap().containsKey("관리번호")
                || !parser.getHeaderMap().containsKey("화장실명")
                || !parser.getHeaderMap().containsKey("WGS84위도")
                || !parser.getHeaderMap().containsKey("WGS84경도")) {
            throw new IllegalStateException("필수 화장실 CSV 헤더를 찾을 수 없습니다.");
        }
    }

    @Transactional(readOnly = true)
    public RestroomDto.SearchResponse searchLots(double latitude,
                                                 double longitude,
                                                 double radiusKm,
                                                 String restroomType,
                                                 String keyword,
                                                 String sort,
                                                 int limit) {
        GeoSearchBounds bounds = GeoSearchBounds.from(latitude, longitude, radiusKm);
        int responseLimit = GeoSearchCandidateWindow.responseLimit(limit);

        List<RestroomLot> candidates = restroomLotRepository.searchInRadius(
                normalizeKeyword(keyword),
                normalizeRestroomType(restroomType),
                latitude,
                longitude,
                bounds.getMinLatitude(),
                bounds.getMaxLatitude(),
                bounds.getMinLongitude(),
                bounds.getMaxLongitude(),
                PageRequest.of(0, GeoSearchCandidateWindow.candidateLimit(responseLimit))
        );

        Comparator<RestroomDto.LotResponse> comparator;
        if ("toilet_count".equalsIgnoreCase(sort)) {
            comparator = Comparator.<RestroomDto.LotResponse, Integer>comparing(
                            item -> totalToiletCount(item) == null ? Integer.MIN_VALUE : totalToiletCount(item))
                    .reversed()
                    .thenComparing(item -> item.getDistanceKm() == null ? Double.MAX_VALUE : item.getDistanceKm());
        } else {
            comparator = Comparator.comparing(
                    item -> item.getDistanceKm() == null ? Double.MAX_VALUE : item.getDistanceKm());
        }

        List<RestroomDto.LotResponse> items = candidates.stream()
                .map(lot -> toResponse(lot, latitude, longitude))
                .filter(item -> item.getDistanceKm() != null && item.getDistanceKm() <= radiusKm)
                .sorted(comparator)
                .limit(responseLimit)
                .collect(Collectors.toList());

        return RestroomDto.SearchResponse.builder()
                .totalCount(items.size())
                .items(items)
                .build();
    }

    private Integer totalToiletCount(RestroomDto.LotResponse item) {
        int male = item.getMaleToiletCount() == null ? 0 : item.getMaleToiletCount();
        int female = item.getFemaleToiletCount() == null ? 0 : item.getFemaleToiletCount();
        return male + female;
    }

    private RestroomDto.LotResponse toResponse(RestroomLot lot, double lat, double lng) {
        Double distance = calculateDistanceKm(lat, lng, lot.getLatitude(), lot.getLongitude());
        return RestroomDto.LotResponse.builder()
                .restroomLotId(lot.getRestroomLotId())
                .managementNo(lot.getManagementNo())
                .restroomType(lot.getRestroomType())
                .restroomName(lot.getRestroomName())
                .roadAddress(lot.getRoadAddress())
                .lotAddress(lot.getLotAddress())
                .maleToiletCount(lot.getMaleToiletCount())
                .maleUrinalCount(lot.getMaleUrinalCount())
                .maleDisabledToiletCount(lot.getMaleDisabledToiletCount())
                .femaleToiletCount(lot.getFemaleToiletCount())
                .femaleDisabledToiletCount(lot.getFemaleDisabledToiletCount())
                .managerName(lot.getManagerName())
                .phoneNumber(lot.getPhoneNumber())
                .openingTime(lot.getOpeningTime())
                .openingTimeDetail(lot.getOpeningTimeDetail())
                .ownershipType(lot.getOwnershipType())
                .emergencyBellYn(lot.getEmergencyBellYn())
                .entranceCctvYn(lot.getEntranceCctvYn())
                .diaperChangeYn(lot.getDiaperChangeYn())
                .latitude(lot.getLatitude())
                .longitude(lot.getLongitude())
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

    private String normalizeRestroomType(String restroomType) {
        if (!StringUtils.hasText(restroomType) || "all".equalsIgnoreCase(restroomType)) {
            return null;
        }
        if ("public".equalsIgnoreCase(restroomType)) {
            return RESTROOM_TYPE_PUBLIC;
        }
        if ("open".equalsIgnoreCase(restroomType)) {
            return RESTROOM_TYPE_OPEN;
        }
        return restroomType.trim();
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
