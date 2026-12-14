package com.example.house_moving_service.modules.inventory.service;

import com.example.house_moving_service.common.exception.AppException;
import com.example.house_moving_service.common.exception.ErrorCode;
import com.example.house_moving_service.modules.inventory.dto.request.AdjustInventoryRequest;
import com.example.house_moving_service.modules.inventory.dto.request.CreateMaterialRequest;
import com.example.house_moving_service.modules.inventory.dto.request.DamageInventoryRequest;
import com.example.house_moving_service.modules.inventory.dto.request.ImportInventoryItemRequest;
import com.example.house_moving_service.modules.inventory.dto.request.ImportInventoryRequest;
import com.example.house_moving_service.modules.inventory.dto.request.InventoryTransactionFilterRequest;
import com.example.house_moving_service.modules.inventory.dto.response.InventoryTransactionResponse;
import com.example.house_moving_service.modules.inventory.dto.response.MaterialHistoryResponse;
import com.example.house_moving_service.modules.inventory.enums.InventoryItemKind;
import com.example.house_moving_service.modules.inventory.enums.InventoryTxnType;
import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.data.domain.PageRequest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * Chạy hết đường đi service → ledger → mapper → DB thật, với người thao tác là nhân viên có sẵn trong seed (V2), để bắt
 * lỗi mapping của các entity được tải khi map tên người thao tác. Rollback sau mỗi test.
 */
@SpringBootTest
@Transactional
class InventoryServiceIntegrationTest {

    @Autowired
    private InventoryService inventoryService;
    @Autowired
    private MaterialService materialService;
    @Autowired
    private JdbcTemplate jdbc;
    @Autowired
    private EntityManager entityManager;

    private Long staffUserId;
    private String staffEmail;
    private String staffName;
    private Integer trolleyId;
    private int initialStock;

    @BeforeEach
    void setUp() {
        staffEmail = "hung.tv@moveflow.vn";
        staffUserId = jdbc.queryForObject("SELECT id FROM users WHERE email = ?", Long.class, staffEmail);
        staffName = jdbc.queryForObject("SELECT full_name FROM users WHERE id = ?", String.class, staffUserId);
        trolleyId = jdbc.queryForObject("SELECT id FROM inventory_items WHERE name = 'Xe đẩy hàng'", Integer.class);
        initialStock = jdbc.queryForObject("SELECT stock FROM inventory_items WHERE id = ?", Integer.class, trolleyId);
    }

    private int stockInDb() {
        entityManager.flush();
        return jdbc.queryForObject("SELECT stock FROM inventory_items WHERE id = ?", Integer.class, trolleyId);
    }

    @Test
    @DisplayName("Nhập kho → hủy hàng hư → kiểm kê bằng tài khoản nhân viên seed: tồn và sổ kho đúng, có tên người thao tác")
    void importDamageAdjust_withSeedStaff() {
        List<InventoryTransactionResponse> imported = inventoryService.importStock(ImportInventoryRequest.builder()
                .items(List.of(ImportInventoryItemRequest.builder().inventoryItemId(trolleyId).quantity(5).build()))
                .note("Nhập lô test").build(), staffUserId);
        assertThat(imported).singleElement().satisfies(tx -> {
            assertThat(tx.txnType()).isEqualTo(InventoryTxnType.IN);
            assertThat(tx.delta()).isEqualTo(5);
            assertThat(tx.stockAfter()).isEqualTo(initialStock + 5);
            assertThat(tx.createdBy()).isEqualTo(staffName);
        });
        assertThat(stockInDb()).isEqualTo(initialStock + 5);

        InventoryTransactionResponse damaged = inventoryService.writeOffDamaged(DamageInventoryRequest.builder()
                .inventoryItemId(trolleyId).quantity(2).note("Gãy bánh").build(), staffUserId);
        assertThat(damaged.txnType()).isEqualTo(InventoryTxnType.OUT);
        assertThat(damaged.slipId()).isNull();
        assertThat(damaged.stockAfter()).isEqualTo(initialStock + 3);

        InventoryTransactionResponse adjusted = inventoryService.adjust(AdjustInventoryRequest.builder()
                .inventoryItemId(trolleyId).actualQuantity(initialStock).note("Kiểm kê cuối tháng").build(), staffUserId);
        assertThat(adjusted.txnType()).isEqualTo(InventoryTxnType.ADJUST);
        assertThat(adjusted.delta()).isEqualTo(-3);
        assertThat(stockInDb()).isEqualTo(initialStock);

        Integer txCount = jdbc.queryForObject(
                "SELECT count(*) FROM inventory_transactions WHERE inventory_item_id = ? AND created_by = ?",
                Integer.class, trolleyId, staffUserId);
        assertThat(txCount).isEqualTo(3);
    }

    @Test
    @DisplayName("Gắn dịch vụ seed: không phải PACKING → 9012; dịch vụ PACKING đã gắn hàng khác → 9013")
    void createConsumable_serviceRulesOnSeed() {
        Integer nonPacking = jdbc.queryForObject("SELECT s.id FROM services s JOIN service_types t "
                + "ON t.id = s.service_type_id WHERE t.code <> 'PACKING' AND s.is_active ORDER BY s.id LIMIT 1",
                Integer.class);
        Integer usedPacking = jdbc.queryForObject(
                "SELECT service_id FROM inventory_items WHERE service_id IS NOT NULL ORDER BY id LIMIT 1", Integer.class);

        assertThatThrownBy(() -> materialService.create(CreateMaterialRequest.builder().name("ZZTEST thùng")
                .unit("thùng").kind(InventoryItemKind.CONSUMABLE).serviceId(nonPacking).build()))
                .isInstanceOf(AppException.class)
                .extracting("errorCode").isEqualTo(ErrorCode.ERR_INVENTORY_SERVICE_INVALID);
        assertThatThrownBy(() -> materialService.create(CreateMaterialRequest.builder().name("ZZTEST thùng")
                .unit("thùng").kind(InventoryItemKind.CONSUMABLE).serviceId(usedPacking).build()))
                .isInstanceOf(AppException.class)
                .extracting("errorCode").isEqualTo(ErrorCode.ERR_INVENTORY_SERVICE_DUPLICATE);
    }

    @Test
    @DisplayName("Tra cứu và lịch sử đọc lại được giao dịch có created_by (map tên người thao tác từ DB)")
    void searchAndHistory_readCreatedBy() {
        inventoryService.importStock(ImportInventoryRequest.builder()
                .items(List.of(ImportInventoryItemRequest.builder().inventoryItemId(trolleyId).quantity(1).build()))
                .build(), staffUserId);
        entityManager.flush();
        entityManager.clear();

        var page = inventoryService.searchTransactions(
                InventoryTransactionFilterRequest.builder().itemId(trolleyId).txnType(InventoryTxnType.IN).build(),
                PageRequest.of(0, 10));
        assertThat(page.getItems()).isNotEmpty();
        assertThat(page.getItems().get(0).createdBy()).isEqualTo(staffName);

        MaterialHistoryResponse history = inventoryService.getMaterialHistory(trolleyId, null, PageRequest.of(0, 10));
        assertThat(history.material().stock()).isEqualTo(initialStock + 1);
        assertThat(history.transactions().getItems().get(0).createdBy()).isEqualTo(staffName);
    }
}
