package com.example.house_moving_service.common.exception;

import java.sql.SQLException;
import org.springframework.http.HttpMethod;
import org.springframework.dao.InvalidDataAccessApiUsageException;
import org.springframework.data.core.PropertyReferenceException;
import org.springframework.web.ErrorResponse;
import org.springframework.web.bind.MissingPathVariableException;
import org.springframework.web.bind.MissingServletRequestParameterException;
import org.springframework.web.HttpMediaTypeNotAcceptableException;
import org.springframework.web.HttpMediaTypeNotSupportedException;
import org.springframework.web.HttpRequestMethodNotSupportedException;
import org.springframework.web.servlet.resource.NoResourceFoundException;
import com.example.house_moving_service.common.dto.ApiResponse;
import jakarta.servlet.http.HttpServletRequest;
import lombok.extern.slf4j.Slf4j;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.multipart.MaxUploadSizeExceededException;
import org.springframework.web.multipart.support.MissingServletRequestPartException;

import java.util.HashMap;
import java.util.Map;

@Slf4j
@RestControllerAdvice
public class GlobalExceptionHandler {

    // Tên unique index trong migration -> lỗi nghiệp vụ trả cho client (đổi tên index thì phải sửa ở đây)
    /** Lớp SQLState 22 của PostgreSQL: dữ liệu quá dài, tràn số, ngày ngoài khoảng, ký tự không hợp lệ. */
    private static final String SQL_DATA_EXCEPTION = "22";
    private static final String SQL_FOREIGN_KEY_VIOLATION = "23503";

    private static final Map<String, ErrorCode> CONSTRAINT_ERROR_CODES = Map.of(
            "uq_booking_surveys_staff_slot", ErrorCode.ERR_SURVEY_STAFF_CONFLICT,
            "uq_booking_surveys_one_active_per_booking", ErrorCode.ERR_SURVEY_ACTIVE_EXISTS,
            "users_email_key", ErrorCode.ERR_EMAIL_DUPLICATE,
            "staff_staff_code_key", ErrorCode.ERR_STAFF_CODE_DUPLICATE,
            "vouchers_code_key", ErrorCode.ERR_VOUCHER_CODE_DUPLICATE,
            "vehicles_license_plate_key", ErrorCode.ERR_DUPLICATE_LICENSE_PLATE
    );

    @ExceptionHandler(AppException.class)
    public ResponseEntity<ApiResponse<Void>> handleAppException(AppException ex, HttpServletRequest request) {
        ErrorCode errorCode = ex.getErrorCode();
        ApiResponse<Void> body = ex.getDetails() != null
                ? ApiResponse.error(errorCode.getCode(), ex.getMessage(), ex.getDetails(), request.getRequestURI())
                : ApiResponse.error(errorCode.getCode(), ex.getMessage(), request.getRequestURI());
        return ResponseEntity.status(errorCode.getHttpStatus()).body(body);
    }

    @ExceptionHandler(MethodArgumentNotValidException.class)
    public ResponseEntity<ApiResponse<Void>> handleValidationExceptions(MethodArgumentNotValidException ex, HttpServletRequest request) {
        Map<String, String> errors = new HashMap<>();
        ex.getBindingResult().getFieldErrors().forEach(error ->
                errors.put(error.getField(), error.getDefaultMessage())
        );
        ApiResponse<Void> body = ApiResponse.error(
                ErrorCode.ERR_INVALID_INPUT.getCode(),
                "Dữ liệu không hợp lệ",
                errors,
                request.getRequestURI()
        );
        return ResponseEntity.status(HttpStatus.BAD_REQUEST).body(body);
    }

    @ExceptionHandler(BadCredentialsException.class)
    public ResponseEntity<ApiResponse<Void>> handleBadCredentials(BadCredentialsException ex, HttpServletRequest request) {
        ApiResponse<Void> body = ApiResponse.error(
                ErrorCode.ERR_UNAUTHORIZED.getCode(),
                "Email hoặc mật khẩu không chính xác!",
                request.getRequestURI()
        );
        return ResponseEntity.status(HttpStatus.UNAUTHORIZED).body(body);
    }

    @ExceptionHandler(org.springframework.security.access.AccessDeniedException.class)
    public ResponseEntity<ApiResponse<Void>> handleAccessDenied(org.springframework.security.access.AccessDeniedException ex, HttpServletRequest request) {
        ApiResponse<Void> body = ApiResponse.error(
                ErrorCode.ERR_FORBIDDEN.getCode(),
                ErrorCode.ERR_FORBIDDEN.formatMessage(),
                request.getRequestURI()
        );
        return ResponseEntity.status(HttpStatus.FORBIDDEN).body(body);
    }

