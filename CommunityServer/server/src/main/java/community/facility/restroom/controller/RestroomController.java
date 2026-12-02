package community.facility.restroom.controller;

import community.common.dto.SingleResponseDto;
import community.facility.restroom.dto.RestroomDto;
import community.facility.restroom.service.RestroomService;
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
@RequestMapping("/restrooms")
@RequiredArgsConstructor
@Validated
public class RestroomController {
    private final RestroomService restroomService;

    @GetMapping("/lots")
    public ResponseEntity<?> searchLots(
            @RequestParam @Min(-90) @Max(90) double latitude,
            @RequestParam @Min(-180) @Max(180) double longitude,
            @RequestParam(name = "radius_km", defaultValue = "3") @Min(0) @Max(30) double radiusKm,
            @RequestParam(name = "open_type", defaultValue = "all") String openType,
            @RequestParam(required = false) String keyword,
            @RequestParam(defaultValue = "distance") String sort,
            @RequestParam(defaultValue = "50") @Min(1) @Max(200) int limit
    ) {
        RestroomDto.SearchResponse response = restroomService.searchLots(
                latitude,
                longitude,
                radiusKm,
                openType,
                keyword,
                sort,
                limit
        );
        return new ResponseEntity<>(new SingleResponseDto<>(response), HttpStatus.OK);
    }
}
