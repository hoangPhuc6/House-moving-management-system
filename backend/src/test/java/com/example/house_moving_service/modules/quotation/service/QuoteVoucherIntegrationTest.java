package com.example.house_moving_service.modules.quotation.service;

import com.example.house_moving_service.common.exception.AppException;
import com.example.house_moving_service.common.exception.ErrorCode;
import com.example.house_moving_service.modules.booking.entity.Booking;
import com.example.house_moving_service.modules.booking.entity.BookingRoute;
import com.example.house_moving_service.modules.booking.enums.BookingStatus;
import com.example.house_moving_service.modules.booking.enums.HouseType;
import com.example.house_moving_service.modules.booking.enums.ServiceMode;
import com.example.house_moving_service.modules.identity.entity.Customer;
import com.example.house_moving_service.modules.pricing.engine.model.PricingInput;
import com.example.house_moving_service.modules.pricing.engine.model.QuoteChanges;
import com.example.house_moving_service.modules.pricing.enums.QuoteItemCategory;
import com.example.house_moving_service.modules.quotation.dto.request.CreateQuoteRequest;
import com.example.house_moving_service.modules.quotation.dto.response.QuotationResponse;
import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;

/**
 * D-08 trên DB thật (Flyway + seed): voucher và bookings.voucher_id chèn bằng SQL (Q-09 chưa có phần nhận mã lúc
 * đặt đơn); lập báo giá rồi đối chiếu quotations.discount_amount, final_amount. Phần khảo sát (M4) được mock.
 * Rollback sau mỗi test.
 */
@SpringBootTest
@Transactional
class QuoteVoucherIntegrationTest {

    @MockitoBean private SurveyCompletionChecker surveyCompletionChecker;
    @MockitoBean private SurveyQuoteGateway surveyQuoteGateway;

    @Autowired private QuoteService quoteService;
    @Autowired private QuoteRevisionService quoteRevisionService;
    @Autowired private EntityManager entityManager;
    @Autowired private JdbcTemplate jdbc;

    private Long ownerId;
    private Long staffUserId;
    private Integer bookingId;

    @BeforeEach
    void setUp() {
        when(surveyCompletionChecker.isLatestSurveyCompleted(any())).thenReturn(true);
        when(surveyQuoteGateway.isLatestSurveyor(any(), any())).thenReturn(true);
        // Không có lần khảo sát thật: báo giá không gắn survey_id
        when(surveyQuoteGateway.submitLatestSurvey(any(), any())).thenReturn(null);
        Long customerUserId = jdbc.queryForObject("SELECT id FROM users WHERE email = 'lan.nguyen@gmail.com'", Long.class);
        ownerId = jdbc.queryForObject("SELECT id FROM customers WHERE user_id = ?", Long.class, customerUserId);
        staffUserId = jdbc.queryForObject("""
                SELECT ur.user_id FROM user_roles ur JOIN roles r ON r.id = ur.role_id
                WHERE r.code = 'STAFF' ORDER BY ur.user_id LIMIT 1""", Long.class);

        Booking booking = Booking.builder()
                .bookingCode("BK-M5-VOUCHER")
                .customer(entityManager.getReference(Customer.class, ownerId))
                .serviceMode(ServiceMode.FULL_PACKAGE)
                .status(BookingStatus.NEW_PENDING_SURVEY)
                .desiredStartAt(LocalDateTime.of(2030, 3, 1, 8, 0))
                .contactName("Anh Hùng")
                .contactPhone("0901234567")
                .build();
        entityManager.persist(booking);
        entityManager.persist(BookingRoute.builder()
                .booking(booking)
                .pickupProvince("TP. Hồ Chí Minh").pickupWard("Phường Sài Gòn").pickupStreet("123 Lê Lợi")
                .pickupAddress("123 Lê Lợi, Phường Sài Gòn, TP. Hồ Chí Minh")
                .pickupHouseType(HouseType.GROUND_FLOOR)
                .dropoffProvince("TP. Hồ Chí Minh").dropoffWard("Phường Bàn Cờ").dropoffStreet("456 CMT8")
                .dropoffAddress("456 CMT8, Phường Bàn Cờ, TP. Hồ Chí Minh")
                .dropoffHouseType(HouseType.APARTMENT).dropoffFloor(5)
                .estimatedDistanceKm(new BigDecimal("14.30"))
                .depotToPickupKm(new BigDecimal("6.20"))
                .depotToDropoffKm(new BigDecimal("12.60"))
                .build());
        entityManager.flush();
        bookingId = booking.getId();
    }

