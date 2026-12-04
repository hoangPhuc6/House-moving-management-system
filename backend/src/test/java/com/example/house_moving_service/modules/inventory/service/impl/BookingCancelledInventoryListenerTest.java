package com.example.house_moving_service.modules.inventory.service.impl;

import com.example.house_moving_service.modules.booking.entity.Booking;
import com.example.house_moving_service.modules.booking.event.BookingCancelledEvent;
import com.example.house_moving_service.modules.booking.service.BookingWorkflowService;
import com.example.house_moving_service.modules.identity.entity.User;
import com.example.house_moving_service.modules.identity.service.UserLookupService;
import com.example.house_moving_service.modules.inventory.entity.InventoryItem;
import com.example.house_moving_service.modules.inventory.entity.InventoryTransaction;
import com.example.house_moving_service.modules.inventory.entity.MaterialSlip;
import com.example.house_moving_service.modules.inventory.entity.MaterialSlipLine;
import com.example.house_moving_service.modules.inventory.enums.InventoryItemKind;
import com.example.house_moving_service.modules.inventory.enums.InventoryTxnType;
import com.example.house_moving_service.modules.inventory.enums.MaterialSlipStatus;
import com.example.house_moving_service.modules.inventory.repository.InventoryItemRepository;
import com.example.house_moving_service.modules.inventory.repository.InventoryTransactionRepository;
import com.example.house_moving_service.modules.inventory.repository.MaterialSlipRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.mockito.ArgumentCaptor;
import org.mockito.InOrder;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.Clock;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

/** Dùng InventoryLedger thật trên repository giả để kiểm được số tồn sau khi hoàn kho. */
@ExtendWith(MockitoExtension.class)
class BookingCancelledInventoryListenerTest {

    private static final int BOOKING_ID = 7;
    private static final int SLIP_ID = 30;
    private static final long ACTOR_ID = 3L;
    private static final ZoneId ZONE = ZoneId.of("Asia/Ho_Chi_Minh");
    private static final LocalDateTime NOW = LocalDateTime.of(2026, 12, 4, 10, 0);
    private static final Clock CLOCK = Clock.fixed(NOW.atZone(ZONE).toInstant(), ZONE);

    @Mock
    private MaterialSlipRepository slipRepository;
    @Mock
    private InventoryItemRepository itemRepository;
    @Mock
    private InventoryTransactionRepository transactionRepository;
    @Mock
    private BookingWorkflowService bookingWorkflowService;
    @Mock
    private UserLookupService userLookupService;

    private BookingCancelledInventoryListener listener;

    @BeforeEach
    void setUp() {
        InventoryLedger ledger = new InventoryLedger(itemRepository, transactionRepository, slipRepository,
                bookingWorkflowService, userLookupService, CLOCK);
        listener = new BookingCancelledInventoryListener(slipRepository, ledger);
        lenient().when(userLookupService.getUserReference(anyLong()))
                .thenAnswer(inv -> User.builder().id(inv.getArgument(0)).build());
        lenient().when(slipRepository.getReferenceById(anyInt()))
                .thenAnswer(inv -> MaterialSlip.builder().id(inv.getArgument(0)).build());
        lenient().when(bookingWorkflowService.getReference(anyInt()))
                .thenAnswer(inv -> Booking.builder().id(inv.getArgument(0)).build());
        lenient().when(transactionRepository.save(any(InventoryTransaction.class))).thenAnswer(inv -> inv.getArgument(0));
        lenient().when(itemRepository.save(any(InventoryItem.class))).thenAnswer(inv -> inv.getArgument(0));
    }

    private InventoryItem item(int id, InventoryItemKind kind, int stock) {
        InventoryItem item = InventoryItem.builder().id(id).name("Hàng " + id).kind(kind).unit("cái").stock(stock).build();
        lenient().when(itemRepository.findByIdForUpdate(id)).thenReturn(Optional.of(item));
        return item;
    }

    private MaterialSlip givenSlip(MaterialSlipStatus status, MaterialSlipLine... lines) {
        MaterialSlip slip = MaterialSlip.builder().id(SLIP_ID).booking(Booking.builder().id(BOOKING_ID).build())
                .status(status).lines(new ArrayList<>(List.of(lines))).build();
        for (MaterialSlipLine line : lines) {
            line.setSlip(slip);
        }
        when(slipRepository.findByBookingIdForUpdate(BOOKING_ID)).thenReturn(Optional.of(slip));
        return slip;
    }

    private static MaterialSlipLine line(int id, InventoryItem item, int issued) {
        return MaterialSlipLine.builder().id(id).item(item).issued(issued).build();
    }

    @Test
    @DisplayName("Không có phiếu: không làm gì")
    void noSlip() {
        when(slipRepository.findByBookingIdForUpdate(BOOKING_ID)).thenReturn(Optional.empty());

        listener.onBookingCancelled(new BookingCancelledEvent(BOOKING_ID, ACTOR_ID, "khách đổi ý"));

        verify(slipRepository, never()).save(any());
        verifyNoInteractions(itemRepository, transactionRepository);
    }

