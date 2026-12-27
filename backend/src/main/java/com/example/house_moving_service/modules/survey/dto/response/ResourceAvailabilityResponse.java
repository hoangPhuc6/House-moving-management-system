package com.example.house_moving_service.modules.survey.dto.response;

import lombok.Builder;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

/**
 * Ngày còn xe và người, để người khảo sát thương lượng ngày chuyển với khách trước khi gửi báo giá.
 *
 * @param desiredStartAt giờ chuyển khách chọn lúc đặt đơn, để đối chiếu
 */
@Builder
public record ResourceAvailabilityResponse(
        Integer surveyId,
        Integer bookingId,
        LocalDateTime desiredStartAt,
        List<Day> days
) {

    /**
     * Một ngày, xét trong khung [windowStart, windowEnd).
     *
     * @param availableStaff số nhân viên hiện trường còn nhận chuyến được trong khung, đã chừa người cho đơn đã cọc chưa xếp đội
     * @param totalStaff     số nhân viên hiện trường đang làm việc
     * @param vehicles       số xe còn theo loại xe, đã chừa xe cho đơn đã cọc chưa xếp đội; loại không còn xe nào thì không có trong danh sách
     */
    @Builder
    public record Day(
            LocalDate date,
            LocalDateTime windowStart,
            LocalDateTime windowEnd,
            int availableStaff,
            int totalStaff,
            List<VehicleTypeCount> vehicles
    ) {
    }

    @Builder
    public record VehicleTypeCount(
            Integer vehicleTypeId,
            String vehicleTypeName,
            int available
    ) {
    }
}
