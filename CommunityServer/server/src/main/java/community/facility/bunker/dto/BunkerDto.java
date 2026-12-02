package community.facility.bunker.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;

import java.time.LocalDate;
import java.util.List;

public class BunkerDto {

    @Getter
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class LotResponse {
        private Long bunkerLotId;
        private String localGovCode;
        private String managementNo;
        private String fullAddress;
        private String roadAddress;
        private String roadZipCode;
        private String dataUpdateType;
        private LocalDate designationDate;
        private LocalDate releaseDate;
        private String operationStatus;
        private String facilityName;
        private String facilityCategory;
        private String facilityLocation;
        private Double facilityAreaSquareMeter;
        private Integer maxCapacity;
        private String lastModifiedAt;
        private Double latitude;
        private Double longitude;
        private Double coordinateX;
        private Double coordinateY;
        private String dataUpdatedAt;
        private Double distanceKm;
    }

    @Getter
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class SearchResponse {
        private int totalCount;
        private List<LotResponse> items;
    }

    @Getter
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class ImportResponse {
        private String csvPath;
        private int importedCount;
        private boolean geocodeJobStarted;
        private long estimatedTargetCount;
    }
}
