package community.admin.banner.service;

import community.admin.banner.dto.AdminBannerDto;
import community.admin.banner.entity.AdminBanner;
import community.admin.banner.entity.AdminBannerEvent;
import community.admin.banner.repository.AdminBannerEventRepository;
import community.admin.banner.repository.AdminBannerRepository;
import community.exception.BusinessLogicException;
import community.exception.ExceptionCode;
import community.member.entity.Member;
import community.member.repository.MemberRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.concurrent.ConcurrentHashMap;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
@Transactional
public class AdminBannerService {
    private static final int ADMIN_BANNER_PAGE_SIZE_MAX = 50;
    private static final long PUBLIC_BANNER_CACHE_TTL_MILLIS = 5_000L;
    private static final long IMPRESSION_DEDUP_TTL_MILLIS = 30_000L;
    private static final int IMPRESSION_DEDUP_CACHE_MAX_SIZE = 50_000;
    private static final int BANNER_EVENT_PLACEMENT_LENGTH_MAX = 40;
    private static final int BANNER_EVENT_CLIENT_IP_LENGTH_MAX = 80;
    private static final int BANNER_EVENT_MEMBER_EMAIL_LENGTH_MAX = 100;
    private static final int BANNER_EVENT_USER_AGENT_LENGTH_MAX = 500;

    private final AdminBannerRepository adminBannerRepository;
    private final AdminBannerEventRepository adminBannerEventRepository;
    private final MemberRepository memberRepository;
    private final Object publicBannerCacheLock = new Object();
    private final Map<String, CachedValue<AdminBannerDto.PublicListResponse>> publicBannerCache = new ConcurrentHashMap<>();
    private final Map<String, Long> recentImpressionEventKeys = new ConcurrentHashMap<>();

    @Transactional(readOnly = true)
    public AdminBannerDto.PageResponse getAdminBanners(String placement, String type, Boolean activeYn, int page, int size) {
        Pageable pageable = pageRequest(page, size);
        AdminBanner.Placement parsedPlacement = parsePlacement(placement, true);
        AdminBanner.BannerType parsedType = parseBannerType(type, true);

        Page<AdminBanner> result = adminBannerRepository.searchAdminPage(parsedPlacement, parsedType, activeYn, pageable);
        List<AdminBannerDto.Response> items = result.getContent().stream()
                .map(AdminBannerDto::toResponse)
                .collect(Collectors.toList());
        return new AdminBannerDto.PageResponse(items, pageable.getPageNumber() + 1, pageable.getPageSize(), result.getTotalElements(), result.getTotalPages());
    }

    public AdminBannerDto.Response createBanner(AdminBannerDto.CreateRequest request) {
        AdminBanner banner = new AdminBanner();
        applyCreateRequest(banner, request);
        validateSchedule(banner.getStartAt(), banner.getEndAt());
        AdminBannerDto.Response response = AdminBannerDto.toResponse(adminBannerRepository.save(banner));
        clearPublicBannerCache();
        return response;
    }

    public AdminBannerDto.Response updateBanner(long bannerId, AdminBannerDto.UpdateRequest request) {
        AdminBanner banner = findBanner(bannerId);
        applyUpdateRequest(banner, request);
        validateSchedule(banner.getStartAt(), banner.getEndAt());
        AdminBannerDto.Response response = AdminBannerDto.toResponse(adminBannerRepository.save(banner));
        clearPublicBannerCache();
        return response;
    }

    public AdminBannerDto.Response updateActive(long bannerId, AdminBannerDto.ActiveRequest request) {
        AdminBanner banner = findBanner(bannerId);
        if (request.getActiveYn() == null) {
            throw new BusinessLogicException(ExceptionCode.INVALID_INPUT_VALUE);
        }
        banner.setActiveYn(request.getActiveYn());
        AdminBannerDto.Response response = AdminBannerDto.toResponse(adminBannerRepository.save(banner));
        clearPublicBannerCache();
        return response;
    }

    public void deleteBanner(long bannerId) {
        AdminBanner banner = findBanner(bannerId);
        adminBannerRepository.delete(banner);
        clearPublicBannerCache();
    }