    @ExceptionHandler(org.springframework.security.core.AuthenticationException.class)
    public ResponseEntity<ApiResponse<Void>> handleAuthenticationException(org.springframework.security.core.AuthenticationException ex, HttpServletRequest request) {
        ApiResponse<Void> body = ApiResponse.error(
                ErrorCode.ERR_UNAUTHORIZED.getCode(),
                "Phiên đăng nhập không hợp lệ hoặc đã hết hạn",
                request.getRequestURI()
        );
        return ResponseEntity.status(HttpStatus.UNAUTHORIZED).body(body);
    }

    @ExceptionHandler(org.springframework.web.method.annotation.MethodArgumentTypeMismatchException.class)
    public ResponseEntity<ApiResponse<Void>> handleTypeMismatch(org.springframework.web.method.annotation.MethodArgumentTypeMismatchException ex, HttpServletRequest request) {
        String msg = String.format("Tham số '%s' có giá trị không hợp lệ: '%s'", ex.getName(), ex.getValue());
        ApiResponse<Void> body = ApiResponse.error(
                ErrorCode.ERR_INVALID_INPUT.getCode(),
                msg,
                request.getRequestURI()
        );
        return ResponseEntity.status(HttpStatus.BAD_REQUEST).body(body);
    }

    // Body không phải JSON hợp lệ hoặc sai kiểu dữ liệu (vd. quantity: 1.5, "abc" cho trường số)
    @ExceptionHandler(HttpMessageNotReadableException.class)
    public ResponseEntity<ApiResponse<Void>> handleNotReadable(HttpMessageNotReadableException ex, HttpServletRequest request) {
        log.warn("Unreadable request body at {}: {}", request.getRequestURI(), ex.getMostSpecificCause().getMessage());
        ApiResponse<Void> body = ApiResponse.error(
                ErrorCode.ERR_INVALID_INPUT.getCode(),
                ErrorCode.ERR_INVALID_INPUT.formatMessage("body không đúng định dạng JSON hoặc sai kiểu dữ liệu"),
                request.getRequestURI());
        return ResponseEntity.status(HttpStatus.BAD_REQUEST).body(body);
    }

    @ExceptionHandler(IllegalArgumentException.class)
    public ResponseEntity<ApiResponse<Void>> handleIllegalArgument(IllegalArgumentException ex, HttpServletRequest request) {
        ApiResponse<Void> body = ApiResponse.error(
                ErrorCode.ERR_INVALID_INPUT.getCode(),
                ex.getMessage(),
                request.getRequestURI()
        );
        return ResponseEntity.status(HttpStatus.BAD_REQUEST).body(body);
    }

    // Lớp chặn cuối khi 2 request chạy đua cùng vượt qua kiểm tra ở service: DB từ chối theo unique index,
    // trả lỗi nghiệp vụ tương ứng thay vì 500. Vi phạm ràng buộc khác vẫn xử lý như lỗi hệ thống
    @ExceptionHandler(DataIntegrityViolationException.class)
    public ResponseEntity<ApiResponse<Void>> handleDataIntegrityViolation(DataIntegrityViolationException ex, HttpServletRequest request) {
        String detail = ex.getMostSpecificCause().getMessage();
        if (detail != null) {
            for (Map.Entry<String, ErrorCode> entry : CONSTRAINT_ERROR_CODES.entrySet()) {
                if (detail.contains(entry.getKey())) {
                    ErrorCode errorCode = entry.getValue();
                    ApiResponse<Void> body = ApiResponse.error(errorCode.getCode(), errorCode.formatMessage(), request.getRequestURI());
                    return ResponseEntity.status(errorCode.getHttpStatus()).body(body);
                }
            }
        }
        String sqlState = sqlStateOf(ex);
        if (sqlState != null && sqlState.startsWith(SQL_DATA_EXCEPTION)) {
            return invalidInput("giá trị quá lớn, quá dài hoặc có ký tự không hợp lệ", request);
        }
        if (SQL_FOREIGN_KEY_VIOLATION.equals(sqlState)) {
            return error(HttpStatus.CONFLICT, ErrorCode.ERR_INVALID_INPUT,
                    ErrorCode.ERR_INVALID_INPUT.formatMessage("dữ liệu đang được dùng ở nơi khác, không xóa được"), request);
        }
        return handleGeneralException(ex, request);
    }

