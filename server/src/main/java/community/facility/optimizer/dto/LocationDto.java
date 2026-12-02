package community.facility.optimizer.dto;

import lombok.*;

/**
 * 사용자 위치 정보를 담는 DTO
 * (이름, 주소, 좌표, 가중치 등 포함)
 */
@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class LocationDto {
    private String name;         // 사용자 이름 (예: 홍길동)
    private String address;      // 입력 주소 (예: 서울시 강남구 ...)
    private Double latitude;     // 위도 (Geocoding 결과)
    private Double longitude;    // 경도 (Geocoding 결과)
    private Integer weight;      // 가중치 (예: 1~10, 멀리 사는 사람 우대 등)
}
