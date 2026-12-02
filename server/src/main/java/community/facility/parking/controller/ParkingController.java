package community.facility.parking.controller;

import community.common.dto.SingleResponseDto;
import community.facility.parking.dto.ParkingDto;
import community.facility.parking.service.ParkingService;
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
@RequestMapping("/parking")
@RequiredArgsConstructor
@Validated
public class ParkingController {
    private final ParkingService parkingService;

    @GetMapping("/lots")
    public ResponseEntity<?> searchLots(
            @RequestParam @Min(-90) @Max(90) double latitude,
            @RequestParam @Min(-180) @Max(180) double longitude,
            @RequestParam(name = "radius_km", defaultValue = "3") @Min(0) @Max(30) double radiusKm,
            @RequestParam(name = "paid_only", defaultValue = "false") boolean paidOnly,
            @RequestParam(required = false) String keyword,
            @RequestParam(defaultValue = "distance") String sort,
            @RequestParam(defaultValue = "50") @Min(1) @Max(200) int limit
    ) {
        ParkingDto.SearchResponse response = parkingService.searchLots(
                latitude,
                longitude,
                radiusKm,
                paidOnly,
                keyword,
                sort,
                limit
        );
        return new ResponseEntity<>(new SingleResponseDto<>(response), HttpStatus.OK);
    }
}
