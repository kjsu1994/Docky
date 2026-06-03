package community.facility.bunker.service;

import community.common.csv.CsvImportPathResolver;
import community.common.csv.CsvValueParser;
import community.common.location.GeoSearchCandidateWindow;
import community.common.location.GeoSearchBounds;
import community.exception.BusinessLogicException;
import community.exception.ExceptionCode;
import community.facility.bunker.dto.BunkerDto;
import community.facility.bunker.entity.BunkerLot;
import community.facility.bunker.repository.BunkerLotRepository;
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
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;

@Slf4j
@Service
@RequiredArgsConstructor
public class BunkerService {
    private static final String COL_LOCAL_GOV_CODE = "\uAC1C\uBC29\uC790\uCE58\uB2E8\uCCB4\uCF54\uB4DC";
    private static final String COL_MANAGEMENT_NO = "\uAD00\uB9AC\uBC88\uD638";
    private static final String COL_FULL_ADDRESS = "\uC18C\uC7AC\uC9C0\uC804\uCCB4\uC8FC\uC18C";
    private static final String COL_ROAD_ADDRESS = "\uB3C4\uB85C\uBA85\uC804\uCCB4\uC8FC\uC18C";
    private static final String COL_ROAD_ZIP_CODE = "\uB3C4\uB85C\uBA85\uC6B0\uD3B8\uBC88\uD638";
    private static final String COL_DATA_UPDATE_TYPE = "\uB370\uC774\uD130\uAC31\uC2E0\uAD6C\uBD84";
    private static final String COL_DESIGNATION_DATE = "\uC9C0\uC815\uC77C\uC790";
    private static final String COL_RELEASE_DATE = "\uD574\uC81C\uC77C\uC790";
    private static final String COL_OPERATION_STATUS = "\uC6B4\uC601\uC0C1\uD0DC";
    private static final String COL_FACILITY_NAME = "\uC2DC\uC124\uBA85";
    private static final String COL_FACILITY_CATEGORY = "\uC2DC\uC124\uAD6C\uBD84";
    private static final String COL_FACILITY_LOCATION = "\uC2DC\uC124\uC704\uCE58(\uC9C0\uC0C1/\uC9C0\uD558)";
    private static final String COL_FACILITY_AREA = "\uC2DC\uC124\uBA74\uC801(\u33A1)";
    private static final String COL_MAX_CAPACITY = "\uCD5C\uB300\uC218\uC6A9\uC778\uC6D0";
    private static final String COL_LAST_MODIFIED_AT = "\uCD5C\uC885\uC218\uC815\uC2DC\uC810";
    private static final String COL_LATITUDE = "\uC704\uB3C4(EPSG4326)";
    private static final String COL_LONGITUDE = "\uACBD\uB3C4(EPSG4326)";
    private static final String COL_COORDINATE_X = "\uC88C\uD45C\uC815\uBCF4X(EPSG5179)";
    private static final String COL_COORDINATE_Y = "\uC88C\uD45C\uC815\uBCF4Y(EPSG5179)";
    private static final String COL_DATA_UPDATED_AT = "\uB370\uC774\uD130\uAC31\uC2E0\uC2DC\uC810";

    private final BunkerLotRepository bunkerLotRepository;
    private final BunkerCoordinateBackfillService bunkerCoordinateBackfillService;

    @Value("${bunker.csv.path}")
    private String bunkerCsvPath;

    @Value("${bunker.csv.auto-import-on-startup:true}")
    private boolean autoImportOnStartup;

    @PostConstruct
    public void autoImportIfEnabled() {
        if (!autoImportOnStartup) {
            return;
        }
        Path path = Path.of(bunkerCsvPath);
        if (!Files.exists(path)) {
            log.warn("Bunker CSV import skipped: file not found at {}", path);
            return;
        }
        try {
            ImportResult result = importFromCsv(path.toString());
            log.info("Bunker CSV auto import completed. count={}, geocodeJobStarted={}, estimatedTargetCount={}, path={}",
                    result.getImportedCount(), result.isGeocodeJobStarted(), result.getEstimatedTargetCount(), path);
        } catch (Exception e) {
            log.error("Bunker CSV auto import failed. path={}", path, e);
        }
    }

