package community.admin.banner.controller;

import community.admin.banner.dto.AdminBannerDto;
import community.admin.banner.service.AdminBannerService;
import community.board.service.S3Service;
import community.common.dto.SingleResponseDto;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import javax.validation.Valid;
import javax.validation.constraints.Max;
import javax.validation.constraints.Min;
import javax.validation.constraints.Positive;

@RestController
@RequestMapping("/admin/banners")
@RequiredArgsConstructor
@Validated
public class AdminBannerController {

    private final AdminBannerService adminBannerService;
    private final S3Service s3Service;

    @GetMapping
    public ResponseEntity<?> getBanners(@RequestParam(required = false) String placement,
                                        @RequestParam(required = false) String type,
                                        @RequestParam(required = false) Boolean activeYn,
                                        @RequestParam(defaultValue = "1") @Min(1) int page,
                                        @RequestParam(defaultValue = "20") @Min(1) @Max(200) int size) {
        AdminBannerDto.PageResponse response = adminBannerService.getAdminBanners(placement, type, activeYn, page, size);
        return new ResponseEntity<>(new SingleResponseDto<>(response), HttpStatus.OK);
    }

    @PostMapping
    public ResponseEntity<?> createBanner(@Valid @RequestBody AdminBannerDto.CreateRequest request) {
        AdminBannerDto.Response response = adminBannerService.createBanner(request);
        return new ResponseEntity<>(new SingleResponseDto<>(response), HttpStatus.CREATED);
    }

    @PostMapping(value = "/image", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public ResponseEntity<?> uploadBannerImage(@RequestParam("file") MultipartFile file) throws Exception {
        AdminBannerDto.ImageUploadResponse response = new AdminBannerDto.ImageUploadResponse(s3Service.uploadBannerImage(file));
        return new ResponseEntity<>(new SingleResponseDto<>(response), HttpStatus.CREATED);
    }

    @PatchMapping("/{banner-id}")
    public ResponseEntity<?> updateBanner(@PathVariable("banner-id") @Positive long bannerId,
                                          @Valid @RequestBody AdminBannerDto.UpdateRequest request) {
        AdminBannerDto.Response response = adminBannerService.updateBanner(bannerId, request);
        return new ResponseEntity<>(new SingleResponseDto<>(response), HttpStatus.OK);
    }

    @PatchMapping("/{banner-id}/active")
    public ResponseEntity<?> updateActive(@PathVariable("banner-id") @Positive long bannerId,
                                          @RequestBody AdminBannerDto.ActiveRequest request) {
        AdminBannerDto.Response response = adminBannerService.updateActive(bannerId, request);
        return new ResponseEntity<>(new SingleResponseDto<>(response), HttpStatus.OK);
    }

    @DeleteMapping("/{banner-id}")
    public ResponseEntity<?> deleteBanner(@PathVariable("banner-id") @Positive long bannerId) {
        adminBannerService.deleteBanner(bannerId);
        return new ResponseEntity<>(HttpStatus.NO_CONTENT);
    }
}
