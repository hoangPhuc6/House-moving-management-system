package com.example.house_moving_service.modules.inventory.service.impl;

import com.example.house_moving_service.common.exception.AppException;
import com.example.house_moving_service.common.exception.ErrorCode;
import com.example.house_moving_service.modules.booking.dto.response.BookingSnapshot;
import com.example.house_moving_service.modules.booking.entity.Booking;
import com.example.house_moving_service.modules.booking.enums.BookingStatus;
import com.example.house_moving_service.modules.booking.enums.ServiceMode;
import com.example.house_moving_service.modules.booking.service.BookingWorkflowService;
import com.example.house_moving_service.modules.catalog.entity.Service;
import com.example.house_moving_service.modules.identity.entity.User;
import com.example.house_moving_service.modules.identity.service.UserLookupService;
import com.example.house_moving_service.modules.inventory.dto.request.ConfirmMaterialSlipReturnRequest;
import com.example.house_moving_service.modules.inventory.dto.request.CreateMaterialSlipRequest;
import com.example.house_moving_service.modules.inventory.dto.request.MaterialSlipLineRequest;
import com.example.house_moving_service.modules.inventory.dto.request.MaterialSlipReturnLineRequest;
import com.example.house_moving_service.modules.inventory.dto.response.MaterialSlipResponse;
import com.example.house_moving_service.modules.inventory.entity.InventoryItem;
import com.example.house_moving_service.modules.inventory.entity.MaterialSlip;
import com.example.house_moving_service.modules.inventory.entity.MaterialSlipLine;
import com.example.house_moving_service.modules.inventory.enums.InventoryItemKind;
import com.example.house_moving_service.modules.inventory.enums.InventoryTxnType;
import com.example.house_moving_service.modules.inventory.enums.MaterialSlipStatus;
import com.example.house_moving_service.modules.inventory.event.MaterialSlipReturnedEvent;
import com.example.house_moving_service.modules.inventory.mapper.MaterialSlipMapper;
import com.example.house_moving_service.modules.inventory.repository.InventoryItemRepository;
import com.example.house_moving_service.modules.inventory.repository.MaterialSlipRepository;
import com.example.house_moving_service.modules.pricing.enums.QuoteItemCategory;
import com.example.house_moving_service.modules.quotation.dto.response.EffectiveQuotation;
import com.example.house_moving_service.modules.quotation.service.QuotationLookupService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InOrder;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.context.ApplicationEventPublisher;

