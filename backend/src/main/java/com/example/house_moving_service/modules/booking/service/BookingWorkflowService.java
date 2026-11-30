package com.example.house_moving_service.modules.booking.service;

import com.example.house_moving_service.modules.booking.dto.RouteAccessInfo;
import com.example.house_moving_service.modules.booking.dto.response.BookingItemSnapshot;
import com.example.house_moving_service.modules.booking.dto.response.BookingRouteResponse;
import com.example.house_moving_service.modules.booking.dto.response.BookingSnapshot;
import com.example.house_moving_service.modules.booking.entity.Booking;
import com.example.house_moving_service.modules.booking.entity.BookingItem;
import com.example.house_moving_service.modules.booking.enums.BookingStatus;
import com.example.house_moving_service.modules.booking.util.BookingStatusTransitions;

import java.math.BigDecimal;
import java.util.List;
import java.util.Set;

/**
 * Thao tác trên đơn hàng dành cho module khác (survey, quotation...) — tách khỏi BookingService/BookingManagementService
 * (API cho controller) để module khác chỉ phụ thuộc đúng phần cần dùng.
 * Mọi method ném ERR_BOOKING_NOT_FOUND nếu đơn hàng không tồn tại.
 */
public interface BookingWorkflowService {

    // Reference (proxy) tới đơn hàng để gắn quan hệ JPA. 
    Booking getReference(Integer bookingId);

    BookingSnapshot getSnapshot(Integer bookingId);

    /**
     * Đồ đạc khai báo theo đơn (bảng booking_items).
     *
     * @deprecated Đặt đơn không còn ghi đồ đạc nên đơn mới luôn trả danh sách rỗng; đồ đạc nằm ở survey_items của
     * phần khảo sát. Xóa khi phần khảo sát / báo giá thôi gọi.
     */
    @Deprecated
    List<BookingItemSnapshot> getItems(Integer bookingId);

    /**
     * Reference (proxy) tới một món đồ để gắn quan hệ JPA (ví dụ quotation_items.booking_item_id).
     *
     * @deprecated Bảng booking_items không còn trong schema mới; xóa khi phần báo giá thôi gọi.
     */
    @Deprecated
    BookingItem getItemReference(Integer bookingItemId);

    // Lộ trình kèm điều kiện ra vào đã tách từ chuỗi (pickupAccess / dropoffAccess). 
    BookingRouteResponse getRoute(Integer bookingId);

    /**
     * Ghi đè điều kiện ra vào; truyền null cho đầu nào thì giữ nguyên đầu đó. Ghi chuỗi vào *_note và số tầng vào *_floor.
     *
     * @deprecated Tầng và loại nhà đã có cột riêng (booking_routes.*_floor, *_house_type); số lầu, độ dài hẻm khi báo giá nằm trên quotations. Còn giữ vì phần khảo sát đang đọc / ghi; xóa khi phần khảo sát chuyển xong.
     */
    @Deprecated(forRemoval = true)
    void updateRouteAccess(Integer bookingId, RouteAccessInfo pickup, RouteAccessInfo dropoff);

    /**
     * Đổi trạng thái đơn theo bảng chuyển trạng thái ({@link BookingStatusTransitions}): bước không có trong bảng thì
     * ném ERR_BOOKING_INVALID_STATUS; đã ở trạng thái đích thì không làm gì (không ghi nhật ký). Đơn được khóa dòng
     * trong lúc đổi; ghi nhật ký booking_audit_logs với mã thao tác của module gọi (vai trò suy từ tài khoản).
     *
     * @param action mã nhật ký của module gọi, ví dụ QUOTE_SENT, DEPOSIT_CONFIRMED; trống thì dùng STATUS_CHANGED
     */
    void transitionStatus(Integer bookingId, BookingStatus to, Long actorUserId, String action, String note);

    /**
     * Như {@link #transitionStatus(Integer, BookingStatus, Long, String, String)} với mã STATUS_CHANGED, kiểm thêm
     * trạng thái hiện tại phải thuộc allowedFrom (bước phải vừa có trong bảng vừa thuộc allowedFrom).
     *
     * @deprecated Bảng chuyển trạng thái đã quy định bước hợp lệ; dùng hàm không có allowedFrom và truyền mã nhật ký
     * riêng. Còn giữ vì khảo sát, xếp lịch, vận chuyển, thanh toán đang gọi.
     */
    @Deprecated
    void changeStatus(Integer bookingId, Set<BookingStatus> allowedFrom, BookingStatus to, Long actorUserId, String note);

    /**
     * Đơn hết hạn vì báo giá quá hạn mà khách chưa cọc (job của phần báo giá gọi): SURVEYED_PENDING_CONFIRM → EXPIRED,
     * nhật ký QUOTE_EXPIRED do hệ thống làm (actor_role = SYSTEM). Đơn được khóa dòng trong lúc kiểm.
     * Đơn không còn ở SURVEYED_PENDING_CONFIRM (vừa cọc, đã hủy, đã hết hạn...) thì bỏ qua, không báo lỗi, để job chạy
     * lại nhiều lần vẫn an toàn.
     *
     * @return true nếu đơn vừa chuyển EXPIRED; false nếu bỏ qua
     */
    boolean expire(Integer bookingId, String reason);

    /**
     * Ghi giá đã chốt (bookings.final_amount) mỗi khi một báo giá chuyển ACCEPTED: báo giá đầu, bản sửa tại điểm đi,
     * bản quyết toán. Không đổi trạng thái đơn (chấp nhận báo giá chưa phải là cọc). Nhật ký FINAL_AMOUNT_SET.
     * Nhận đơn từ SURVEYED_PENDING_CONFIRM tới PENDING_PAYMENT_OR_CLAIM; đơn chưa có báo giá hoặc đã kết thúc →
     * ERR_BOOKING_INVALID_STATUS; số tiền trống hoặc âm → ERR_INVALID_INPUT.
     */
    void recordAcceptedQuote(Integer bookingId, BigDecimal finalAmount, Long actorUserId);

    /**
     * Khóa dòng đơn (SELECT ... FOR UPDATE) đến hết transaction của người gọi rồi trả snapshot, để người gọi kiểm tra
     * trạng thái trước khi ghi (ví dụ addToTotalAmount). Phải gọi trong một transaction đang mở.
     */
    BookingSnapshot lockForUpdate(Integer bookingId);

    /**
     * Trước đây cộng amount vào bookings.total_amount. Bảng không còn cột này: giá đơn chỉ là final_amount của báo giá
     * ACCEPTED cuối cùng, phụ phí và tiền vật tư phải đi qua báo giá version mới. Giờ không làm gì, chỉ ghi log cảnh báo
     * và trả final_amount hiện tại (null nếu chưa chốt).
     *
     * @deprecated Dùng báo giá version mới (QuotePricingService.reprice) cho phụ phí, tiền vật tư. Còn giữ vì phần vận
     * chuyển (phụ phí) và phần kho (vật tư) đang gọi; xóa khi hai chỗ đó chuyển xong.
     */
    @Deprecated(forRemoval = true)
    BigDecimal addToTotalAmount(Integer bookingId, BigDecimal amount);
}