    @Transactional
    public ImportResult importFromCsv(String csvPath) throws IOException {
        Path path = CsvImportPathResolver.resolveExistingCsv(
                csvPath,
                "대피소 CSV 파일을 찾을 수 없습니다. Docker 환경에서는 /data/csv_data/Bunker_Dataset.csv 경로를 사용해주세요.",
                bunkerCsvPath
        );
        List<BunkerLot> buffer;
        try {
            buffer = parseBunkerCsv(path, StandardCharsets.UTF_8);
        } catch (IOException | IllegalStateException e) {
            log.warn("Bunker CSV UTF-8 parse failed. retrying with MS949. path={}", path, e);
            buffer = parseBunkerCsv(path, Charset.forName("MS949"));
        }

        bunkerLotRepository.deleteAllInBatch();
        bunkerLotRepository.saveAll(buffer);
        BunkerCoordinateBackfillService.TriggerResult triggerResult = bunkerCoordinateBackfillService.triggerAfterImport(path.toString());
        return new ImportResult(buffer.size(), triggerResult.isGeocodeJobStarted(), triggerResult.getEstimatedTargetCount());
    }

    private Path resolveImportPath(String csvPath) {
        Path requestedPath = Path.of(csvPath);
        if (Files.exists(requestedPath)) {
            return requestedPath;
        }

        String normalized = csvPath.replace('\\', '/');
        String composePrefix = "C:/compose/minio-data/csv_data/";
        if (normalized.startsWith(composePrefix)) {
            String fileName = normalized.substring(composePrefix.length());
            Path containerPath = Path.of("/data/csv_data", fileName);
            if (Files.exists(containerPath)) {
                log.info("Bunker CSV path fallback applied. requestedPath={}, containerPath={}", requestedPath, containerPath);
                return containerPath;
            }
        }

        throw new BusinessLogicException(
                ExceptionCode.INVALID_INPUT_VALUE,
                "대피소 CSV 파일을 찾을 수 없습니다. Docker 런타임에서는 /data/csv_data/Bunker_Dataset.csv 경로를 사용해주세요."
        );
    }

    private List<BunkerLot> parseBunkerCsv(Path path, Charset charset) throws IOException {
        List<BunkerLot> buffer = new ArrayList<>();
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
                BunkerLot lot = new BunkerLot();
                lot.setLocalGovCode(getString(row, COL_LOCAL_GOV_CODE));
                lot.setManagementNo(getString(row, COL_MANAGEMENT_NO));
                lot.setFullAddress(getString(row, COL_FULL_ADDRESS));
                lot.setRoadAddress(getString(row, COL_ROAD_ADDRESS));
                lot.setRoadZipCode(getString(row, COL_ROAD_ZIP_CODE));
                lot.setDataUpdateType(getString(row, COL_DATA_UPDATE_TYPE));
                lot.setDesignationDate(getDate(row, COL_DESIGNATION_DATE));
                lot.setReleaseDate(getDate(row, COL_RELEASE_DATE));
                lot.setOperationStatus(getString(row, COL_OPERATION_STATUS));
                lot.setFacilityName(getString(row, COL_FACILITY_NAME));
                lot.setFacilityCategory(getString(row, COL_FACILITY_CATEGORY));
                lot.setFacilityLocation(getString(row, COL_FACILITY_LOCATION));
                lot.setFacilityAreaSquareMeter(getDouble(row, COL_FACILITY_AREA));
                lot.setMaxCapacity(getInt(row, COL_MAX_CAPACITY));
                lot.setLastModifiedAt(getString(row, COL_LAST_MODIFIED_AT));
                lot.setLatitude(getDouble(row, COL_LATITUDE));
                lot.setLongitude(getDouble(row, COL_LONGITUDE));
                lot.setCoordinateX(getDouble(row, COL_COORDINATE_X));
                lot.setCoordinateY(getDouble(row, COL_COORDINATE_Y));
                lot.setDataUpdatedAt(getString(row, COL_DATA_UPDATED_AT));

                if (!StringUtils.hasText(lot.getManagementNo()) || !StringUtils.hasText(lot.getFacilityName())) {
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
                || !parser.getHeaderMap().containsKey(COL_MANAGEMENT_NO)
                || !parser.getHeaderMap().containsKey(COL_FACILITY_NAME)
                || !parser.getHeaderMap().containsKey(COL_LATITUDE)
                || !parser.getHeaderMap().containsKey(COL_LONGITUDE)) {
            throw new IllegalStateException("필수 대피소 CSV 헤더를 찾을 수 없습니다.");
        }
    }

