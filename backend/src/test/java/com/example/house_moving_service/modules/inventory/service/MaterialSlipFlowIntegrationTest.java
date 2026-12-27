package com.example.house_moving_service.modules.inventory.service;

import com.example.house_moving_service.common.exception.AppException;
import com.example.house_moving_service.common.exception.ErrorCode;
import com.example.house_moving_service.modules.booking.entity.Booking;
import com.example.house_moving_service.modules.booking.enums.BookingStatus;
import com.example.house_moving_service.modules.booking.enums.ServiceMode;
import com.example.house_moving_service.modules.identity.entity.Customer;
import com.example.house_moving_service.modules.inventory.dto.request.ConfirmMaterialSlipReturnRequest;
import com.example.house_moving_service.modules.inventory.dto.request.CreateMaterialSlipRequest;
import com.example.house_moving_service.modules.inventory.dto.request.MaterialSlipLineRequest;
import com.example.house_moving_service.modules.inventory.dto.request.MaterialSlipLinesRequest;
import com.example.house_moving_service.modules.inventory.dto.request.MaterialSlipReturnLineRequest;
import com.example.house_moving_service.modules.inventory.dto.request.ReturnMaterialSlipRequest;
import com.example.house_moving_service.modules.inventory.dto.response.MaterialSlipLineResponse;
import com.example.house_moving_service.modules.inventory.dto.response.MaterialSlipResponse;
import com.example.house_moving_service.modules.inventory.enums.MaterialSlipStatus;
import com.example.house_moving_service.modules.pricing.enums.QuoteItemCategory;
import com.example.house_moving_service.modules.quotation.dto.response.EffectiveQuotation;
import com.example.house_moving_service.modules.quotation.service.QuotationLookupService;
import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.data.domain.PageRequest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * Cả luồng phiếu vật tư trên DB thật (Flyway + seed): lập phiếu từ báo giá → Leader nhận → Leader khai trả → Admin
 * kiểm nhận; đối chiếu stock và chuỗi inventory_transactions. Báo giá và chuyến (module khác) được giả lập. Rollback
 * sau mỗi test.
 */
@SpringBootTest
@Transactional
class MaterialSlipFlowIntegrationTest {

    @Autowired
    private MaterialSlipService materialSlipService;
    @Autowired
    private FieldMaterialSlipService fieldMaterialSlipService;
    @Autowired
    private MaterialSlipLookupService materialSlipLookupService;
    @Autowired
    private EntityManager entityManager;
    @Autowired
    private JdbcTemplate jdbc;

    @MockitoBean
    private QuotationLookupService quotationLookupService;
    @MockitoBean
    private MovingTripAccess movingTripAccess;

    private Long adminId;
    private Long leaderId;
    private Booking booking;
    private int boxId;
    private int boxServiceId;
    private int trolleyId;
    private int boxStock;
    private int trolleyStock;

    @BeforeEach
    void setUp() {
        adminId = jdbc.queryForObject("SELECT id FROM users WHERE email = 'hung.tv@moveflow.vn'", Long.class);
        // Leader là ai không quan trọng ở đây: MovingTripAccess được giả lập
        leaderId = jdbc.queryForObject("SELECT id FROM users WHERE email = 'lan.nguyen@gmail.com'", Long.class);
        Long customerId = jdbc.queryForObject("SELECT id FROM customers WHERE user_id = ?", Long.class, leaderId);
        booking = Booking.builder()
                .bookingCode("BK-M8-SLIP-FLOW")
                .customer(entityManager.getReference(Customer.class, customerId))
                .serviceMode(ServiceMode.FULL_PACKAGE)
                .status(BookingStatus.QUOTED_PENDING_SCHEDULE)
                .desiredStartAt(LocalDateTime.of(2030, 3, 10, 8, 0))
                .contactName("Anh Hùng")
                .contactPhone("0901234567")
                .build();
        entityManager.persist(booking);
        entityManager.flush();

        Map<String, Object> box = jdbc.queryForMap(
                "SELECT id, service_id, stock FROM inventory_items WHERE name = 'Thùng carton 60x40x40'");
        boxId = ((Number) box.get("id")).intValue();
        boxServiceId = ((Number) box.get("service_id")).intValue();
        boxStock = ((Number) box.get("stock")).intValue();
        trolleyId = jdbc.queryForObject("SELECT id FROM inventory_items WHERE name = 'Xe đẩy hàng'", Integer.class);
        trolleyStock = stock(trolleyId);

        when(quotationLookupService.findEffective(booking.getId())).thenReturn(Optional.of(EffectiveQuotation.builder()
                .id(1).bookingId(booking.getId())
                .lines(List.of(EffectiveQuotation.Line.builder().lineIndex(0).category(QuoteItemCategory.MATERIAL)
                        .serviceId(boxServiceId).itemName("Thùng carton").quantity(new BigDecimal("19.5")).build()))
                .build()));
        when(movingTripAccess.isLeader(booking.getId(), leaderId)).thenReturn(true);
        // Như bản thật: câu UPDATE chuyến flush rồi xóa persistence context (updateFieldStage, clearAutomatically)
        doAnswer(inv -> {
            endRequest();
            return null;
        }).when(movingTripAccess).markMaterialsPicked(booking.getId(), leaderId);
    }

