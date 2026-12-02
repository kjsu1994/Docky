package community.facility.restroom.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;

import java.util.List;

public class RestroomDto {

    @Getter
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class LotResponse {
        private Long restroomLotId;
        private String managementNo;
        private String restroomType;
        private String restroomName;
        private String roadAddress;
        private String lotAddress;
        private Integer maleToiletCount;
        private Integer maleUrinalCount;
        private Integer maleDisabledToiletCount;
        private Integer femaleToiletCount;
        private Integer femaleDisabledToiletCount;
        private String managerName;
        private String phoneNumber;
        private String openingTime;
        private String openingTimeDetail;
        private String ownershipType;
        private String emergencyBellYn;
        private String entranceCctvYn;
        private String diaperChangeYn;
        private Double latitude;
        private Double longitude;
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
