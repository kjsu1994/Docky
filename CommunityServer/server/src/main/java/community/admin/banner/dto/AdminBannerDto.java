package community.admin.banner.dto;

import com.fasterxml.jackson.annotation.JsonAlias;
import com.fasterxml.jackson.annotation.JsonProperty;
import community.admin.banner.entity.AdminBanner;
import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import javax.validation.constraints.Max;
import javax.validation.constraints.Min;
import javax.validation.constraints.NotBlank;
import javax.validation.constraints.NotNull;
import javax.validation.constraints.Size;
import java.time.LocalDateTime;
import java.util.List;

public class AdminBannerDto {

    @Getter
    @Setter
    @NoArgsConstructor
    public static class CreateRequest {
        @JsonProperty("banner_type")
        @JsonAlias("bannerType")
        private String bannerType;

        private String placement;

        @NotBlank
        @Size(max = 200)
        private String title;

        @Size(max = 1000)
        private String description;

        @JsonProperty("image_url")
        @JsonAlias("imageUrl")
        @Size(max = 500)
        private String imageUrl;

        @JsonProperty("link_url")
        @JsonAlias("linkUrl")
        @Size(max = 500)
        private String linkUrl;

        @JsonProperty("cta_text")
        @JsonAlias("ctaText")
        @Size(max = 60)
        private String ctaText;

        @JsonProperty("render_mode")
        @JsonAlias("renderMode")
        private String renderMode;

        @JsonProperty("ad_provider")
        @JsonAlias("adProvider")
        @Size(max = 30)
        private String adProvider;

        @JsonProperty("adsense_client")
        @JsonAlias("adsenseClient")
        @Size(max = 80)
        private String adsenseClient;

        @JsonProperty("adsense_slot")
        @JsonAlias("adsenseSlot")
        @Size(max = 40)
        private String adsenseSlot;

        @Min(0)
        @Max(1000)
        private Integer priority;

        @JsonProperty("start_at")
        @JsonAlias("startAt")
        private LocalDateTime startAt;

        @JsonProperty("end_at")
        @JsonAlias("endAt")
        private LocalDateTime endAt;

        @JsonProperty("target_audience")
        @JsonAlias("targetAudience")
        private String targetAudience;

        @JsonProperty("active_yn")
        @JsonAlias("activeYn")
        private Boolean activeYn;
    }

    @Getter
    @Setter
    @NoArgsConstructor
    public static class UpdateRequest {
        @JsonProperty("banner_type")
        @JsonAlias("bannerType")
        private String bannerType;
        private String placement;
        @Size(max = 200)
        private String title;
        @Size(max = 1000)
        private String description;
        @JsonProperty("image_url")
        @JsonAlias("imageUrl")
        @Size(max = 500)
        private String imageUrl;
        @JsonProperty("link_url")
        @JsonAlias("linkUrl")
        @Size(max = 500)
        private String linkUrl;
        @JsonProperty("cta_text")
        @JsonAlias("ctaText")
        @Size(max = 60)
        private String ctaText;
        @JsonProperty("render_mode")
        @JsonAlias("renderMode")
        private String renderMode;
        @JsonProperty("ad_provider")
        @JsonAlias("adProvider")
        @Size(max = 30)
        private String adProvider;
        @JsonProperty("adsense_client")
        @JsonAlias("adsenseClient")
        @Size(max = 80)
        private String adsenseClient;
        @JsonProperty("adsense_slot")
        @JsonAlias("adsenseSlot")
        @Size(max = 40)
        private String adsenseSlot;
        @Min(0)
        @Max(1000)
        private Integer priority;
        @JsonProperty("start_at")
        @JsonAlias("startAt")
        private LocalDateTime startAt;
        @JsonProperty("end_at")
        @JsonAlias("endAt")
        private LocalDateTime endAt;
        @JsonProperty("target_audience")
        @JsonAlias("targetAudience")
        private String targetAudience;
        @JsonProperty("active_yn")
        @JsonAlias("activeYn")
        private Boolean activeYn;
    }

    @Getter
    @Setter
    @NoArgsConstructor
    public static class ActiveRequest {
        @JsonProperty("active_yn")
        @JsonAlias("activeYn")
        private Boolean activeYn;
    }

    @Getter
    @AllArgsConstructor
    public static class Response {
        private Long bannerId;
        private String bannerType;
        private String placement;
        private String title;
        private String description;
        private String imageUrl;
        private String linkUrl;
        private String ctaText;
        private String renderMode;
        private String adProvider;
        private String adsenseClient;
        private String adsenseSlot;
        private Integer priority;
        private LocalDateTime startAt;
        private LocalDateTime endAt;
        private String targetAudience;
        private Boolean activeYn;
        private LocalDateTime createdAt;
        private LocalDateTime modifiedAt;
    }

    @Getter
    @AllArgsConstructor
    public static class PageResponse {
        private List<Response> items;
        private int page;
        private int size;
        private long totalElements;
        private int totalPages;
    }

    @Getter
    @AllArgsConstructor
    public static class PublicListResponse {
        private List<Response> items;
    }

    @Getter
    @AllArgsConstructor
    public static class ImageUploadResponse {
        private String imageUrl;
    }

    @Getter
    @Setter
    @NoArgsConstructor
    public static class EventCreateRequest {
        @JsonProperty("banner_id")
        @JsonAlias("bannerId")
        @NotNull
        private Long bannerId;

        @JsonProperty("event_type")
        @JsonAlias("eventType")
        @NotBlank
        private String eventType;

        @Size(max = 40)
        private String placement;
    }

    public static Response toResponse(AdminBanner banner) {
        return new Response(
                banner.getBannerId(),
                banner.getBannerType().name(),
                banner.getPlacement().name(),
                banner.getTitle(),
                banner.getDescription(),
                banner.getImageUrl(),
                banner.getLinkUrl(),
                banner.getCtaText(),
                banner.getRenderMode().name(),
                banner.getAdProvider(),
                banner.getAdsenseClient(),
                banner.getAdsenseSlot(),
                banner.getPriority(),
                banner.getStartAt(),
                banner.getEndAt(),
                banner.getTargetAudience().name(),
                banner.getActiveYn(),
                banner.getCreatedAt(),
                banner.getModifiedAt()
        );
    }
}