    @Test
    @DisplayName("PREPARED: RETURN +issued từng dòng theo id hàng tăng dần, tồn cộng lại đúng, phiếu → CANCELLED")
    void prepared_returnsAllAndCancels() {
        InventoryItem trolley = item(9, InventoryItemKind.TOOL, 6);      // đã xuất 2 lúc lập phiếu
        InventoryItem box = item(4, InventoryItemKind.CONSUMABLE, 80);   // đã xuất 20
        MaterialSlip slip = givenSlip(MaterialSlipStatus.PREPARED, line(1, trolley, 2), line(2, box, 20));

        listener.onBookingCancelled(new BookingCancelledEvent(BOOKING_ID, ACTOR_ID, "  khách đổi ý "));

        assertThat(box.getStock()).isEqualTo(100);
        assertThat(trolley.getStock()).isEqualTo(8);
        assertThat(slip.getStatus()).isEqualTo(MaterialSlipStatus.CANCELLED);
        verify(slipRepository).save(slip);

        // Thứ tự khóa: phiếu trước, rồi hàng kho theo id tăng dần (4 rồi 9)
        InOrder order = inOrder(slipRepository, itemRepository);
        order.verify(slipRepository).findByBookingIdForUpdate(BOOKING_ID);
        order.verify(itemRepository).findByIdForUpdate(4);
        order.verify(itemRepository).findByIdForUpdate(9);

        ArgumentCaptor<InventoryTransaction> captor = ArgumentCaptor.forClass(InventoryTransaction.class);
        verify(transactionRepository, times(2)).save(captor.capture());
        assertThat(captor.getAllValues()).allSatisfy(tx -> {
            assertThat(tx.getTxnType()).isEqualTo(InventoryTxnType.RETURN);
            assertThat(tx.getSlip().getId()).isEqualTo(SLIP_ID);
            assertThat(tx.getBooking().getId()).isEqualTo(BOOKING_ID);
            assertThat(tx.getNote()).isEqualTo("Hủy đơn: khách đổi ý");
            assertThat(tx.getCreatedBy().getId()).isEqualTo(ACTOR_ID);
            assertThat(tx.getCreatedAt()).isEqualTo(NOW);
        });
        assertThat(captor.getAllValues()).extracting(InventoryTransaction::getDelta).containsExactly(20, 2);
        assertThat(captor.getAllValues()).extracting(InventoryTransaction::getStockAfter).containsExactly(100, 8);
    }

    @Test
    @DisplayName("PREPARED, không có lý do hủy: note = \"Hủy đơn\"")
    void prepared_withoutReason() {
        InventoryItem box = item(4, InventoryItemKind.CONSUMABLE, 0);
        givenSlip(MaterialSlipStatus.PREPARED, line(1, box, 5));

        listener.onBookingCancelled(new BookingCancelledEvent(BOOKING_ID, ACTOR_ID, "   "));

        ArgumentCaptor<InventoryTransaction> captor = ArgumentCaptor.forClass(InventoryTransaction.class);
        verify(transactionRepository).save(captor.capture());
        assertThat(captor.getValue().getNote()).isEqualTo("Hủy đơn");
        assertThat(box.getStock()).isEqualTo(5);
    }

    @ParameterizedTest(name = "{0}: giữ phiếu, không hoàn kho")
    @EnumSource(value = MaterialSlipStatus.class, names = {"RECEIVED", "RETURN_PENDING"})
    @DisplayName("RECEIVED / RETURN_PENDING: hàng đang ở chỗ Leader, không tự hoàn kho, giữ nguyên phiếu")
    void withLeader_keepsSlip(MaterialSlipStatus status) {
        InventoryItem box = item(4, InventoryItemKind.CONSUMABLE, 80);
        MaterialSlip slip = givenSlip(status, line(1, box, 20));

        listener.onBookingCancelled(new BookingCancelledEvent(BOOKING_ID, ACTOR_ID, "khách đổi ý"));

        assertThat(slip.getStatus()).isEqualTo(status);
        assertThat(box.getStock()).isEqualTo(80);
        verify(slipRepository, never()).save(any());
        verifyNoInteractions(transactionRepository);
    }

    @ParameterizedTest(name = "{0}: không làm gì")
    @EnumSource(value = MaterialSlipStatus.class, names = {"RETURNED", "CANCELLED"})
    @DisplayName("RETURNED / CANCELLED: trạng thái cuối, không làm gì")
    void finalStatus_noop(MaterialSlipStatus status) {
        InventoryItem box = item(4, InventoryItemKind.CONSUMABLE, 80);
        MaterialSlip slip = givenSlip(status, line(1, box, 20));

        listener.onBookingCancelled(new BookingCancelledEvent(BOOKING_ID, ACTOR_ID, "khách đổi ý"));

        assertThat(slip.getStatus()).isEqualTo(status);
        assertThat(box.getStock()).isEqualTo(80);
        verify(slipRepository, never()).save(any());
        verifyNoInteractions(transactionRepository);
    }
}
