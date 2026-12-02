package community.exception;

import community.admin.notification.service.OperationalAlertService;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.validation.BindException;
import org.springframework.web.HttpMediaTypeNotAcceptableException;
import org.springframework.web.HttpMediaTypeNotSupportedException;
import org.springframework.web.HttpRequestMethodNotSupportedException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.MissingPathVariableException;
import org.springframework.web.bind.MissingServletRequestParameterException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;
import org.springframework.web.multipart.MaxUploadSizeExceededException;

import javax.servlet.http.HttpServletRequest;
import javax.validation.ConstraintViolationException;
import java.math.BigDecimal;
import java.math.BigInteger;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;

@Slf4j
@RestControllerAdvice
public class ExceptionController {
    private final OperationalAlertService operationalAlertService;

    public ExceptionController() {
        this(null);
    }

    @Autowired
    public ExceptionController(OperationalAlertService operationalAlertService) {
        this.operationalAlertService = operationalAlertService;
    }

    @ExceptionHandler(MethodArgumentNotValidException.class)
    public ResponseEntity<ErrorResponse> handleMethodArgumentNotValidException(MethodArgumentNotValidException e) {
        ErrorResponse response = ErrorResponse.of(e.getBindingResult());
        return ResponseEntity.status(HttpStatus.BAD_REQUEST).body(response);
    }

    @ExceptionHandler(ConstraintViolationException.class)
    public ResponseEntity<ErrorResponse> handleConstraintViolationException(ConstraintViolationException e) {
        ErrorResponse response = ErrorResponse.of(e.getConstraintViolations());
        return ResponseEntity.status(HttpStatus.BAD_REQUEST).body(response);
    }

    @ExceptionHandler(BindException.class)
    public ResponseEntity<ErrorResponse> handleBindException(BindException e) {
        ErrorResponse response = ErrorResponse.of(e.getBindingResult());
        return ResponseEntity.status(HttpStatus.BAD_REQUEST).body(response);
    }

    @ExceptionHandler(BusinessLogicException.class)
    public ResponseEntity<ErrorResponse> handleBusinessException(BusinessLogicException e) {
        ErrorResponse response = ErrorResponse.of(e.getExceptionCode(), e.getMessage());
        return ResponseEntity.status(e.getExceptionCode().getStatus()).body(response);
    }

    @ExceptionHandler(HttpRequestMethodNotSupportedException.class)
    public ResponseEntity<ErrorResponse> handleHttpMethodNotSupportedException(HttpRequestMethodNotSupportedException e) {
        ErrorResponse response = ErrorResponse.of(ExceptionCode.METHOD_NOT_ALLOWED);
        return ResponseEntity.status(HttpStatus.METHOD_NOT_ALLOWED).body(response);
    }

    @ExceptionHandler(HttpMediaTypeNotSupportedException.class)
    public ResponseEntity<ErrorResponse> handleHttpMediaTypeNotSupportedException(HttpMediaTypeNotSupportedException e) {
        ErrorResponse response = ErrorResponse.of(ExceptionCode.UNSUPPORTED_MEDIA_TYPE);
        return ResponseEntity.status(HttpStatus.UNSUPPORTED_MEDIA_TYPE).body(response);
    }

    @ExceptionHandler(HttpMediaTypeNotAcceptableException.class)
    public ResponseEntity<ErrorResponse> handleHttpMediaTypeNotAcceptableException(HttpMediaTypeNotAcceptableException e) {
        ErrorResponse response = ErrorResponse.of(ExceptionCode.NOT_ACCEPTABLE);
        return ResponseEntity.status(HttpStatus.NOT_ACCEPTABLE).body(response);
    }

    @ExceptionHandler(HttpMessageNotReadableException.class)
    public ResponseEntity<ErrorResponse> handleHttpMessageNotReadableException(HttpMessageNotReadableException e) {
        ErrorResponse response = ErrorResponse.of(ExceptionCode.MESSAGE_NOT_READABLE);
        return ResponseEntity.status(HttpStatus.BAD_REQUEST).body(response);
    }

