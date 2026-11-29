package community.admin.banner.service;

import community.admin.banner.dto.AdminBannerDto;
import community.admin.banner.entity.AdminBanner;
import community.admin.banner.entity.AdminBannerAudit;
import community.admin.banner.entity.AdminBannerEvent;
import community.admin.banner.repository.AdminBannerAuditRepository;
import community.admin.banner.repository.AdminBannerEventRepository;
import community.admin.banner.repository.AdminBannerRepository;
import community.exception.BusinessLogicException;
import community.exception.ExceptionCode;
import community.member.entity.Member;
import community.member.repository.MemberRepository;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.net.URI;
import java.time.LocalDateTime;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.concurrent.ConcurrentHashMap;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

@Service
@Transactional
public class AdminBannerService {
    private static final int ADMIN_BANNER_PAGE_SIZE_MAX = 50;
    private static final long PUBLIC_BANNER_CACHE_TTL_MILLIS = 60_000L;
    private static final int PUBLIC_BANNER_CACHE_MAX_SIZE = 128;
    private static final long IMPRESSION_DEDUP_TTL_MILLIS = 30_000L;
    private static final long IMPRESSION_DEDUP_TRIM_INTERVAL_MILLIS = 5_000L;
    private static final int IMPRESSION_DEDUP_CACHE_MAX_SIZE = 50_000;
    private static final long BANNER_EVENT_RATE_LIMIT_WINDOW_MILLIS = 30_000L;
    private static final long BANNER_EVENT_RATE_LIMIT_TRIM_INTERVAL_MILLIS = 60_000L;
    private static final int BANNER_EVENT_RATE_LIMIT_MAX = 120;
    private static final int BANNER_EVENT_RATE_LIMIT_CACHE_MAX_SIZE = 20_000;
    private static final int BANNER_EVENT_PLACEMENT_LENGTH_MAX = 40;
    private static final int BANNER_EVENT_CLIENT_IP_LENGTH_MAX = 80;
    private static final int BANNER_EVENT_MEMBER_EMAIL_LENGTH_MAX = 100;
    private static final int BANNER_EVENT_USER_AGENT_LENGTH_MAX = 500;
    private static final int BANNER_LINK_URL_LENGTH_MAX = 300;
    private static final Pattern UNSAFE_BANNER_URL_CHARS = Pattern.compile("[\"'\\\\\\x00-\\x1F\\x7F]");
    private static final String ADSENSE_PROVIDER = "ADSENSE";
    private static final Pattern ADSENSE_CLIENT_ID = Pattern.compile("ca-pub-\\d{10,30}");
    private static final Pattern ADSENSE_SLOT_ID = Pattern.compile("\\d{4,20}");

    private final AdminBannerRepository adminBannerRepository;
    private final AdminBannerEventRepository adminBannerEventRepository;
    private final MemberRepository memberRepository;
    private final AdminBannerAuditRepository adminBannerAuditRepository;
    private final Object publicBannerCacheLock = new Object();
    private final Map<String, CachedValue<AdminBannerDto.PublicListResponse>> publicBannerCache = new ConcurrentHashMap<>();
    private final Map<String, Long> recentImpressionEventKeys = new ConcurrentHashMap<>();
    private final Map<String, EventRateBucket> bannerEventRateBuckets = new ConcurrentHashMap<>();
    private volatile long lastImpressionDedupTrimAtMillis;
    private volatile long lastEventRateBucketTrimAtMillis;

    @Autowired
    public AdminBannerService(AdminBannerRepository adminBannerRepository,
                              AdminBannerEventRepository adminBannerEventRepository,
                              MemberRepository memberRepository,
                              AdminBannerAuditRepository adminBannerAuditRepository) {
        this.adminBannerRepository = adminBannerRepository;
        this.adminBannerEventRepository = adminBannerEventRepository;
        this.memberRepository = memberRepository;
        this.adminBannerAuditRepository = adminBannerAuditRepository;
    }

