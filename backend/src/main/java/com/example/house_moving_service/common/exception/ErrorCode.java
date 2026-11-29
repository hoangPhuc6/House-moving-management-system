package com.example.house_moving_service.common.exception;

import lombok.Getter;
import org.springframework.http.HttpStatus;

@Getter
public enum ErrorCode {

    ERR_INVALID_INPUT(1001, HttpStatus.BAD_REQUEST, "Dữ liệu đầu vào không hợp lệ: %s"),
    ERR_UNAUTHORIZED(1002, HttpStatus.UNAUTHORIZED, "Email hoặc mật khẩu không chính xác!"),
    ERR_FORBIDDEN(1006, HttpStatus.FORBIDDEN, "Bạn không có quyền thực hiện hành động này"),
    ERR_CUSTOMER_NOT_FOUND(1007, HttpStatus.NOT_FOUND, "Không tìm thấy thông tin khách hàng cho tài khoản này"),
    ERR_SERVICE_TYPE_NOT_FOUND(2001, HttpStatus.NOT_FOUND, "Không tìm thấy loại dịch vụ với ID: %s"),
    ERR_SERVICE_NOT_FOUND(2002, HttpStatus.NOT_FOUND, "Không tìm thấy dịch vụ với ID: %s"),
    ERR_SERVICE_TYPE_INACTIVE(2003, HttpStatus.BAD_REQUEST, "Không thể tạo hoặc kích hoạt dịch vụ thuộc nhóm loại dịch vụ đang bị vô hiệu hóa"),
    ERR_SERVICE_INACTIVE(2004, HttpStatus.BAD_REQUEST, "Dịch vụ đã ngừng hoạt động: %s"),
    ERR_DUPLICATE_NAME(2005, HttpStatus.CONFLICT, "Tên đã tồn tại trên hệ thống: %s"),
    ERR_SERVICE_SYSTEM_PROTECTED(2006, HttpStatus.CONFLICT, "Dịch vụ hệ thống dùng để tự tính giá, không thể %s"),
    ERR_SERVICE_TYPE_CODE_DUPLICATE(2007, HttpStatus.CONFLICT, "Mã loại dịch vụ đã tồn tại: %s"),
    ERR_SERVICE_CODE_READONLY(2008, HttpStatus.BAD_REQUEST, "Mã dịch vụ chỉ được gán bằng migration, không tạo hoặc đổi qua API"),
    ERR_PRICE_INVALID_INPUT(3001, HttpStatus.BAD_REQUEST, "Dữ liệu tính giá không hợp lệ: %s"),
    ERR_INVALID_SCHEDULE(3002, HttpStatus.BAD_REQUEST, "Thời gian bắt đầu vận chuyển phải cách hiện tại tối thiểu %d giờ"),
    ERR_VOUCHER_NOT_FOUND(3003, HttpStatus.NOT_FOUND, "Mã voucher '%s' không tồn tại trên hệ thống"),
    ERR_VOUCHER_EXPIRED(3004, HttpStatus.BAD_REQUEST, "Voucher '%s' đã hết hạn hoặc chưa tới thời gian áp dụng"),
    ERR_VOUCHER_MIN_VALUE(3005, HttpStatus.BAD_REQUEST, "Đơn hàng chưa đạt giá trị tối thiểu (%,.0f đ) để áp dụng voucher"),
    ERR_PRICING_SETTINGS_MISSING(3006, HttpStatus.INTERNAL_SERVER_ERROR, "Chưa có cấu hình giá trong hệ thống (pricing_settings id = 1), kiểm tra lại migration"),
    ERR_PRICE_VEHICLE_TYPE_UNKNOWN(3007, HttpStatus.BAD_REQUEST, "Loại xe id %s không có trong bảng giá"),
    ERR_PRICE_VEHICLE_TYPE_INACTIVE(3008, HttpStatus.BAD_REQUEST, "Loại xe \"%s\" đã ngừng hoạt động, không dùng để báo giá được"),
    ERR_PRICE_VEHICLE_TYPE_NO_TIERS(3009, HttpStatus.BAD_REQUEST, "Loại xe \"%s\" chưa có bậc giá theo km"),
    ERR_PRICE_SERVICE_UNKNOWN(3010, HttpStatus.BAD_REQUEST, "Dịch vụ id %s không có trong bảng giá"),
    ERR_PRICE_SERVICE_INACTIVE(3011, HttpStatus.BAD_REQUEST, "Dịch vụ \"%s\" đã ngừng hoạt động, không dùng để báo giá được"),
    ERR_PRICE_SYSTEM_SERVICE_MISSING(3012, HttpStatus.INTERNAL_SERVER_ERROR, "Bảng giá thiếu dịch vụ hệ thống %s, kiểm tra lại dữ liệu bảng giá"),
    ERR_PRICE_OFF_CATALOG_INVALID(3013, HttpStatus.BAD_REQUEST, "Khoản ngoài bảng giá không hợp lệ: %s"),
    ERR_PRICE_DISCOUNT_INVALID(3014, HttpStatus.BAD_REQUEST, "Số tiền giảm không hợp lệ: %s"),
    ERR_PRICE_DEPOSIT_INVALID(3015, HttpStatus.BAD_REQUEST, "Số cọc giữ nguyên không hợp lệ: %s"),
    ERR_PRICE_WORKERS_EXCEED_CAPACITY(3016, HttpStatus.BAD_REQUEST, "Số người (%s) vượt sức chở của các xe đã chọn (tối đa %s người)"),
    ERR_PRICE_MATERIAL_NOT_PACKING(3017, HttpStatus.BAD_REQUEST, "\"%s\" không phải vật tư đóng gói, hãy đưa vào dịch vụ thêm"),
    ERR_PRICE_RENTAL_HOURS_INVALID(3018, HttpStatus.BAD_REQUEST, "Số giờ thuê không hợp lệ: %s"),
    ERR_PRICE_HOURS_REASON_REQUIRED(3019, HttpStatus.BAD_REQUEST, "Phải ghi lý do khi sửa số giờ: %s"),
    ERR_BOOKING_NOT_FOUND(4001, HttpStatus.NOT_FOUND, "Không tìm thấy đơn hàng với ID: %s"),
    ERR_BOOKING_INVALID_STATUS(4002, HttpStatus.BAD_REQUEST, "Trạng thái đơn hàng hiện tại không cho phép thực hiện thao tác này"),
    ERR_VOUCHER_LIMIT_REACHED(4003, HttpStatus.BAD_REQUEST, "Voucher đã đạt giới hạn sử dụng tối đa"),
    ERR_BOOKING_FORBIDDEN(4004, HttpStatus.FORBIDDEN, "Bạn không có quyền truy cập hoặc thao tác trên đơn hàng này"),
    ERR_BOOKING_ITEM_NOT_FOUND(4005, HttpStatus.NOT_FOUND, "Không tìm thấy đồ đạc với ID: %s trong đơn hàng"),
    ERR_SURVEY_NOT_FOUND(5001, HttpStatus.NOT_FOUND, "Không tìm thấy lịch khảo sát với ID: %s"),
    ERR_SURVEY_INVALID_STATUS(5002, HttpStatus.BAD_REQUEST, "Trạng thái khảo sát hiện tại không cho phép thực hiện thao tác này"),
    ERR_SURVEY_ACTIVE_EXISTS(5003, HttpStatus.CONFLICT, "Đơn hàng đã có lịch khảo sát đang hoạt động"),
    ERR_SURVEY_BOOKING_INVALID_STATUS(5004, HttpStatus.BAD_REQUEST, "Trạng thái đơn hàng không cho phép tạo hoặc thay đổi khảo sát"),
    ERR_SURVEY_STAFF_INVALID(5005, HttpStatus.BAD_REQUEST, "Nhân viên khảo sát không hợp lệ hoặc không còn hoạt động: %s"),
    ERR_SURVEY_STAFF_CONFLICT(5006, HttpStatus.CONFLICT, "Nhân viên đã có lịch khảo sát khác trong khung giờ này"),
    ERR_SURVEY_TIME_SLOT_NOT_FOUND(5007, HttpStatus.NOT_FOUND, "Không tìm thấy khung giờ khảo sát với ID: %s"),
    ERR_SURVEY_TIME_SLOT_INACTIVE(5008, HttpStatus.BAD_REQUEST, "Khung giờ khảo sát đã ngừng sử dụng"),
    ERR_SURVEY_TIME_SLOT_OVERLAP(5009, HttpStatus.CONFLICT, "Khung giờ bị trùng hoặc chồng lấn với khung giờ đang hoạt động"),
    ERR_SURVEY_INVALID_DATE(5010, HttpStatus.BAD_REQUEST, "Ngày/giờ khảo sát không hợp lệ: %s"),
    ERR_SURVEY_FORBIDDEN(5011, HttpStatus.FORBIDDEN, "Bạn không được phân công cho lịch khảo sát này"),
    ERR_SURVEY_RESULT_INCOMPLETE(5012, HttpStatus.BAD_REQUEST, "Chưa đủ dữ liệu để hoàn tất khảo sát: %s"),
    ERR_SURVEY_ATTACHMENT_NOT_FOUND(5013, HttpStatus.NOT_FOUND, "Không tìm thấy tệp đính kèm với ID: %s"),
    ERR_FILE_INVALID_TYPE(5014, HttpStatus.BAD_REQUEST, "Định dạng tệp không được hỗ trợ: %s"),
    ERR_FILE_TOO_LARGE(5015, HttpStatus.CONTENT_TOO_LARGE, "Tệp vượt quá dung lượng cho phép"),
    ERR_FILE_STORAGE(5016, HttpStatus.BAD_GATEWAY, "Không thể lưu trữ tệp, vui lòng thử lại"),
    ERR_SURVEY_ATTACHMENT_LIMIT(5017, HttpStatus.BAD_REQUEST, "Vượt giới hạn tệp đính kèm của lịch khảo sát: %s"),
    ERR_SURVEY_STAFF_BUSY(5018, HttpStatus.CONFLICT, "Nhân viên đã có lịch làm việc khác trong khung giờ này"),
    ERR_SURVEY_TIME_SLOT_IN_USE(5019, HttpStatus.CONFLICT, "Khung giờ đang được dùng cho lịch khảo sát sắp tới, không thể đổi giờ"),
    ERR_QUOTATION_NOT_FOUND(6001, HttpStatus.NOT_FOUND, "Không tìm thấy báo giá với ID: %s"),
    ERR_QUOTATION_NOT_EDITABLE(6002, HttpStatus.BAD_REQUEST, "Báo giá không còn ở trạng thái nháp, không thể chỉnh sửa"),
    ERR_QUOTATION_ITEM_NOT_FOUND(6003, HttpStatus.NOT_FOUND, "Không tìm thấy dòng báo giá với ID: %s"),
    ERR_QUOTATION_ALREADY_ACCEPTED(6004, HttpStatus.CONFLICT, "Đơn hàng đã có báo giá được chấp nhận, không thể khảo sát lại"),
    ERR_QUOTATION_INVALID_STATUS(6005, HttpStatus.BAD_REQUEST, "Trạng thái báo giá hiện tại không cho phép thực hiện thao tác này"),
    ERR_QUOTATION_EXPIRED(6006, HttpStatus.BAD_REQUEST, "Báo giá đã hết hạn, vui lòng chờ nhân viên lập báo giá mới"),
    ERR_PAYMENT_NOT_FOUND(7001, HttpStatus.NOT_FOUND, "Không tìm thấy giao dịch thanh toán với ID: %s"),
    ERR_PAYMENT_INVALID_STATUS(7002, HttpStatus.BAD_REQUEST, "Trạng thái giao dịch không cho phép thực hiện thao tác này: %s"),
    ERR_PAYMENT_ALREADY_PROCESSED(7003, HttpStatus.BAD_REQUEST, "Giao dịch thanh toán đã được xử lý trước đó"),
    ERR_MOVING_SCHEDULE_NOT_FOUND(8001, HttpStatus.NOT_FOUND, "Không tìm thấy lịch vận chuyển với ID: %s"),
    ERR_MOVING_INVALID_STATUS(8002, HttpStatus.BAD_REQUEST, "Trạng thái lịch vận chuyển hiện tại không cho phép thực hiện thao tác này"),
    ERR_MOVING_FORBIDDEN(8003, HttpStatus.FORBIDDEN, "Bạn không được phân công cho lịch vận chuyển này"),
    ERR_MOVING_NOT_SUPERVISOR(8004, HttpStatus.FORBIDDEN, "Chỉ giám sát viên của chuyến mới được thực hiện thao tác này"),
    ERR_MOVING_INVALID_TIME(8005, HttpStatus.BAD_REQUEST, "Thời điểm thao tác không hợp lệ: %s"),
    ERR_MOVING_BOOKING_INVALID_STATUS(8006, HttpStatus.BAD_REQUEST, "Trạng thái đơn hàng không cho phép vận chuyển"),
    ERR_MOVING_SCHEDULE_INVALID_TIME(8007, HttpStatus.BAD_REQUEST, "Thời gian lịch vận chuyển không hợp lệ: %s"),
    ERR_MOVING_BOOKING_NOT_SCHEDULABLE(8008, HttpStatus.BAD_REQUEST, "Đơn hàng phải đã đặt cọc (CONFIRMED) mới được lập lịch vận chuyển, trạng thái hiện tại: %s"),
    ERR_MOVING_ASSIGNMENT_INVALID(8009, HttpStatus.BAD_REQUEST, "Phân công không hợp lệ: %s"),
    ERR_MOVING_VEHICLE_UNAVAILABLE(8010, HttpStatus.BAD_REQUEST, "Xe không sẵn sàng để phân công: %s"),
    ERR_MOVING_VEHICLE_CONFLICT(8011, HttpStatus.CONFLICT, "Xe đã được phân công cho chuyến khác trùng khung giờ: %s"),
    ERR_MOVING_STAFF_INVALID(8012, HttpStatus.BAD_REQUEST, "Nhân viên không hợp lệ hoặc không còn hoạt động: %s"),
    ERR_MOVING_STAFF_CONFLICT(8013, HttpStatus.CONFLICT, "Nhân viên đã có chuyến vận chuyển khác trùng khung giờ: %s"),
    ERR_MOVING_STAFF_SURVEY_CONFLICT(8014, HttpStatus.CONFLICT, "Nhân viên đã có lịch khảo sát trùng khung giờ: %s"),
    ERR_MOVING_PENDING_ADJUSTMENT(8007, HttpStatus.CONFLICT, "Đơn còn báo giá điều chỉnh chưa được khách xác nhận, chưa thể bắt đầu vận chuyển"),
    ERR_INCIDENT_NOT_FOUND(8101, HttpStatus.NOT_FOUND, "Không tìm thấy sự cố với ID: %s"),
    ERR_INCIDENT_INVALID_STATUS(8102, HttpStatus.BAD_REQUEST, "Trạng thái sự cố hiện tại không cho phép thực hiện thao tác này"),
    ERR_INCIDENT_FORBIDDEN(8103, HttpStatus.FORBIDDEN, "Bạn không có quyền truy cập sự cố này"),
    ERR_INCIDENT_SCHEDULE_INVALID(8104, HttpStatus.BAD_REQUEST, "Lịch vận chuyển không hợp lệ để ghi nhận sự cố: %s"),
    ERR_INCIDENT_BOOKING_INVALID_STATUS(8105, HttpStatus.BAD_REQUEST, "Đơn hàng đã hủy, không thể ghi nhận sự cố"),
    ERR_INCIDENT_CUSTOMER_REPORT_NOT_ALLOWED(8106, HttpStatus.BAD_REQUEST, "Không thể báo sự cố: %s"),
    ERR_VEHICLE_TYPE_NOT_FOUND(8201, HttpStatus.NOT_FOUND, "Không tìm thấy loại xe với ID: %s"),
    ERR_VEHICLE_TYPE_INACTIVE(8202, HttpStatus.BAD_REQUEST, "Loại xe đã ngừng sử dụng, không thể gán cho xe: %s"),
    ERR_VEHICLE_TYPE_IN_USE(8203, HttpStatus.CONFLICT, "Loại xe đang có %s xe, không thể xóa. Hãy chuyển xe sang loại khác hoặc ngừng kích hoạt loại xe"),
    ERR_VEHICLE_NOT_FOUND(8204, HttpStatus.NOT_FOUND, "Không tìm thấy xe với ID: %s"),
    ERR_DUPLICATE_LICENSE_PLATE(8205, HttpStatus.CONFLICT, "Biển số xe đã tồn tại trên hệ thống: %s"),
    ERR_VEHICLE_BUSY(8206, HttpStatus.CONFLICT, "Xe đang được phân công cho chuyến chưa hoàn thành, không thể %s"),
    ERR_VEHICLE_INVALID_STATUS(8207, HttpStatus.BAD_REQUEST, "Trạng thái xe không hợp lệ: %s"),
    ERR_VEHICLE_TYPE_CAPACITY_DUPLICATE(8208, HttpStatus.CONFLICT, "Đã có loại xe tải trọng %s tấn"),
    ERR_VEHICLE_PRICE_TIER_INVALID(8209, HttpStatus.BAD_REQUEST, "Bậc giá không hợp lệ: %s"),
    ERR_SURCHARGE_NOT_FOUND(8201, HttpStatus.NOT_FOUND, "Không tìm thấy phụ phí với ID: %s"),
    ERR_SURCHARGE_INVALID_STATUS(8202, HttpStatus.BAD_REQUEST, "Trạng thái phụ phí hiện tại không cho phép thực hiện thao tác này"),
    ERR_SURCHARGE_FORBIDDEN(8203, HttpStatus.FORBIDDEN, "Bạn không có quyền thao tác phụ phí này"),
    ERR_SURCHARGE_SCHEDULE_INVALID(8204, HttpStatus.BAD_REQUEST, "Lịch vận chuyển không hợp lệ để tạo phụ phí: %s"),
    ERR_SURCHARGE_INVALID_AMOUNT(8205, HttpStatus.BAD_REQUEST, "Số tiền phụ phí không hợp lệ: %s"),
    ERR_SURCHARGE_REFERENCE_INVALID(8206, HttpStatus.BAD_REQUEST, "Tham chiếu không hợp lệ: %s"),
    ERR_SURCHARGE_BOOKING_INVALID_STATUS(8207, HttpStatus.BAD_REQUEST, "Trạng thái đơn hàng không cho phép tạo phụ phí"),
    ERR_MATERIAL_NOT_FOUND(9001, HttpStatus.NOT_FOUND, "Không tìm thấy vật tư với ID: %s"),
    ERR_MATERIAL_CODE_DUPLICATE(9002, HttpStatus.CONFLICT, "Mã vật tư đã tồn tại trên hệ thống: %s"),
    ERR_MATERIAL_INACTIVE(9003, HttpStatus.BAD_REQUEST, "Vật tư đang ngừng sử dụng, không thể nhập / xuất kho: %s"),
    ERR_INVENTORY_INSUFFICIENT(9004, HttpStatus.CONFLICT, "Không đủ tồn kho cho vật tư: %s"),
    ERR_INVENTORY_INVALID_QUANTITY(9005, HttpStatus.BAD_REQUEST, "Số lượng không hợp lệ: %s"),
    ERR_ALLOCATION_NOT_FOUND(9006, HttpStatus.NOT_FOUND, "Không tìm thấy dòng cấp phát vật tư với ID: %s"),
    ERR_ALLOCATION_INVALID_STATUS(9007, HttpStatus.BAD_REQUEST, "Trạng thái dòng cấp phát không cho phép thực hiện thao tác này"),
    ERR_ALLOCATION_SCHEDULE_INVALID_STATUS(9008, HttpStatus.BAD_REQUEST, "Trạng thái chuyến không cho phép xuất / hoàn kho: %s"),
    ERR_ALLOCATION_SETTLE_MISMATCH(9009, HttpStatus.BAD_REQUEST, "Số liệu chốt vật tư không khớp: %s"),
    ERR_ALLOCATION_TOOL_USED(9010, HttpStatus.BAD_REQUEST, "Dụng cụ (TOOL) phải hoàn kho, không được ghi số đã dùng: %s"),
    ERR_INVENTORY_ADJUST_NO_CHANGE(9011, HttpStatus.BAD_REQUEST, "Số kiểm kê khớp tồn hiện tại, không có chênh lệch để điều chỉnh"),
    ERR_INTERNAL_SERVER(9999, HttpStatus.INTERNAL_SERVER_ERROR, "Lỗi hệ thống ngoài dự tính");

    private final int code;
    private final HttpStatus httpStatus;
    private final String messageTemplate;

    ErrorCode(int code, HttpStatus httpStatus, String messageTemplate) {
        this.code = code;
        this.httpStatus = httpStatus;
        this.messageTemplate = messageTemplate;
    }

    public String formatMessage(Object... args) {
        if (args == null || args.length == 0) {
            return messageTemplate.replace(": %s", "").replace(" %s", "");
        }
        return String.format(messageTemplate, args);
    }
}
