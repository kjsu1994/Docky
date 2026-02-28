package community.facility.bunker.controller;

import community.common.dto.SingleResponseDto;
import community.facility.bunker.dto.BunkerDto;
import community.facility.bunker.service.BunkerService;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.io.IOException;

@RestController
@RequestMapping("/admin/bunker")
@RequiredArgsConstructor
public class AdminBunkerController {
    private final BunkerService bunkerService;

    @Value("${bunker.csv.path}")
    private String defaultCsvPath;

    @PostMapping("/import")
    public ResponseEntity<?> importBunkerCsv(@RequestParam(required = false) String csvPath) throws IOException {
        String targetPath = (csvPath == null || csvPath.isBlank()) ? defaultCsvPath : csvPath;
        BunkerService.ImportResult importResult = bunkerService.importFromCsv(targetPath);

        BunkerDto.ImportResponse response = BunkerDto.ImportResponse.builder()
                .csvPath(targetPath)
                .importedCount(importResult.getImportedCount())
                .geocodeJobStarted(importResult.isGeocodeJobStarted())
                .estimatedTargetCount(importResult.getEstimatedTargetCount())
                .build();
        return new ResponseEntity<>(new SingleResponseDto<>(response), HttpStatus.OK);
    }
}
