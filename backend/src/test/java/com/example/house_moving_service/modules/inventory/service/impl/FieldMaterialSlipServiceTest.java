package com.example.house_moving_service.modules.inventory.service.impl;

import com.example.house_moving_service.common.exception.AppException;
import com.example.house_moving_service.common.exception.ErrorCode;
import com.example.house_moving_service.modules.booking.entity.Booking;
import com.example.house_moving_service.modules.identity.entity.User;
import com.example.house_moving_service.modules.identity.service.UserLookupService;
import com.example.house_moving_service.modules.inventory.dto.request.MaterialSlipReturnLineRequest;
import com.example.house_moving_service.modules.inventory.dto.request.ReturnMaterialSlipRequest;
import com.example.house_moving_service.modules.inventory.dto.response.MaterialSlipResponse;
import com.example.house_moving_service.modules.inventory.entity.InventoryItem;
import com.example.house_moving_service.modules.inventory.entity.MaterialSlip;
import com.example.house_moving_service.modules.inventory.entity.MaterialSlipLine;
import com.example.house_moving_service.modules.inventory.enums.InventoryItemKind;
import com.example.house_moving_service.modules.inventory.enums.MaterialSlipStatus;
import com.example.house_moving_service.modules.inventory.mapper.MaterialSlipMapper;
import com.example.house_moving_service.modules.inventory.repository.MaterialSlipRepository;
import com.example.house_moving_service.modules.inventory.service.MovingTripAccess;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.beans.factory.ObjectProvider;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class FieldMaterialSlipServiceTest {

    private static final Clock CLOCK = Clock.fixed(Instant.parse("2026-12-06T01:00:00Z"),
            ZoneId.of("Asia/Ho_Chi_Minh"));
    private static final LocalDateTime NOW = LocalDateTime.now(CLOCK);
    private static final long LEADER_ID = 21L;
    private static final long OTHER_STAFF_ID = 22L;
    private static final int BOOKING_ID = 11;
    private static final int SCHEDULE_ID = 31;
    private static final int SLIP_ID = 50;

    @Mock
    private MaterialSlipRepository slipRepository;
    @Mock
    private ObjectProvider<MovingTripAccess> accessProvider;
    @Mock
    private MovingTripAccess access;
    @Mock
    private UserLookupService userLookupService;

    private FieldMaterialSlipServiceImpl service;
    private MaterialSlip slip;

    @BeforeEach
    void setUp() {
        service = new FieldMaterialSlipServiceImpl(slipRepository, accessProvider, userLookupService,
                new MaterialSlipMapper(), CLOCK);
        lenient().when(accessProvider.getIfAvailable()).thenReturn(access);
        lenient().when(access.isLeader(BOOKING_ID, LEADER_ID)).thenReturn(true);
        lenient().when(userLookupService.getUserReference(any()))
                .thenAnswer(inv -> User.builder().id(inv.getArgument(0)).build());
        lenient().when(slipRepository.save(any(MaterialSlip.class))).thenAnswer(inv -> inv.getArgument(0));

        InventoryItem box = InventoryItem.builder().id(1).name("Thùng carton").kind(InventoryItemKind.CONSUMABLE)
                .stock(80).build();
        InventoryItem trolley = InventoryItem.builder().id(3).name("Xe đẩy").kind(InventoryItemKind.TOOL)
                .stock(3).build();
        slip = MaterialSlip.builder().id(SLIP_ID)
                .booking(Booking.builder().id(BOOKING_ID).bookingCode("BK-11")
                        .status(com.example.house_moving_service.modules.booking.enums.BookingStatus.ASSIGNED).build())
                .status(MaterialSlipStatus.PREPARED).createdAt(NOW.minusDays(1)).build();
        slip.getLines().add(MaterialSlipLine.builder().id(500).slip(slip).item(box).issued(20).build());
        slip.getLines().add(MaterialSlipLine.builder().id(501).slip(slip).item(trolley).issued(2).build());
        lenient().when(slipRepository.findByIdForUpdate(SLIP_ID)).thenReturn(Optional.of(slip));
        lenient().when(slipRepository.findWithBookingById(SLIP_ID)).thenReturn(Optional.of(slip));
    }

    private static ReturnMaterialSlipRequest returnRequest(int boxReturned, int trolleyReturned, String note) {
        return ReturnMaterialSlipRequest.builder()
                .lines(List.of(new MaterialSlipReturnLineRequest(500, boxReturned),
                        new MaterialSlipReturnLineRequest(501, trolleyReturned)))
                .note(note).build();
    }

    @Test
    @DisplayName("Nhận vật tư: PREPARED → RECEIVED, ghi người / giờ nhận, chuyển field_stage")
    void receive_success() {
        MaterialSlipResponse response = service.receive(SLIP_ID, LEADER_ID);

        assertThat(response.status()).isEqualTo(MaterialSlipStatus.RECEIVED);
        assertThat(response.receivedById()).isEqualTo(LEADER_ID);
        assertThat(response.receivedAt()).isEqualTo(NOW);
        verify(access).markMaterialsPicked(BOOKING_ID, LEADER_ID);
    }

    @Test
    @DisplayName("Không phải Leader của chuyến → ERR_SLIP_NOT_LEADER, phiếu không đổi")
    void receive_notLeader() {
        assertThatThrownBy(() -> service.receive(SLIP_ID, OTHER_STAFF_ID))
                .isInstanceOf(AppException.class)
                .extracting("errorCode").isEqualTo(ErrorCode.ERR_SLIP_NOT_LEADER);
        assertThat(slip.getStatus()).isEqualTo(MaterialSlipStatus.PREPARED);
        verify(access, never()).markMaterialsPicked(anyInt(), anyLong());
    }

    @Test
    @DisplayName("Chưa có cài đặt MovingTripAccess (chờ T-02 / T-03) → từ chối ERR_SLIP_NOT_LEADER")
    void receive_noTripAccessBean() {
        when(accessProvider.getIfAvailable()).thenReturn(null);

        assertThatThrownBy(() -> service.receive(SLIP_ID, LEADER_ID))
                .isInstanceOf(AppException.class)
                .extracting("errorCode").isEqualTo(ErrorCode.ERR_SLIP_NOT_LEADER);
        assertThat(slip.getStatus()).isEqualTo(MaterialSlipStatus.PREPARED);
    }

    @Test
    @DisplayName("Nhận khi phiếu không còn PREPARED (đã hủy) → ERR_SLIP_INVALID_STATUS")
    void receive_wrongStatus() {
        slip.setStatus(MaterialSlipStatus.CANCELLED);

        assertThatThrownBy(() -> service.receive(SLIP_ID, LEADER_ID))
                .isInstanceOf(AppException.class)
                .extracting("errorCode").isEqualTo(ErrorCode.ERR_SLIP_INVALID_STATUS);
    }

    @Test
    @DisplayName("Khai trả: RECEIVED → RETURN_PENDING, lưu returned từng dòng và biên bản")
    void declareReturn_success() {
        slip.setStatus(MaterialSlipStatus.RECEIVED);
        slip.setNote("[2026-12-05 07:00][LAP_PHIEU][user#7] giao trước 8h");

        MaterialSlipResponse response = service.declareReturn(SLIP_ID, returnRequest(5, 1, "1 xe gãy bánh"),
                LEADER_ID);

        assertThat(response.status()).isEqualTo(MaterialSlipStatus.RETURN_PENDING);
        // Nối thêm, giữ ghi chú Admin lúc lập phiếu
        assertThat(response.note()).isEqualTo("[2026-12-05 07:00][LAP_PHIEU][user#7] giao trước 8h\n"
                + "[2026-12-06 08:00][LEADER_TRA][user#21] 1 xe gãy bánh");
        // Vật tư: đã dùng 15; dụng cụ: mất 1
        assertThat(response.lines()).extracting("returned", "shortfall")
                .containsExactly(org.assertj.core.groups.Tuple.tuple(5, 15),
                        org.assertj.core.groups.Tuple.tuple(1, 1));
    }

    @Test
    @DisplayName("Bug cũ: trả thiếu dụng cụ không ghi biên bản, ghi chú lúc lập phiếu không được tính → lỗi")
    void declareReturn_toolLostWithoutReport() {
        slip.setStatus(MaterialSlipStatus.RECEIVED);
        slip.setNote("[2026-12-05 07:00][LAP_PHIEU][user#7] giao trước 8h");

        assertThatThrownBy(() -> service.declareReturn(SLIP_ID, returnRequest(5, 1, "  "), LEADER_ID))
                .isInstanceOf(AppException.class)
                .extracting("errorCode").isEqualTo(ErrorCode.ERR_SLIP_RETURN_MISMATCH);
        assertThat(slip.getStatus()).isEqualTo(MaterialSlipStatus.RECEIVED);
    }

    @Test
    @DisplayName("Vật tư dùng hết, dụng cụ trả đủ: không cần ghi chú")
    void declareReturn_consumableUsed_noNoteNeeded() {
        slip.setStatus(MaterialSlipStatus.RECEIVED);

        MaterialSlipResponse response = service.declareReturn(SLIP_ID, returnRequest(0, 2, null), LEADER_ID);

        assertThat(response.status()).isEqualTo(MaterialSlipStatus.RETURN_PENDING);
        assertThat(response.note()).isNull();
    }

    @Test
    @DisplayName("Khai trả returned > issued → ERR_SLIP_RETURN_MISMATCH, không dòng nào đổi")
    void declareReturn_overIssued() {
        slip.setStatus(MaterialSlipStatus.RECEIVED);

        assertThatThrownBy(() -> service.declareReturn(SLIP_ID, returnRequest(5, 3, null), LEADER_ID))
                .isInstanceOf(AppException.class)
                .extracting("errorCode").isEqualTo(ErrorCode.ERR_SLIP_RETURN_MISMATCH);
        assertThat(slip.getLines()).extracting(MaterialSlipLine::getReturned).containsOnlyNulls();
        assertThat(slip.getStatus()).isEqualTo(MaterialSlipStatus.RECEIVED);
    }

    @Test
    @DisplayName("Khai trả thiếu dòng → ERR_SLIP_RETURN_MISMATCH")
    void declareReturn_missingLine() {
        slip.setStatus(MaterialSlipStatus.RECEIVED);
        ReturnMaterialSlipRequest request = ReturnMaterialSlipRequest.builder()
                .lines(List.of(new MaterialSlipReturnLineRequest(500, 5))).build();

        assertThatThrownBy(() -> service.declareReturn(SLIP_ID, request, LEADER_ID))
                .isInstanceOf(AppException.class)
                .extracting("errorCode").isEqualTo(ErrorCode.ERR_SLIP_RETURN_MISMATCH);
    }

    @Test
    @DisplayName("Khai trả khi chưa nhận hàng → ERR_SLIP_INVALID_STATUS")
    void declareReturn_wrongStatus() {
        assertThatThrownBy(() -> service.declareReturn(SLIP_ID, returnRequest(5, 2, null), LEADER_ID))
                .isInstanceOf(AppException.class)
                .extracting("errorCode").isEqualTo(ErrorCode.ERR_SLIP_INVALID_STATUS);
    }

    @Test
    @DisplayName("Xem phiếu theo chuyến: Leader xem được; người khác bị chặn; chuyến không có → 8001")
    void getBySchedule() {
        when(access.findBookingIdOfSchedule(SCHEDULE_ID)).thenReturn(Optional.of(BOOKING_ID));
        when(slipRepository.findWithBookingByBookingId(BOOKING_ID)).thenReturn(Optional.of(slip));

        assertThat(service.getBySchedule(SCHEDULE_ID, LEADER_ID).id()).isEqualTo(SLIP_ID);

        assertThatThrownBy(() -> service.getBySchedule(SCHEDULE_ID, OTHER_STAFF_ID))
                .isInstanceOf(AppException.class)
                .extracting("errorCode").isEqualTo(ErrorCode.ERR_SLIP_NOT_LEADER);

        when(access.findBookingIdOfSchedule(99)).thenReturn(Optional.empty());
        assertThatThrownBy(() -> service.getBySchedule(99, LEADER_ID))
                .isInstanceOf(AppException.class)
                .extracting("errorCode").isEqualTo(ErrorCode.ERR_MOVING_SCHEDULE_NOT_FOUND);
    }
}
