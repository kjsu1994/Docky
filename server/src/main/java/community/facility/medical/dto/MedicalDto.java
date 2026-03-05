package community.facility.medical.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

public class MedicalDto {

    @Getter
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class LotResponse {
        private Long medicalLotId;
        private String institutionCode;
        private String institutionName;
        private String institutionType;
        private String sidoName;
        private String sigunguName;
        private String regionAddress;
        private String roadAddress;
        private String departmentName;
        private LocalDate openedAt;
        private String primaryEquipmentCategory;
        private String primaryEquipmentCategoryCode;
        private Integer equipmentTypeCount;
        private Integer modelCount;
        private Integer totalEquipmentCount;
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
        private String locationCsvPath;
        private int importedCount;
        private int geocodedAddressCount;
    }

    @Getter
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class ImportJobResponse {
        private String status;
        private String phase;
        private String csvPath;
        private String locationCsvPath;
        private Integer round;
        private Integer importedCount;
        private Integer geocodedAddressCount;
        private Integer geocodeApiCallCount;
        private Integer importedEquipmentRowCount;
        private Integer progressTotalLots;
        private Integer progressProcessedLots;
        private Integer progressSavedLots;
        private Integer progressTotalEquipmentRows;
        private Integer progressSavedEquipmentRows;
        private Long totalLots;
        private Long joinableLots;
        private Long joinableLotsWithCoordinate;
        private Long unresolvedByLocationCsv;
        private Long joinableMissingCoordinate;
        private String message;
        private LocalDateTime startedAt;
        private LocalDateTime finishedAt;
    }

    @Getter
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class EquipmentItem {
        private Long medicalEquipmentId;
        private String equipmentCategoryName;
        private String equipmentCategoryCode;
        private String equipmentTypeName;
        private String equipmentTypeCode;
        private String modelName;
        private String permitNo;
        private Integer equipmentCount;
    }

    @Getter
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class LotDetailResponse {
        private LotResponse lot;
        private int equipmentTotalCount;
        private List<EquipmentItem> equipmentItems;
    }
}
