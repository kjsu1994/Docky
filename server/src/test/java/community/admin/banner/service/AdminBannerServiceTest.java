package community.admin.banner.service;

import community.admin.banner.dto.AdminBannerDto;
import community.admin.banner.entity.AdminBanner;
import community.admin.banner.entity.AdminBannerEvent;
import community.admin.banner.repository.AdminBannerEventRepository;
import community.admin.banner.repository.AdminBannerRepository;
import community.member.repository.MemberRepository;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.data.domain.Pageable;
import org.springframework.security.core.context.SecurityContextHolder;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentCaptor.forClass;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyCollection;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class AdminBannerServiceTest {

    @AfterEach
    void clearSecurityContext() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void publicBannersUseShortInstanceCache() {
        AdminBannerRepository bannerRepository = mock(AdminBannerRepository.class);
        AdminBannerService service = new AdminBannerService(
                bannerRepository,
                mock(AdminBannerEventRepository.class),
                mock(MemberRepository.class)
        );
        when(bannerRepository.findPublicDisplay(
                eq(AdminBanner.Placement.HOME_HERO),
                anyCollection(),
                any(LocalDateTime.class),
                any(Pageable.class)
        )).thenReturn(List.of(banner(1L)));

        AdminBannerDto.PublicListResponse first = service.getPublicBanners("HOME_HERO", "USER", 10);
        AdminBannerDto.PublicListResponse second = service.getPublicBanners("HOME_HERO", "USER", 10);

        assertThat(second).isSameAs(first);
        assertThat(first.getItems()).hasSize(1);
        verify(bannerRepository, times(1)).findPublicDisplay(
                eq(AdminBanner.Placement.HOME_HERO),
                anyCollection(),
                any(LocalDateTime.class),
                any(Pageable.class)
        );
    }

    @Test
    void cachedPublicBannerItemsAreImmutableSnapshot() {
        AdminBannerRepository bannerRepository = mock(AdminBannerRepository.class);
        AdminBannerService service = new AdminBannerService(
                bannerRepository,
                mock(AdminBannerEventRepository.class),
                mock(MemberRepository.class)
        );
        when(bannerRepository.findPublicDisplay(
                eq(AdminBanner.Placement.HOME_HERO),
                anyCollection(),
                any(LocalDateTime.class),
                any(Pageable.class)
        )).thenReturn(List.of(banner(1L)));

        AdminBannerDto.PublicListResponse response = service.getPublicBanners("HOME_HERO", "USER", 10);

        assertThat(response.getItems()).hasSize(1);
        assertThatThrownBy(() -> response.getItems().clear())
                .isInstanceOf(UnsupportedOperationException.class);
    }

    @Test
    void bannerMutationClearsPublicBannerCache() {
        AdminBannerRepository bannerRepository = mock(AdminBannerRepository.class);
        AdminBannerService service = new AdminBannerService(
                bannerRepository,
                mock(AdminBannerEventRepository.class),
                mock(MemberRepository.class)
        );
        AdminBanner banner = banner(1L);
        when(bannerRepository.findPublicDisplay(
                eq(AdminBanner.Placement.HOME_HERO),
                anyCollection(),
                any(LocalDateTime.class),
                any(Pageable.class)
        )).thenReturn(List.of(banner));
        when(bannerRepository.findById(1L)).thenReturn(Optional.of(banner));
        when(bannerRepository.save(any(AdminBanner.class))).thenAnswer(invocation -> invocation.getArgument(0));

        service.getPublicBanners("HOME_HERO", "USER", 10);

        AdminBannerDto.ActiveRequest request = new AdminBannerDto.ActiveRequest();
        request.setActiveYn(false);
        service.updateActive(1L, request);
        service.getPublicBanners("HOME_HERO", "USER", 10);

        verify(bannerRepository, times(2)).findPublicDisplay(
                eq(AdminBanner.Placement.HOME_HERO),
                anyCollection(),
                any(LocalDateTime.class),
                any(Pageable.class)
        );
    }

    @Test
    void duplicateImpressionEventsAreSuppressedInShortWindow() {
        AdminBannerRepository bannerRepository = mock(AdminBannerRepository.class);
        AdminBannerEventRepository eventRepository = mock(AdminBannerEventRepository.class);
        AdminBannerService service = new AdminBannerService(
                bannerRepository,
                eventRepository,
                mock(MemberRepository.class)
        );
        when(bannerRepository.findById(1L)).thenReturn(Optional.of(banner(1L)));

        AdminBannerDto.EventCreateRequest request = new AdminBannerDto.EventCreateRequest();
        request.setBannerId(1L);
        request.setEventType("IMPRESSION");
        request.setPlacement("HOME_HERO");

        service.createBannerEvent(request, "127.0.0.1", "smoke-agent");
        service.createBannerEvent(request, "127.0.0.1", "smoke-agent");

        verify(bannerRepository, times(1)).findById(1L);
        verify(eventRepository, times(1)).save(any(AdminBannerEvent.class));
    }

    @Test
    void knownPlacementVariantsShareImpressionDedupKey() {
        AdminBannerRepository bannerRepository = mock(AdminBannerRepository.class);
        AdminBannerEventRepository eventRepository = mock(AdminBannerEventRepository.class);
        AdminBannerService service = new AdminBannerService(
                bannerRepository,
                eventRepository,
                mock(MemberRepository.class)
        );
        when(bannerRepository.findById(1L)).thenReturn(Optional.of(banner(1L)));

        AdminBannerDto.EventCreateRequest first = eventRequest("IMPRESSION", " home_hero ");
        AdminBannerDto.EventCreateRequest second = eventRequest("IMPRESSION", "HOME_HERO");

        service.createBannerEvent(first, "127.0.0.1", "smoke-agent");
        service.createBannerEvent(second, "127.0.0.1", "smoke-agent");

        verify(bannerRepository, times(1)).findById(1L);
        verify(eventRepository, times(1)).save(any(AdminBannerEvent.class));
    }

    @Test
    void bannerEventsNormalizeKnownPlacementAndBoundHeaderValues() {
        AdminBannerRepository bannerRepository = mock(AdminBannerRepository.class);
        AdminBannerEventRepository eventRepository = mock(AdminBannerEventRepository.class);
        AdminBannerService service = new AdminBannerService(
                bannerRepository,
                eventRepository,
                mock(MemberRepository.class)
        );
        when(bannerRepository.findById(1L)).thenReturn(Optional.of(banner(1L)));

        AdminBannerDto.EventCreateRequest request = eventRequest("CLICK", " home_hero ");

        service.createBannerEvent(request, "1".repeat(100), "A".repeat(520));

        org.mockito.ArgumentCaptor<AdminBannerEvent> eventCaptor = forClass(AdminBannerEvent.class);
        verify(eventRepository).save(eventCaptor.capture());
        AdminBannerEvent event = eventCaptor.getValue();
        assertThat(event.getPlacement()).isEqualTo("HOME_HERO");
        assertThat(event.getClientIp()).hasSize(80);
        assertThat(event.getUserAgent()).hasSize(500);
    }

    @Test
    void clickEventsAreNotDeduplicatedByImpressionWindow() {
        AdminBannerRepository bannerRepository = mock(AdminBannerRepository.class);
        AdminBannerEventRepository eventRepository = mock(AdminBannerEventRepository.class);
        AdminBannerService service = new AdminBannerService(
                bannerRepository,
                eventRepository,
                mock(MemberRepository.class)
        );
        when(bannerRepository.findById(1L)).thenReturn(Optional.of(banner(1L)));

        AdminBannerDto.EventCreateRequest request = new AdminBannerDto.EventCreateRequest();
        request.setBannerId(1L);
        request.setEventType("CLICK");
        request.setPlacement("HOME_HERO");

        service.createBannerEvent(request, "127.0.0.1", "smoke-agent");
        service.createBannerEvent(request, "127.0.0.1", "smoke-agent");

        verify(bannerRepository, times(2)).findById(1L);
        verify(eventRepository, times(2)).save(any(AdminBannerEvent.class));
    }

    private AdminBannerDto.EventCreateRequest eventRequest(String eventType, String placement) {
        AdminBannerDto.EventCreateRequest request = new AdminBannerDto.EventCreateRequest();
        request.setBannerId(1L);
        request.setEventType(eventType);
        request.setPlacement(placement);
        return request;
    }

    private AdminBanner banner(Long id) {
        AdminBanner banner = new AdminBanner();
        banner.setBannerId(id);
        banner.setBannerType(AdminBanner.BannerType.NOTICE);
        banner.setPlacement(AdminBanner.Placement.HOME_HERO);
        banner.setTitle("운영 배너");
        banner.setRenderMode(AdminBanner.RenderMode.CONTENT);
        banner.setPriority(10);
        banner.setTargetAudience(AdminBanner.TargetAudience.ALL);
        banner.setActiveYn(true);
        return banner;
    }
}
