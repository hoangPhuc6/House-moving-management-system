package com.example.house_moving_service.modules.quotation.service;

import com.example.house_moving_service.modules.pricing.dto.RouteDistances;
import com.example.house_moving_service.modules.pricing.dto.TruckOnlyOrder;
import com.example.house_moving_service.modules.quotation.dto.request.CreateQuoteRequest;
import com.example.house_moving_service.modules.quotation.dto.request.RejectQuotationRequest;
import com.example.house_moving_service.modules.quotation.dto.response.QuotationResponse;

import java.util.List;

public interface QuoteService {

    /**
     * Gửi báo giá trọn gói (version mới, SENT). Đơn NEW_PENDING_SURVEY chuyển SURVEYED_PENDING_CONFIRM; đơn đã ở
     * SURVEYED_PENDING_CONFIRM (báo giá lại trước khi cọc) giữ trạng thái. Bản SENT / REJECTED cũ → SUPERSEDED.
     * Km lấy từ lộ trình của đơn; hạn = bây giờ + pricing_settings.quote_valid_hours.
     */
    QuotationResponse createQuote(Integer bookingId, CreateQuoteRequest request, Long actorUserId);

    /**
     * Báo giá hệ thống cho đơn thuê xe khi Điều phối duyệt (created_by = null), cùng cách tính với lúc khách đặt.
     * Chạy trong transaction duyệt đơn (đơn đã khóa và đã chuyển SURVEYED_PENDING_CONFIRM); không đổi trạng thái đơn.
     * Lỗi tính giá ném ra làm thao tác duyệt rollback.
     */
    QuotationResponse createSystemQuoteForTruckOnly(Integer bookingId, TruckOnlyOrder order, RouteDistances route);

    /** Mọi version của đơn cho nhân viên, mới nhất trước, kèm dòng. */
    List<QuotationResponse> getQuotations(Integer bookingId);

    /** Một version của đơn cho nhân viên. */
    QuotationResponse getQuotation(Integer bookingId, Integer quotationId);

    /** Mọi version của đơn cho khách (chỉ chủ đơn), mới nhất trước. */
    List<QuotationResponse> getCustomerQuotations(Integer bookingId, Long currentUserId);

    /**
     * Khách chấp nhận: phải là version mới nhất, SENT, còn hạn. Báo giá → ACCEPTED, bản ACCEPTED cũ → SUPERSEDED,
     * ghi giá chốt vào đơn (recordAcceptedQuote); không đổi trạng thái đơn.
     */
    QuotationResponse acceptQuotation(Integer bookingId, Integer quotationId, Long currentUserId);

    /** Khách từ chối: version mới nhất, SENT. Báo giá → REJECTED, đơn giữ trạng thái chờ báo giá lại. */
    QuotationResponse rejectQuotation(Integer bookingId, Integer quotationId, RejectQuotationRequest request, Long currentUserId);
}