    @Transactional(readOnly = true)
    public AdminBannerDto.PublicListResponse getPublicBanners(String placement, String target, int limit) {
        int normalizedLimit = Math.max(1, Math.min(30, limit));
        AdminBanner.Placement parsedPlacement = parsePlacement(placement, false);
        AdminBanner.TargetAudience parsedTarget = parseTargetAudience(target, false);
        String cacheKey = parsedPlacement.name() + ":" + parsedTarget.name() + ":" + normalizedLimit;
        long now = System.currentTimeMillis();
        CachedValue<AdminBannerDto.PublicListResponse> cached = publicBannerCache.get(cacheKey);
        if (isFresh(cached, now)) {
            return cached.value;
        }

        synchronized (publicBannerCacheLock) {
            cached = publicBannerCache.get(cacheKey);
            if (isFresh(cached, now)) {
                return cached.value;
            }
            AdminBannerDto.PublicListResponse response = loadPublicBanners(parsedPlacement, parsedTarget, normalizedLimit);
            publicBannerCache.put(cacheKey, new CachedValue<>(response, now + PUBLIC_BANNER_CACHE_TTL_MILLIS));
            return response;
        }
    }

    private AdminBannerDto.PublicListResponse loadPublicBanners(AdminBanner.Placement parsedPlacement,
                                                               AdminBanner.TargetAudience parsedTarget,
                                                               int normalizedLimit) {
        Pageable pageable = PageRequest.of(0, normalizedLimit);
        List<AdminBanner.TargetAudience> targets = parsedTarget == AdminBanner.TargetAudience.ALL
                ? Arrays.asList(AdminBanner.TargetAudience.ALL)
                : Arrays.asList(AdminBanner.TargetAudience.ALL, parsedTarget);

        List<AdminBannerDto.Response> items = adminBannerRepository.findPublicDisplay(
                        parsedPlacement,
                        targets,
                        LocalDateTime.now(),
                        pageable
                ).stream()
                .map(AdminBannerDto::toResponse)
                .collect(Collectors.toList());
        // 캐시 응답은 caller-side mutation으로 오염되지 않도록 immutable snapshot으로 보관한다.
        return new AdminBannerDto.PublicListResponse(List.copyOf(items));
    }

    public void createBannerEvent(AdminBannerDto.EventCreateRequest request, String clientIp, String userAgent) {
        Long bannerId = request.getBannerId();
        if (bannerId == null) {
            throw new BusinessLogicException(ExceptionCode.INVALID_INPUT_VALUE);
        }
        AdminBannerEvent.EventType eventType = parseEventType(request.getEventType());
        String placement = normalizeEventPlacement(request.getPlacement());
        String normalizedClientIp = trimToLength(clientIp, BANNER_EVENT_CLIENT_IP_LENGTH_MAX);
        String normalizedUserAgent = trimToLength(userAgent, BANNER_EVENT_USER_AGENT_LENGTH_MAX);
        String principal = resolvePrincipal();
        String impressionDedupKey = eventType == AdminBannerEvent.EventType.IMPRESSION
                ? buildImpressionDedupKey(bannerId, placement, normalizedClientIp, normalizedUserAgent, principal)
                : null;

        if (impressionDedupKey != null && reserveDuplicateImpressionEvent(impressionDedupKey)) {
            return;
        }

        try {
            AdminBanner banner = findBanner(bannerId);
            AdminBannerEvent event = new AdminBannerEvent();
            event.setBannerId(banner.getBannerId());
            event.setEventType(eventType);
            event.setPlacement(placement);
            event.setClientIp(normalizedClientIp);
            event.setUserAgent(normalizedUserAgent);

            if (principal != null) {
                Member member = memberRepository.findByEmail(principal).orElse(null);
                if (member != null) {
                    event.setMemberId(member.getMemberId());
                    event.setMemberEmail(trimToLength(member.getEmail(), BANNER_EVENT_MEMBER_EMAIL_LENGTH_MAX));
                } else {
                    event.setMemberEmail(trimToLength(principal, BANNER_EVENT_MEMBER_EMAIL_LENGTH_MAX));
                }
            }

            adminBannerEventRepository.save(event);
        } catch (RuntimeException eventError) {
            releaseImpressionEventKey(impressionDedupKey);
            throw eventError;
        }
    }

    private String resolvePrincipal() {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        if (authentication == null) return null;
        String principal = authentication.getName();
        if (principal == null || principal.isBlank() || "anonymousUser".equalsIgnoreCase(principal)) return null;
        return principal;
    }

