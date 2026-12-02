package community.facility.restroom.controller;

import community.common.csv.CsvImportUploadService;
import community.common.dto.SingleResponseDto;
import community.facility.restroom.dto.RestroomDto;
import community.facility.restroom.service.RestroomService;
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
@RequestMapping("/admin/restroom")
@RequiredArgsConstructor
public class AdminRestroomController {
    private final RestroomService restroomService;
    private final CsvImportUploadService csvImportUploadService;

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

    @PostMapping(path = "/import-file", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public ResponseEntity<?> importRestroomCsvFile(@RequestParam("file") MultipartFile file) throws IOException {
        Path savedPath = csvImportUploadService.saveUploadedCsv(file, "restroom", defaultCsvPath);
        RestroomService.ImportResult importResult = restroomService.importFromCsv(savedPath.toString());

        RestroomDto.ImportResponse response = RestroomDto.ImportResponse.builder()
                .csvPath(savedPath.toString())
                .importedCount(importResult.getImportedCount())
                .geocodeJobStarted(importResult.isGeocodeJobStarted())
                .estimatedTargetCount(importResult.getEstimatedTargetCount())
                .build();
        return new ResponseEntity<>(new SingleResponseDto<>(response), HttpStatus.OK);
    }
}