    private int stock(int itemId) {
        return jdbc.queryForObject("SELECT stock FROM inventory_items WHERE id = ?", Integer.class, itemId);
    }

    /** Đủ xe và đội (đơn ASSIGNED) rồi Leader nhận hàng. */
    private MaterialSlipResponse receiveAssigned(int slipId) {
        setBookingStatus("ASSIGNED");
        return fieldMaterialSlipService.receive(slipId, leaderId);
    }

    private void setBookingStatus(String status) {
        endRequest();
        jdbc.update("UPDATE bookings SET status = ? WHERE id = ?", status, booking.getId());
    }

    private void endRequest() {
        entityManager.flush();
        entityManager.clear();
    }

    private static int lineId(MaterialSlipResponse slip, int itemId) {
        return slip.lines().stream().filter(l -> l.inventoryItemId() == itemId)
                .map(MaterialSlipLineResponse::id).findFirst().orElseThrow();
    }

    @Test
    @DisplayName("PREPARED → RECEIVED → RETURN_PENDING → RETURNED: tồn và sổ kho khớp từng bước")
    void fullFlow() {
        // 1. Admin lập phiếu: 20 thùng theo báo giá (19.5 làm tròn lên) + 2 xe đẩy thêm tay
        MaterialSlipResponse created = materialSlipService.create(booking.getId(), CreateMaterialSlipRequest.builder()
                .lines(List.of(new MaterialSlipLineRequest(boxId, 20), new MaterialSlipLineRequest(trolleyId, 2)))
                .build(), adminId);
        endRequest();
        assertThat(created.status()).isEqualTo(MaterialSlipStatus.PREPARED);
        assertThat(stock(boxId)).isEqualTo(boxStock - 20);
        assertThat(stock(trolleyId)).isEqualTo(trolleyStock - 2);
        assertThat(materialSlipLookupService.isSlipReturned(booking.getId())).isFalse();

        // 2. Leader nhận: không ghi sổ, chuyến chuyển MATERIALS_PICKED
        MaterialSlipResponse received = receiveAssigned(created.id());
        endRequest();
        assertThat(received.status()).isEqualTo(MaterialSlipStatus.RECEIVED);
        assertThat(received.lines()).hasSize(2);
        verify(movingTripAccess).markMaterialsPicked(booking.getId(), leaderId);
        assertThat(stock(boxId)).isEqualTo(boxStock - 20);

        // 3. Leader khai trả: còn 6 thùng, 1 xe đẩy (mất 1). Chưa nhập kho
        MaterialSlipResponse declared = fieldMaterialSlipService.declareReturn(created.id(),
                ReturnMaterialSlipRequest.builder()
                        .lines(List.of(new MaterialSlipReturnLineRequest(lineId(created, boxId), 6),
                                new MaterialSlipReturnLineRequest(lineId(created, trolleyId), 1)))
                        .note("1 xe đẩy gãy bánh, bỏ lại").build(),
                leaderId);
        endRequest();
        assertThat(declared.status()).isEqualTo(MaterialSlipStatus.RETURN_PENDING);
        assertThat(stock(boxId)).isEqualTo(boxStock - 20);

        // 4. Admin kiểm nhận theo số Leader khai: RETURN +6 thùng, +1 xe đẩy
        MaterialSlipResponse returned = materialSlipService.confirmReturn(created.id(),
                new ConfirmMaterialSlipReturnRequest(), adminId);
        endRequest();
        assertThat(returned.status()).isEqualTo(MaterialSlipStatus.RETURNED);
        assertThat(returned.note()).endsWith("[LEADER_TRA][user#" + leaderId + "] 1 xe đẩy gãy bánh, bỏ lại");
        assertThat(stock(boxId)).isEqualTo(boxStock - 14);
        assertThat(stock(trolleyId)).isEqualTo(trolleyStock - 1);
        assertThat(materialSlipLookupService.isSlipReturned(booking.getId())).isTrue();

        Map<String, Object> slipRow = jdbc.queryForMap(
                "SELECT status, created_by, received_by, returned_by FROM material_slips WHERE id = ?", created.id());
        assertThat(slipRow.get("status")).isEqualTo("RETURNED");
        assertThat(((Number) slipRow.get("created_by")).longValue()).isEqualTo(adminId);
        assertThat(((Number) slipRow.get("received_by")).longValue()).isEqualTo(leaderId);
        assertThat(((Number) slipRow.get("returned_by")).longValue()).isEqualTo(adminId);

        List<Map<String, Object>> txns = jdbc.queryForList(
                "SELECT inventory_item_id, txn_type, delta, stock_after, booking_id FROM inventory_transactions "
                        + "WHERE slip_id = ? ORDER BY id", created.id());
        assertThat(txns).extracting(r -> r.get("txn_type") + ":" + r.get("inventory_item_id") + ":" + r.get("delta"))
                .containsExactly(
                        "OUT:" + Math.min(boxId, trolleyId) + ":" + (boxId < trolleyId ? -20 : -2),
                        "OUT:" + Math.max(boxId, trolleyId) + ":" + (boxId < trolleyId ? -2 : -20),
                        "RETURN:" + Math.min(boxId, trolleyId) + ":" + (boxId < trolleyId ? 6 : 1),
                        "RETURN:" + Math.max(boxId, trolleyId) + ":" + (boxId < trolleyId ? 1 : 6));
        assertThat(txns).allSatisfy(r ->
                assertThat(((Number) r.get("booking_id")).intValue()).isEqualTo(booking.getId()));
        assertThat(txns).filteredOn(r -> ((Number) r.get("inventory_item_id")).intValue() == boxId)
                .extracting(r -> ((Number) r.get("stock_after")).intValue())
                .containsExactly(boxStock - 20, boxStock - 14);
    }

