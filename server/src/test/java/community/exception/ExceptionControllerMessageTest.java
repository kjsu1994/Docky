package community.exception;

import org.junit.jupiter.api.Test;
import org.springframework.http.ResponseEntity;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;

import java.time.LocalDate;

import static org.assertj.core.api.Assertions.assertThat;

class ExceptionControllerMessageTest {

    private final ExceptionController controller = new ExceptionController();

    @Test
    void methodArgumentTypeMismatchUsesKoreanTypeLabels() {
        ResponseEntity<ErrorResponse> integerResponse = controller.handleMethodArgumentTypeMismatchException(
                new MethodArgumentTypeMismatchException("abc", Long.class, "boardId", null, new NumberFormatException())
        );
        ResponseEntity<ErrorResponse> dateResponse = controller.handleMethodArgumentTypeMismatchException(
                new MethodArgumentTypeMismatchException("wrong", LocalDate.class, "fromDate", null, new IllegalArgumentException())
        );
        ResponseEntity<ErrorResponse> unknownResponse = controller.handleMethodArgumentTypeMismatchException(
                new MethodArgumentTypeMismatchException("wrong", null, "value", null, new IllegalArgumentException())
        );

        assertThat(integerResponse.getBody()).isNotNull();
        assertThat(integerResponse.getBody().getMessage())
                .isEqualTo("요청 파라미터 'boardId' 타입이 올바르지 않습니다. 필요한 형식: 정수");

        assertThat(dateResponse.getBody()).isNotNull();
        assertThat(dateResponse.getBody().getMessage())
                .isEqualTo("요청 파라미터 'fromDate' 타입이 올바르지 않습니다. 필요한 형식: 날짜");

        assertThat(unknownResponse.getBody()).isNotNull();
        assertThat(unknownResponse.getBody().getMessage())
                .isEqualTo("요청 파라미터 'value' 타입이 올바르지 않습니다. 필요한 형식: 확인 가능한 요청 형식");
    }

    @Test
    void businessExceptionHidesTechnicalOrEnglishOnlyCustomMessages() {
        ResponseEntity<ErrorResponse> technicalResponse = controller.handleBusinessException(
                new BusinessLogicException(ExceptionCode.UPSTREAM_API_ERROR, "root_cause: java.lang.NullPointerException")
        );
        ResponseEntity<ErrorResponse> englishResponse = controller.handleBusinessException(
                new BusinessLogicException(ExceptionCode.ACCESS_DENIED, "custom deny message")
        );
        ResponseEntity<ErrorResponse> koreanResponse = controller.handleBusinessException(
                new BusinessLogicException(ExceptionCode.ACCESS_DENIED, "관리자 권한이 필요합니다.")
        );

        assertThat(technicalResponse.getBody()).isNotNull();
        assertThat(technicalResponse.getBody().getMessage()).isEqualTo("외부 API 호출 중 오류가 발생했습니다.");

        assertThat(englishResponse.getBody()).isNotNull();
        assertThat(englishResponse.getBody().getMessage()).isEqualTo("접근 권한이 없습니다.");

        assertThat(koreanResponse.getBody()).isNotNull();
        assertThat(koreanResponse.getBody().getMessage()).isEqualTo("관리자 권한이 필요합니다.");
    }
}
