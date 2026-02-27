package community.facility.restroom.controller;

import community.common.dto.SingleResponseDto;
import community.facility.restroom.dto.RestroomDto;
import community.facility.restroom.service.RestroomService;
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
@RequestMapping("/admin/restroom")
@RequiredArgsConstructor
public class AdminRestroomController {
    private final RestroomService restroomService;

    @Value("${restroom.csv.path}")
    private String defaultCsvPath;

    @PostMapping("/import")
    public ResponseEntity<?> importRestroomCsv(@RequestParam(required = false) String csvPath) throws IOException {
        String targetPath = (csvPath == null || csvPath.isBlank()) ? defaultCsvPath : csvPath;
        RestroomService.ImportResult importResult = restroomService.importFromCsv(targetPath);

        RestroomDto.ImportResponse response = RestroomDto.ImportResponse.builder()
                .csvPath(targetPath)
                .importedCount(importResult.getImportedCount())
                .geocodeJobStarted(importResult.isGeocodeJobStarted())
                .estimatedTargetCount(importResult.getEstimatedTargetCount())
                .build();
        return new ResponseEntity<>(new SingleResponseDto<>(response), HttpStatus.OK);
    }
}
