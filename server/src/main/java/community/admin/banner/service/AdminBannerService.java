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
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
@Transactional
public class AdminBannerService {

    private final AdminBannerRepository adminBannerRepository;
    private final AdminBannerEventRepository adminBannerEventRepository;
    private final MemberRepository memberRepository;

    @Transactional(readOnly = true)
    public AdminBannerDto.PageResponse getAdminBanners(String placement, String type, Boolean activeYn, int page, int size) {
        Pageable pageable = PageRequest.of(Math.max(0, page - 1), size);
        AdminBanner.Placement parsedPlacement = parsePlacement(placement, true);
        AdminBanner.BannerType parsedType = parseBannerType(type, true);

        Page<AdminBanner> result = adminBannerRepository.searchAdminPage(parsedPlacement, parsedType, activeYn, pageable);
        List<AdminBannerDto.Response> items = result.getContent().stream()
                .map(AdminBannerDto::toResponse)
                .collect(Collectors.toList());
        return new AdminBannerDto.PageResponse(items, page, size, result.getTotalElements(), result.getTotalPages());
    }

    public AdminBannerDto.Response createBanner(AdminBannerDto.CreateRequest request) {
        AdminBanner banner = new AdminBanner();
        applyCreateRequest(banner, request);
        validateSchedule(banner.getStartAt(), banner.getEndAt());
        return AdminBannerDto.toResponse(adminBannerRepository.save(banner));
    }

    public AdminBannerDto.Response updateBanner(long bannerId, AdminBannerDto.UpdateRequest request) {
        AdminBanner banner = findBanner(bannerId);
        applyUpdateRequest(banner, request);
        validateSchedule(banner.getStartAt(), banner.getEndAt());
        return AdminBannerDto.toResponse(adminBannerRepository.save(banner));
    }

    public AdminBannerDto.Response updateActive(long bannerId, AdminBannerDto.ActiveRequest request) {
        AdminBanner banner = findBanner(bannerId);
        if (request.getActiveYn() == null) {
            throw new BusinessLogicException(ExceptionCode.INVALID_INPUT_VALUE);
        }
        banner.setActiveYn(request.getActiveYn());
        return AdminBannerDto.toResponse(adminBannerRepository.save(banner));
    }

    public void deleteBanner(long bannerId) {
        AdminBanner banner = findBanner(bannerId);
        adminBannerRepository.delete(banner);
    }

    @Transactional(readOnly = true)
    public AdminBannerDto.PublicListResponse getPublicBanners(String placement, String target, int limit) {
        int normalizedLimit = Math.max(1, Math.min(30, limit));
        Pageable pageable = PageRequest.of(0, normalizedLimit);
        AdminBanner.Placement parsedPlacement = parsePlacement(placement, false);
        AdminBanner.TargetAudience parsedTarget = parseTargetAudience(target, false);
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
        return new AdminBannerDto.PublicListResponse(items);
    }

    public void createBannerEvent(AdminBannerDto.EventCreateRequest request, String clientIp, String userAgent) {
        AdminBanner banner = findBanner(request.getBannerId());
        AdminBannerEvent event = new AdminBannerEvent();
        event.setBannerId(banner.getBannerId());
        event.setEventType(parseEventType(request.getEventType()));
        event.setPlacement(trimToNull(request.getPlacement()));
        event.setClientIp(trimToNull(clientIp));
        event.setUserAgent(trimToNull(userAgent));

        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        if (authentication != null) {
            String principal = authentication.getName();
            if (principal != null && !principal.isBlank() && !"anonymousUser".equalsIgnoreCase(principal)) {
                Member member = memberRepository.findByEmail(principal).orElse(null);
                if (member != null) {
                    event.setMemberId(member.getMemberId());
                    event.setMemberEmail(member.getEmail());
                } else {
                    event.setMemberEmail(principal);
                }
            }
        }

        adminBannerEventRepository.save(event);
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
}
