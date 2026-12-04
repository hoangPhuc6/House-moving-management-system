package com.example.house_moving_service.modules.inventory.service.impl;

import com.example.house_moving_service.common.dto.PageResponse;
import com.example.house_moving_service.common.exception.AppException;
import com.example.house_moving_service.common.exception.ErrorCode;
import com.example.house_moving_service.modules.inventory.dto.request.AdjustInventoryRequest;
import com.example.house_moving_service.modules.inventory.dto.request.DamageInventoryRequest;
import com.example.house_moving_service.modules.inventory.dto.request.ImportInventoryItemRequest;
import com.example.house_moving_service.modules.inventory.dto.request.ImportInventoryRequest;
import com.example.house_moving_service.modules.inventory.dto.request.InventoryTransactionFilterRequest;
import com.example.house_moving_service.modules.inventory.dto.request.MaterialHistoryFilterRequest;
import com.example.house_moving_service.modules.inventory.dto.response.InventoryTransactionResponse;
import com.example.house_moving_service.modules.inventory.dto.response.MaterialHistoryResponse;
import com.example.house_moving_service.modules.inventory.entity.InventoryItem;
import com.example.house_moving_service.modules.inventory.entity.InventoryTransaction;
import com.example.house_moving_service.modules.inventory.enums.InventoryItemKind;
import com.example.house_moving_service.modules.inventory.enums.InventoryTxnType;
import com.example.house_moving_service.modules.inventory.mapper.InventoryTransactionMapper;
import com.example.house_moving_service.modules.inventory.mapper.MaterialMapper;
import com.example.house_moving_service.modules.inventory.repository.InventoryItemRepository;
import com.example.house_moving_service.modules.inventory.repository.InventoryTransactionRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InOrder;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class InventoryServiceTest {

    private static final long ACTOR_ID = 5L;

    @Mock
    private InventoryLedger ledger;
    @Mock
    private InventoryItemRepository itemRepository;
    @Mock
    private InventoryTransactionRepository transactionRepository;

    private InventoryServiceImpl service;

    @BeforeEach
    void setUp() {
        service = new InventoryServiceImpl(ledger, new InventoryTransactionMapper(), itemRepository,
                new MaterialMapper(), transactionRepository);
        // Ledger giả: trả giao dịch tương ứng entry để mapper có dữ liệu
        lenient().when(ledger.post(any())).thenAnswer(inv -> {
            InventoryLedger.Entry e = inv.getArgument(0);
            return InventoryTransaction.builder().id(100 + e.itemId())
                    .item(InventoryItem.builder().id(e.itemId()).name("Hàng " + e.itemId())
                            .kind(InventoryItemKind.TOOL).build())
                    .txnType(e.type()).delta(e.delta()).note(e.note()).build();
        });
    }

    private static InventoryItem item(int id, int stock, boolean active) {
        return InventoryItem.builder().id(id).name("Hàng " + id).kind(InventoryItemKind.CONSUMABLE).unit("thùng")
                .stock(stock).isActive(active).build();
    }

    private void givenLocked(InventoryItem item) {
        when(ledger.lockItem(item.getId())).thenReturn(item);
    }

    // ---- Nhập kho ----

    @Test
    @DisplayName("Nhập kho: khóa mọi món theo id tăng dần rồi mới ghi IN +quantity, kết quả theo id tăng dần")
    void import_locksAllThenPostsInOrder() {
        givenLocked(item(3, 0, true));
        givenLocked(item(9, 0, true));

        List<InventoryTransactionResponse> res = service.importStock(ImportInventoryRequest.builder()
                .items(List.of(
                        ImportInventoryItemRequest.builder().inventoryItemId(9).quantity(4).build(),
                        ImportInventoryItemRequest.builder().inventoryItemId(3).quantity(10).build()))
                .note("  NCC A ").build(), ACTOR_ID);

        InOrder order = inOrder(ledger);
        order.verify(ledger).lockItem(3);
        order.verify(ledger).lockItem(9);
        ArgumentCaptor<InventoryLedger.Entry> captor = ArgumentCaptor.forClass(InventoryLedger.Entry.class);
        order.verify(ledger, org.mockito.Mockito.times(2)).post(captor.capture());
        assertThat(captor.getAllValues()).extracting(InventoryLedger.Entry::itemId).containsExactly(3, 9);
        assertThat(captor.getAllValues()).allSatisfy(e -> {
            assertThat(e.type()).isEqualTo(InventoryTxnType.IN);
            assertThat(e.slipId()).isNull();
            assertThat(e.bookingId()).isNull();
            assertThat(e.note()).isEqualTo("NCC A");
            assertThat(e.actorUserId()).isEqualTo(ACTOR_ID);
        });
        assertThat(captor.getAllValues()).extracting(InventoryLedger.Entry::delta).containsExactly(10, 4);
        assertThat(res).extracting(InventoryTransactionResponse::itemId).containsExactly(3, 9);
    }

    @Test
    @DisplayName("Tên người thao tác tra một lần theo id (không tải entity User); không có người thao tác thì null")
    void actorName_resolvedByScalarQuery() {
        givenLocked(item(3, 0, true));
        org.mockito.Mockito.doAnswer(inv -> InventoryTransaction.builder().id(1)
                .item(InventoryItem.builder().id(3).name("Hàng 3").build()).txnType(InventoryTxnType.IN).delta(1)
                .createdBy(com.example.house_moving_service.modules.identity.entity.User.builder().id(ACTOR_ID).build())
                .build()).when(ledger).post(any());
        InventoryTransactionRepository.ActorEmail row = mock(InventoryTransactionRepository.ActorEmail.class);
        when(row.getId()).thenReturn(ACTOR_ID);
        when(row.getEmail()).thenReturn("hung.tv@moveflow.vn");
        when(transactionRepository.findActorEmails(java.util.Set.of(ACTOR_ID))).thenReturn(List.of(row));

        List<InventoryTransactionResponse> res = service.importStock(ImportInventoryRequest.builder()
                .items(List.of(ImportInventoryItemRequest.builder().inventoryItemId(3).quantity(1).build()))
                .build(), ACTOR_ID);

        assertThat(res).singleElement().extracting(InventoryTransactionResponse::createdBy)
                .isEqualTo("hung.tv@moveflow.vn");
    }

    @Test
    @DisplayName("Nhập kho: một món đang tắt thì không món nào được ghi")
    void import_inactiveItem_nothingPosted() {
        givenLocked(item(3, 0, true));
        givenLocked(item(9, 0, false));

        assertThatThrownBy(() -> service.importStock(ImportInventoryRequest.builder()
                .items(List.of(
                        ImportInventoryItemRequest.builder().inventoryItemId(3).quantity(1).build(),
                        ImportInventoryItemRequest.builder().inventoryItemId(9).quantity(1).build()))
                .build(), ACTOR_ID))
                .isInstanceOf(AppException.class)
                .extracting("errorCode").isEqualTo(ErrorCode.ERR_MATERIAL_INACTIVE);
        verify(ledger, never()).post(any());
    }

    @Test
    @DisplayName("Nhập kho: trùng món → ERR_INVALID_INPUT; quantity ≤ 0 → ERR_INVENTORY_INVALID_QUANTITY")
    void import_invalidRequest() {
        assertThatThrownBy(() -> service.importStock(ImportInventoryRequest.builder()
                .items(List.of(
                        ImportInventoryItemRequest.builder().inventoryItemId(3).quantity(1).build(),
                        ImportInventoryItemRequest.builder().inventoryItemId(3).quantity(2).build()))
                .build(), ACTOR_ID))
                .extracting("errorCode").isEqualTo(ErrorCode.ERR_INVALID_INPUT);
        assertThatThrownBy(() -> service.importStock(ImportInventoryRequest.builder()
                .items(List.of(ImportInventoryItemRequest.builder().inventoryItemId(3).quantity(0).build()))
                .build(), ACTOR_ID))
                .extracting("errorCode").isEqualTo(ErrorCode.ERR_INVENTORY_INVALID_QUANTITY);
        verify(ledger, never()).post(any());
    }

    // ---- Hủy hàng hư trong kho ----

    @Test
    @DisplayName("Hủy hàng hư: ghi OUT −quantity không gắn phiếu, kèm lý do")
    void damage_postsOutWithoutSlip() {
        InventoryItem it = item(4, 10, true);
        givenLocked(it);

        InventoryTransactionResponse res = service.writeOffDamaged(DamageInventoryRequest.builder()
                .inventoryItemId(4).quantity(3).note(" Ướt mưa ").build(), ACTOR_ID);

        ArgumentCaptor<InventoryLedger.Entry> captor = ArgumentCaptor.forClass(InventoryLedger.Entry.class);
        verify(ledger).requireAvailable(it, 3);
        verify(ledger).post(captor.capture());
        InventoryLedger.Entry e = captor.getValue();
        assertThat(e.type()).isEqualTo(InventoryTxnType.OUT);
        assertThat(e.delta()).isEqualTo(-3);
        assertThat(e.slipId()).isNull();
        assertThat(e.note()).isEqualTo("Ướt mưa");
        assertThat(res.txnType()).isEqualTo(InventoryTxnType.OUT);
    }

    @Test
    @DisplayName("Hủy hàng hư: thiếu lý do → ERR_INVALID_INPUT; vượt tồn → ERR_INVENTORY_INSUFFICIENT, không ghi")
    void damage_rejected() {
        assertThatThrownBy(() -> service.writeOffDamaged(DamageInventoryRequest.builder()
                .inventoryItemId(4).quantity(3).note("  ").build(), ACTOR_ID))
                .extracting("errorCode").isEqualTo(ErrorCode.ERR_INVALID_INPUT);

        InventoryItem it = item(4, 2, true);
        givenLocked(it);
        doThrow(new AppException(ErrorCode.ERR_INVENTORY_INSUFFICIENT, "x")).when(ledger).requireAvailable(it, 3);
        assertThatThrownBy(() -> service.writeOffDamaged(DamageInventoryRequest.builder()
                .inventoryItemId(4).quantity(3).note("hư").build(), ACTOR_ID))
                .extracting("errorCode").isEqualTo(ErrorCode.ERR_INVENTORY_INSUFFICIENT);
        verify(ledger, never()).post(any());
    }

    // ---- Kiểm kê ----

    @Test
    @DisplayName("Kiểm kê: delta = tồn kiểm − tồn cũ (âm hoặc dương)")
    void adjust_delta() {
        givenLocked(item(4, 10, false)); // hàng đang tắt vẫn kiểm kê được

        service.adjust(AdjustInventoryRequest.builder().inventoryItemId(4).actualQuantity(7).note("Đếm lại").build(),
                ACTOR_ID);

        ArgumentCaptor<InventoryLedger.Entry> captor = ArgumentCaptor.forClass(InventoryLedger.Entry.class);
        verify(ledger).post(captor.capture());
        assertThat(captor.getValue().type()).isEqualTo(InventoryTxnType.ADJUST);
        assertThat(captor.getValue().delta()).isEqualTo(-3);
        assertThat(captor.getValue().note()).isEqualTo("Đếm lại");
    }

    @Test
    @DisplayName("Kiểm kê không lệch → ERR_INVENTORY_ADJUST_NO_CHANGE, không ghi")
    void adjust_noChange() {
        givenLocked(item(4, 10, true));

        assertThatThrownBy(() -> service.adjust(AdjustInventoryRequest.builder()
                .inventoryItemId(4).actualQuantity(10).note("x").build(), ACTOR_ID))
                .extracting("errorCode").isEqualTo(ErrorCode.ERR_INVENTORY_ADJUST_NO_CHANGE);
        verify(ledger, never()).post(any());
    }

    // ---- Tra cứu ----

    @Test
    @DisplayName("Tồn thấp: map đúng field mới")
    void lowStock() {
        when(itemRepository.findActiveLowStock()).thenReturn(List.of(
                InventoryItem.builder().id(1).name("Băng keo").kind(InventoryItemKind.CONSUMABLE)
                        .stock(2).minStock(10).isActive(true).build()));

        assertThat(service.getLowStock()).singleElement().satisfies(r -> {
            assertThat(r.stock()).isEqualTo(2);
            assertThat(r.minStock()).isEqualTo(10);
            assertThat(r.lowStock()).isTrue();
        });
    }

    @Test
    @DisplayName("Lịch sử: đủ 4 loại trong totals, loại không có = 0; không có hàng → ERR_MATERIAL_NOT_FOUND")
    @SuppressWarnings("unchecked")
    void history() {
        when(itemRepository.findById(4)).thenReturn(Optional.of(item(4, 10, true)));
        Page<InventoryTransaction> empty = new PageImpl<>(List.of(), PageRequest.of(0, 10), 0);
        when(transactionRepository.findAll(any(Specification.class), any(Pageable.class))).thenReturn(empty);
        InventoryTransactionRepository.TypeTotal outTotal = mock(InventoryTransactionRepository.TypeTotal.class);
        when(outTotal.getType()).thenReturn(InventoryTxnType.OUT);
        when(outTotal.getTotal()).thenReturn(-7L);
        when(transactionRepository.sumDeltaByType(eq(4), any(LocalDateTime.class), any(LocalDateTime.class)))
                .thenReturn(List.of(outTotal));

        MaterialHistoryResponse res = service.getMaterialHistory(4,
                MaterialHistoryFilterRequest.builder().from(LocalDate.of(2026, 11, 1)).build(), PageRequest.of(0, 10));

        assertThat(res.totals()).containsOnlyKeys(InventoryTxnType.values());
        assertThat(res.totals().get(InventoryTxnType.OUT)).isEqualTo(-7L);
        assertThat(res.totals().get(InventoryTxnType.IN)).isZero();
        assertThat(res.material().id()).isEqualTo(4);

        when(itemRepository.findById(99)).thenReturn(Optional.empty());
        assertThatThrownBy(() -> service.getMaterialHistory(99, null, PageRequest.of(0, 10)))
                .extracting("errorCode").isEqualTo(ErrorCode.ERR_MATERIAL_NOT_FOUND);
    }

    @Test
    @DisplayName("Tra cứu: không truyền sort thì mới nhất trước")
    @SuppressWarnings("unchecked")
    void search_defaultSort() {
        when(transactionRepository.findAll(any(Specification.class), any(Pageable.class)))
                .thenReturn(new PageImpl<>(List.of()));

        PageResponse<InventoryTransactionResponse> res = service.searchTransactions(
                InventoryTransactionFilterRequest.builder().slipId(3).build(), PageRequest.of(0, 10));

        ArgumentCaptor<Pageable> captor = ArgumentCaptor.forClass(Pageable.class);
        verify(transactionRepository).findAll(any(Specification.class), captor.capture());
        assertThat(captor.getValue().getSort()).isEqualTo(InventoryServiceImpl.DEFAULT_TRANSACTION_SORT);
        assertThat(res).isNotNull();
    }
}