    private boolean reserveDuplicateImpressionEvent(String key) {
        long now = System.currentTimeMillis();
        trimExpiredImpressionKeys(now);

        long expiresAt = now + IMPRESSION_DEDUP_TTL_MILLIS;
        Long previousExpiresAt = recentImpressionEventKeys.putIfAbsent(key, expiresAt);
        if (previousExpiresAt == null) return false;
        if (previousExpiresAt > now) return true;

        recentImpressionEventKeys.put(key, expiresAt);
        return false;
    }

    private String buildImpressionDedupKey(Long bannerId, String placement, String clientIp, String userAgent, String principal) {
        String actor = principal == null || principal.isBlank()
                ? "anon:" + nullToDash(clientIp) + ":" + Integer.toHexString(Objects.hashCode(userAgent))
                : "member:" + principal.trim().toLowerCase(Locale.ROOT);
        return bannerId + ":" + nullToDash(placement) + ":" + actor;
    }

    private void releaseImpressionEventKey(String key) {
        if (key != null) {
            recentImpressionEventKeys.remove(key);
        }
    }

    private void trimExpiredImpressionKeys(long now) {
        if (recentImpressionEventKeys.size() <= IMPRESSION_DEDUP_CACHE_MAX_SIZE) return;
        recentImpressionEventKeys.entrySet().removeIf(entry -> entry.getValue() <= now);
        if (recentImpressionEventKeys.size() > IMPRESSION_DEDUP_CACHE_MAX_SIZE) {
            recentImpressionEventKeys.clear();
        }
    }

    private String nullToDash(String value) {
        return value == null ? "-" : value;
    }

    private AdminBanner findBanner(long bannerId) {
        return adminBannerRepository.findById(bannerId)
                .orElseThrow(() -> new BusinessLogicException(ExceptionCode.NOT_ACCEPTABLE));
    }

    private void applyCreateRequest(AdminBanner banner, AdminBannerDto.CreateRequest request) {
        banner.setBannerType(parseBannerType(request.getBannerType(), false));
        banner.setPlacement(parsePlacement(request.getPlacement(), false));
        banner.setTitle(request.getTitle());
        banner.setDescription(trimToNull(request.getDescription()));
        banner.setImageUrl(trimToNull(request.getImageUrl()));
        banner.setLinkUrl(trimToNull(request.getLinkUrl()));
        banner.setCtaText(trimToNull(request.getCtaText()));
        banner.setRenderMode(parseRenderMode(request.getRenderMode(), false));
        banner.setAdProvider(trimToNull(request.getAdProvider()));
        banner.setAdsenseClient(trimToNull(request.getAdsenseClient()));
        banner.setAdsenseSlot(trimToNull(request.getAdsenseSlot()));
        banner.setPriority(request.getPriority() == null ? 0 : request.getPriority());
        banner.setStartAt(request.getStartAt());
        banner.setEndAt(request.getEndAt());
        banner.setTargetAudience(parseTargetAudience(request.getTargetAudience(), false));
        banner.setActiveYn(request.getActiveYn() == null || request.getActiveYn());
    }

    private void applyUpdateRequest(AdminBanner banner, AdminBannerDto.UpdateRequest request) {
        if (request.getBannerType() != null) banner.setBannerType(parseBannerType(request.getBannerType(), false));
        if (request.getPlacement() != null) banner.setPlacement(parsePlacement(request.getPlacement(), false));
        if (request.getTitle() != null && !request.getTitle().trim().isEmpty()) banner.setTitle(request.getTitle().trim());
        if (request.getDescription() != null) banner.setDescription(trimToNull(request.getDescription()));
        if (request.getImageUrl() != null) banner.setImageUrl(trimToNull(request.getImageUrl()));
        if (request.getLinkUrl() != null) banner.setLinkUrl(trimToNull(request.getLinkUrl()));
        if (request.getCtaText() != null) banner.setCtaText(trimToNull(request.getCtaText()));
        if (request.getRenderMode() != null) banner.setRenderMode(parseRenderMode(request.getRenderMode(), false));
        if (request.getAdProvider() != null) banner.setAdProvider(trimToNull(request.getAdProvider()));
        if (request.getAdsenseClient() != null) banner.setAdsenseClient(trimToNull(request.getAdsenseClient()));
        if (request.getAdsenseSlot() != null) banner.setAdsenseSlot(trimToNull(request.getAdsenseSlot()));
        if (request.getPriority() != null) banner.setPriority(request.getPriority());
        if (request.getStartAt() != null || request.getEndAt() != null) {
            banner.setStartAt(request.getStartAt());
            banner.setEndAt(request.getEndAt());
        }
        if (request.getTargetAudience() != null) banner.setTargetAudience(parseTargetAudience(request.getTargetAudience(), false));
        if (request.getActiveYn() != null) banner.setActiveYn(request.getActiveYn());
    }

