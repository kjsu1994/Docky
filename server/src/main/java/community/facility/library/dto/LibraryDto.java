package community.facility.library.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;

import java.util.List;

public class LibraryDto {

    @Getter
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class LotResponse {
        private Long libraryLotId;
        private String libraryName;
        private String sidoName;
        private String sigunguName;
        private String libraryType;
        private String closedDay;
        private String weekdayStart;
        private String weekdayEnd;
        private String saturdayStart;
        private String saturdayEnd;
        private String holidayStart;
        private String holidayEnd;
        private Integer readingSeatCount;
        private Integer bookCount;
        private Integer serialCount;
        private Integer nonBookCount;
        private Integer lendableCount;
        private Integer lendableDays;
        private String roadAddress;
        private String operatorName;
        private String phoneNumber;
        private Double siteArea;
        private Double buildingArea;
        private String homepageUrl;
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
