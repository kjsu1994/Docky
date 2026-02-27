package community.restroom.controller;

import community.globaldto.SingleResponseDto;
import community.restroom.dto.RestroomDto;
import community.restroom.service.RestroomService;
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
        int importedCount = restroomService.importFromCsv(targetPath);

        RestroomDto.ImportResponse response = RestroomDto.ImportResponse.builder()
                .csvPath(targetPath)
                .importedCount(importedCount)
                .build();
        return new ResponseEntity<>(new SingleResponseDto<>(response), HttpStatus.OK);
    }
}
