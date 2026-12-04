package com.example.house_moving_service.modules.inventory.service;

import com.example.house_moving_service.modules.booking.entity.Booking;
import com.example.house_moving_service.modules.booking.enums.BookingStatus;
import com.example.house_moving_service.modules.booking.enums.ServiceMode;
import com.example.house_moving_service.modules.booking.event.BookingCancelledEvent;
import com.example.house_moving_service.modules.identity.entity.Customer;
import com.example.house_moving_service.modules.inventory.entity.InventoryItem;
import com.example.house_moving_service.modules.inventory.entity.MaterialSlip;
import com.example.house_moving_service.modules.inventory.entity.MaterialSlipLine;
import com.example.house_moving_service.modules.inventory.enums.MaterialSlipStatus;
import com.example.house_moving_service.modules.inventory.service.impl.BookingCancelledInventoryListener;
import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Hủy đơn có phiếu PREPARED trên DB thật (Flyway V1–V3 + seed): tồn được cộng lại, sổ kho có RETURN theo phiếu, phiếu
 * CANCELLED. Phiếu dựng tay giống lúc lập phiếu ở D-02 (tồn đã trừ). Rollback sau mỗi test.
 */
@SpringBootTest
@Transactional
class BookingCancelledInventoryIntegrationTest {

    @Autowired
    private BookingCancelledInventoryListener listener;
    @Autowired
    private EntityManager entityManager;
    @Autowired
    private JdbcTemplate jdbc;

    private Long actorUserId;
    private Booking booking;
    private InventoryItem box;
    private InventoryItem trolley;
    private int boxStock;
    private int trolleyStock;

    @BeforeEach
    void setUp() {
        actorUserId = jdbc.queryForObject("SELECT id FROM users WHERE email = 'hung.tv@moveflow.vn'", Long.class);
        Long customerUserId = jdbc.queryForObject(
                "SELECT id FROM users WHERE email = 'lan.nguyen@gmail.com'", Long.class);
        Long customerId = jdbc.queryForObject("SELECT id FROM customers WHERE user_id = ?", Long.class, customerUserId);
        booking = Booking.builder()
                .bookingCode("BK-M8-CANCEL-01")
                .customer(entityManager.getReference(Customer.class, customerId))
                .serviceMode(ServiceMode.FULL_PACKAGE)
                .status(BookingStatus.ASSIGNED)
                .desiredStartAt(LocalDateTime.of(2030, 3, 10, 8, 0))
                .contactName("Anh Hùng")
                .contactPhone("0901234567")
                .build();
        entityManager.persist(booking);

        box = entityManager.find(InventoryItem.class, jdbc.queryForObject(
                "SELECT id FROM inventory_items WHERE name = 'Thùng carton 60x40x40'", Integer.class));
        trolley = entityManager.find(InventoryItem.class, jdbc.queryForObject(
                "SELECT id FROM inventory_items WHERE name = 'Xe đẩy hàng'", Integer.class));
        boxStock = box.getStock();
        trolleyStock = trolley.getStock();
    }

    private MaterialSlip saveSlip(MaterialSlipStatus status, int boxIssued, int trolleyIssued) {
        MaterialSlip slip = MaterialSlip.builder().booking(booking).status(status)
                .createdAt(LocalDateTime.of(2026, 12, 1, 8, 0)).build();
        slip.getLines().add(MaterialSlipLine.builder().slip(slip).item(trolley).issued(trolleyIssued).build());
        slip.getLines().add(MaterialSlipLine.builder().slip(slip).item(box).issued(boxIssued).build());
        entityManager.persist(slip);
        // Tồn đã trừ lúc lập phiếu
        jdbc.update("UPDATE inventory_items SET stock = stock - ? WHERE id = ?", boxIssued, box.getId());
        jdbc.update("UPDATE inventory_items SET stock = stock - ? WHERE id = ?", trolleyIssued, trolley.getId());
        entityManager.flush();
        entityManager.clear();
        return slip;
    }

    private int stock(InventoryItem item) {
        return jdbc.queryForObject("SELECT stock FROM inventory_items WHERE id = ?", Integer.class, item.getId());
    }

    private String slipStatus(MaterialSlip slip) {
        return jdbc.queryForObject("SELECT status FROM material_slips WHERE id = ?", String.class, slip.getId());
    }

    @Test
    @DisplayName("PREPARED: tồn cộng lại đúng số issued, ghi RETURN kèm slip / booking / người hủy, phiếu CANCELLED")
    void prepared_restoresStock() {
        MaterialSlip slip = saveSlip(MaterialSlipStatus.PREPARED, 20, 2);

        listener.onBookingCancelled(new BookingCancelledEvent(booking.getId(), actorUserId, "Khách đổi ngày"));
        entityManager.flush();

        assertThat(stock(box)).isEqualTo(boxStock);
        assertThat(stock(trolley)).isEqualTo(trolleyStock);
        assertThat(slipStatus(slip)).isEqualTo("CANCELLED");

        List<Map<String, Object>> rows = jdbc.queryForList(
                "SELECT inventory_item_id, txn_type, delta, stock_after, booking_id, created_by, note "
                        + "FROM inventory_transactions WHERE slip_id = ? ORDER BY id", slip.getId());
        assertThat(rows).hasSize(2);
        assertThat(rows).allSatisfy(row -> {
            assertThat(row.get("txn_type")).isEqualTo("RETURN");
            assertThat(((Number) row.get("booking_id")).intValue()).isEqualTo(booking.getId());
            assertThat(((Number) row.get("created_by")).longValue()).isEqualTo(actorUserId);
            assertThat(row.get("note")).isEqualTo("Hủy đơn: Khách đổi ngày");
        });
        // Thứ tự ghi theo id hàng tăng dần
        List<Integer> itemOrder = rows.stream().map(r -> ((Number) r.get("inventory_item_id")).intValue()).toList();
        assertThat(itemOrder).isSorted();
        assertThat(rows).anySatisfy(row -> {
            assertThat(((Number) row.get("inventory_item_id")).intValue()).isEqualTo(box.getId());
            assertThat(((Number) row.get("delta")).intValue()).isEqualTo(20);
            assertThat(((Number) row.get("stock_after")).intValue()).isEqualTo(boxStock);
        });
    }

    @Test
    @DisplayName("RECEIVED: không hoàn kho, phiếu giữ nguyên")
    void received_untouched() {
        MaterialSlip slip = saveSlip(MaterialSlipStatus.RECEIVED, 20, 2);

        listener.onBookingCancelled(new BookingCancelledEvent(booking.getId(), actorUserId, "Khách đổi ngày"));
        entityManager.flush();

        assertThat(stock(box)).isEqualTo(boxStock - 20);
        assertThat(slipStatus(slip)).isEqualTo("RECEIVED");
        assertThat(jdbc.queryForObject("SELECT count(*) FROM inventory_transactions WHERE slip_id = ?",
                Integer.class, slip.getId())).isZero();
    }
}