    @Test
    @DisplayName("Lập phiếu từ báo giá (không gửi lines): 19.5 thùng → issued 20")
    void createFromQuotation() {
        MaterialSlipResponse created = materialSlipService.create(booking.getId(), null, adminId);
        endRequest();

        assertThat(created.lines()).singleElement().satisfies(line -> {
            assertThat(line.inventoryItemId()).isEqualTo(boxId);
            assertThat(line.issued()).isEqualTo(20);
        });
        assertThat(stock(boxId)).isEqualTo(boxStock - 20);
    }

    @Test
    @DisplayName("Thiếu tồn khi lập phiếu: ERR_INVENTORY_INSUFFICIENT, không có phiếu, không giao dịch, tồn giữ nguyên")
    void insufficientStock() {
        CreateMaterialSlipRequest request = CreateMaterialSlipRequest.builder()
                .lines(List.of(new MaterialSlipLineRequest(boxId, 5),
                        new MaterialSlipLineRequest(trolleyId, trolleyStock + 1)))
                .build();

        assertThatThrownBy(() -> materialSlipService.create(booking.getId(), request, adminId))
                .isInstanceOf(AppException.class)
                .extracting("errorCode").isEqualTo(ErrorCode.ERR_INVENTORY_INSUFFICIENT);

        assertThat(stock(boxId)).isEqualTo(boxStock);
        assertThat(stock(trolleyId)).isEqualTo(trolleyStock);
        assertThat(jdbc.queryForObject("SELECT count(*) FROM material_slips WHERE booking_id = ?",
                Integer.class, booking.getId())).isZero();
        assertThat(jdbc.queryForObject("SELECT count(*) FROM inventory_transactions WHERE booking_id = ?",
                Integer.class, booking.getId())).isZero();
    }

