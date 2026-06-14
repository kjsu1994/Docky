package community.exception;

import lombok.Getter;

@Getter
public enum ExceptionCode {
    // Common / Validation
    INVALID_INPUT_VALUE(400, "입력값이 올바르지 않습니다."),
    MISSING_REQUEST_PARAMETER(400, "필수 요청 값이 누락되었습니다."),
    MESSAGE_NOT_READABLE(400, "요청 본문을 읽을 수 없습니다. JSON 형식을 확인해주세요."),
    METHOD_ARGUMENT_TYPE_MISMATCH(400, "요청 파라미터 타입이 올바르지 않습니다."),
    METHOD_NOT_ALLOWED(405, "허용되지 않는 HTTP 메서드입니다."),
    UNSUPPORTED_MEDIA_TYPE(415, "지원하지 않는 미디어 형식입니다."),
    NOT_ACCEPTABLE(406, "요청한 응답 형식을 제공할 수 없습니다."),

    // Authentication / Authorization
    UNAUTHORIZED(401, "로그인이 필요합니다."),
    AUTHENTICATION_FAILED(401, "인증에 실패했습니다."),
    BAD_CREDENTIALS(401, "이메일 또는 비밀번호가 올바르지 않습니다."),
    ACCOUNT_LOCKED(423, "계정이 잠금 상태입니다."),
    ACCOUNT_REAUTH_REQUIRED(403, "OAuth 재인증이 필요합니다."),
    ACCOUNT_DISABLED(403, "비활성화된 계정입니다."),
    ACCOUNT_EXPIRED(401, "계정 유효기간이 만료되었습니다."),
    CREDENTIALS_EXPIRED(401, "인증 정보 유효기간이 만료되었습니다."),
    ACCESS_DENIED(403, "접근 권한이 없습니다."),

    PASSWORD_RESET_REQUIRED(403, "비밀번호 변경이 필요합니다."),
    PASSWORD_RECENTLY_USED(400, "최근 사용한 비밀번호는 다시 사용할 수 없습니다."),
    ADMIN_MFA_REQUIRED(403, "관리자 인증이 필요합니다."),
    ADMIN_MFA_CODE_INVALID(400, "관리자 인증 코드가 올바르지 않습니다."),
    TEMPORARY_PASSWORD_EXPIRED(401, "임시 비밀번호가 만료되었습니다. 비밀번호 찾기를 다시 진행해주세요."),

    // Legacy auth codes used in current services
    NOT_LOGIN(401, "로그인이 필요합니다."),
    REFRESH_TOKEN_NOT_FOUND(404, "재발급 토큰을 찾을 수 없습니다."),
    NOT_VALIDATE(401, "유효하지 않은 토큰입니다."),

    // Domain
    BOARD_CANNOT_CHANGE(403, "게시글을 수정할 권한이 없습니다."),
    COMMENT_CANNOT_CHANGE(403, "댓글을 수정할 권한이 없습니다."),
    TODO_CANNOT_CHANGE(403, "할 일을 수정할 권한이 없습니다."),

    MEMBER_NOT_FOUND(404, "회원을 찾을 수 없습니다."),
    ADDRESS_NOT_FOUND(404, "주소를 찾을 수 없습니다."),
    BOARD_NOT_FOUND(404, "게시글을 찾을 수 없습니다."),
    COMMENT_NOT_FOUND(404, "댓글을 찾을 수 없습니다."),
    CHAT_ROOM_NOT_FOUND(404, "채팅방을 찾을 수 없습니다."),
    CONTENT_REPORT_NOT_FOUND(404, "신고를 찾을 수 없습니다."),
    ADMIN_NOTIFICATION_NOT_FOUND(404, "알림을 찾을 수 없습니다."),
    MEMBER_NOTIFICATION_NOT_FOUND(404, "알림을 찾을 수 없습니다."),
    TODO_NOT_FOUND(404, "할 일을 찾을 수 없습니다."),
    UPLOAD_FILE_NOT_FOUND(404, "첨부파일을 찾을 수 없습니다."),
    TOKEN_NOT_FOUND(404, "토큰을 찾을 수 없습니다."),
    NOT_AUTHORIZED(403, "권한이 없습니다."),
    PASSWORD_NOT_CONFIRMED(401, "비밀번호 확인이 필요합니다."),
    EMAIL_VERIFICATION_NOT_FOUND(404, "이메일 인증 요청을 찾을 수 없습니다."),

    MEMBER_EXISTS(409, "이미 가입된 회원입니다."),
    ACTIVE_SANCTION_EXISTS(409, "이미 적용 중인 제재가 있습니다."),
    BOARD_EXISTS(409, "이미 존재하는 게시글입니다."),
    COMMENT_EXISTS(409, "이미 존재하는 댓글입니다."),
    CONTENT_REPORT_EXISTS(409, "이미 접수된 신고가 있습니다."),
    GAME_ROOM_BUSY(409, "Game room state is being updated. Please retry."),
    DATA_INTEGRITY_VIOLATION(409, "데이터 무결성 제약을 위반했습니다."),

    LIKE_NOT_ACCEPTED(400, "좋아요 요청을 처리할 수 없습니다."),
    PUBLIC_REQUEST_RATE_LIMITED(429, "요청이 너무 잦습니다. 잠시 후 다시 시도해주세요."),
    EMAIL_VERIFICATION_REQUIRED(400, "이메일 인증이 필요합니다."),
    EMAIL_VERIFICATION_CODE_INVALID(400, "이메일 인증 코드가 올바르지 않습니다."),
    EMAIL_VERIFICATION_CODE_EXPIRED(400, "이메일 인증 코드가 만료되었습니다."),
    EMAIL_VERIFICATION_REQUEST_RATE_LIMITED(429, "이메일 인증 요청이 너무 잦습니다. 잠시 후 다시 시도해주세요."),
    EMAIL_VERIFICATION_ATTEMPTS_EXCEEDED(429, "이메일 인증 시도 횟수를 초과했습니다."),
    INVEST_SYMBOL_NOT_FOUND(404, "종목을 찾을 수 없습니다."),
    INVEST_DATA_NOT_FOUND(404, "투자 데이터를 찾을 수 없습니다."),
    INVEST_PROVIDER_NOT_CONFIGURED(500, "투자 데이터 제공자 설정이 필요합니다."),
    AI_PROVIDER_NOT_CONFIGURED(500, "AI 제공자 설정이 필요합니다."),
    AI_INVALID_MESSAGE(400, "AI 요청 메시지가 올바르지 않습니다."),
    AI_STREAM_NOT_SUPPORTED(400, "스트리밍 응답은 지원하지 않습니다."),
    AI_IMAGE_TOO_LARGE(400, "AI 이미지가 허용 크기를 초과했습니다."),
    UPSTREAM_API_ERROR(502, "외부 API 호출 중 오류가 발생했습니다."),
    INTERNAL_SERVER_ERROR(500, "서버 내부 오류가 발생했습니다.");

    private final int status;
    private final String message;

    ExceptionCode(int status, String message) {
        this.status = status;
        this.message = message;
    }
}
