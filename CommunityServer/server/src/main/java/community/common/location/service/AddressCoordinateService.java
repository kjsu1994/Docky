package community.common.location.service;

import community.common.location.dto.LocationSearchDto;
import community.exception.BusinessLogicException;
import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;
// 주소를 기준으로 좌표정보로 변경
@Slf4j
@Service
@RequiredArgsConstructor
public class AddressCoordinateService {
    private final LocationSearchService locationSearchService;

    public Coordinate resolve(String roadAddress, String lotAddress) {
        String chosenAddress = choosePrimaryAddress(roadAddress, lotAddress);
        if (!StringUtils.hasText(chosenAddress)) {
            return null;
        }

        try {
            LocationSearchDto.GeocodeResponse geocoded = locationSearchService.geocode(chosenAddress);
            if (geocoded.getLatitude() == null || geocoded.getLongitude() == null) {
                return null;
            }
            return new Coordinate(geocoded.getLatitude(), geocoded.getLongitude());
        } catch (BusinessLogicException e) {
            // 주소 미존재/외부 API 오류는 row-level failure로 처리하고 배치를 계속 진행한다.
            // Keep batch resilient: treat geocode failure as a row miss, not a whole-job failure.
            log.debug("Address geocode skipped. addressLength={}", chosenAddress.length(), e);
            return null;
        }
    }

    public String choosePrimaryAddress(String roadAddress, String lotAddress) {
        if (StringUtils.hasText(roadAddress)) {
            return normalize(roadAddress);
        }
        if (StringUtils.hasText(lotAddress)) {
            return normalize(lotAddress);
        }
        return null;
    }

    public String normalize(String rawAddress) {
        if (!StringUtils.hasText(rawAddress)) {
            return null;
        }
        return rawAddress.trim().replaceAll("\\s+", " ");
    }

    @Getter
    @AllArgsConstructor
    public static class Coordinate {
        private Double latitude;
        private Double longitude;
    }
}