    /** Chèn voucher và gán vào đơn bằng SQL, như Q-09 sẽ làm lúc đặt đơn. */
    private void holdVoucher(String type, String value, String max, String minOrder) {
        Integer voucherId = jdbc.queryForObject("""
                INSERT INTO vouchers (code, name, discount_type, discount_value, max_discount_amount, min_order_value,
                                      service_mode, starts_at, ends_at, created_at)
                VALUES ('D08TEST', 'Voucher test D-08', ?, ?, ?, ?, 'FULL_PACKAGE',
                        now() - interval '1 day', now() + interval '30 day', now())
                RETURNING id""", Integer.class,
                type, new BigDecimal(value), max == null ? null : new BigDecimal(max), new BigDecimal(minOrder));
        jdbc.update("UPDATE bookings SET voucher_id = ? WHERE id = ?", voucherId, bookingId);
        // Đơn đã nằm trong persistence context: đọc lại để thấy voucher_id
        entityManager.clear();
    }

    private CreateQuoteRequest request() {
        Integer vehicleTypeId = jdbc.queryForObject("SELECT id FROM vehicle_types WHERE capacity_tons = 2.00", Integer.class);
        Integer packing = jdbc.queryForObject("""
                SELECT s.id FROM services s JOIN service_types t ON t.id = s.service_type_id
                WHERE t.code = 'PACKING' ORDER BY s.id LIMIT 1""", Integer.class);
        return CreateQuoteRequest.builder()
                .vehicles(List.of(new CreateQuoteRequest.VehicleLine(vehicleTypeId, 1)))
                .workers(3)
                .estimatedHours(new BigDecimal("5"))
                .floorsFrom(0).floorsTo(5)
                .materials(List.of(new CreateQuoteRequest.ServiceLine(packing, new BigDecimal("10"), null)))
                .note("Ghi chú cho khách")
                .build();
    }

    private Map<String, Object> quotationRow(Integer quotationId) {
        entityManager.flush();
        return jdbc.queryForMap(
                "SELECT amount, discount_amount, final_amount, deposit_required, note FROM quotations WHERE id = ?",
                quotationId);
    }

    private static BigDecimal money(Map<String, Object> row, String column) {
        return (BigDecimal) row.get(column);
    }

    private static BigDecimal tenPercentCapped(BigDecimal amount, String cap) {
        return amount.multiply(new BigDecimal("0.1")).setScale(0, RoundingMode.HALF_UP).min(new BigDecimal(cap));
    }

    @Test
    @DisplayName("Voucher 10% trần 100.000: quotations.discount_amount theo voucher, final_amount = amount − giảm, nhật ký ghi mã")
    void createQuote_PercentVoucher() {
        holdVoucher("PERCENTAGE", "10", "100000", "0");

        QuotationResponse v1 = quoteService.createQuote(bookingId, request(), staffUserId);

        Map<String, Object> row = quotationRow(v1.getId());
        BigDecimal amount = money(row, "amount");
        BigDecimal expected = tenPercentCapped(amount, "100000");
        assertThat(expected).isPositive();
        assertThat(money(row, "discount_amount")).isEqualByComparingTo(expected);
        assertThat(money(row, "final_amount")).isEqualByComparingTo(amount.subtract(expected));
        assertThat(money(row, "deposit_required")).isLessThan(money(row, "final_amount"));
        assertThat(row.get("note")).isEqualTo("Ghi chú cho khách");
        assertThat(jdbc.queryForObject("""
                SELECT detail FROM booking_audit_logs WHERE booking_id = ? AND action = 'QUOTE_SENT'""",
                String.class, bookingId)).contains("voucher D08TEST: giảm");
    }

