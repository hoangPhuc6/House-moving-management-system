package com.example.house_moving_service.modules.inventory.repository;

import com.example.house_moving_service.modules.booking.entity.Booking;
import com.example.house_moving_service.modules.booking.enums.BookingStatus;
import com.example.house_moving_service.modules.booking.enums.ServiceMode;
import com.example.house_moving_service.modules.identity.entity.Customer;
import com.example.house_moving_service.modules.inventory.dto.request.InventoryTransactionFilterRequest;
import com.example.house_moving_service.modules.inventory.entity.InventoryItem;
import com.example.house_moving_service.modules.inventory.entity.InventoryTransaction;
import com.example.house_moving_service.modules.inventory.entity.MaterialSlip;
import com.example.house_moving_service.modules.inventory.entity.MaterialSlipLine;
import com.example.house_moving_service.modules.inventory.enums.InventoryItemKind;
import com.example.house_moving_service.modules.inventory.enums.InventoryTxnType;
import com.example.house_moving_service.modules.inventory.enums.MaterialSlipStatus;
import com.example.house_moving_service.modules.inventory.repository.specification.InventoryTransactionSpecification;
import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

import static org.assertj.core.api.Assertions.assertThat;

// Chạy trên database thật (Flyway V1–V3) và rollback sau mỗi test; hàng kho có tên tiền tố riêng để không lẫn seed
@SpringBootTest
@Transactional
class InventoryTransactionRepositoryTest {

    private static final String PREFIX = "ZZTEST-M8-TX-";

    @Autowired
    private InventoryItemRepository itemRepository;
    @Autowired
    private InventoryTransactionRepository transactionRepository;
    @Autowired
    private MaterialSlipRepository slipRepository;
    @Autowired
    private EntityManager entityManager;
    @Autowired
    private JdbcTemplate jdbc;

    private InventoryItem box;
    private InventoryItem tape;
    private Booking booking;
    private MaterialSlip slip;

    @BeforeEach
    void setUp() {
        box = saveItem("BOX");
        tape = saveItem("TAPE");
        booking = saveBooking();
        slip = saveSlip(booking, box, 5);

        // box: IN +50 (01/11), OUT −2 hủy hàng hư (10/11 cuối ngày), ADJUST +3 (20/11),
        //      OUT −5 theo phiếu (21/11), RETURN +1 theo phiếu (22/11)
        saveTx(box, InventoryTxnType.IN, 50, 50, LocalDateTime.of(2026, 11, 1, 8, 0), null, null);
        saveTx(box, InventoryTxnType.OUT, -2, 48, LocalDateTime.of(2026, 11, 10, 23, 59), "Ướt", null);
        saveTx(box, InventoryTxnType.ADJUST, 3, 51, LocalDateTime.of(2026, 11, 20, 9, 0), "Kiểm kê", null);
        saveTx(box, InventoryTxnType.OUT, -5, 46, LocalDateTime.of(2026, 11, 21, 9, 0), null, slip);
        saveTx(box, InventoryTxnType.RETURN, 1, 47, LocalDateTime.of(2026, 11, 22, 9, 0), null, slip);
        // tape: IN +10 (05/11) — không được lẫn vào lịch sử của box
        saveTx(tape, InventoryTxnType.IN, 10, 10, LocalDateTime.of(2026, 11, 5, 8, 0), null, null);
        entityManager.flush();
        entityManager.clear();
    }

    private InventoryItem saveItem(String suffix) {
        return itemRepository.save(InventoryItem.builder()
                .name(PREFIX + suffix).kind(InventoryItemKind.TOOL).unit("cái")
                .stock(0).minStock(0).isActive(true).createdAt(LocalDateTime.now()).build());
    }

    private Booking saveBooking() {
        Long customerUserId = jdbc.queryForObject(
                "SELECT id FROM users WHERE email = 'lan.nguyen@gmail.com'", Long.class);
        Long customerId = jdbc.queryForObject("SELECT id FROM customers WHERE user_id = ?", Long.class, customerUserId);
        Booking b = Booking.builder()
                .bookingCode("BK-M8-TX-01")
                .customer(entityManager.getReference(Customer.class, customerId))
                .serviceMode(ServiceMode.FULL_PACKAGE)
                .status(BookingStatus.ASSIGNED)
                .desiredStartAt(LocalDateTime.of(2030, 3, 10, 8, 0))
                .contactName("Anh Hùng")
                .contactPhone("0901234567")
                .build();
        entityManager.persist(b);
        return b;
    }

    private MaterialSlip saveSlip(Booking b, InventoryItem item, int issued) {
        MaterialSlip s = MaterialSlip.builder().booking(b).createdAt(LocalDateTime.of(2026, 11, 21, 8, 0)).build();
        s.getLines().add(MaterialSlipLine.builder().slip(s).item(item).issued(issued).build());
        return slipRepository.save(s);
    }

