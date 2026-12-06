package com.example.house_moving_service.modules.inventory.service;

import com.example.house_moving_service.common.dto.PageResponse;
import com.example.house_moving_service.modules.inventory.dto.request.ConfirmMaterialSlipReturnRequest;
import com.example.house_moving_service.modules.inventory.dto.request.CreateMaterialSlipRequest;
import com.example.house_moving_service.modules.inventory.dto.request.MaterialSlipFilterRequest;
import com.example.house_moving_service.modules.inventory.dto.request.MaterialSlipLinesRequest;
import com.example.house_moving_service.modules.inventory.dto.response.MaterialSlipResponse;
import com.example.house_moving_service.modules.inventory.dto.response.MaterialSlipSuggestionResponse;
import com.example.house_moving_service.modules.inventory.dto.response.MaterialSlipSummaryResponse;
import com.example.house_moving_service.modules.inventory.dto.response.PendingSlipBookingResponse;
import org.springframework.data.domain.Pageable;

/** Thao tác phiếu vật tư phía quản lý kho: lập, sửa, xuất thêm, tra cứu, kiểm nhận hàng trả. */
public interface MaterialSlipService {

    /**
     * Lập phiếu PREPARED cho đơn FULL_PACKAGE đã có báo giá ACCEPTED, đơn ở QUOTED_PENDING_SCHEDULE hoặc ASSIGNED,
     * chưa có phiếu. Mỗi dòng ghi issued và một giao dịch OUT gắn slip_id. Một món thiếu tồn thì không ghi gì.
     */
    MaterialSlipResponse create(Integer bookingId, CreateMaterialSlipRequest request, Long actorUserId);

    /** Gợi ý dòng phiếu từ báo giá ACCEPTED; không ghi gì. Chưa có báo giá → ERR_SLIP_BOOKING_NOT_ELIGIBLE. */
    MaterialSlipSuggestionResponse suggest(Integer bookingId);

    /** Đơn FULL_PACKAGE ở QUOTED_PENDING_SCHEDULE / ASSIGNED (đã cọc theo báo giá ACCEPTED) chưa có phiếu. */
    PageResponse<PendingSlipBookingResponse> findPendingBookings(Pageable pageable);

    /**
     * Thay toàn bộ dòng khi phiếu PREPARED: quantity là issued mới. Tăng thì OUT phần chênh, giảm thì RETURN phần
     * chênh, món bị bỏ thì RETURN toàn bộ và xóa dòng.
     */
    MaterialSlipResponse replaceLines(Integer slipId, MaterialSlipLinesRequest request, Long actorUserId);

    /**
     * Xuất thêm khi phiếu RECEIVED hoặc RETURN_PENDING: món đã có thì tăng issued của dòng cũ, món mới thì thêm dòng.
     * OUT ngay. Phiếu RETURN_PENDING có dòng mới (chưa có số trả) thì lúc kiểm nhận Admin phải gửi số đếm.
     */
    MaterialSlipResponse issueAdditional(Integer slipId, MaterialSlipLinesRequest request, Long actorUserId);

    PageResponse<MaterialSlipSummaryResponse> search(MaterialSlipFilterRequest filter, Pageable pageable);

    MaterialSlipResponse getById(Integer slipId);

    MaterialSlipResponse getByBooking(Integer bookingId);

    /**
     * Kiểm nhận RETURN_PENDING → RETURNED: ghi RETURN +returned cho dòng có returned &gt; 0, phát
     * MaterialSlipReturnedEvent. Dụng cụ hư / mất mà Admin đếm khác số Leader khai thì bắt buộc biên bản trong request.
     */
    MaterialSlipResponse confirmReturn(Integer slipId, ConfirmMaterialSlipReturnRequest request, Long actorUserId);
}