    @Transactional(readOnly = true)
    public BunkerDto.SearchResponse searchLots(double latitude,
                                               double longitude,
                                               double radiusKm,
                                               int limit) {
        GeoSearchBounds bounds = GeoSearchBounds.from(latitude, longitude, radiusKm);
        int responseLimit = GeoSearchCandidateWindow.responseLimit(limit);

        List<BunkerLot> candidates = bunkerLotRepository.searchInRadius(
                latitude,
                longitude,
                bounds.getMinLatitude(),
                bounds.getMaxLatitude(),
                bounds.getMinLongitude(),
                bounds.getMaxLongitude(),
                PageRequest.of(0, GeoSearchCandidateWindow.candidateLimit(responseLimit))
        );

        Comparator<BunkerDto.LotResponse> comparator = Comparator.comparing(
                item -> item.getDistanceKm() == null ? Double.MAX_VALUE : item.getDistanceKm());

        List<BunkerDto.LotResponse> items = candidates.stream()
                .map(lot -> toResponse(lot, latitude, longitude))
                .filter(item -> item.getDistanceKm() != null && item.getDistanceKm() <= radiusKm)
                .sorted(comparator)
                .limit(responseLimit)
                .collect(Collectors.toList());

        return BunkerDto.SearchResponse.builder()
                .totalCount(items.size())
                .items(items)
                .build();
    }

    private BunkerDto.LotResponse toResponse(BunkerLot lot, double lat, double lng) {
        Double distance = calculateDistanceKm(lat, lng, lot.getLatitude(), lot.getLongitude());
        return BunkerDto.LotResponse.builder()
                .bunkerLotId(lot.getBunkerLotId())
                .localGovCode(lot.getLocalGovCode())
                .managementNo(lot.getManagementNo())
                .fullAddress(lot.getFullAddress())
                .roadAddress(lot.getRoadAddress())
                .roadZipCode(lot.getRoadZipCode())
                .dataUpdateType(lot.getDataUpdateType())
                .designationDate(lot.getDesignationDate())
                .releaseDate(lot.getReleaseDate())
                .operationStatus(lot.getOperationStatus())
                .facilityName(lot.getFacilityName())
                .facilityCategory(lot.getFacilityCategory())
                .facilityLocation(lot.getFacilityLocation())
                .facilityAreaSquareMeter(lot.getFacilityAreaSquareMeter())
                .maxCapacity(lot.getMaxCapacity())
                .lastModifiedAt(lot.getLastModifiedAt())
                .latitude(lot.getLatitude())
                .longitude(lot.getLongitude())
                .coordinateX(lot.getCoordinateX())
                .coordinateY(lot.getCoordinateY())
                .dataUpdatedAt(lot.getDataUpdatedAt())
                .distanceKm(distance)
                .build();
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

    private LocalDate getDate(CSVRecord row, String column) {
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
