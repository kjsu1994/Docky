package community.facility.medical.controller;

import community.common.csv.CsvImportUploadService;
import community.common.dto.SingleResponseDto;
import community.facility.medical.dto.MedicalDto;
import community.facility.medical.service.MedicalImportJobService;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import java.nio.file.Path;

@RestController
@RequestMapping("/admin/medical")
@RequiredArgsConstructor
public class AdminMedicalController {
    private final MedicalImportJobService medicalImportJobService;
    private final CsvImportUploadService csvImportUploadService;

    @Value("${medical.csv.path}")
    private String defaultCsvPath;

    @Value("${medical.location-csv.path:}")
    private String defaultLocationCsvPath;

    @PostMapping("/import")
    public ResponseEntity<?> importMedicalCsv(@RequestParam(required = false) String csvPath) {
        String targetPath = (csvPath == null || csvPath.isBlank()) ? defaultCsvPath : csvPath;
        MedicalDto.ImportJobResponse response = medicalImportJobService.start(targetPath, defaultLocationCsvPath);
        return new ResponseEntity<>(new SingleResponseDto<>(response), HttpStatus.OK);
    }

    @PostMapping(path = "/import-file", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public ResponseEntity<?> importMedicalCsvFile(
            @RequestParam("file") MultipartFile file,
            @RequestParam(value = "locationFile", required = false) MultipartFile locationFile) {
        Path savedPath = csvImportUploadService.saveUploadedCsv(file, "medical", defaultCsvPath);
        String locationCsvPath = defaultLocationCsvPath;
        if (locationFile != null && !locationFile.isEmpty()) {
            locationCsvPath = csvImportUploadService
                    .saveUploadedCsv(locationFile, "medical-location", defaultLocationCsvPath)
                    .toString();
        }
        MedicalDto.ImportJobResponse response = medicalImportJobService.start(savedPath.toString(), locationCsvPath);
        return new ResponseEntity<>(new SingleResponseDto<>(response), HttpStatus.OK);
    }

    @GetMapping("/import/status")
    public ResponseEntity<?> getImportStatus() {
        MedicalDto.ImportJobResponse response = medicalImportJobService.getStatus();
        return new ResponseEntity<>(new SingleResponseDto<>(response), HttpStatus.OK);
    }
}
