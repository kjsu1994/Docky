package community.facility.parking.controller;

import community.common.dto.SingleResponseDto;
import community.facility.parking.dto.ParkingDto;
import community.facility.parking.service.ParkingService;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.io.IOException;

@RestController
@RequestMapping("/admin/parking")
@RequiredArgsConstructor
public class AdminParkingController {
    private final ParkingService parkingService;

    @Value("${parking.csv.path}")
    private String defaultCsvPath;

    @PostMapping("/import")
    public ResponseEntity<?> importParkingCsv(@RequestParam(required = false) String csvPath) throws IOException {
        String targetPath = (csvPath == null || csvPath.isBlank()) ? defaultCsvPath : csvPath;
        ParkingService.ImportResult importResult = parkingService.importFromCsv(targetPath);

        ParkingDto.ImportResponse response = ParkingDto.ImportResponse.builder()
                .csvPath(targetPath)
                .importedCount(importResult.getImportedCount())
                .geocodeJobStarted(importResult.isGeocodeJobStarted())
                .estimatedTargetCount(importResult.getEstimatedTargetCount())
                .build();
        return new ResponseEntity<>(new SingleResponseDto<>(response), HttpStatus.OK);
    }
}