    @Test
    @DisplayName("Lập phiếu lần hai cho cùng đơn → ERR_SLIP_ALREADY_EXISTS")
    void secondSlipRejected() {
        materialSlipService.create(booking.getId(), null, adminId);
        endRequest();

        assertThatThrownBy(() -> materialSlipService.create(booking.getId(), null, adminId))
                .isInstanceOf(AppException.class)
                .extracting("errorCode").isEqualTo(ErrorCode.ERR_SLIP_ALREADY_EXISTS);
    }

    @Test
    @DisplayName("Người không phải Leader nhận hàng → ERR_SLIP_NOT_LEADER")
    void notLeaderRejected() {
        MaterialSlipResponse created = materialSlipService.create(booking.getId(), null, adminId);
        endRequest();
        when(movingTripAccess.isLeader(eq(booking.getId()), eq(adminId))).thenReturn(false);

        assertThatThrownBy(() -> fieldMaterialSlipService.receive(created.id(), adminId))
                .isInstanceOf(AppException.class)
                .extracting("errorCode").isEqualTo(ErrorCode.ERR_SLIP_NOT_LEADER);
        verify(movingTripAccess, never()).markMaterialsPicked(anyInt(), anyLong());
    }

    @Test
    @DisplayName("Lập → sửa dòng → nhận → xuất thêm → khai trả → kiểm nhận (Admin đếm lại): tồn khớp từng bước")
    void flowWithEditAndAdditionalIssue() {
        MaterialSlipResponse created = materialSlipService.create(booking.getId(), CreateMaterialSlipRequest.builder()
                .lines(List.of(new MaterialSlipLineRequest(boxId, 20), new MaterialSlipLineRequest(trolleyId, 2)))
                .note("giao trước 8h").build(), adminId);
        endRequest();

        // Sửa: thùng 20 → 15, bỏ xe đẩy
        MaterialSlipResponse edited = materialSlipService.replaceLines(created.id(), MaterialSlipLinesRequest.builder()
                .lines(List.of(new MaterialSlipLineRequest(boxId, 15))).build(), adminId);
        endRequest();
        assertThat(edited.lines()).singleElement().extracting(MaterialSlipLineResponse::issued).isEqualTo(15);
        assertThat(stock(boxId)).isEqualTo(boxStock - 15);
        assertThat(stock(trolleyId)).isEqualTo(trolleyStock);

        receiveAssigned(created.id());
        endRequest();

        // Xuất thêm 5 thùng (tăng dòng cũ) và 1 xe đẩy (dòng mới)
        MaterialSlipResponse more = materialSlipService.issueAdditional(created.id(), MaterialSlipLinesRequest.builder()
                .lines(List.of(new MaterialSlipLineRequest(boxId, 5), new MaterialSlipLineRequest(trolleyId, 1)))
                .build(), adminId);
        endRequest();
        assertThat(more.lines()).hasSize(2);
        assertThat(stock(boxId)).isEqualTo(boxStock - 20);
        assertThat(stock(trolleyId)).isEqualTo(trolleyStock - 1);

        fieldMaterialSlipService.declareReturn(created.id(), ReturnMaterialSlipRequest.builder()
                .lines(List.of(new MaterialSlipReturnLineRequest(lineId(more, boxId), 8),
                        new MaterialSlipReturnLineRequest(lineId(more, trolleyId), 1)))
                .build(), leaderId);
        endRequest();

        // Admin đếm ra xe đẩy bị hỏng: không có biên bản thì không qua dù phiếu có ghi chú lúc lập
        ConfirmMaterialSlipReturnRequest recount = ConfirmMaterialSlipReturnRequest.builder()
                .lines(List.of(new MaterialSlipReturnLineRequest(lineId(more, boxId), 8),
                        new MaterialSlipReturnLineRequest(lineId(more, trolleyId), 0)))
                .build();
        assertThatThrownBy(() -> materialSlipService.confirmReturn(created.id(), recount, adminId))
                .isInstanceOf(AppException.class)
                .extracting("errorCode").isEqualTo(ErrorCode.ERR_SLIP_RETURN_MISMATCH);
        entityManager.clear();

        recount.setNote("Xe đẩy gãy trục");
        MaterialSlipResponse returned = materialSlipService.confirmReturn(created.id(), recount, adminId);
        endRequest();
        assertThat(returned.status()).isEqualTo(MaterialSlipStatus.RETURNED);
        assertThat(returned.note()).contains("[LAP_PHIEU]", "giao trước 8h", "[KIEM_NHAN]", "Xe đẩy gãy trục");
        assertThat(stock(boxId)).isEqualTo(boxStock - 12);
        assertThat(stock(trolleyId)).isEqualTo(trolleyStock - 1);

        assertThat(jdbc.queryForList("SELECT txn_type || ':' || delta FROM inventory_transactions "
                + "WHERE slip_id = ? AND inventory_item_id = ? ORDER BY id", String.class, created.id(), boxId))
                .containsExactly("OUT:-20", "RETURN:5", "OUT:-5", "RETURN:8");
        assertThat(jdbc.queryForList("SELECT txn_type || ':' || delta FROM inventory_transactions "
                + "WHERE slip_id = ? AND inventory_item_id = ? ORDER BY id", String.class, created.id(), trolleyId))
                .containsExactly("OUT:-2", "RETURN:2", "OUT:-1");
    }