    private void validateSchedule(LocalDateTime startAt, LocalDateTime endAt) {
        if (startAt != null && endAt != null && endAt.isBefore(startAt)) {
            throw new BusinessLogicException(ExceptionCode.INVALID_INPUT_VALUE);
        }
    }

    private AdminBanner.BannerType parseBannerType(String raw, boolean nullable) {
        if (raw == null || raw.isBlank()) {
            if (nullable) return null;
            return AdminBanner.BannerType.NOTICE;
        }
        try {
            return AdminBanner.BannerType.valueOf(raw.trim().toUpperCase(Locale.ROOT));
        } catch (Exception e) {
            throw new BusinessLogicException(ExceptionCode.INVALID_INPUT_VALUE);
        }
    }

    private AdminBanner.Placement parsePlacement(String raw, boolean nullable) {
        if (raw == null || raw.isBlank()) {
            if (nullable) return null;
            return AdminBanner.Placement.HOME_HERO;
        }
        try {
            return AdminBanner.Placement.valueOf(raw.trim().toUpperCase(Locale.ROOT));
        } catch (Exception e) {
            throw new BusinessLogicException(ExceptionCode.INVALID_INPUT_VALUE);
        }
    }

    private AdminBanner.TargetAudience parseTargetAudience(String raw, boolean nullable) {
        if (raw == null || raw.isBlank()) {
            if (nullable) return null;
            return AdminBanner.TargetAudience.ALL;
        }
        try {
            return AdminBanner.TargetAudience.valueOf(raw.trim().toUpperCase(Locale.ROOT));
        } catch (Exception e) {
            throw new BusinessLogicException(ExceptionCode.INVALID_INPUT_VALUE);
        }
    }

    private AdminBanner.RenderMode parseRenderMode(String raw, boolean nullable) {
        if (raw == null || raw.isBlank()) {
            if (nullable) return null;
            return AdminBanner.RenderMode.CONTENT;
        }
        try {
            return AdminBanner.RenderMode.valueOf(raw.trim().toUpperCase(Locale.ROOT));
        } catch (Exception e) {
            throw new BusinessLogicException(ExceptionCode.INVALID_INPUT_VALUE);
        }
    }

    private String trimToNull(String value) {
        if (value == null) return null;
        String trimmed = value.trim();
        return trimmed.isEmpty() ? null : trimmed;
    }

    private String trimToLength(String value, int maxLength) {
        String trimmed = trimToNull(value);
        if (trimmed == null || trimmed.length() <= maxLength) return trimmed;
        return trimmed.substring(0, maxLength);
    }

    private String normalizeEventPlacement(String raw) {
        String trimmed = trimToLength(raw, BANNER_EVENT_PLACEMENT_LENGTH_MAX);
        if (trimmed == null) return null;
        try {
            return AdminBanner.Placement.valueOf(trimmed.toUpperCase(Locale.ROOT)).name();
        } catch (Exception ignored) {
            return trimmed;
        }
    }

    private void clearPublicBannerCache() {
        publicBannerCache.clear();
    }

    private boolean isFresh(CachedValue<?> cached, long now) {
        return cached != null && cached.expiresAtMillis > now;
    }

    private Pageable pageRequest(int page, int size) {
        int safePage = Math.max(1, page);
        int safeSize = Math.min(Math.max(1, size), ADMIN_BANNER_PAGE_SIZE_MAX);
        return PageRequest.of(safePage - 1, safeSize);
    }

    private AdminBannerEvent.EventType parseEventType(String raw) {
        if (raw == null || raw.isBlank()) {
            throw new BusinessLogicException(ExceptionCode.INVALID_INPUT_VALUE);
        }
        try {
            return AdminBannerEvent.EventType.valueOf(raw.trim().toUpperCase(Locale.ROOT));
        } catch (Exception e) {
            throw new BusinessLogicException(ExceptionCode.INVALID_INPUT_VALUE);
        }
    }

    private static class CachedValue<T> {
        private final T value;
        private final long expiresAtMillis;

        private CachedValue(T value, long expiresAtMillis) {
            this.value = value;
            this.expiresAtMillis = expiresAtMillis;
        }
    }
}
