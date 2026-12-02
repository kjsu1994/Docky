package community.facility.medical.service;

import org.junit.jupiter.api.Test;

import java.nio.file.Files;
import java.nio.file.Path;

import static org.assertj.core.api.Assertions.assertThat;

class MedicalImportMessageKoreanTextTest {

    @Test
    void importStatusAndGeocodeMessagesStayKorean() throws Exception {
        String medicalService = Files.readString(Path.of(
                "src/main/java/community/facility/medical/service/MedicalService.java"
        ));
        String importJobService = Files.readString(Path.of(
                "src/main/java/community/facility/medical/service/MedicalImportJobService.java"
        ));

        assertThat(medicalService)
                .contains(
                        "의료기관 CSV를 분석하는 중입니다.",
                        "의료기관 좌표를 확인하는 중입니다.",
                        "좌표 API 호출 한도에 도달해 다음 라운드에서 다시 처리합니다.",
                        "좌표를 확인하지 못했습니다.",
                        "처리 임대 시간이 만료되어 다시 대기 상태로 전환했습니다."
                )
                .doesNotContain(
                        "Medical CSV parsing started.",
                        "Resolving medical lot coordinates.",
                        "Deferred: geocode API cap reached for this round",
                        "Coordinate not resolved",
                        "Processing lease expired before completion"
                );

        assertThat(importJobService)
                .contains(
                        "아직 의료기관 가져오기 작업이 시작되지 않았습니다.",
                        "의료기관 CSV 가져오기를 시작했습니다.",
                        "분산 좌표 보강 작업을 진행하는 중입니다.",
                        "의료기관 가져오기에 실패했습니다. 서버 로그를 확인해 주세요."
                )
                .doesNotContain(
                        "No medical import job has been started.",
                        "Medical CSV import started.",
                        "Distributed backfill in progress.",
                        "Full import completed. Switching to distributed backfill.",
                        "root_cause:"
                );
    }
}