import java.math.BigDecimal;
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
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class MaterialSlipServiceTest {

    private static final ZoneId ZONE = ZoneId.of("Asia/Ho_Chi_Minh");
    private static final Clock CLOCK = Clock.fixed(Instant.parse("2026-12-06T01:00:00Z"), ZONE);
    private static final LocalDateTime NOW = LocalDateTime.now(CLOCK);
    private static final long ACTOR_ID = 7L;
    private static final int BOOKING_ID = 11;
    private static final int SLIP_ID = 50;

    @Mock
    private MaterialSlipRepository slipRepository;
    @Mock
    private InventoryItemRepository itemRepository;
    @Mock
    private InventoryLedger ledger;
    @Mock
    private BookingWorkflowService bookingWorkflowService;
    @Mock
    private QuotationLookupService quotationLookupService;
    @Mock
    private UserLookupService userLookupService;
    @Mock
    private ApplicationEventPublisher eventPublisher;

    private MaterialSlipServiceImpl service;

    // Hàng kho: 1 thùng carton (vật tư, dịch vụ 101), 2 băng keo (vật tư, dịch vụ 102), 3 xe đẩy (dụng cụ)
    private InventoryItem box;
    private InventoryItem tape;
    private InventoryItem trolley;

    @BeforeEach
    void setUp() {
        service = new MaterialSlipServiceImpl(slipRepository, itemRepository, ledger, bookingWorkflowService,
                quotationLookupService, userLookupService, new MaterialSlipMapper(), eventPublisher, CLOCK);
        box = item(1, "Thùng carton", InventoryItemKind.CONSUMABLE, 101, 100);
        tape = item(2, "Băng keo", InventoryItemKind.CONSUMABLE, 102, 50);
        trolley = item(3, "Xe đẩy", InventoryItemKind.TOOL, null, 5);
        lenient().when(userLookupService.getUserReference(any()))
                .thenAnswer(inv -> User.builder().id(inv.getArgument(0)).build());
    }

    private static InventoryItem item(int id, String name, InventoryItemKind kind, Integer serviceId, int stock) {
        return InventoryItem.builder().id(id).name(name).unit("cái").kind(kind)
                .service(serviceId != null ? Service.builder().id(serviceId).build() : null)
                .stock(stock).minStock(0).isActive(true).build();
    }

    private Booking booking(ServiceMode mode) {
        return Booking.builder().id(BOOKING_ID).bookingCode("BK-11").serviceMode(mode).build();
    }

    private void givenBooking(ServiceMode mode, BookingStatus status) {
        when(bookingWorkflowService.lockForUpdate(BOOKING_ID))
                .thenReturn(BookingSnapshot.builder().id(BOOKING_ID).status(status).build());
        when(bookingWorkflowService.getReference(BOOKING_ID)).thenReturn(booking(mode));
    }

    private static EffectiveQuotation.Line materialLine(Integer serviceId, String name, String qty) {
        return EffectiveQuotation.Line.builder().category(QuoteItemCategory.MATERIAL).serviceId(serviceId)
                .itemName(name).quantity(new BigDecimal(qty)).build();
    }

    private void givenQuotation(EffectiveQuotation.Line... lines) {
        when(quotationLookupService.findEffective(BOOKING_ID)).thenReturn(Optional.of(
                EffectiveQuotation.builder().id(90).bookingId(BOOKING_ID).lines(List.of(lines)).build()));
    }

    private void givenItemsLockable(InventoryItem... items) {
        for (InventoryItem it : items) {
            lenient().when(ledger.lockItem(it.getId())).thenReturn(it);
        }
    }

    private void givenSlipSavedWithId() {
        when(slipRepository.save(any(MaterialSlip.class))).thenAnswer(inv -> {
            MaterialSlip s = inv.getArgument(0);
            if (s.getId() == null) {
                s.setId(SLIP_ID);
            }
            return s;
        });
    }

    private List<InventoryLedger.Entry> postedEntries(int count) {
        ArgumentCaptor<InventoryLedger.Entry> captor = ArgumentCaptor.forClass(InventoryLedger.Entry.class);
        verify(ledger, times(count)).post(captor.capture());
        return captor.getAllValues();
    }

    @Nested
    @DisplayName("Lập phiếu")
    class Create {

        @Test
        @DisplayName("Từ báo giá: khớp hàng kho theo service_id, cộng dồn, làm tròn lên; OUT gắn phiếu; PREPARED")
        void fromQuotation_success() {
            givenBooking(ServiceMode.FULL_PACKAGE, BookingStatus.QUOTED_PENDING_SCHEDULE);
            givenQuotation(
                    materialLine(102, "Băng keo", "2.5"),
                    materialLine(101, "Thùng carton", "10"),
                    materialLine(101, "Thùng carton", "5"),
                    EffectiveQuotation.Line.builder().category(QuoteItemCategory.LABOR)
                            .quantity(BigDecimal.ONE).build());
            when(itemRepository.findAllByServiceIdIn(any())).thenReturn(List.of(box, tape));
            givenItemsLockable(box, tape);
            givenSlipSavedWithId();

            MaterialSlipResponse response = service.create(BOOKING_ID, null, ACTOR_ID);

            assertThat(response.id()).isEqualTo(SLIP_ID);
            assertThat(response.status()).isEqualTo(MaterialSlipStatus.PREPARED);
            assertThat(response.createdById()).isEqualTo(ACTOR_ID);
            assertThat(response.createdAt()).isEqualTo(NOW);
            assertThat(response.lines()).extracting("inventoryItemId", "issued")
                    .containsExactly(org.assertj.core.groups.Tuple.tuple(1, 15),
                            org.assertj.core.groups.Tuple.tuple(2, 3));

            // Khóa đơn → khóa hàng theo id tăng dần → lưu phiếu → ghi sổ
            InOrder order = inOrder(bookingWorkflowService, ledger, slipRepository);
            order.verify(bookingWorkflowService).lockForUpdate(BOOKING_ID);
            order.verify(ledger).lockItem(1);
            order.verify(ledger).lockItem(2);
            order.verify(slipRepository).save(any(MaterialSlip.class));
            order.verify(ledger, times(2)).post(any());

            List<InventoryLedger.Entry> entries = postedEntries(2);
            assertThat(entries).allSatisfy(e -> {
                assertThat(e.type()).isEqualTo(InventoryTxnType.OUT);
                assertThat(e.slipId()).isEqualTo(SLIP_ID);
                assertThat(e.bookingId()).isEqualTo(BOOKING_ID);
                assertThat(e.actorUserId()).isEqualTo(ACTOR_ID);
            });
            assertThat(entries).extracting(InventoryLedger.Entry::itemId, InventoryLedger.Entry::delta)
                    .containsExactly(org.assertj.core.groups.Tuple.tuple(1, -15),
                            org.assertj.core.groups.Tuple.tuple(2, -3));
        }

        @Test
        @DisplayName("Gửi lines: dùng đúng các dòng gửi lên (kèm dụng cụ), không đọc hàng kho theo báo giá")
        void fromRequest_success() {
            givenBooking(ServiceMode.FULL_PACKAGE, BookingStatus.ASSIGNED);
            givenQuotation(materialLine(101, "Thùng carton", "10"));
            givenItemsLockable(box, trolley);
            givenSlipSavedWithId();
            CreateMaterialSlipRequest request = CreateMaterialSlipRequest.builder()
                    .lines(List.of(new MaterialSlipLineRequest(3, 2), new MaterialSlipLineRequest(1, 12)))
                    .note("Thêm 2 xe đẩy").build();

            MaterialSlipResponse response = service.create(BOOKING_ID, request, ACTOR_ID);

            assertThat(response.note()).isEqualTo("[2026-12-06 08:00][LAP_PHIEU][user#7] Thêm 2 xe đẩy");
            assertThat(response.lines()).extracting("inventoryItemId").containsExactly(1, 3);
            verify(itemRepository, never()).findAllByServiceIdIn(any());
            assertThat(postedEntries(2)).extracting(InventoryLedger.Entry::delta).containsExactly(-12, -2);
        }

        @Test
        @DisplayName("Đơn TRUCK_ONLY → ERR_SLIP_BOOKING_NOT_ELIGIBLE")
        void truckOnly_rejected() {
            givenBooking(ServiceMode.TRUCK_ONLY, BookingStatus.ASSIGNED);

            assertThatThrownBy(() -> service.create(BOOKING_ID, null, ACTOR_ID))
                    .isInstanceOf(AppException.class)
                    .extracting("errorCode").isEqualTo(ErrorCode.ERR_SLIP_BOOKING_NOT_ELIGIBLE);
            verify(slipRepository, never()).save(any());
            verify(ledger, never()).post(any());
        }

        @Test
        @DisplayName("Đơn sai trạng thái (chưa cọc) → ERR_SLIP_BOOKING_NOT_ELIGIBLE")
        void wrongBookingStatus_rejected() {
            givenBooking(ServiceMode.FULL_PACKAGE, BookingStatus.SURVEYED_PENDING_CONFIRM);

            assertThatThrownBy(() -> service.create(BOOKING_ID, null, ACTOR_ID))
                    .isInstanceOf(AppException.class)
                    .extracting("errorCode").isEqualTo(ErrorCode.ERR_SLIP_BOOKING_NOT_ELIGIBLE);
        }

        @Test
        @DisplayName("Chưa có báo giá ACCEPTED → ERR_SLIP_BOOKING_NOT_ELIGIBLE")
        void noAcceptedQuotation_rejected() {
            givenBooking(ServiceMode.FULL_PACKAGE, BookingStatus.QUOTED_PENDING_SCHEDULE);
            when(quotationLookupService.findEffective(BOOKING_ID)).thenReturn(Optional.empty());

            assertThatThrownBy(() -> service.create(BOOKING_ID, null, ACTOR_ID))
                    .isInstanceOf(AppException.class)
                    .extracting("errorCode").isEqualTo(ErrorCode.ERR_SLIP_BOOKING_NOT_ELIGIBLE);
            verify(ledger, never()).post(any());
        }

        @Test
        @DisplayName("Đơn đã có phiếu → ERR_SLIP_ALREADY_EXISTS")
        void alreadyExists_rejected() {
            givenBooking(ServiceMode.FULL_PACKAGE, BookingStatus.QUOTED_PENDING_SCHEDULE);
            givenQuotation(materialLine(101, "Thùng carton", "10"));
            when(slipRepository.existsByBookingId(BOOKING_ID)).thenReturn(true);

            assertThatThrownBy(() -> service.create(BOOKING_ID, null, ACTOR_ID))
                    .isInstanceOf(AppException.class)
                    .extracting("errorCode").isEqualTo(ErrorCode.ERR_SLIP_ALREADY_EXISTS);
            verify(ledger, never()).post(any());
        }

        @Test
        @DisplayName("Thiếu tồn một món → ERR_INVENTORY_INSUFFICIENT, không lưu phiếu, không ghi sổ món nào")
        void insufficientStock_nothingWritten() {
            givenBooking(ServiceMode.FULL_PACKAGE, BookingStatus.QUOTED_PENDING_SCHEDULE);
            givenQuotation(materialLine(101, "Thùng carton", "10"), materialLine(102, "Băng keo", "999"));
            when(itemRepository.findAllByServiceIdIn(any())).thenReturn(List.of(box, tape));
            givenItemsLockable(box, tape);
            lenient().doThrow(new AppException(ErrorCode.ERR_INVENTORY_INSUFFICIENT, "Băng keo"))
                    .when(ledger).requireAvailable(tape, 999);

            assertThatThrownBy(() -> service.create(BOOKING_ID, null, ACTOR_ID))
                    .isInstanceOf(AppException.class)
                    .extracting("errorCode").isEqualTo(ErrorCode.ERR_INVENTORY_INSUFFICIENT);
            verify(slipRepository, never()).save(any());
            verify(ledger, never()).post(any());
        }

        @Test
        @DisplayName("Vật tư trên báo giá chưa gắn hàng kho → ERR_SLIP_BOOKING_NOT_ELIGIBLE")
        void quotationMaterialWithoutStockItem_rejected() {
            givenBooking(ServiceMode.FULL_PACKAGE, BookingStatus.QUOTED_PENDING_SCHEDULE);
            givenQuotation(materialLine(999, "Màng PE", "3"));
            when(itemRepository.findAllByServiceIdIn(any())).thenReturn(List.of());

            assertThatThrownBy(() -> service.create(BOOKING_ID, null, ACTOR_ID))
                    .isInstanceOf(AppException.class)
                    .extracting("errorCode").isEqualTo(ErrorCode.ERR_SLIP_BOOKING_NOT_ELIGIBLE);
        }

        @Test
        @DisplayName("Trùng inventoryItemId hoặc số lượng ≤ 0 trong lines → lỗi, không ghi")
        void invalidRequestLines_rejected() {
            givenBooking(ServiceMode.FULL_PACKAGE, BookingStatus.QUOTED_PENDING_SCHEDULE);
            givenQuotation();
            CreateMaterialSlipRequest duplicated = CreateMaterialSlipRequest.builder()
                    .lines(List.of(new MaterialSlipLineRequest(1, 2), new MaterialSlipLineRequest(1, 3))).build();

            assertThatThrownBy(() -> service.create(BOOKING_ID, duplicated, ACTOR_ID))
                    .isInstanceOf(AppException.class)
                    .extracting("errorCode").isEqualTo(ErrorCode.ERR_INVALID_INPUT);

            CreateMaterialSlipRequest zero = CreateMaterialSlipRequest.builder()
                    .lines(List.of(new MaterialSlipLineRequest(1, 0))).build();
            assertThatThrownBy(() -> service.create(BOOKING_ID, zero, ACTOR_ID))
                    .isInstanceOf(AppException.class)
                    .extracting("errorCode").isEqualTo(ErrorCode.ERR_INVENTORY_INVALID_QUANTITY);
            verify(ledger, never()).post(any());
        }
    }

    @Nested
    @DisplayName("Kiểm nhận")
    class ConfirmReturn {

        private MaterialSlip slip(MaterialSlipStatus status, Integer boxReturned, Integer trolleyReturned) {
            MaterialSlip slip = MaterialSlip.builder().id(SLIP_ID).booking(booking(ServiceMode.FULL_PACKAGE))
                    .status(status).createdAt(NOW.minusDays(1)).build();
            // Dòng dụng cụ đứng trước để kiểm thứ tự ghi sổ theo id hàng
            slip.getLines().add(MaterialSlipLine.builder().id(501).slip(slip).item(trolley)
                    .issued(2).returned(trolleyReturned).build());
            slip.getLines().add(MaterialSlipLine.builder().id(500).slip(slip).item(box)
                    .issued(20).returned(boxReturned).build());
            when(slipRepository.findByIdForUpdate(SLIP_ID)).thenReturn(Optional.of(slip));
            return slip;
        }

        @Test
        @DisplayName("RETURN theo số trả (bỏ dòng trả 0), id hàng tăng dần, RETURNED, phát sự kiện")
        void success() {
            slip(MaterialSlipStatus.RETURN_PENDING, 0, 2);
            when(slipRepository.save(any(MaterialSlip.class))).thenAnswer(inv -> inv.getArgument(0));

            MaterialSlipResponse response = service.confirmReturn(SLIP_ID, null, ACTOR_ID);

            assertThat(response.status()).isEqualTo(MaterialSlipStatus.RETURNED);
            assertThat(response.returnedById()).isEqualTo(ACTOR_ID);
            assertThat(response.returnedAt()).isEqualTo(NOW);
            List<InventoryLedger.Entry> entries = postedEntries(1);
            assertThat(entries.get(0).itemId()).isEqualTo(3);
            assertThat(entries.get(0).type()).isEqualTo(InventoryTxnType.RETURN);
            assertThat(entries.get(0).delta()).isEqualTo(2);
            assertThat(entries.get(0).slipId()).isEqualTo(SLIP_ID);
            assertThat(entries.get(0).bookingId()).isEqualTo(BOOKING_ID);
            verify(eventPublisher).publishEvent(new MaterialSlipReturnedEvent(BOOKING_ID, SLIP_ID, ACTOR_ID));
        }

        @Test
        @DisplayName("Admin đếm lại: ghi đè số Leader khai, ghi sổ theo số mới")
        void adminRecount_overridesDeclared() {
            MaterialSlip slip = slip(MaterialSlipStatus.RETURN_PENDING, 5, 2);
            when(slipRepository.save(any(MaterialSlip.class))).thenAnswer(inv -> inv.getArgument(0));
            ConfirmMaterialSlipReturnRequest request = ConfirmMaterialSlipReturnRequest.builder()
                    .lines(List.of(new MaterialSlipReturnLineRequest(500, 4),
                            new MaterialSlipReturnLineRequest(501, 2)))
                    .build();

            service.confirmReturn(SLIP_ID, request, ACTOR_ID);

            assertThat(postedEntries(2)).extracting(InventoryLedger.Entry::itemId, InventoryLedger.Entry::delta)
                    .containsExactly(org.assertj.core.groups.Tuple.tuple(1, 4),
                            org.assertj.core.groups.Tuple.tuple(3, 2));
            assertThat(slip.getLines()).extracting(MaterialSlipLine::getReturned).containsExactly(2, 4);
        }

        @Test
        @DisplayName("Dụng cụ thiếu đúng như Leader khai (Leader đã ghi biên bản): kiểm nhận không cần note")
        void toolLossDeclaredByLeader_noNoteNeeded() {
            MaterialSlip slip = slip(MaterialSlipStatus.RETURN_PENDING, 0, 1);
            slip.setNote("[2026-12-05 09:00][LEADER_TRA][user#21] 1 xe gãy bánh");
            when(slipRepository.save(any(MaterialSlip.class))).thenAnswer(inv -> inv.getArgument(0));

            MaterialSlipResponse response = service.confirmReturn(SLIP_ID, null, ACTOR_ID);

            assertThat(response.status()).isEqualTo(MaterialSlipStatus.RETURNED);
            assertThat(response.note()).isEqualTo("[2026-12-05 09:00][LEADER_TRA][user#21] 1 xe gãy bánh");
            assertThat(response.lines()).filteredOn(l -> l.inventoryItemId() == 3)
                    .extracting("shortfall").containsExactly(1);
        }

        @Test
        @DisplayName("Bug cũ: Admin đếm ra thiếu dụng cụ, ghi chú lúc lập phiếu không được tính là biên bản")
        void toolLossFoundByAdmin_createNoteIsNotAReport() {
            MaterialSlip slip = slip(MaterialSlipStatus.RETURN_PENDING, 0, 2);
            slip.setNote("[2026-12-01 08:00][LAP_PHIEU][user#7] giao trước 8h");
            ConfirmMaterialSlipReturnRequest recount = ConfirmMaterialSlipReturnRequest.builder()
                    .lines(List.of(new MaterialSlipReturnLineRequest(500, 0),
                            new MaterialSlipReturnLineRequest(501, 1)))
                    .build();

            assertThatThrownBy(() -> service.confirmReturn(SLIP_ID, recount, ACTOR_ID))
                    .isInstanceOf(AppException.class)
                    .extracting("errorCode").isEqualTo(ErrorCode.ERR_SLIP_RETURN_MISMATCH);
            verify(ledger, never()).post(any());
        }

        @Test
        @DisplayName("Admin đếm ra thiếu dụng cụ và có biên bản: qua, biên bản nối sau ghi chú cũ")
        void toolLossFoundByAdmin_withReport() {
            MaterialSlip slip = slip(MaterialSlipStatus.RETURN_PENDING, 0, 2);
            slip.setNote("[2026-12-01 08:00][LAP_PHIEU][user#7] giao trước 8h");
            when(slipRepository.save(any(MaterialSlip.class))).thenAnswer(inv -> inv.getArgument(0));
            ConfirmMaterialSlipReturnRequest recount = ConfirmMaterialSlipReturnRequest.builder()
                    .lines(List.of(new MaterialSlipReturnLineRequest(500, 0),
                            new MaterialSlipReturnLineRequest(501, 1)))
                    .note("Kiểm lại thấy 1 xe đẩy gãy trục")
                    .build();

            MaterialSlipResponse response = service.confirmReturn(SLIP_ID, recount, ACTOR_ID);

            assertThat(response.note()).isEqualTo("[2026-12-01 08:00][LAP_PHIEU][user#7] giao trước 8h\n"
                    + "[2026-12-06 08:00][KIEM_NHAN][user#7] Kiểm lại thấy 1 xe đẩy gãy trục");
            assertThat(postedEntries(1).get(0).delta()).isEqualTo(1);
        }

        @Test
        @DisplayName("Dòng chưa có số trả (xuất thêm lúc RETURN_PENDING) mà Admin không gửi số đếm → lỗi")
        void undeclaredLine_rejected() {
            slip(MaterialSlipStatus.RETURN_PENDING, null, 2);

            assertThatThrownBy(() -> service.confirmReturn(SLIP_ID, null, ACTOR_ID))
                    .isInstanceOf(AppException.class)
                    .extracting("errorCode").isEqualTo(ErrorCode.ERR_SLIP_RETURN_MISMATCH);
        }

        @Test
        @DisplayName("Số đếm lại > issued hoặc thiếu dòng → ERR_SLIP_RETURN_MISMATCH, không ghi")
        void invalidRecount_rejected() {
            slip(MaterialSlipStatus.RETURN_PENDING, 0, 2);

            ConfirmMaterialSlipReturnRequest over = ConfirmMaterialSlipReturnRequest.builder()
                    .lines(List.of(new MaterialSlipReturnLineRequest(500, 21),
                            new MaterialSlipReturnLineRequest(501, 2))).build();
            assertThatThrownBy(() -> service.confirmReturn(SLIP_ID, over, ACTOR_ID))
                    .isInstanceOf(AppException.class)
                    .extracting("errorCode").isEqualTo(ErrorCode.ERR_SLIP_RETURN_MISMATCH);

            ConfirmMaterialSlipReturnRequest missing = ConfirmMaterialSlipReturnRequest.builder()
                    .lines(List.of(new MaterialSlipReturnLineRequest(500, 3))).build();
            assertThatThrownBy(() -> service.confirmReturn(SLIP_ID, missing, ACTOR_ID))
                    .isInstanceOf(AppException.class)
                    .extracting("errorCode").isEqualTo(ErrorCode.ERR_SLIP_RETURN_MISMATCH);
            verify(ledger, never()).post(any());
        }

        @Test
        @DisplayName("Phiếu chưa RETURN_PENDING → ERR_SLIP_INVALID_STATUS")
        void wrongStatus_rejected() {
            slip(MaterialSlipStatus.RECEIVED, null, null);

            assertThatThrownBy(() -> service.confirmReturn(SLIP_ID, null, ACTOR_ID))
                    .isInstanceOf(AppException.class)
                    .extracting("errorCode").isEqualTo(ErrorCode.ERR_SLIP_INVALID_STATUS);
            verify(ledger, never()).post(any());
            verify(eventPublisher, never()).publishEvent(any());
        }

        @Test
        @DisplayName("Không có phiếu → ERR_SLIP_NOT_FOUND")
        void notFound() {
            when(slipRepository.findByIdForUpdate(anyInt())).thenReturn(Optional.empty());

            assertThatThrownBy(() -> service.confirmReturn(SLIP_ID, null, ACTOR_ID))
                    .isInstanceOf(AppException.class)
                    .extracting("errorCode").isEqualTo(ErrorCode.ERR_SLIP_NOT_FOUND);
        }
    }

    /** Phiếu có 2 dòng: thùng carton issued 20 (dòng 500), xe đẩy issued 2 (dòng 501). */
    private MaterialSlip existingSlip(MaterialSlipStatus status) {
        MaterialSlip slip = MaterialSlip.builder().id(SLIP_ID).booking(booking(ServiceMode.FULL_PACKAGE))
                .status(status).createdAt(NOW.minusDays(1)).build();
        slip.getLines().add(MaterialSlipLine.builder().id(500).slip(slip).item(box).issued(20).build());
        slip.getLines().add(MaterialSlipLine.builder().id(501).slip(slip).item(trolley).issued(2).build());
        when(slipRepository.findByIdForUpdate(SLIP_ID)).thenReturn(Optional.of(slip));
        lenient().when(slipRepository.saveAndFlush(any(MaterialSlip.class))).thenAnswer(inv -> inv.getArgument(0));
        return slip;
    }

    private static com.example.house_moving_service.modules.inventory.dto.request.MaterialSlipLinesRequest lines(
            MaterialSlipLineRequest... lines) {
        return com.example.house_moving_service.modules.inventory.dto.request.MaterialSlipLinesRequest.builder()
                .lines(List.of(lines)).build();
    }

    @Nested
    @DisplayName("Sửa dòng")
    class ReplaceLines {

        @Test
        @DisplayName("Tăng thì OUT phần chênh, giảm thì RETURN phần chênh, bỏ dòng thì RETURN toàn bộ, món mới thì OUT")
        void diffs() {
            MaterialSlip slip = existingSlip(MaterialSlipStatus.PREPARED);
            givenItemsLockable(box, tape, trolley);

            // thùng 20 → 25, băng keo mới 4, xe đẩy bị bỏ (2 → 0)
            MaterialSlipResponse response = service.replaceLines(SLIP_ID,
                    lines(new MaterialSlipLineRequest(1, 25), new MaterialSlipLineRequest(2, 4)), ACTOR_ID);

            assertThat(response.lines()).extracting("inventoryItemId", "issued")
                    .containsExactly(org.assertj.core.groups.Tuple.tuple(1, 25),
                            org.assertj.core.groups.Tuple.tuple(2, 4));
            assertThat(slip.getLines()).hasSize(2);
            assertThat(postedEntries(3))
                    .extracting(InventoryLedger.Entry::itemId, InventoryLedger.Entry::type,
                            InventoryLedger.Entry::delta)
                    .containsExactly(
                            org.assertj.core.groups.Tuple.tuple(1, InventoryTxnType.OUT, -5),
                            org.assertj.core.groups.Tuple.tuple(2, InventoryTxnType.OUT, -4),
                            org.assertj.core.groups.Tuple.tuple(3, InventoryTxnType.RETURN, 2));
            // Khóa theo id tăng dần
            InOrder order = inOrder(ledger);
            order.verify(ledger).lockItem(1);
            order.verify(ledger).lockItem(2);
            order.verify(ledger).lockItem(3);
        }

        @Test
        @DisplayName("Giảm số lượng thì RETURN, không cần kiểm tồn")
        void decrease() {
            existingSlip(MaterialSlipStatus.PREPARED);
            givenItemsLockable(box, trolley);

            service.replaceLines(SLIP_ID,
                    lines(new MaterialSlipLineRequest(1, 8), new MaterialSlipLineRequest(3, 2)), ACTOR_ID);

            List<InventoryLedger.Entry> entries = postedEntries(1);
            assertThat(entries.get(0).type()).isEqualTo(InventoryTxnType.RETURN);
            assertThat(entries.get(0).delta()).isEqualTo(12);
            verify(ledger, never()).requireAvailable(any(), anyInt());
        }

        @Test
        @DisplayName("Phiếu không còn PREPARED → ERR_SLIP_INVALID_STATUS")
        void notPrepared() {
            existingSlip(MaterialSlipStatus.RECEIVED);

            assertThatThrownBy(() -> service.replaceLines(SLIP_ID, lines(new MaterialSlipLineRequest(1, 5)), ACTOR_ID))
                    .isInstanceOf(AppException.class)
                    .extracting("errorCode").isEqualTo(ErrorCode.ERR_SLIP_INVALID_STATUS);
            verify(ledger, never()).post(any());
        }
    }

    @Nested
    @DisplayName("Xuất thêm")
    class AdditionalIssue {

        @Test
        @DisplayName("Món đã có thì tăng dòng cũ, không tạo dòng mới; món mới thì thêm dòng; OUT ngay")
        void existingAndNew() {
            MaterialSlip slip = existingSlip(MaterialSlipStatus.RECEIVED);
            givenItemsLockable(box, tape);

            service.issueAdditional(SLIP_ID,
                    lines(new MaterialSlipLineRequest(1, 5), new MaterialSlipLineRequest(2, 3)), ACTOR_ID);

            assertThat(slip.getLines()).hasSize(3);
            assertThat(slip.getLines()).filteredOn(l -> l.getItem().getId() == 1)
                    .singleElement().extracting(MaterialSlipLine::getIssued).isEqualTo(25);
            assertThat(slip.getLines()).filteredOn(l -> l.getItem().getId() == 2)
                    .singleElement().extracting(MaterialSlipLine::getIssued).isEqualTo(3);
            assertThat(postedEntries(2)).extracting(InventoryLedger.Entry::type, InventoryLedger.Entry::delta)
                    .containsExactly(org.assertj.core.groups.Tuple.tuple(InventoryTxnType.OUT, -5),
                            org.assertj.core.groups.Tuple.tuple(InventoryTxnType.OUT, -3));
        }

        @Test
        @DisplayName("Được xuất thêm khi RETURN_PENDING")
        void returnPendingAllowed() {
            existingSlip(MaterialSlipStatus.RETURN_PENDING);
            givenItemsLockable(box);

            service.issueAdditional(SLIP_ID, lines(new MaterialSlipLineRequest(1, 1)), ACTOR_ID);

            postedEntries(1);
        }

        @Test
        @DisplayName("PREPARED, RETURNED, CANCELLED → ERR_SLIP_INVALID_STATUS")
        void wrongStatuses() {
            for (MaterialSlipStatus status : List.of(MaterialSlipStatus.PREPARED, MaterialSlipStatus.RETURNED,
                    MaterialSlipStatus.CANCELLED)) {
                existingSlip(status);
                assertThatThrownBy(() -> service.issueAdditional(SLIP_ID, lines(new MaterialSlipLineRequest(1, 1)),
                        ACTOR_ID))
                        .isInstanceOf(AppException.class)
                        .extracting("errorCode").isEqualTo(ErrorCode.ERR_SLIP_INVALID_STATUS);
            }
            verify(ledger, never()).post(any());
        }
    }

    @Test
    @DisplayName("Gợi ý: khớp service_id, làm tròn lên; dịch vụ chưa gắn hàng và vật tư ngoài danh mục vào unmatched")
    void suggest() {
        givenQuotation(
                materialLine(101, "Thùng carton", "9.2"),
                materialLine(555, "Màng PE", "3"),
                materialLine(null, "Dây thừng ngoài danh mục", "2"));
        when(itemRepository.findAllByServiceIdIn(any())).thenReturn(List.of(box));

        var response = service.suggest(BOOKING_ID);

        assertThat(response.lines()).singleElement().satisfies(line -> {
            assertThat(line.inventoryItemId()).isEqualTo(1);
            assertThat(line.quantity()).isEqualTo(10);
            assertThat(line.currentStock()).isEqualTo(100);
        });
        assertThat(response.unmatched()).extracting("serviceId", "itemName")
                .containsExactlyInAnyOrder(org.assertj.core.groups.Tuple.tuple(555, "Màng PE"),
                        org.assertj.core.groups.Tuple.tuple(null, "Dây thừng ngoài danh mục"));
        verify(ledger, never()).post(any());
    }
}
