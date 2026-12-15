package com.example.house_moving_service.modules.report.dto.response;

import com.example.house_moving_service.modules.booking.dto.response.ServiceUsage;
import com.example.house_moving_service.modules.booking.enums.BookingStatus;
import com.example.house_moving_service.modules.claim.dto.response.ClaimSummary;
import com.example.house_moving_service.modules.feedback.dto.response.FeedbackSummary;
import com.example.house_moving_service.modules.payment.dto.response.ReceivableSummary;
import com.example.house_moving_service.modules.payment.dto.response.RevenueSummary;
import lombok.Builder;

import java.time.LocalDate;
import java.util.Map;
import java.util.List;

/**
 * Dashboard Admin (M11) cho khoảng ngày [from, to]:
 * bookings: số đơn hiện tại theo trạng thái (mọi đơn) và số đơn tạo trong khoảng; revenue: tiền thu / hoàn theo phiếu
 * SUCCESS; receivables: công nợ hiện tại; topServices: dịch vụ được chọn nhiều nhất; feedback: điểm đánh giá trong
 * khoảng; claims: khiếu nại trong khoảng.
 */
@Builder
public record DashboardResponse(
        LocalDate from,
        LocalDate to,
        Bookings bookings,
        RevenueSummary revenue,
        ReceivableSummary receivables,
        List<ServiceUsage> topServices,
        FeedbackSummary feedback,
        ClaimSummary claims
) {

    /**
     * currentByStatus: mọi đơn theo trạng thái hiện tại; createdInRange / createdByStatus: đơn tạo trong khoảng (theo
     * trạng thái hiện tại của đơn đó).
     */
    @Builder
    public record Bookings(
            Map<BookingStatus, Long> currentByStatus,
            long createdInRange,
            Map<BookingStatus, Long> createdByStatus
    ) {
    }
}