    @Test
    @DisplayName("Voucher cố định, tổng chưa đạt min_order_value → discount_amount = 0, final_amount = amount, ghi chú có lý do")
    void createQuote_BelowMinOrder() {
        holdVoucher("FIXED_AMOUNT", "200000", null, "999999999");

        QuotationResponse v1 = quoteService.createQuote(bookingId, request(), staffUserId);

        Map<String, Object> row = quotationRow(v1.getId());
        assertThat(money(row, "discount_amount")).isZero();
        assertThat(money(row, "final_amount")).isEqualByComparingTo(money(row, "amount"));
        assertThat((String) row.get("note")).contains("Voucher D08TEST không được áp");
    }

    @Test
    @DisplayName("Đơn có voucher mà Admin / Điều phối nhập giảm tay → 3014")
    void createQuote_ManualDiscountRejected() {
        holdVoucher("FIXED_AMOUNT", "200000", null, "0");
        Long adminId = jdbc.queryForObject("SELECT id FROM users WHERE email = 'trang.pt@moveflow.vn'", Long.class);
        CreateQuoteRequest withDiscount = request();
        withDiscount.setDiscountAmount(new BigDecimal("50000"));

        assertThatThrownBy(() -> quoteService.createQuote(bookingId, withDiscount, adminId))
                .isInstanceOf(AppException.class)
                .hasFieldOrPropertyWithValue("errorCode", ErrorCode.ERR_PRICE_DISCOUNT_INVALID);
    }

    @Test
    @DisplayName("Bản phát sinh: thêm khoản 500.000 → giảm 10% tính lại trên tổng mới (trần 1.000.000), cọc giữ, bản cũ không đổi")
    void revise_RecomputesDiscount() {
        holdVoucher("PERCENTAGE", "10", "1000000", "0");
        QuotationResponse v1 = quoteService.createQuote(bookingId, request(), staffUserId);
        quoteService.acceptQuotation(bookingId, v1.getId(), ownerId);
        Map<String, Object> before = quotationRow(v1.getId());
        jdbc.update("UPDATE bookings SET status = 'ASSIGNED' WHERE id = ?", bookingId);
        entityManager.clear();

        QuotationResponse v2 = quoteRevisionService.revise(bookingId, QuoteChanges.builder()
                .offCatalog(List.of(PricingInput.OffCatalogItem.builder().name("Thêm chuyến")
                        .category(QuoteItemCategory.SURCHARGE).quantity(BigDecimal.ONE)
                        .unitPrice(new BigDecimal("500000")).note("Khách thêm tủ lớn").build()))
                .build(), staffUserId, null);

        Map<String, Object> row = quotationRow(v2.getId());
        BigDecimal amount = money(row, "amount");
        assertThat(amount).isEqualByComparingTo(money(before, "amount").add(new BigDecimal("500000")));
        BigDecimal expected = tenPercentCapped(amount, "1000000");
        assertThat(money(row, "discount_amount")).isEqualByComparingTo(expected)
                .isGreaterThan(money(before, "discount_amount"));
        assertThat(money(row, "final_amount")).isEqualByComparingTo(amount.subtract(expected));
        assertThat(money(row, "deposit_required")).isEqualByComparingTo(money(before, "deposit_required"));
        // Số đã gửi khách là snapshot: version cũ giữ nguyên
        assertThat(money(quotationRow(v1.getId()), "discount_amount"))
                .isEqualByComparingTo(money(before, "discount_amount"));
    }
}