    private void saveTx(InventoryItem item, InventoryTxnType type, int delta, int stockAfter,
                        LocalDateTime createdAt, String note, MaterialSlip s) {
        transactionRepository.save(InventoryTransaction.builder()
                .item(item).txnType(type).delta(delta).stockAfter(stockAfter).note(note)
                .slip(s).booking(s != null ? s.getBooking() : null)
                .createdAt(createdAt).build());
    }

    private List<InventoryTxnType> types(InventoryTransactionFilterRequest filter) {
        return transactionRepository.findAll(InventoryTransactionSpecification.filter(filter)).stream()
                .sorted((x, y) -> x.getCreatedAt().compareTo(y.getCreatedAt()))
                .map(InventoryTransaction::getTxnType).toList();
    }

    @Test
    @DisplayName("Lọc theo itemId chỉ trả giao dịch của hàng đó")
    void filter_itemOnly() {
        assertThat(types(InventoryTransactionFilterRequest.builder().itemId(box.getId()).build()))
                .containsExactly(InventoryTxnType.IN, InventoryTxnType.OUT, InventoryTxnType.ADJUST,
                        InventoryTxnType.OUT, InventoryTxnType.RETURN);
    }

    @Test
    @DisplayName("Lọc theo loại và khoảng ngày; to tính hết ngày")
    void filter_typeAndDateRange() {
        assertThat(types(InventoryTransactionFilterRequest.builder().itemId(box.getId())
                .txnType(InventoryTxnType.IN).build()))
                .containsExactly(InventoryTxnType.IN);
        // 23:59 ngày 10/11 vẫn nằm trong to = 10/11
        assertThat(types(InventoryTransactionFilterRequest.builder().itemId(box.getId())
                .from(LocalDate.of(2026, 11, 2)).to(LocalDate.of(2026, 11, 10)).build()))
                .containsExactly(InventoryTxnType.OUT);
    }

    @Test
    @DisplayName("Lọc theo slipId và bookingId chỉ trả giao dịch theo phiếu")
    void filter_slipAndBooking() {
        assertThat(types(InventoryTransactionFilterRequest.builder().slipId(slip.getId()).build()))
                .containsExactly(InventoryTxnType.OUT, InventoryTxnType.RETURN);
        assertThat(types(InventoryTransactionFilterRequest.builder().bookingId(booking.getId())
                .txnType(InventoryTxnType.RETURN).build()))
                .containsExactly(InventoryTxnType.RETURN);
    }

    @Test
    @DisplayName("Phiếu và dòng phiếu map đúng cột: trạng thái mặc định PREPARED, returned = null")
    void slipMapping() {
        MaterialSlip loaded = slipRepository.findById(slip.getId()).orElseThrow();
        assertThat(loaded.getStatus()).isEqualTo(MaterialSlipStatus.PREPARED);
        assertThat(loaded.getBooking().getId()).isEqualTo(booking.getId());
        assertThat(loaded.getLines()).singleElement().satisfies(line -> {
            assertThat(line.getItem().getId()).isEqualTo(box.getId());
            assertThat(line.getIssued()).isEqualTo(5);
            assertThat(line.getReturned()).isNull();
        });
    }

    @Test
    @DisplayName("sumDeltaByType cộng delta có dấu theo loại trong khoảng, chỉ của hàng đã cho")
    void sumDeltaByType_range() {
        Map<InventoryTxnType, Long> all = transactionRepository.sumDeltaByType(box.getId(),
                        LocalDate.of(1970, 1, 1).atStartOfDay(), LocalDate.of(9999, 1, 1).atStartOfDay()).stream()
                .collect(Collectors.toMap(InventoryTransactionRepository.TypeTotal::getType,
                        InventoryTransactionRepository.TypeTotal::getTotal));
        assertThat(all).containsOnly(Map.entry(InventoryTxnType.IN, 50L), Map.entry(InventoryTxnType.OUT, -7L),
                Map.entry(InventoryTxnType.ADJUST, 3L), Map.entry(InventoryTxnType.RETURN, 1L));

        Map<InventoryTxnType, Long> early = transactionRepository.sumDeltaByType(box.getId(),
                        LocalDate.of(2026, 11, 1).atStartOfDay(), LocalDate.of(2026, 11, 11).atStartOfDay()).stream()
                .collect(Collectors.toMap(InventoryTransactionRepository.TypeTotal::getType,
                        InventoryTransactionRepository.TypeTotal::getTotal));
        assertThat(early).containsOnly(Map.entry(InventoryTxnType.IN, 50L), Map.entry(InventoryTxnType.OUT, -2L));
    }
}
