package com.example.house_moving_service.modules.inventory.service.impl;

import com.example.house_moving_service.common.exception.AppException;
import com.example.house_moving_service.common.exception.ErrorCode;
import com.example.house_moving_service.modules.booking.entity.Booking;
import com.example.house_moving_service.modules.booking.service.BookingWorkflowService;
import com.example.house_moving_service.modules.identity.entity.User;
import com.example.house_moving_service.modules.identity.service.UserLookupService;
import com.example.house_moving_service.modules.inventory.entity.InventoryItem;
import com.example.house_moving_service.modules.inventory.entity.InventoryTransaction;
import com.example.house_moving_service.modules.inventory.entity.MaterialSlip;
import com.example.house_moving_service.modules.inventory.enums.InventoryItemKind;
import com.example.house_moving_service.modules.inventory.enums.InventoryTxnType;
import com.example.house_moving_service.modules.inventory.repository.InventoryItemRepository;
import com.example.house_moving_service.modules.inventory.repository.InventoryTransactionRepository;
import com.example.house_moving_service.modules.inventory.repository.MaterialSlipRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.Clock;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.Map;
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
class InventoryLedgerTest {

    private static final int ITEM_ID = 11;
    private static final int SLIP_ID = 21;
    private static final int BOOKING_ID = 7;
    private static final long ACTOR_ID = 5L;
    private static final ZoneId ZONE = ZoneId.of("Asia/Ho_Chi_Minh");
    private static final LocalDateTime NOW = LocalDateTime.of(2026, 11, 16, 9, 0);
    private static final Clock CLOCK = Clock.fixed(NOW.atZone(ZONE).toInstant(), ZONE);

    @Mock
    private InventoryItemRepository itemRepository;
    @Mock
    private InventoryTransactionRepository transactionRepository;
    @Mock
    private MaterialSlipRepository slipRepository;
    @Mock
    private BookingWorkflowService bookingWorkflowService;
    @Mock
    private UserLookupService userLookupService;

    private InventoryLedger ledger;

    @BeforeEach
    void setUp() {
        ledger = new InventoryLedger(itemRepository, transactionRepository, slipRepository, bookingWorkflowService,
                userLookupService, CLOCK);
        lenient().when(userLookupService.getUserReference(anyLong()))
                .thenAnswer(inv -> User.builder().id(inv.getArgument(0)).build());
        lenient().when(slipRepository.getReferenceById(anyInt()))
                .thenAnswer(inv -> MaterialSlip.builder().id(inv.getArgument(0)).build());
        lenient().when(bookingWorkflowService.getReference(anyInt()))
                .thenAnswer(inv -> Booking.builder().id(inv.getArgument(0)).build());
        lenient().when(transactionRepository.save(any(InventoryTransaction.class))).thenAnswer(inv -> inv.getArgument(0));
        lenient().when(itemRepository.save(any(InventoryItem.class))).thenAnswer(inv -> inv.getArgument(0));
    }

    private InventoryItem givenItem(int stock) {
        InventoryItem item = InventoryItem.builder().id(ITEM_ID).name("Thùng carton 60x40x40")
                .kind(InventoryItemKind.CONSUMABLE).unit("thùng").stock(stock).build();
        when(itemRepository.findByIdForUpdate(ITEM_ID)).thenReturn(Optional.of(item));
        return item;
    }

    private static InventoryLedger.Entry.EntryBuilder entry(InventoryTxnType type, int delta) {
        return InventoryLedger.Entry.builder().itemId(ITEM_ID).type(type).delta(delta).actorUserId(ACTOR_ID);
    }

    private static InventoryLedger.Entry.EntryBuilder slipEntry(InventoryTxnType type, int delta) {
        return entry(type, delta).slipId(SLIP_ID).bookingId(BOOKING_ID);
    }

    private void assertRejected(InventoryLedger.Entry e, ErrorCode code) {
        assertThatThrownBy(() -> ledger.post(e))
                .isInstanceOf(AppException.class)
                .extracting("errorCode").isEqualTo(code);
        verify(transactionRepository, never()).save(any());
        verify(itemRepository, never()).save(any());
    }

    // ---- Đủ 4 loại giao dịch với dấu đúng, stockAfter đúng ----

