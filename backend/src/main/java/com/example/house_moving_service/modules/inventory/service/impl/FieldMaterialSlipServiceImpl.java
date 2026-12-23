package com.example.house_moving_service.modules.inventory.service.impl;

import com.example.house_moving_service.modules.booking.enums.BookingStatus;
import com.example.house_moving_service.common.exception.AppException;
import com.example.house_moving_service.common.exception.ErrorCode;
import com.example.house_moving_service.modules.identity.service.UserLookupService;
import com.example.house_moving_service.modules.inventory.dto.request.ReturnMaterialSlipRequest;
import com.example.house_moving_service.modules.inventory.dto.response.MaterialSlipResponse;
import com.example.house_moving_service.modules.inventory.entity.MaterialSlip;
import com.example.house_moving_service.modules.inventory.enums.MaterialSlipStatus;
import com.example.house_moving_service.modules.inventory.mapper.MaterialSlipMapper;
import com.example.house_moving_service.modules.inventory.repository.MaterialSlipRepository;
import com.example.house_moving_service.modules.inventory.service.FieldMaterialSlipService;
import com.example.house_moving_service.modules.inventory.service.MovingTripAccess;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.LocalDateTime;

/**
 * Phiếu vật tư phía Leader chuyến. Không ghi sổ kho: tồn đã trừ lúc lập phiếu, hàng trả chỉ nhập lại khi Admin kiểm
 * nhận. Khóa phiếu (FOR UPDATE) xong mới kiểm Leader và trạng thái.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class FieldMaterialSlipServiceImpl implements FieldMaterialSlipService {

    private final MaterialSlipRepository slipRepository;
    private final ObjectProvider<MovingTripAccess> movingTripAccess;
    private final UserLookupService userLookupService;
    private final MaterialSlipMapper slipMapper;
    private final Clock clock;

    @Override
    @Transactional(readOnly = true)
    public MaterialSlipResponse getBySchedule(Integer scheduleId, Long userId) {
        MovingTripAccess access = requireTripAccess();
        Integer bookingId = access.findBookingIdOfSchedule(scheduleId)
                .orElseThrow(() -> new AppException(ErrorCode.ERR_MOVING_SCHEDULE_NOT_FOUND, scheduleId));
        requireLeader(access, bookingId, userId);
        return slipMapper.toResponse(slipRepository.findWithBookingByBookingId(bookingId)
                .orElseThrow(() -> new AppException(ErrorCode.ERR_SLIP_NOT_FOUND, "chuyến " + scheduleId)));
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public MaterialSlipResponse receive(Integer slipId, Long userId) {
        MovingTripAccess access = requireTripAccess();
        slipRepository.findBookingIdById(slipId).ifPresent(access::lockTrip);
        MaterialSlip slip = lockSlip(slipId);
        Integer bookingId = slip.getBooking().getId();
        requireLeader(access, bookingId, userId);
        MaterialSlipChecks.requireStatus(slip, MaterialSlipStatus.PREPARED);
        // Nhận xong thì chuyến khóa phần xếp xe và người, nên đội phải đủ trước (đơn ASSIGNED)
        if (slip.getBooking().getStatus() != BookingStatus.ASSIGNED) {
            throw new AppException(ErrorCode.ERR_SLIP_INVALID_STATUS,
                    "đơn chưa xếp đủ xe và đội, chờ Điều phối xếp xong rồi nhận vật tư");
        }

        slip.setStatus(MaterialSlipStatus.RECEIVED);
        slip.setReceivedBy(userLookupService.getUserReference(userId));
        slip.setReceivedAt(LocalDateTime.now(clock));
        slipRepository.save(slip);
        // Cùng transaction: chuyển chuyến lỗi thì phiếu cũng không đổi
        access.markMaterialsPicked(bookingId, userId);

        log.info("Material slip id: {} of booking id: {} PREPARED -> RECEIVED by leader {}",
                slipId, bookingId, userId);
        // Câu UPDATE chuyến xóa persistence context nên slip đã bị tách: đọc lại để tải được các dòng (lazy)
        return slipMapper.toResponse(slipRepository.findWithBookingById(slipId)
                .orElseThrow(() -> new AppException(ErrorCode.ERR_SLIP_NOT_FOUND, slipId)));
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public MaterialSlipResponse declareReturn(Integer slipId, ReturnMaterialSlipRequest request, Long userId) {
        MaterialSlip slip = lockSlip(slipId);
        requireLeader(requireTripAccess(), slip.getBooking().getId(), userId);
        MaterialSlipChecks.requireStatus(slip, MaterialSlipStatus.RECEIVED);

        MaterialSlipChecks.applyReturned(slip, request.getLines());
        // Dụng cụ hư / mất thì biên bản phải nằm trong chính lần khai này, không tính ghi chú lúc lập phiếu
        String reportNote = InventoryRequestChecks.trimToNull(request.getNote());
        MaterialSlipChecks.requireLossReport(
                slip.getLines().stream().anyMatch(MaterialSlipChecks::isToolLost), reportNote);
        // Nối thêm, giữ ghi chú của Admin lúc lập phiếu
        MaterialSlipChecks.appendNote(slip, MaterialSlipChecks.TAG_LEADER_RETURN, userId, reportNote,
                LocalDateTime.now(clock));
        slip.setStatus(MaterialSlipStatus.RETURN_PENDING);
        MaterialSlip saved = slipRepository.save(slip);

        log.info("Material slip id: {} of booking id: {} RECEIVED -> RETURN_PENDING by leader {}",
                slip.getId(), slip.getBooking().getId(), userId);
        return slipMapper.toResponse(saved);
    }

    private MaterialSlip lockSlip(Integer slipId) {
        return slipRepository.findByIdForUpdate(slipId)
                .orElseThrow(() -> new AppException(ErrorCode.ERR_SLIP_NOT_FOUND, slipId));
    }

    // Chưa có cài đặt (scheduling chưa làm T-02 / T-03) thì từ chối, không đoán ai là Leader
    private MovingTripAccess requireTripAccess() {
        MovingTripAccess access = movingTripAccess.getIfAvailable();
        if (access == null) {
            log.warn("No MovingTripAccess bean (waiting for scheduling T-02/T-03), leader action rejected");
            throw new AppException(ErrorCode.ERR_SLIP_NOT_LEADER);
        }
        return access;
    }

    private static void requireLeader(MovingTripAccess access, Integer bookingId, Long userId) {
        if (userId == null || !access.isLeader(bookingId, userId)) {
            throw new AppException(ErrorCode.ERR_SLIP_NOT_LEADER);
        }
    }
}