    public AdminBannerService(AdminBannerRepository adminBannerRepository,
                              AdminBannerEventRepository adminBannerEventRepository,
                              MemberRepository memberRepository) {
        this(adminBannerRepository, adminBannerEventRepository, memberRepository, null);
    }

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
        AdminBanner saved = adminBannerRepository.save(banner);
        logBannerAudit("CREATE", saved);
        AdminBannerDto.Response response = AdminBannerDto.toResponse(saved);
        clearPublicBannerCache();
        return response;
    }

    public AdminBannerDto.Response updateBanner(long bannerId, AdminBannerDto.UpdateRequest request) {
        AdminBanner banner = findBanner(bannerId);
        applyUpdateRequest(banner, request);
        validateSchedule(banner.getStartAt(), banner.getEndAt());
        AdminBanner saved = adminBannerRepository.save(banner);
        logBannerAudit("UPDATE", saved);
        AdminBannerDto.Response response = AdminBannerDto.toResponse(saved);
        clearPublicBannerCache();
        return response;
    }

    public AdminBannerDto.Response updateActive(long bannerId, AdminBannerDto.ActiveRequest request) {
        AdminBanner banner = findBanner(bannerId);
        if (request.getActiveYn() == null) {
            throw new BusinessLogicException(ExceptionCode.INVALID_INPUT_VALUE);
        }
        banner.setActiveYn(request.getActiveYn());
        AdminBanner saved = adminBannerRepository.save(banner);
        logBannerAudit(Boolean.TRUE.equals(saved.getActiveYn()) ? "ACTIVATE" : "DEACTIVATE", saved);
        AdminBannerDto.Response response = AdminBannerDto.toResponse(saved);
        clearPublicBannerCache();
        return response;
    }

    public void deleteBanner(long bannerId) {
        AdminBanner banner = findBanner(bannerId);
        logBannerAudit("DELETE", banner);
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
            trimPublicBannerCache(now, cacheKey);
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
                .map(this::toPublicBannerResponse)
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
        if (reserveBannerEventRateLimitKey(buildEventActor(normalizedClientIp, normalizedUserAgent, principal))) {
            return;
        }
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
        return bannerId + ":" + nullToDash(placement) + ":" + buildEventActor(clientIp, userAgent, principal);
    }

    private String buildEventActor(String clientIp, String userAgent, String principal) {
        return principal == null || principal.isBlank()
                ? "anon:" + nullToDash(clientIp) + ":" + Integer.toHexString(Objects.hashCode(userAgent))
                : "member:" + principal.trim().toLowerCase(Locale.ROOT);
    }

    private void releaseImpressionEventKey(String key) {
        if (key != null) {
            recentImpressionEventKeys.remove(key);
        }
    }

    private void trimExpiredImpressionKeys(long now) {
        boolean overMaxSize = recentImpressionEventKeys.size() > IMPRESSION_DEDUP_CACHE_MAX_SIZE;
        if (!overMaxSize && now - lastImpressionDedupTrimAtMillis < IMPRESSION_DEDUP_TRIM_INTERVAL_MILLIS) {
            return;
        }

        lastImpressionDedupTrimAtMillis = now;
        recentImpressionEventKeys.entrySet().removeIf(entry -> entry.getValue() <= now);
        if (recentImpressionEventKeys.size() > IMPRESSION_DEDUP_CACHE_MAX_SIZE) {
            recentImpressionEventKeys.clear();
        }
    }

    private boolean reserveBannerEventRateLimitKey(String actor) {
        long now = System.currentTimeMillis();
        trimExpiredEventRateBuckets(now);
        boolean[] limited = {false};
        bannerEventRateBuckets.compute(actor, (key, bucket) -> {
            if (bucket == null || bucket.expiresAtMillis <= now) {
                return new EventRateBucket(now + BANNER_EVENT_RATE_LIMIT_WINDOW_MILLIS, 1);
            }
            if (bucket.count >= BANNER_EVENT_RATE_LIMIT_MAX) {
                limited[0] = true;
                return bucket;
            }
            return new EventRateBucket(bucket.expiresAtMillis, bucket.count + 1);
        });
        if (bannerEventRateBuckets.size() > BANNER_EVENT_RATE_LIMIT_CACHE_MAX_SIZE) {
            bannerEventRateBuckets.clear();
        }
        return limited[0];
    }

    private void trimExpiredEventRateBuckets(long now) {
        if (bannerEventRateBuckets.isEmpty()) {
            return;
        }
        // 매 배너 이벤트 요청마다 최대 2만건 맵을 전체 순회하지 않도록 60초 주기 가드를 적용한다.
        boolean overCapacity = bannerEventRateBuckets.size() > BANNER_EVENT_RATE_LIMIT_CACHE_MAX_SIZE;
        if (!overCapacity && now - lastEventRateBucketTrimAtMillis < BANNER_EVENT_RATE_LIMIT_TRIM_INTERVAL_MILLIS) {
            return;
        }
        lastEventRateBucketTrimAtMillis = now;
        bannerEventRateBuckets.entrySet().removeIf(entry -> entry.getValue().expiresAtMillis <= now);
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
        banner.setImageUrl(normalizeBannerUrl(request.getImageUrl()));
        banner.setLinkUrl(normalizeBannerLinkUrl(request.getLinkUrl()));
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
        normalizeAdvertisingFields(banner);
    }

    private void applyUpdateRequest(AdminBanner banner, AdminBannerDto.UpdateRequest request) {
        if (request.getBannerType() != null) banner.setBannerType(parseBannerType(request.getBannerType(), false));
        if (request.getPlacement() != null) banner.setPlacement(parsePlacement(request.getPlacement(), false));
        if (request.getTitle() != null && !request.getTitle().trim().isEmpty()) banner.setTitle(request.getTitle().trim());
        if (request.getDescription() != null) banner.setDescription(trimToNull(request.getDescription()));
        if (request.getImageUrl() != null) banner.setImageUrl(normalizeBannerUrl(request.getImageUrl()));
        if (request.getLinkUrl() != null) banner.setLinkUrl(normalizeBannerLinkUrl(request.getLinkUrl()));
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
        normalizeAdvertisingFields(banner);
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

    private String normalizeBannerUrl(String value) {
        String trimmed = trimToNull(value);
        if (trimmed == null) return null;
        if (UNSAFE_BANNER_URL_CHARS.matcher(trimmed).find()) {
            throw new BusinessLogicException(ExceptionCode.INVALID_INPUT_VALUE, "배너 URL에 사용할 수 없는 문자가 포함되어 있습니다.");
        }
        if (trimmed.startsWith("/") && !trimmed.startsWith("//")) {
            return trimmed;
        }
        try {
            URI uri = URI.create(trimmed);
            String scheme = uri.getScheme();
            if (scheme != null
                    && ("http".equalsIgnoreCase(scheme) || "https".equalsIgnoreCase(scheme))
                    && uri.getHost() != null
                    && !uri.getHost().isBlank()) {
                return trimmed;
            }
        } catch (IllegalArgumentException ignored) {
            // 아래 표준 오류로 통일한다.
        }
        throw new BusinessLogicException(ExceptionCode.INVALID_INPUT_VALUE, "배너 URL은 http(s) 또는 /로 시작하는 내부 경로만 사용할 수 있습니다.");
    }

    private String normalizeBannerLinkUrl(String value) {
        String trimmed = trimToNull(value);
        if (trimmed == null) return null;
        if (trimmed.length() > BANNER_LINK_URL_LENGTH_MAX || UNSAFE_BANNER_URL_CHARS.matcher(trimmed).find()) {
            throw new BusinessLogicException(ExceptionCode.INVALID_INPUT_VALUE);
        }
        if (isAllowedInternalBannerLink(trimmed)) {
            return trimmed;
        }
        try {
            URI uri = URI.create(trimmed);
            String scheme = uri.getScheme();
            if (scheme != null
                    && ("http".equalsIgnoreCase(scheme) || "https".equalsIgnoreCase(scheme))
                    && uri.getHost() != null
                    && !uri.getHost().isBlank()) {
                return trimmed;
            }
        } catch (IllegalArgumentException ignored) {
            // Fall through to the shared validation error.
        }
        throw invalidBannerUrlException();
    }

    private BusinessLogicException invalidBannerUrlException() {
        try {
            normalizeBannerUrl("javascript:invalid");
        } catch (BusinessLogicException exception) {
            return exception;
        }
        return new BusinessLogicException(ExceptionCode.INVALID_INPUT_VALUE);
    }

    private boolean isAllowedInternalBannerLink(String value) {
        if (!value.startsWith("/") || value.startsWith("//")) {
            return false;
        }
        try {
            URI uri = URI.create(value);
            if (uri.isAbsolute() || uri.getRawAuthority() != null) {
                return false;
            }
            String path = uri.getPath();
            String query = uri.getRawQuery();
            String fragment = uri.getRawFragment();
            if ("/".equals(path) || "/login".equals(path) || "/register".equals(path)) {
                return query == null && fragment == null;
            }
            if ("/queue".equals(path)) {
                return fragment == null;
            }
            return "/app".equals(path) || path.startsWith("/app/");
        } catch (IllegalArgumentException ignored) {
            return false;
        }
    }

    private AdminBannerDto.Response toPublicBannerResponse(AdminBanner banner) {
        AdminBannerDto.Response response = AdminBannerDto.toResponse(banner);
        String renderMode = response.getRenderMode();
        String adProvider = trimToNull(response.getAdProvider());
        String adsenseClient = trimToNull(response.getAdsenseClient());
        String adsenseSlot = trimToNull(response.getAdsenseSlot());
        if (AdminBanner.RenderMode.ADSENSE.name().equals(renderMode)) {
            if (isValidAdsenseProvider(adProvider)
                    && isValidAdsenseClient(adsenseClient)
                    && isValidAdsenseSlot(adsenseSlot)) {
                adProvider = ADSENSE_PROVIDER;
            } else {
                renderMode = AdminBanner.RenderMode.CONTENT.name();
                adProvider = null;
                adsenseClient = null;
                adsenseSlot = null;
            }
        }
        return new AdminBannerDto.Response(
                response.getBannerId(),
                response.getBannerType(),
                response.getPlacement(),
                response.getTitle(),
                response.getDescription(),
                safePublicBannerUrl(response.getImageUrl()),
                safePublicBannerLinkUrl(response.getLinkUrl()),
                response.getCtaText(),
                renderMode,
                adProvider,
                adsenseClient,
                adsenseSlot,
                response.getPriority(),
                response.getStartAt(),
                response.getEndAt(),
                response.getTargetAudience(),
                response.getActiveYn(),
                response.getCreatedAt(),
                response.getModifiedAt()
        );
    }

    private String safePublicBannerUrl(String value) {
        try {
            return normalizeBannerUrl(value);
        } catch (BusinessLogicException ignored) {
            return null;
        }
    }

    private String safePublicBannerLinkUrl(String value) {
        try {
            return normalizeBannerLinkUrl(value);
        } catch (BusinessLogicException ignored) {
            return null;
        }
    }

    private void normalizeAdvertisingFields(AdminBanner banner) {
        if (banner.getRenderMode() == AdminBanner.RenderMode.ADSENSE) {
            banner.setAdProvider(requireAdsenseProvider(banner.getAdProvider()));
            banner.setAdsenseClient(requireAdsenseClient(banner.getAdsenseClient()));
            banner.setAdsenseSlot(requireAdsenseSlot(banner.getAdsenseSlot()));
            return;
        }
        banner.setAdProvider(trimToNull(banner.getAdProvider()));
        banner.setAdsenseClient(trimToNull(banner.getAdsenseClient()));
        banner.setAdsenseSlot(trimToNull(banner.getAdsenseSlot()));
    }

    private String requireAdsenseProvider(String value) {
        String trimmed = trimToNull(value);
        if (!isValidAdsenseProvider(trimmed)) {
            throw new BusinessLogicException(ExceptionCode.INVALID_INPUT_VALUE, "애드센스 배너의 광고 제공자는 ADSENSE여야 합니다.");
        }
        return ADSENSE_PROVIDER;
    }

    private String requireAdsenseClient(String value) {
        String trimmed = trimToNull(value);
        if (!isValidAdsenseClient(trimmed)) {
            throw new BusinessLogicException(ExceptionCode.INVALID_INPUT_VALUE, "애드센스 클라이언트 ID 형식을 확인해주세요.");
        }
        return trimmed;
    }

    private String requireAdsenseSlot(String value) {
        String trimmed = trimToNull(value);
        if (!isValidAdsenseSlot(trimmed)) {
            throw new BusinessLogicException(ExceptionCode.INVALID_INPUT_VALUE, "애드센스 슬롯 ID는 숫자만 사용할 수 있습니다.");
        }
        return trimmed;
    }

    private boolean isValidAdsenseProvider(String value) {
        return ADSENSE_PROVIDER.equalsIgnoreCase(String.valueOf(value).trim());
    }

    private boolean isValidAdsenseClient(String value) {
        return value != null && ADSENSE_CLIENT_ID.matcher(value).matches();
    }

    private boolean isValidAdsenseSlot(String value) {
        return value != null && ADSENSE_SLOT_ID.matcher(value).matches();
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

    private void logBannerAudit(String actionType, AdminBanner banner) {
        if (adminBannerAuditRepository == null || banner == null) {
            return;
        }

        AuditActor actor = resolveAuditActor();
        AdminBannerAudit audit = new AdminBannerAudit();
        audit.setBannerId(banner.getBannerId());
        audit.setActionType(actionType);
        audit.setActorMemberId(actor.memberId);
        audit.setActorEmail(actor.email);
        audit.setBannerTitle(trimToLength(banner.getTitle(), 200));
        audit.setPlacement(banner.getPlacement() == null ? null : banner.getPlacement().name());
        audit.setActiveYn(banner.getActiveYn());
        audit.setDetail(trimToLength(bannerAuditDetail(banner), 1000));
        adminBannerAuditRepository.save(audit);
    }

    private AuditActor resolveAuditActor() {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        if (authentication == null || authentication.getName() == null || authentication.getName().isBlank()
                || "anonymousUser".equalsIgnoreCase(authentication.getName())) {
            return new AuditActor(null, "system");
        }

        String principal = authentication.getName().trim();
        return memberRepository.findByEmail(principal)
                .map(member -> new AuditActor(member.getMemberId(), trimToLength(member.getEmail(), 100)))
                .orElseGet(() -> new AuditActor(null, trimToLength(principal, 100)));
    }

    private String bannerAuditDetail(AdminBanner banner) {
        return "type=" + valueOf(banner.getBannerType())
                + ", placement=" + valueOf(banner.getPlacement())
                + ", target=" + valueOf(banner.getTargetAudience())
                + ", renderMode=" + valueOf(banner.getRenderMode())
                + ", priority=" + banner.getPriority()
                + ", active=" + banner.getActiveYn();
    }

    private String valueOf(Enum<?> value) {
        return value == null ? "-" : value.name();
    }

    private void clearPublicBannerCache() {
        publicBannerCache.clear();
    }

    private void trimPublicBannerCache(long now, String nextCacheKey) {
        publicBannerCache.entrySet().removeIf(entry -> !isFresh(entry.getValue(), now));
        if (publicBannerCache.size() >= PUBLIC_BANNER_CACHE_MAX_SIZE && !publicBannerCache.containsKey(nextCacheKey)) {
            publicBannerCache.clear();
        }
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

    private static class EventRateBucket {
        private final long expiresAtMillis;
        private final int count;

        private EventRateBucket(long expiresAtMillis, int count) {
            this.expiresAtMillis = expiresAtMillis;
            this.count = count;
        }
    }

    private static class AuditActor {
        private final Long memberId;
        private final String email;

        private AuditActor(Long memberId, String email) {
            this.memberId = memberId;
            this.email = email == null || email.isBlank() ? "system" : email;
        }
    }
}