    @Test
    @DisplayName("IN cộng tồn, ghi stockAfter, người tạo, note đã trim và giờ theo Clock; không gắn phiếu / đơn")
    void in_increasesStock() {
        InventoryItem item = givenItem(10);

        InventoryTransaction tx = ledger.post(entry(InventoryTxnType.IN, 5).note("  nhập lô 1  ").build());

        assertThat(item.getStock()).isEqualTo(15);
        assertThat(tx.getItem()).isSameAs(item);
        assertThat(tx.getTxnType()).isEqualTo(InventoryTxnType.IN);
        assertThat(tx.getDelta()).isEqualTo(5);
        assertThat(tx.getStockAfter()).isEqualTo(15);
        assertThat(tx.getNote()).isEqualTo("nhập lô 1");
        assertThat(tx.getCreatedBy().getId()).isEqualTo(ACTOR_ID);
        assertThat(tx.getCreatedAt()).isEqualTo(NOW);
        assertThat(tx.getSlip()).isNull();
        assertThat(tx.getBooking()).isNull();
        verify(itemRepository).save(item);
    }

    @Test
    @DisplayName("OUT theo phiếu trừ tồn, gắn phiếu và đơn của phiếu, note không bắt buộc")
    void outWithSlip_decreasesStock() {
        InventoryItem item = givenItem(10);

        InventoryTransaction tx = ledger.post(slipEntry(InventoryTxnType.OUT, -4).build());

        assertThat(item.getStock()).isEqualTo(6);
        assertThat(tx.getDelta()).isEqualTo(-4);
        assertThat(tx.getStockAfter()).isEqualTo(6);
        assertThat(tx.getSlip().getId()).isEqualTo(SLIP_ID);
        assertThat(tx.getBooking().getId()).isEqualTo(BOOKING_ID);
        assertThat(tx.getNote()).isNull();
    }

    @Test
    @DisplayName("OUT không theo phiếu (hủy hàng hư trong kho) có note: trừ tồn")
    void outWithoutSlip_withNote() {
        InventoryItem item = givenItem(10);

        InventoryTransaction tx = ledger.post(entry(InventoryTxnType.OUT, -3).note("Ướt mưa").build());

        assertThat(item.getStock()).isEqualTo(7);
        assertThat(tx.getStockAfter()).isEqualTo(7);
        assertThat(tx.getSlip()).isNull();
    }

    @Test
    @DisplayName("RETURN theo phiếu cộng tồn")
    void return_increasesStock() {
        InventoryItem item = givenItem(10);

        InventoryTransaction tx = ledger.post(slipEntry(InventoryTxnType.RETURN, 2).build());

        assertThat(item.getStock()).isEqualTo(12);
        assertThat(tx.getStockAfter()).isEqualTo(12);
        assertThat(tx.getSlip().getId()).isEqualTo(SLIP_ID);
    }

    @Test
    @DisplayName("ADJUST âm và dương đưa tồn về đúng số kiểm")
    void adjust_bothDirections() {
        InventoryItem item = givenItem(10);

        InventoryTransaction down = ledger.post(entry(InventoryTxnType.ADJUST, -4).note("Kiểm kê thiếu").build());
        assertThat(down.getStockAfter()).isEqualTo(6);
        InventoryTransaction up = ledger.post(entry(InventoryTxnType.ADJUST, 1).note("Kiểm kê dư").build());
        assertThat(up.getStockAfter()).isEqualTo(7);
        assertThat(item.getStock()).isEqualTo(7);
    }

    @Test
    @DisplayName("OUT lấy hết tồn về đúng 0 vẫn hợp lệ")
    void out_toZero() {
        givenItem(4);

        assertThat(ledger.post(slipEntry(InventoryTxnType.OUT, -4).build()).getStockAfter()).isZero();
    }

    // ---- Sai dấu ----

    @ParameterizedTest(name = "{0} delta {1} → lỗi")
    @CsvSource({"IN, 0", "IN, -1", "OUT, 0", "OUT, 3", "RETURN, 0", "RETURN, -2", "ADJUST, 0"})
    @DisplayName("Sai dấu delta theo loại → ERR_INVENTORY_INVALID_QUANTITY, không ghi")
    void wrongSign(InventoryTxnType type, int delta) {
        InventoryLedger.Entry.EntryBuilder b = type == InventoryTxnType.RETURN || type == InventoryTxnType.OUT
                ? slipEntry(type, delta) : entry(type, delta);
        assertRejected(b.note("lý do").build(), ErrorCode.ERR_INVENTORY_INVALID_QUANTITY);
        verify(itemRepository, never()).findByIdForUpdate(any());
    }

