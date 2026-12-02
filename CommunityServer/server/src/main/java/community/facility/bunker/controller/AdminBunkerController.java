package community.facility.bunker.controller;

import community.common.csv.CsvImportUploadService;
import community.common.dto.SingleResponseDto;
import community.facility.bunker.dto.BunkerDto;
import community.facility.bunker.service.BunkerService;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.nio.file.Path;

@RestController
@RequestMapping("/admin/bunker")
@RequiredArgsConstructor
public class AdminBunkerController {
    private final BunkerService bunkerService;
    private final CsvImportUploadService csvImportUploadService;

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

    @PostMapping(path = "/import-file", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public ResponseEntity<?> importBunkerCsvFile(@RequestParam("file") MultipartFile file) throws IOException {
        Path savedPath = csvImportUploadService.saveUploadedCsv(file, "bunker", defaultCsvPath);
        BunkerService.ImportResult importResult = bunkerService.importFromCsv(savedPath.toString());

        BunkerDto.ImportResponse response = BunkerDto.ImportResponse.builder()
                .csvPath(savedPath.toString())
                .importedCount(importResult.getImportedCount())
                .geocodeJobStarted(importResult.isGeocodeJobStarted())
                .estimatedTargetCount(importResult.getEstimatedTargetCount())
                .build();
        return new ResponseEntity<>(new SingleResponseDto<>(response), HttpStatus.OK);
    }
}
