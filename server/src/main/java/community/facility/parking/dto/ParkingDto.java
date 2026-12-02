package community.facility.parking.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;

import java.util.List;

public class ParkingDto {

    @Getter
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class LotResponse {
        private Long parkingLotId;
        private String managementNo;
        private String parkingName;
        private String parkingCategory;
        private String parkingType;
        private String roadAddress;
        private String lotAddress;
        private Integer parkingSpaces;
        private String feeInfo;
        private Integer baseTimeMinutes;
        private Integer baseFee;
        private Integer extraTimeMinutes;
        private Integer extraFee;
        private Integer dayTicketFee;
        private Integer monthlyFee;
        private String operationDays;
        private String weekdayStart;
        private String weekdayEnd;
        private String saturdayStart;
        private String saturdayEnd;
        private String holidayStart;
        private String holidayEnd;
        private String paymentMethod;
        private String phoneNumber;
        private Double latitude;
        private Double longitude;
        private String accessibleYn;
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