    @ExceptionHandler(MissingServletRequestParameterException.class)
    public ResponseEntity<ErrorResponse> handleMissingServletRequestParameterException(MissingServletRequestParameterException e) {
        String message = "필수 요청 파라미터가 누락되었습니다: " + e.getParameterName();
        ErrorResponse response = ErrorResponse.of(ExceptionCode.MISSING_REQUEST_PARAMETER, message);
        return ResponseEntity.status(HttpStatus.BAD_REQUEST).body(response);
    }

    @ExceptionHandler(MissingPathVariableException.class)
    public ResponseEntity<ErrorResponse> handleMissingPathVariableException(MissingPathVariableException e) {
        String message = "필수 경로 변수가 누락되었습니다: " + e.getVariableName();
        ErrorResponse response = ErrorResponse.of(ExceptionCode.MISSING_REQUEST_PARAMETER, message);
        return ResponseEntity.status(HttpStatus.BAD_REQUEST).body(response);
    }

    @ExceptionHandler(MethodArgumentTypeMismatchException.class)
    public ResponseEntity<ErrorResponse> handleMethodArgumentTypeMismatchException(MethodArgumentTypeMismatchException e) {
        String message = String.format("요청 파라미터 '%s' 타입이 올바르지 않습니다. 필요한 형식: %s",
                e.getName(), requiredTypeLabel(e.getRequiredType()));
        ErrorResponse response = ErrorResponse.of(ExceptionCode.METHOD_ARGUMENT_TYPE_MISMATCH, message);
        return ResponseEntity.status(HttpStatus.BAD_REQUEST).body(response);
    }

    @ExceptionHandler(DataIntegrityViolationException.class)
    public ResponseEntity<ErrorResponse> handleDataIntegrityViolationException(DataIntegrityViolationException e) {
        ErrorResponse response = ErrorResponse.of(ExceptionCode.DATA_INTEGRITY_VIOLATION);
        return ResponseEntity.status(HttpStatus.CONFLICT).body(response);
    }

    @ExceptionHandler(MaxUploadSizeExceededException.class)
    public ResponseEntity<ErrorResponse> handleMaxUploadSizeExceededException(MaxUploadSizeExceededException e) {
        ErrorResponse response = ErrorResponse.of(ExceptionCode.INVALID_INPUT_VALUE, "업로드 파일이 허용된 최대 크기를 초과했습니다.");
        return ResponseEntity.status(HttpStatus.BAD_REQUEST).body(response);
    }

    @ExceptionHandler(Exception.class)
    public ResponseEntity<ErrorResponse> handleException(Exception e, HttpServletRequest request) {
        log.error("Unhandled exception", e);
        if (operationalAlertService != null) {
            operationalAlertService.notifyUnhandledException(request, e);
        }
        ErrorResponse response = ErrorResponse.of(ExceptionCode.INTERNAL_SERVER_ERROR);
        return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR).body(response);
    }

    public ResponseEntity<ErrorResponse> handleException(Exception e) {
        return handleException(e, null);
    }

    private String requiredTypeLabel(Class<?> requiredType) {
        if (requiredType == null) {
            return "확인 가능한 요청 형식";
        }
        if (requiredType == String.class) {
            return "문자열";
        }
        if (requiredType == Boolean.class || requiredType == boolean.class) {
            return "참/거짓";
        }
        if (requiredType == Long.class || requiredType == long.class
                || requiredType == Integer.class || requiredType == int.class
                || requiredType == Short.class || requiredType == short.class
                || requiredType == Byte.class || requiredType == byte.class
                || requiredType == BigInteger.class) {
            return "정수";
        }
        if (requiredType == Double.class || requiredType == double.class
                || requiredType == Float.class || requiredType == float.class
                || requiredType == BigDecimal.class) {
            return "숫자";
        }
        if (requiredType == LocalDate.class) {
            return "날짜";
        }
        if (requiredType == LocalDateTime.class) {
            return "날짜와 시간";
        }
        if (requiredType == LocalTime.class) {
            return "시간";
        }
        if (requiredType.isEnum()) {
            return "허용된 값";
        }
        return "요청 형식";
    }
}
