package community.facility.library.controller;

import community.common.csv.CsvImportUploadService;
import community.common.dto.SingleResponseDto;
import community.facility.library.dto.LibraryDto;
import community.facility.library.service.LibraryService;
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
@RequestMapping("/admin/library")
@RequiredArgsConstructor
public class AdminLibraryController {
    private final LibraryService libraryService;
    private final CsvImportUploadService csvImportUploadService;

    @Value("${library.csv.path}")
    private String defaultCsvPath;

    @PostMapping("/import")
    public ResponseEntity<?> importLibraryCsv(@RequestParam(required = false) String csvPath) throws IOException {
        String targetPath = (csvPath == null || csvPath.isBlank()) ? defaultCsvPath : csvPath;
        LibraryService.ImportResult importResult = libraryService.importFromCsv(targetPath);

        LibraryDto.ImportResponse response = LibraryDto.ImportResponse.builder()
                .csvPath(targetPath)
                .importedCount(importResult.getImportedCount())
                .geocodeJobStarted(importResult.isGeocodeJobStarted())
                .estimatedTargetCount(importResult.getEstimatedTargetCount())
                .build();
        return new ResponseEntity<>(new SingleResponseDto<>(response), HttpStatus.OK);
    }

    @PostMapping(path = "/import-file", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public ResponseEntity<?> importLibraryCsvFile(@RequestParam("file") MultipartFile file) throws IOException {
        Path savedPath = csvImportUploadService.saveUploadedCsv(file, "library", defaultCsvPath);
        LibraryService.ImportResult importResult = libraryService.importFromCsv(savedPath.toString());

        LibraryDto.ImportResponse response = LibraryDto.ImportResponse.builder()
                .csvPath(savedPath.toString())
                .importedCount(importResult.getImportedCount())
                .geocodeJobStarted(importResult.isGeocodeJobStarted())
                .estimatedTargetCount(importResult.getEstimatedTargetCount())
                .build();
        return new ResponseEntity<>(new SingleResponseDto<>(response), HttpStatus.OK);
    }
}