    @Test
    @DisplayName("Đơn chưa xếp đủ đội: Leader không nhận hàng được, phiếu và chuyến giữ nguyên")
    void receiveBeforeTeamComplete_Rejected() {
        MaterialSlipResponse created = materialSlipService.create(booking.getId(), null, adminId);
        endRequest();

        assertThatThrownBy(() -> fieldMaterialSlipService.receive(created.id(), leaderId))
                .isInstanceOf(AppException.class)
                .extracting("errorCode").isEqualTo(ErrorCode.ERR_SLIP_INVALID_STATUS);
        verify(movingTripAccess, never()).markMaterialsPicked(anyInt(), anyLong());
        assertThat(materialSlipService.getById(created.id()).status()).isEqualTo(MaterialSlipStatus.PREPARED);
    }

    @Test
    @DisplayName("Đơn hủy khi Leader đang giữ hàng: Admin đếm và kiểm nhận thẳng, hàng về kho")
    void cancelledWhileHeld_AdminConfirmsReturn() {
        MaterialSlipResponse created = materialSlipService.create(booking.getId(), CreateMaterialSlipRequest.builder()
                .lines(List.of(new MaterialSlipLineRequest(boxId, 10), new MaterialSlipLineRequest(trolleyId, 2)))
                .build(), adminId);
        receiveAssigned(created.id());
        ConfirmMaterialSlipReturnRequest all = ConfirmMaterialSlipReturnRequest.builder()
                .lines(List.of(new MaterialSlipReturnLineRequest(lineId(created, boxId), 10),
                        new MaterialSlipReturnLineRequest(lineId(created, trolleyId), 2)))
                .build();
        // Đơn chưa hủy thì vẫn phải chờ Leader khai trả
        assertThatThrownBy(() -> materialSlipService.confirmReturn(created.id(), all, adminId))
                .isInstanceOf(AppException.class)
                .extracting("errorCode").isEqualTo(ErrorCode.ERR_SLIP_INVALID_STATUS);

        setBookingStatus("CANCELLED");
        MaterialSlipResponse returned = materialSlipService.confirmReturn(created.id(), all, adminId);
        endRequest();

        assertThat(returned.status()).isEqualTo(MaterialSlipStatus.RETURNED);
        assertThat(stock(boxId)).isEqualTo(boxStock);
        assertThat(stock(trolleyId)).isEqualTo(trolleyStock);
    }

