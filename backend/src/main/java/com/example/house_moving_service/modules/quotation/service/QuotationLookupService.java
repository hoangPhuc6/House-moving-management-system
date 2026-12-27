package com.example.house_moving_service.modules.quotation.service;

import com.example.house_moving_service.modules.quotation.dto.response.EffectiveQuotation;
import com.example.house_moving_service.modules.quotation.dto.response.HeldOrder;
import com.example.house_moving_service.modules.quotation.dto.response.RevisionSummary;
import com.example.house_moving_service.modules.quotation.dto.response.TripNeeds;

import java.util.List;
import java.util.Optional;

/**
 * Đọc báo giá cho module khác: giữ xe, người (M6), xuất vật tư (M8), cọc và tiền cuối (M9), khiếu nại (M11).
 */
public interface QuotationLookupService {

    /** Báo giá đang có hiệu lực = bản ACCEPTED mới nhất của đơn, kèm các dòng theo thứ tự; chưa có → empty. */
    Optional<EffectiveQuotation> findEffective(Integer bookingId);

    /**
     * Đơn còn bản phát sinh chờ khách (SENT, lập sau cọc nên valid_until = null) không. Vận chuyển chặn bắt đầu chuyến
     * khi true.
     */
    boolean hasPendingRevision(Integer bookingId);

    /**
     * ID bản phát sinh / quyết toán đang chờ khách (SENT, valid_until = null); không có → empty. Khách xác nhận quyết
     * toán thì chấp nhận luôn bản này.
     */
    Optional<Integer> findPendingRevisionId(Integer bookingId);

    /**
     * Version mới nhất của đơn đang REJECTED không. Quyết toán: khách đã từ chối số tiền, chưa xác nhận được tới khi
     * Leader gửi lại (version mới, hoặc gửi lại không đổi tiền thì bản bị từ chối → SUPERSEDED).
     */
    boolean isLatestRejected(Integer bookingId);

    /** Các bản lập sau cọc (valid_until = null: phát sinh, quyết toán), mới nhất trước. */
    List<RevisionSummary> findRevisions(Integer bookingId);

    /** Xe, người, số giờ đơn cần: theo báo giá đã chấp nhận, chưa có thì theo bản đang chờ khách; chưa báo giá → empty. */
    Optional<TripNeeds> findTripNeeds(Integer bookingId);

    /** Mọi đơn đã cọc đang chờ xếp đội (QUOTED_PENDING_SCHEDULE), kèm xe và người theo báo giá đã chấp nhận. */
    List<HeldOrder> findHeldOrders();
}
