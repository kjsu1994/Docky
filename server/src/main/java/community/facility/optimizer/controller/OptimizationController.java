package community.facility.optimizer.controller;

import community.facility.optimizer.dto.OptimizationResponseDto;
import community.facility.optimizer.service.OptimizationService;
import community.exception.BusinessLogicException;
import community.exception.ExceptionCode;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;

/**
 * 시간 및 위치 최적화 API 컨트롤러
 * (다수의 주소를 입력받아 최적의 중간 지점 추천)
 */
@RestController
@RequestMapping({"/optimizer", "/api/optimizer"})
@RequiredArgsConstructor
public class OptimizationController {

    private static final int MAX_PARTICIPANT_COUNT = 8;

    private final OptimizationService optimizationService;

    /**
     * 최적 중간 지점 추천 요청 (POST /optimizer/optimize, legacy /api/optimizer/optimize)
     * Body: ["서울시 강남구...", "서울시 마포구...", ...]
     */
    @PostMapping("/optimize")
    public ResponseEntity<OptimizationResponseDto> optimize(@RequestBody List<String> addresses) {
        if (addresses == null || addresses.size() < 2) {
            throw new BusinessLogicException(ExceptionCode.INVALID_INPUT_VALUE, "주소는 최소 2개 이상 입력해주세요.");
        }
        if (addresses.size() > MAX_PARTICIPANT_COUNT) {
            throw new BusinessLogicException(ExceptionCode.INVALID_INPUT_VALUE, "주소는 최대 8개까지 입력할 수 있습니다.");
        }
        return ResponseEntity.ok(optimizationService.optimize(addresses));
    }
}
