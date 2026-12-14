package com.example.house_moving_service.modules.inventory.repository;

import com.example.house_moving_service.modules.inventory.dto.request.MaterialFilterRequest;
import com.example.house_moving_service.modules.inventory.entity.InventoryItem;
import com.example.house_moving_service.modules.inventory.enums.InventoryItemKind;
import com.example.house_moving_service.modules.inventory.repository.specification.InventoryItemSpecification;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

// Chạy trên database thật (Flyway V1–V3) và rollback sau mỗi test; tên có tiền tố riêng để không lẫn dữ liệu seed
@SpringBootTest
@Transactional
class InventoryItemRepositoryTest {

    private static final String PREFIX = "ZZTEST-M8-";

    @Autowired
    private InventoryItemRepository itemRepository;
    @Autowired
    private JdbcTemplate jdbc;

    @BeforeEach
    void setUp() {
        save("LOW", InventoryItemKind.CONSUMABLE, 2, 10, true);     // tồn thấp
        save("EQUAL", InventoryItemKind.CONSUMABLE, 10, 10, true);  // bằng mức tối thiểu: không thấp
        save("OK", InventoryItemKind.TOOL, 30, 5, true);
        save("LOW-OFF", InventoryItemKind.TOOL, 0, 3, false);       // tồn thấp nhưng đang tắt
    }

    private InventoryItem save(String suffix, InventoryItemKind kind, int stock, int minStock, boolean active) {
        return itemRepository.save(InventoryItem.builder()
                .name(PREFIX + suffix).kind(kind).unit("cái")
                .stock(stock).minStock(minStock).isActive(active).createdAt(LocalDateTime.now()).build());
    }

    private List<String> names(MaterialFilterRequest filter) {
        filter.setKeyword(PREFIX);
        return itemRepository.findAll(InventoryItemSpecification.filter(filter)).stream()
                .map(InventoryItem::getName).sorted().toList();
    }

    @Test
    @DisplayName("lowStock = true chỉ lấy hàng có tồn < tồn tối thiểu")
    void filter_lowStockTrue() {
        assertThat(names(MaterialFilterRequest.builder().lowStock(true).build()))
                .containsExactly(PREFIX + "LOW", PREFIX + "LOW-OFF");
    }

    @Test
    @DisplayName("lowStock = false lấy hàng có tồn ≥ tồn tối thiểu")
    void filter_lowStockFalse() {
        assertThat(names(MaterialFilterRequest.builder().lowStock(false).build()))
                .containsExactly(PREFIX + "EQUAL", PREFIX + "OK");
    }

    @Test
    @DisplayName("Kết hợp lowStock + isActive + kind")
    void filter_combined() {
        assertThat(names(MaterialFilterRequest.builder().lowStock(true).isActive(true).build()))
                .containsExactly(PREFIX + "LOW");
        assertThat(names(MaterialFilterRequest.builder().kind(InventoryItemKind.TOOL).build()))
                .containsExactly(PREFIX + "LOW-OFF", PREFIX + "OK");
    }

    @Test
    @DisplayName("keyword tìm theo một phần tên, không phân biệt hoa thường")
    void filter_keyword() {
        List<String> byName = itemRepository.findAll(InventoryItemSpecification.filter(
                        MaterialFilterRequest.builder().keyword("zztest-m8-equ").build())).stream()
                .map(InventoryItem::getName).toList();
        assertThat(byName).containsExactly(PREFIX + "EQUAL");
    }

    @Test
    @DisplayName("findActiveLowStock: chỉ hàng đang hoạt động có tồn < tối thiểu, thiếu nhiều nhất trước")
    void findActiveLowStock_activeOnlyOrderedByShortage() {
        save("LOW-BIG", InventoryItemKind.CONSUMABLE, 1, 20, true); // thiếu 19

        List<String> names = itemRepository.findActiveLowStock().stream()
                .map(InventoryItem::getName).filter(name -> name.startsWith(PREFIX)).toList();

        // LOW thiếu 8, LOW-BIG thiếu 19; LOW-OFF đang tắt; EQUAL / OK không thấp
        assertThat(names).containsExactly(PREFIX + "LOW-BIG", PREFIX + "LOW");
    }

    @Test
    @DisplayName("existsByServiceId: dịch vụ đã gắn với hàng seed; bỏ qua chính hàng đó khi sửa")
    void existsByServiceId_seed() {
        Integer serviceId = jdbc.queryForObject(
                "SELECT service_id FROM inventory_items WHERE service_id IS NOT NULL ORDER BY id LIMIT 1", Integer.class);
        Integer itemId = jdbc.queryForObject(
                "SELECT id FROM inventory_items WHERE service_id = ?", Integer.class, serviceId);

        assertThat(itemRepository.existsByServiceId(serviceId)).isTrue();
        assertThat(itemRepository.existsByServiceIdAndIdNot(serviceId, itemId)).isFalse();
        assertThat(itemRepository.findById(itemId)).get()
                .satisfies(item -> assertThat(item.getService().getId()).isEqualTo(serviceId));
    }
}