    @Test
    @DisplayName("Xuất thêm dụng cụ sau khi Leader đã khai trả: phải đếm lại dòng đó, không tự coi là mất")
    void additionalIssueAfterDeclare_RequiresRecount() {
        MaterialSlipResponse created = materialSlipService.create(booking.getId(), CreateMaterialSlipRequest.builder()
                .lines(List.of(new MaterialSlipLineRequest(trolleyId, 2))).build(), adminId);
        receiveAssigned(created.id());
        endRequest();
        fieldMaterialSlipService.declareReturn(created.id(), ReturnMaterialSlipRequest.builder()
                .lines(List.of(new MaterialSlipReturnLineRequest(lineId(created, trolleyId), 2))).build(), leaderId);
        endRequest();
        materialSlipService.issueAdditional(created.id(), MaterialSlipLinesRequest.builder()
                .lines(List.of(new MaterialSlipLineRequest(trolleyId, 1))).build(), adminId);
        endRequest();

        assertThatThrownBy(() -> materialSlipService.confirmReturn(created.id(),
                new ConfirmMaterialSlipReturnRequest(), adminId))
                .isInstanceOf(AppException.class)
                .extracting("errorCode").isEqualTo(ErrorCode.ERR_SLIP_RETURN_MISMATCH);
        assertThat(stock(trolleyId)).isEqualTo(trolleyStock - 3);
    }

    @Test
    @DisplayName("Đơn chờ lập phiếu: có trong danh sách trước khi lập, mất khỏi danh sách sau khi lập")
    void pendingBookings() {
        assertThat(materialSlipService.findPendingBookings(PageRequest.of(0, 500)).getItems())
                .extracting("bookingId").contains(booking.getId());

        materialSlipService.create(booking.getId(), null, adminId);
        endRequest();

        assertThat(materialSlipService.findPendingBookings(PageRequest.of(0, 500)).getItems())
                .extracting("bookingId").doesNotContain(booking.getId());
        assertThat(materialSlipService.getByBooking(booking.getId()).status()).isEqualTo(MaterialSlipStatus.PREPARED);
    }

    private void quoteLines(EffectiveQuotation.Line... lines) {
        when(quotationLookupService.findEffective(booking.getId())).thenReturn(Optional.of(
                EffectiveQuotation.builder().id(1).bookingId(booking.getId()).lines(List.of(lines)).build()));
    }

    @Test
    @DisplayName("needsPickup: báo giá có vật tư trong kho → đội chờ phiếu, kể cả khi Admin chưa lập")
    void needsPickup_quotationHasStockedMaterial() {
        assertThat(materialSlipLookupService.hasSlip(booking.getId())).isFalse();
        assertThat(materialSlipLookupService.needsPickup(booking.getId())).isTrue();
    }

    @Test
    @DisplayName("needsPickup: báo giá không có vật tư, hoặc chỉ có vật tư ngoài danh mục → bỏ bước nhận vật tư")
    void needsPickup_nothingFromStock() {
        quoteLines(EffectiveQuotation.Line.builder().category(QuoteItemCategory.LABOR).serviceId(boxServiceId)
                .quantity(BigDecimal.ONE).build());
        assertThat(materialSlipLookupService.needsPickup(booking.getId())).isFalse();

        quoteLines(EffectiveQuotation.Line.builder().category(QuoteItemCategory.MATERIAL).itemName("Màng co khách tự chọn")
                .quantity(BigDecimal.ONE).build());
        assertThat(materialSlipLookupService.needsPickup(booking.getId())).isFalse();
        // Khớp với màn hình Admin: không có dòng nào để lập phiếu
        assertThat(materialSlipService.suggest(booking.getId()).lines()).isEmpty();
    }

    @Test
    @DisplayName("needsPickup: báo giá không có vật tư nhưng Admin đã lập phiếu dụng cụ → vẫn phải nhận")
    void needsPickup_toolOnlySlip() {
        quoteLines();
        CreateMaterialSlipRequest request = new CreateMaterialSlipRequest();
        MaterialSlipLineRequest line = new MaterialSlipLineRequest();
        line.setInventoryItemId(trolleyId);
        line.setQuantity(1);
        request.setLines(List.of(line));
        materialSlipService.create(booking.getId(), request, adminId);

        assertThat(materialSlipLookupService.needsPickup(booking.getId())).isTrue();
    }
}
