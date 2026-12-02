package community.common.location.controller;

import community.common.location.dto.LocationSearchDto;
import community.common.location.service.LocationSearchService;
import community.common.dto.SingleResponseDto;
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
@RequestMapping
@RequiredArgsConstructor
@Validated
public class LocationSearchController {

    private final LocationSearchService locationSearchService;

    @GetMapping("/addresses/suggest")
    public ResponseEntity<?> suggestAddresses(
            @RequestParam String query,
            @RequestParam(defaultValue = "8") @Min(1) @Max(20) int limit
    ) {
        LocationSearchDto.SuggestResponse response = locationSearchService.suggest(query, limit);
        return new ResponseEntity<>(new SingleResponseDto<>(response), HttpStatus.OK);
    }

    @GetMapping("/addresses/geocode")
    public ResponseEntity<?> geocodeAddress(@RequestParam String address) {
        LocationSearchDto.GeocodeResponse response = locationSearchService.geocode(address);
        return new ResponseEntity<>(new SingleResponseDto<>(response), HttpStatus.OK);
    }

    @GetMapping("/places/nearby")
    public ResponseEntity<?> nearbyPlaces(
            @RequestParam @Min(-90) @Max(90) double latitude,
            @RequestParam @Min(-180) @Max(180) double longitude,
            @RequestParam(name = "radius_km", defaultValue = "3") @Min(1) @Max(30) double radiusKm,
            @RequestParam(required = false) String keyword,
            @RequestParam(defaultValue = "20") @Min(1) @Max(50) int limit
    ) {
        LocationSearchDto.NearbyResponse response = locationSearchService.nearby(
                latitude,
                longitude,
                radiusKm,
                keyword,
                limit
        );
        return new ResponseEntity<>(new SingleResponseDto<>(response), HttpStatus.OK);
    }
}
