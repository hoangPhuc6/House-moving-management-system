package com.example.house_moving_service.modules.booking.event;

import com.example.house_moving_service.modules.booking.enums.ServiceMode;
import com.example.house_moving_service.modules.survey.enums.SurveyMethod;
import lombok.Builder;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;

/**
 * Phát ra trong transaction đặt đơn, sau khi đã lưu đơn, lộ trình, dịch vụ và nhật ký. Phần khảo sát lắng nghe để
 * tạo hồ sơ khảo sát (booking_surveys, PENDING) cho đơn trọn gói; chạy chung transaction nên lỗi ở bên nghe
 * làm đơn không được lưu.
 * Bên nghe: BookingCreatedSurveyListener (kiểm ngày / khung giờ theo hình thức khảo sát).
 *
 * @param bookingId         đơn vừa tạo
 * @param customerUserId    tài khoản khách đặt đơn
 * @param serviceMode       gói dịch vụ
 * @param desiredStartAt    giờ khách muốn chuyển (ngày khảo sát phải trước ngày này)
 * @param surveyMethod      hình thức khảo sát; null nếu gói không khảo sát
 * @param surveyDate        ngày hẹn khảo sát (có thể null)
 * @param surveyTimeSlotId  khung giờ hẹn khảo sát (có thể null)
 * @param depotToPickupKm   km bãi xe → điểm đi (đã dùng kiểm bán kính khảo sát tận nơi)
 */
@Builder
public record BookingCreatedEvent(
        Integer bookingId,
        Long customerUserId,
        ServiceMode serviceMode,
        LocalDateTime desiredStartAt,
        SurveyMethod surveyMethod,
        LocalDate surveyDate,
        Integer surveyTimeSlotId,
        BigDecimal depotToPickupKm
) {
}
