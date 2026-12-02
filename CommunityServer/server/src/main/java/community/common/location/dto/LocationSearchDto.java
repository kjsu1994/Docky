package community.common.location.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;

import java.util.List;

public class LocationSearchDto {

    @Getter
    @Builder
    @AllArgsConstructor
    public static class SuggestItem {
        private String address;
        private String roadAddress;
        private String jibunAddress;
        private Double latitude;
        private Double longitude;
    }

    @Getter
    @Builder
    @AllArgsConstructor
    public static class SuggestResponse {
        private int totalCount;
        private List<SuggestItem> items;
    }

    @Getter
    @Builder
    @AllArgsConstructor
    public static class GeocodeResponse {
        private String address;
        private String roadAddress;
        private String jibunAddress;
        private Double latitude;
        private Double longitude;
    }

    @Getter
    @Builder
    @AllArgsConstructor
    public static class NearbyItem {
        private String name;
        private String category;
        private String address;
        private String roadAddress;
        private Double latitude;
        private Double longitude;
        private Double distanceKm;
    }

    @Getter
    @Builder
    @AllArgsConstructor
    public static class NearbyResponse {
        private int totalCount;
        private List<NearbyItem> items;
    }
}
