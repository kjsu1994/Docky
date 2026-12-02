package community.facility.library.controller;

import community.common.dto.SingleResponseDto;
import community.facility.library.dto.LibraryDto;
import community.facility.library.service.LibraryService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import javax.validation.constraints.Max;
import javax.validation.constraints.Min;

@RestController
@RequestMapping("/libraries")
@RequiredArgsConstructor
@Validated
public class LibraryController {
    private final LibraryService libraryService;

    @GetMapping("/lots")
    public ResponseEntity<?> searchLots(
            @RequestParam @Min(-90) @Max(90) double latitude,
            @RequestParam @Min(-180) @Max(180) double longitude,
            @RequestParam(name = "radius_km", defaultValue = "3") @Min(0) @Max(30) double radiusKm,
            @RequestParam(defaultValue = "50") @Min(1) @Max(200) int limit
    ) {
        LibraryDto.SearchResponse response = libraryService.searchLots(
                latitude,
                longitude,
                radiusKm,
                limit
        );
        return new ResponseEntity<>(new SingleResponseDto<>(response), HttpStatus.OK);
    }
}
