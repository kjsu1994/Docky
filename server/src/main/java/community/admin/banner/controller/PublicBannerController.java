package community.admin.banner.controller;

import community.admin.banner.dto.AdminBannerDto;
import community.admin.banner.service.AdminBannerService;
import community.common.dto.SingleResponseDto;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import javax.servlet.http.HttpServletRequest;
import javax.validation.Valid;
import javax.validation.constraints.Max;
import javax.validation.constraints.Min;

@RestController
@RequestMapping("/banners")
@RequiredArgsConstructor
@Validated
public class PublicBannerController {

    private final AdminBannerService adminBannerService;

    @GetMapping
    public ResponseEntity<?> getPublicBanners(@RequestParam(defaultValue = "HOME_HERO") String placement,
                                              @RequestParam(defaultValue = "GUEST") String target,
                                              @RequestParam(defaultValue = "10") @Min(1) @Max(30) int limit) {
        AdminBannerDto.PublicListResponse response = adminBannerService.getPublicBanners(placement, target, limit);
        return new ResponseEntity<>(new SingleResponseDto<>(response), HttpStatus.OK);
    }

    @PostMapping("/events")
    public ResponseEntity<?> createBannerEvent(@Valid @RequestBody AdminBannerDto.EventCreateRequest request,
                                               HttpServletRequest httpServletRequest) {
        String forwarded = httpServletRequest.getHeader("X-Forwarded-For");
        String clientIp = (forwarded != null && !forwarded.isBlank()) ? forwarded : httpServletRequest.getRemoteAddr();
        String userAgent = httpServletRequest.getHeader("User-Agent");
        adminBannerService.createBannerEvent(request, clientIp, userAgent);
        return new ResponseEntity<>(HttpStatus.CREATED);
    }
}