    // ---- Ràng buộc slip_id / note ----

    @Test
    @DisplayName("OUT không có slip_id mà thiếu note → lỗi")
    void outWithoutSlip_missingNote() {
        assertRejected(entry(InventoryTxnType.OUT, -1).note("   ").build(), ErrorCode.ERR_INVENTORY_INVALID_QUANTITY);
    }

    @Test
    @DisplayName("ADJUST thiếu note → lỗi")
    void adjust_missingNote() {
        assertRejected(entry(InventoryTxnType.ADJUST, 2).build(), ErrorCode.ERR_INVENTORY_INVALID_QUANTITY);
    }

    @Test
    @DisplayName("RETURN không gắn phiếu → lỗi")
    void return_withoutSlip() {
        assertRejected(entry(InventoryTxnType.RETURN, 2).build(), ErrorCode.ERR_INVENTORY_INVALID_QUANTITY);
    }

    @Test
    @DisplayName("IN / ADJUST gắn phiếu → lỗi")
    void inAndAdjust_withSlip() {
        assertRejected(slipEntry(InventoryTxnType.IN, 2).build(), ErrorCode.ERR_INVENTORY_INVALID_QUANTITY);
        assertRejected(slipEntry(InventoryTxnType.ADJUST, 2).note("x").build(),
                ErrorCode.ERR_INVENTORY_INVALID_QUANTITY);
    }

    @Test
    @DisplayName("Có phiếu mà thiếu đơn, hoặc có đơn mà không có phiếu → lỗi (đơn phải lấy từ phiếu)")
    void bookingMustComeWithSlip() {
        assertRejected(entry(InventoryTxnType.RETURN, 2).slipId(SLIP_ID).build(),
                ErrorCode.ERR_INVENTORY_INVALID_QUANTITY);
        assertRejected(entry(InventoryTxnType.IN, 2).bookingId(BOOKING_ID).build(),
                ErrorCode.ERR_INVENTORY_INVALID_QUANTITY);
    }

    // ---- Tồn về âm ----

    @Test
    @DisplayName("Tồn về âm → ERR_INVENTORY_INSUFFICIENT kèm chi tiết, không đổi tồn, không ghi")
    void negativeStock_rejected() {
        InventoryItem item = givenItem(3);

        assertThatThrownBy(() -> ledger.post(slipEntry(InventoryTxnType.OUT, -5).build()))
                .isInstanceOf(AppException.class)
                .satisfies(ex -> {
                    AppException app = (AppException) ex;
                    assertThat(app.getErrorCode()).isEqualTo(ErrorCode.ERR_INVENTORY_INSUFFICIENT);
                    assertThat(app.getDetails()).isEqualTo(Map.of("itemId", ITEM_ID, "stock", 3, "requested", 5));
                });
        assertThat(item.getStock()).isEqualTo(3);
        verify(transactionRepository, never()).save(any());
        verify(itemRepository, never()).save(any());
    }

    @Test
    @DisplayName("ADJUST âm vượt tồn → ERR_INVENTORY_INSUFFICIENT")
    void adjustBelowZero_rejected() {
        givenItem(2);

        assertRejected(entry(InventoryTxnType.ADJUST, -3).note("x").build(), ErrorCode.ERR_INVENTORY_INSUFFICIENT);
    }

    // ---- lockItem / requireAvailable ----

    @Test
    @DisplayName("lockItem: không có hàng → ERR_MATERIAL_NOT_FOUND")
    void lockItem_notFound() {
        when(itemRepository.findByIdForUpdate(ITEM_ID)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> ledger.lockItem(ITEM_ID))
                .isInstanceOf(AppException.class)
                .extracting("errorCode").isEqualTo(ErrorCode.ERR_MATERIAL_NOT_FOUND);
    }

    @Test
    @DisplayName("requireAvailable: đủ thì qua, thiếu thì ERR_INVENTORY_INSUFFICIENT")
    void requireAvailable() {
        InventoryItem item = InventoryItem.builder().id(ITEM_ID).name("Băng keo").stock(5).build();

        ledger.requireAvailable(item, 5);
        assertThatThrownBy(() -> ledger.requireAvailable(item, 6))
                .isInstanceOf(AppException.class)
                .extracting("errorCode").isEqualTo(ErrorCode.ERR_INVENTORY_INSUFFICIENT);
    }
}
