package community.admin.banner.service;

import community.admin.banner.dto.AdminBannerDto;
import community.admin.banner.entity.AdminBanner;
import community.admin.banner.entity.AdminBannerAudit;
import community.admin.banner.repository.AdminBannerAuditRepository;
import community.admin.banner.entity.AdminBannerEvent;
import community.admin.banner.repository.AdminBannerEventRepository;
import community.admin.banner.repository.AdminBannerRepository;
import community.exception.BusinessLogicException;
import community.member.entity.Member;
import community.member.repository.MemberRepository;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.data.domain.Pageable;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.test.util.ReflectionTestUtils;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentCaptor.forClass;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyCollection;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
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
    @SuppressWarnings("unchecked")
    void expiredPublicBannerCacheEntriesArePrunedBeforeNextMiss() {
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

        service.getPublicBanners("HOME_HERO", "USER", 10);
        Map<String, Object> cache = (Map<String, Object>) ReflectionTestUtils.getField(service, "publicBannerCache");
        assertThat(cache).isNotNull();
        Object cachedValue = cache.get("HOME_HERO:USER:10");
        assertThat(cachedValue).isNotNull();
        ReflectionTestUtils.setField(cachedValue, "expiresAtMillis", System.currentTimeMillis() - 1L);

        service.getPublicBanners("HOME_HERO", "ADMIN", 9);

        assertThat(cache).containsOnlyKeys("HOME_HERO:ADMIN:9");
        verify(bannerRepository, times(2)).findPublicDisplay(
                eq(AdminBanner.Placement.HOME_HERO),
                anyCollection(),
                any(LocalDateTime.class),
                any(Pageable.class)
        );
    }

    @Test
    @SuppressWarnings("unchecked")
    void publicBannerCacheResetsWhenKeySpaceExceedsSafetyLimit() {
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

        service.getPublicBanners("HOME_HERO", "USER", 10);
        Map<String, Object> cache = (Map<String, Object>) ReflectionTestUtils.getField(service, "publicBannerCache");
        assertThat(cache).isNotNull();
        Object cachedValue = cache.get("HOME_HERO:USER:10");
        assertThat(cachedValue).isNotNull();
        for (int index = 0; index < 128; index++) {
            cache.put("synthetic-key-" + index, cachedValue);
        }

        service.getPublicBanners("HOME_HERO", "ADMIN", 9);

        assertThat(cache).containsOnlyKeys("HOME_HERO:ADMIN:9");
        verify(bannerRepository, times(2)).findPublicDisplay(
                eq(AdminBanner.Placement.HOME_HERO),
                anyCollection(),
                any(LocalDateTime.class),
                any(Pageable.class)
        );
    }

    @Test
    void publicBannersDoNotExposeLegacyUnsafeUrls() {
        AdminBannerRepository bannerRepository = mock(AdminBannerRepository.class);
        AdminBannerService service = new AdminBannerService(
                bannerRepository,
                mock(AdminBannerEventRepository.class),
                mock(MemberRepository.class)
        );
        AdminBanner legacyUnsafeBanner = banner(1L);
        legacyUnsafeBanner.setImageUrl("/assets/banner.png\");background-image:url(javascript:alert(1))");
        legacyUnsafeBanner.setLinkUrl("javascript:alert(1)");
        AdminBanner safeBanner = banner(2L);
        safeBanner.setImageUrl("/assets/safe-banner.png");
        safeBanner.setLinkUrl("https://example.com/campaign");
        when(bannerRepository.findPublicDisplay(
                eq(AdminBanner.Placement.HOME_HERO),
                anyCollection(),
                any(LocalDateTime.class),
                any(Pageable.class)
        )).thenReturn(List.of(legacyUnsafeBanner, safeBanner));

        AdminBannerDto.PublicListResponse response = service.getPublicBanners("HOME_HERO", "USER", 10);

        assertThat(response.getItems()).hasSize(2);
        assertThat(response.getItems().get(0).getImageUrl()).isNull();
        assertThat(response.getItems().get(0).getLinkUrl()).isNull();
        assertThat(response.getItems().get(1).getImageUrl()).isEqualTo("/assets/safe-banner.png");
        assertThat(response.getItems().get(1).getLinkUrl()).isEqualTo("https://example.com/campaign");
    }

    @Test
    void publicBannersDoNotExposeLegacyServerEndpointLinks() {
        AdminBannerRepository bannerRepository = mock(AdminBannerRepository.class);
        AdminBannerService service = new AdminBannerService(
                bannerRepository,
                mock(AdminBannerEventRepository.class),
                mock(MemberRepository.class)
        );
        AdminBanner legacyInternalEndpoint = banner(1L);
        legacyInternalEndpoint.setImageUrl("/assets/banner.png");
        legacyInternalEndpoint.setLinkUrl("/api/members");
        when(bannerRepository.findPublicDisplay(
                eq(AdminBanner.Placement.HOME_HERO),
                anyCollection(),
                any(LocalDateTime.class),
                any(Pageable.class)
        )).thenReturn(List.of(legacyInternalEndpoint));

        AdminBannerDto.PublicListResponse response = service.getPublicBanners("HOME_HERO", "USER", 10);

        assertThat(response.getItems()).hasSize(1);
        assertThat(response.getItems().get(0).getImageUrl()).isEqualTo("/assets/banner.png");
        assertThat(response.getItems().get(0).getLinkUrl()).isNull();
    }

    @Test
    void publicBannersDowngradeLegacyInvalidAdsenseMetadata() {
        AdminBannerRepository bannerRepository = mock(AdminBannerRepository.class);
        AdminBannerService service = new AdminBannerService(
                bannerRepository,
                mock(AdminBannerEventRepository.class),
                mock(MemberRepository.class)
        );
        AdminBanner invalidAdsense = banner(1L);
        invalidAdsense.setRenderMode(AdminBanner.RenderMode.ADSENSE);
        invalidAdsense.setAdProvider("ADSENSE");
        invalidAdsense.setAdsenseClient("ca-pub-invalid");
        invalidAdsense.setAdsenseSlot("slot-script");
        AdminBanner validAdsense = banner(2L);
        validAdsense.setRenderMode(AdminBanner.RenderMode.ADSENSE);
        validAdsense.setAdProvider("adsense");
        validAdsense.setAdsenseClient("ca-pub-1234567890123456");
        validAdsense.setAdsenseSlot("1234567890");
        when(bannerRepository.findPublicDisplay(
                eq(AdminBanner.Placement.HOME_HERO),
                anyCollection(),
                any(LocalDateTime.class),
                any(Pageable.class)
        )).thenReturn(List.of(invalidAdsense, validAdsense));

        AdminBannerDto.PublicListResponse response = service.getPublicBanners("HOME_HERO", "USER", 10);

        assertThat(response.getItems()).hasSize(2);
        assertThat(response.getItems().get(0).getRenderMode()).isEqualTo("CONTENT");
        assertThat(response.getItems().get(0).getAdProvider()).isNull();
        assertThat(response.getItems().get(0).getAdsenseClient()).isNull();
        assertThat(response.getItems().get(0).getAdsenseSlot()).isNull();
        assertThat(response.getItems().get(1).getRenderMode()).isEqualTo("ADSENSE");
        assertThat(response.getItems().get(1).getAdProvider()).isEqualTo("ADSENSE");
        assertThat(response.getItems().get(1).getAdsenseClient()).isEqualTo("ca-pub-1234567890123456");
        assertThat(response.getItems().get(1).getAdsenseSlot()).isEqualTo("1234567890");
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
    void bannerMutationWritesAdminAuditWithActor() {
        AdminBannerRepository bannerRepository = mock(AdminBannerRepository.class);
        AdminBannerAuditRepository auditRepository = mock(AdminBannerAuditRepository.class);
        MemberRepository memberRepository = mock(MemberRepository.class);
        AdminBannerService service = new AdminBannerService(
                bannerRepository,
                mock(AdminBannerEventRepository.class),
                memberRepository,
                auditRepository
        );
        Member actor = new Member();
        actor.setMemberId(9L);
        actor.setEmail("admin@test.com");
        SecurityContextHolder.getContext().setAuthentication(new UsernamePasswordAuthenticationToken("admin@test.com", null));
        when(memberRepository.findByEmail("admin@test.com")).thenReturn(Optional.of(actor));
        when(bannerRepository.save(any(AdminBanner.class))).thenAnswer(invocation -> {
            AdminBanner banner = invocation.getArgument(0);
            banner.setBannerId(7L);
            return banner;
        });

        service.createBanner(createRequest());

        org.mockito.ArgumentCaptor<AdminBannerAudit> auditCaptor = forClass(AdminBannerAudit.class);
        verify(auditRepository).save(auditCaptor.capture());
        AdminBannerAudit audit = auditCaptor.getValue();
        assertThat(audit.getBannerId()).isEqualTo(7L);
        assertThat(audit.getActionType()).isEqualTo("CREATE");
        assertThat(audit.getActorMemberId()).isEqualTo(9L);
        assertThat(audit.getActorEmail()).isEqualTo("admin@test.com");
        assertThat(audit.getBannerTitle()).isNotBlank();
        assertThat(audit.getDetail()).contains("type=NOTICE").contains("active=true");
    }

    @Test
    void createBannerAcceptsOnlySafeHttpOrInternalUrls() {
        AdminBannerRepository bannerRepository = mock(AdminBannerRepository.class);
        AdminBannerService service = new AdminBannerService(
                bannerRepository,
                mock(AdminBannerEventRepository.class),
                mock(MemberRepository.class)
        );
        when(bannerRepository.save(any(AdminBanner.class))).thenAnswer(invocation -> invocation.getArgument(0));

        AdminBannerDto.CreateRequest request = createRequest();
        request.setImageUrl(" /assets/banner.png ");
        request.setLinkUrl(" https://example.com/campaign?utm=home ");

        service.createBanner(request);

        org.mockito.ArgumentCaptor<AdminBanner> bannerCaptor = forClass(AdminBanner.class);
        verify(bannerRepository).save(bannerCaptor.capture());
        AdminBanner saved = bannerCaptor.getValue();
        assertThat(saved.getImageUrl()).isEqualTo("/assets/banner.png");
        assertThat(saved.getLinkUrl()).isEqualTo("https://example.com/campaign?utm=home");
    }

    @Test
    void createBannerAcceptsOnlyFrontendInternalLinks() {
        AdminBannerRepository bannerRepository = mock(AdminBannerRepository.class);
        AdminBannerService service = new AdminBannerService(
                bannerRepository,
                mock(AdminBannerEventRepository.class),
                mock(MemberRepository.class)
        );
        when(bannerRepository.save(any(AdminBanner.class))).thenAnswer(invocation -> invocation.getArgument(0));

        AdminBannerDto.CreateRequest request = createRequest();
        request.setImageUrl("/assets/banner.png");
        request.setLinkUrl(" /app/games/telestrations?room=12 ");

        service.createBanner(request);

        org.mockito.ArgumentCaptor<AdminBanner> bannerCaptor = forClass(AdminBanner.class);
        verify(bannerRepository).save(bannerCaptor.capture());
        AdminBanner saved = bannerCaptor.getValue();
        assertThat(saved.getImageUrl()).isEqualTo("/assets/banner.png");
        assertThat(saved.getLinkUrl()).isEqualTo("/app/games/telestrations?room=12");
    }

    @Test
    void createBannerRejectsInternalServerEndpointLinks() {
        AdminBannerRepository bannerRepository = mock(AdminBannerRepository.class);
        AdminBannerService service = new AdminBannerService(
                bannerRepository,
                mock(AdminBannerEventRepository.class),
                mock(MemberRepository.class)
        );

        AdminBannerDto.CreateRequest request = createRequest();
        request.setLinkUrl("/api/members");

        assertThatThrownBy(() -> service.createBanner(request))
                .isInstanceOf(BusinessLogicException.class);
        verify(bannerRepository, never()).save(any(AdminBanner.class));
    }

    @Test
    void createBannerRejectsUnsafeBannerUrls() {
        AdminBannerRepository bannerRepository = mock(AdminBannerRepository.class);
        AdminBannerService service = new AdminBannerService(
                bannerRepository,
                mock(AdminBannerEventRepository.class),
                mock(MemberRepository.class)
        );

        AdminBannerDto.CreateRequest javascriptLink = createRequest();
        javascriptLink.setLinkUrl("javascript:alert(1)");

        assertThatThrownBy(() -> service.createBanner(javascriptLink))
                .isInstanceOf(BusinessLogicException.class)
                .hasMessage("배너 URL은 http(s) 또는 /로 시작하는 내부 경로만 사용할 수 있습니다.");

        AdminBannerDto.CreateRequest cssBreakingImage = createRequest();
        cssBreakingImage.setImageUrl("/assets/banner.png\");background-image:url(javascript:alert(1))");

        assertThatThrownBy(() -> service.createBanner(cssBreakingImage))
                .isInstanceOf(BusinessLogicException.class)
                .hasMessage("배너 URL에 사용할 수 없는 문자가 포함되어 있습니다.");
        verify(bannerRepository, never()).save(any(AdminBanner.class));
    }

    @Test
    void createBannerValidatesAdsenseMetadata() {
        AdminBannerRepository bannerRepository = mock(AdminBannerRepository.class);
        AdminBannerService service = new AdminBannerService(
                bannerRepository,
                mock(AdminBannerEventRepository.class),
                mock(MemberRepository.class)
        );
        when(bannerRepository.save(any(AdminBanner.class))).thenAnswer(invocation -> invocation.getArgument(0));

        AdminBannerDto.CreateRequest request = createRequest();
        request.setRenderMode("ADSENSE");
        request.setAdProvider("adsense");
        request.setAdsenseClient("ca-pub-1234567890123456");
        request.setAdsenseSlot("1234567890");

        service.createBanner(request);

        org.mockito.ArgumentCaptor<AdminBanner> bannerCaptor = forClass(AdminBanner.class);
        verify(bannerRepository).save(bannerCaptor.capture());
        AdminBanner saved = bannerCaptor.getValue();
        assertThat(saved.getRenderMode()).isEqualTo(AdminBanner.RenderMode.ADSENSE);
        assertThat(saved.getAdProvider()).isEqualTo("ADSENSE");
        assertThat(saved.getAdsenseClient()).isEqualTo("ca-pub-1234567890123456");
        assertThat(saved.getAdsenseSlot()).isEqualTo("1234567890");
    }

    @Test
    void createBannerRejectsInvalidAdsenseMetadata() {
        AdminBannerRepository bannerRepository = mock(AdminBannerRepository.class);
        AdminBannerService service = new AdminBannerService(
                bannerRepository,
                mock(AdminBannerEventRepository.class),
                mock(MemberRepository.class)
        );

        AdminBannerDto.CreateRequest wrongProvider = createRequest();
        wrongProvider.setRenderMode("ADSENSE");
        wrongProvider.setAdProvider("CUSTOM");
        wrongProvider.setAdsenseClient("ca-pub-1234567890123456");
        wrongProvider.setAdsenseSlot("1234567890");

        assertThatThrownBy(() -> service.createBanner(wrongProvider))
                .isInstanceOf(BusinessLogicException.class)
                .hasMessage("애드센스 배너의 광고 제공자는 ADSENSE여야 합니다.");

        AdminBannerDto.CreateRequest wrongClient = createRequest();
        wrongClient.setRenderMode("ADSENSE");
        wrongClient.setAdProvider("ADSENSE");
        wrongClient.setAdsenseClient("ca-pub-invalid");
        wrongClient.setAdsenseSlot("1234567890");

        assertThatThrownBy(() -> service.createBanner(wrongClient))
                .isInstanceOf(BusinessLogicException.class)
                .hasMessage("애드센스 클라이언트 ID 형식을 확인해주세요.");

        AdminBannerDto.CreateRequest wrongSlot = createRequest();
        wrongSlot.setRenderMode("ADSENSE");
        wrongSlot.setAdProvider("ADSENSE");
        wrongSlot.setAdsenseClient("ca-pub-1234567890123456");
        wrongSlot.setAdsenseSlot("slot-1");

        assertThatThrownBy(() -> service.createBanner(wrongSlot))
                .isInstanceOf(BusinessLogicException.class)
                .hasMessage("애드센스 슬롯 ID는 숫자만 사용할 수 있습니다.");
        verify(bannerRepository, never()).save(any(AdminBanner.class));
    }

    @Test
    void updateBannerRejectsProtocolRelativeBannerUrls() {
        AdminBannerRepository bannerRepository = mock(AdminBannerRepository.class);
        AdminBannerService service = new AdminBannerService(
                bannerRepository,
                mock(AdminBannerEventRepository.class),
                mock(MemberRepository.class)
        );
        when(bannerRepository.findById(1L)).thenReturn(Optional.of(banner(1L)));

        AdminBannerDto.UpdateRequest request = new AdminBannerDto.UpdateRequest();
        request.setImageUrl("//example.com/banner.png");

        assertThatThrownBy(() -> service.updateBanner(1L, request))
                .isInstanceOf(BusinessLogicException.class)
                .hasMessage("배너 URL은 http(s) 또는 /로 시작하는 내부 경로만 사용할 수 있습니다.");
        verify(bannerRepository, never()).save(any(AdminBanner.class));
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
    @SuppressWarnings("unchecked")
    void expiredImpressionDedupKeysArePrunedPeriodically() {
        AdminBannerRepository bannerRepository = mock(AdminBannerRepository.class);
        AdminBannerEventRepository eventRepository = mock(AdminBannerEventRepository.class);
        AdminBannerService service = new AdminBannerService(
                bannerRepository,
                eventRepository,
                mock(MemberRepository.class)
        );
        when(bannerRepository.findById(1L)).thenReturn(Optional.of(banner(1L)));
        Map<String, Long> dedupKeys = (Map<String, Long>) ReflectionTestUtils.getField(service, "recentImpressionEventKeys");
        assertThat(dedupKeys).isNotNull();
        dedupKeys.put("expired-key", System.currentTimeMillis() - 1L);

        service.createBannerEvent(eventRequest("IMPRESSION", "HOME_HERO"), "127.0.0.1", "smoke-agent");

        assertThat(dedupKeys).doesNotContainKey("expired-key");
        verify(eventRepository).save(any(AdminBannerEvent.class));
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

    @Test
    void excessivePublicBannerEventsFromSameActorAreSuppressedBeforeDbWrite() {
        AdminBannerRepository bannerRepository = mock(AdminBannerRepository.class);
        AdminBannerEventRepository eventRepository = mock(AdminBannerEventRepository.class);
        AdminBannerService service = new AdminBannerService(
                bannerRepository,
                eventRepository,
                mock(MemberRepository.class)
        );
        when(bannerRepository.findById(1L)).thenReturn(Optional.of(banner(1L)));
        AdminBannerDto.EventCreateRequest request = eventRequest("CLICK", "HOME_HERO");

        for (int i = 0; i < 121; i++) {
            service.createBannerEvent(request, "127.0.0.1", "same-agent");
        }

        verify(bannerRepository, times(120)).findById(1L);
        verify(eventRepository, times(120)).save(any(AdminBannerEvent.class));
    }

    private AdminBannerDto.EventCreateRequest eventRequest(String eventType, String placement) {
        AdminBannerDto.EventCreateRequest request = new AdminBannerDto.EventCreateRequest();
        request.setBannerId(1L);
        request.setEventType(eventType);
        request.setPlacement(placement);
        return request;
    }

    private AdminBannerDto.CreateRequest createRequest() {
        AdminBannerDto.CreateRequest request = new AdminBannerDto.CreateRequest();
        request.setBannerType("NOTICE");
        request.setPlacement("HOME_HERO");
        request.setTitle("운영 배너");
        request.setRenderMode("CONTENT");
        request.setTargetAudience("ALL");
        request.setPriority(10);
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