    // Lỗi do request sai mà Spring ném trước / ngoài controller: sai đường dẫn, sai method, sai Content-Type, thiếu tham số
    @ExceptionHandler({NoResourceFoundException.class, HttpRequestMethodNotSupportedException.class,
            HttpMediaTypeNotSupportedException.class, HttpMediaTypeNotAcceptableException.class,
            MissingServletRequestParameterException.class, MissingPathVariableException.class})
    public ResponseEntity<ApiResponse<Void>> handleRequestErrors(Exception ex, HttpServletRequest request) {
        HttpStatus status = HttpStatus.BAD_REQUEST;
        // MissingPathVariable: id trên đường dẫn rỗng hoặc chỉ có khoảng trắng, là lỗi của người gọi
        if (!(ex instanceof MissingPathVariableException) && ex instanceof ErrorResponse response) {
            status = HttpStatus.valueOf(response.getStatusCode().value());
        }
        String detail = switch (status) {
            case NOT_FOUND -> "không có đường dẫn này";
            case METHOD_NOT_ALLOWED -> "đường dẫn này không nhận phương thức " + request.getMethod();
            case UNSUPPORTED_MEDIA_TYPE, NOT_ACCEPTABLE -> "Content-Type hoặc Accept không được hỗ trợ";
            default -> ex instanceof MissingServletRequestParameterException missing
                    ? "thiếu tham số '" + missing.getParameterName() + "'" : "thiếu id trên đường dẫn";
        };
        return error(status, ErrorCode.ERR_INVALID_INPUT, ErrorCode.ERR_INVALID_INPUT.formatMessage(detail), request);
    }

    // ?sort= theo trường không có trong entity
    @ExceptionHandler(PropertyReferenceException.class)
    public ResponseEntity<ApiResponse<Void>> handleUnknownSort(PropertyReferenceException ex, HttpServletRequest request) {
        return invalidInput("không sắp xếp được theo '" + ex.getPropertyName() + "'", request);
    }

    // Danh sách (GET) nhận page quá lớn hoặc sort lạ. Request ghi mà gặp lỗi này là lỗi code nên vẫn trả 500 và ghi log
    @ExceptionHandler(InvalidDataAccessApiUsageException.class)
    public ResponseEntity<ApiResponse<Void>> handleInvalidPaging(InvalidDataAccessApiUsageException ex, HttpServletRequest request) {
        if (HttpMethod.GET.matches(request.getMethod())
                && (request.getParameter("page") != null || request.getParameter("sort") != null)) {
            log.warn("Invalid paging or sort at {}: {}", request.getRequestURI(), ex.getMessage());
            return invalidInput("page hoặc sort không hợp lệ", request);
        }
        return handleGeneralException(ex, request);
    }

    private static String sqlStateOf(Throwable ex) {
        for (Throwable t = ex; t != null; t = t.getCause()) {
            if (t instanceof SQLException sql) {
                return sql.getSQLState();
            }
        }
        return null;
    }

    private static ResponseEntity<ApiResponse<Void>> invalidInput(String detail, HttpServletRequest request) {
        return error(HttpStatus.BAD_REQUEST, ErrorCode.ERR_INVALID_INPUT,
                ErrorCode.ERR_INVALID_INPUT.formatMessage(detail), request);
    }

    private static ResponseEntity<ApiResponse<Void>> error(HttpStatus status, ErrorCode code, String message,
            HttpServletRequest request) {
        return ResponseEntity.status(status).body(ApiResponse.error(code.getCode(), message, request.getRequestURI()));
    }

    // File vượt spring.servlet.multipart.max-file-size: bị chặn trước khi vào controller
    @ExceptionHandler(MaxUploadSizeExceededException.class)
    public ResponseEntity<ApiResponse<Void>> handleMaxUploadSize(MaxUploadSizeExceededException ex, HttpServletRequest request) {
        ErrorCode errorCode = ErrorCode.ERR_FILE_TOO_LARGE;
        ApiResponse<Void> body = ApiResponse.error(errorCode.getCode(), errorCode.formatMessage(), request.getRequestURI());
        return ResponseEntity.status(errorCode.getHttpStatus()).body(body);
    }

    // Request multipart thiếu part bắt buộc (vd. không có field "file")
    @ExceptionHandler(MissingServletRequestPartException.class)
    public ResponseEntity<ApiResponse<Void>> handleMissingPart(MissingServletRequestPartException ex, HttpServletRequest request) {
        ApiResponse<Void> body = ApiResponse.error(
                ErrorCode.ERR_INVALID_INPUT.getCode(),
                ErrorCode.ERR_INVALID_INPUT.formatMessage("thiếu phần '" + ex.getRequestPartName() + "' trong request"),
                request.getRequestURI());
        return ResponseEntity.status(HttpStatus.BAD_REQUEST).body(body);
    }

    @ExceptionHandler(Exception.class)
    public ResponseEntity<ApiResponse<Void>> handleGeneralException(Exception ex, HttpServletRequest request) {
        // Client chỉ nhận thông báo chung, nên phải ghi stack trace ở đây để tra nguyên nhân
        log.error("Unhandled exception at {} {}", request.getMethod(), request.getRequestURI(), ex);
        ApiResponse<Void> body = ApiResponse.error(
                ErrorCode.ERR_INTERNAL_SERVER.getCode(),
                ErrorCode.ERR_INTERNAL_SERVER.formatMessage(),
                request.getRequestURI()
        );
        return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR).body(body);
    }
}
