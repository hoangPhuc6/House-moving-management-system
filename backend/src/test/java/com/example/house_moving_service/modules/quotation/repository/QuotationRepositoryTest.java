package com.example.house_moving_service.modules.quotation.repository;

import com.example.house_moving_service.modules.booking.entity.Booking;
import com.example.house_moving_service.modules.booking.enums.BookingStatus;
import com.example.house_moving_service.modules.booking.enums.ServiceMode;
import com.example.house_moving_service.modules.booking.repository.BookingRepository;
import com.example.house_moving_service.modules.identity.entity.Customer;
import com.example.house_moving_service.modules.identity.entity.User;
import com.example.house_moving_service.modules.pricing.enums.QuoteItemCategory;
import com.example.house_moving_service.modules.quotation.entity.Quotation;
import com.example.house_moving_service.modules.quotation.entity.QuotationItem;
import com.example.house_moving_service.modules.quotation.enums.QuotationStatus;
import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.EnumSet;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * Bảng quotations / quotation_items trên PostgreSQL thật (Flyway V1–V3). Đơn tạo mới trong từng test (rollback sau test),
 * khách lấy bằng SQL từ seed (lan.nguyen).
 */
@SpringBootTest
@Transactional
class QuotationRepositoryTest {

    private static final LocalDateTime NOW = LocalDateTime.of(2030, 3, 1, 9, 0);

    @Autowired private QuotationRepository quotationRepository;
    @Autowired private QuotationItemRepository quotationItemRepository;
    @Autowired private BookingRepository bookingRepository;
    @Autowired private JdbcTemplate jdbc;
    @Autowired private EntityManager entityManager;

    private Long customerUserId;
    private Long customerId;
    private int seq;

    @BeforeEach
    void setUp() {
        customerUserId = jdbc.queryForObject("SELECT id FROM users WHERE email = 'lan.nguyen@gmail.com'", Long.class);
        customerId = jdbc.queryForObject("SELECT id FROM customers WHERE user_id = ?", Long.class, customerUserId);
    }

    private Booking booking(BookingStatus status) {
        return bookingRepository.save(Booking.builder()
                .bookingCode("BK-QREPO-" + (++seq))
                .customer(entityManager.getReference(Customer.class, customerId))
                .serviceMode(ServiceMode.FULL_PACKAGE)
                .status(status)
                .desiredStartAt(NOW.plusDays(5))
                .contactName("Anh Hùng")
                .contactPhone("0901234567")
                .build());
    }

    private Quotation quotation(Booking booking, int version, QuotationStatus status, LocalDateTime validUntil) {
        return Quotation.builder()
                .booking(booking)
                .version(version)
                .status(status)
                .amount(new BigDecimal("2000000"))
                .discountAmount(new BigDecimal("100000"))
                .finalAmount(new BigDecimal("1900000"))
                .depositRequired(new BigDecimal("570000"))
                .estimatedHours(new BigDecimal("4.5"))
                .validUntil(validUntil)
                .build();
    }

    @Test
    @DisplayName("Lưu / đọc đủ cột mới: cọc, giờ, căn cứ, người lập; dòng có category, quantity thập phân, khoản ngoài bảng giá, đọc lại theo id tăng dần")
    void saveAndRead_AllColumns() {
        Booking booking = booking(BookingStatus.SURVEYED_PENDING_CONFIRM);
        Quotation quotation = quotation(booking, 1, QuotationStatus.SENT, NOW.plusHours(24));
        quotation.setDistanceKm(new BigDecimal("14"));
        quotation.setDepotToPickupKm(new BigDecimal("6"));
        quotation.setDepotToDropoffKm(new BigDecimal("12"));
        quotation.setServiceRadiusKm(new BigDecimal("20"));
        quotation.setWorkers(3);
        quotation.setFloorsFrom(2);
        quotation.setFloorsTo(0);
        quotation.setAlleyFromM(30);
        quotation.setAlleyToM(0);
        quotation.setCreatedBy(entityManager.getReference(User.class, customerUserId));
        quotation.addItem(QuotationItem.builder().category(QuoteItemCategory.VEHICLE).vehicleTypeId(vehicleTypeId())
                .itemName("Xe tải 2 tấn").unit("xe").quantity(BigDecimal.ONE).unitPrice(new BigDecimal("380000"))
                .lineAmount(new BigDecimal("380000")).note("14 km: 10 × 30.000 + 4 × 20.000").build());
        quotation.addItem(QuotationItem.builder().category(QuoteItemCategory.LABOR).serviceId(serviceId("LABOR"))
                .itemName("Nhân công").unit("người").quantity(new BigDecimal("4.5")).unitPrice(new BigDecimal("100000"))
                .lineAmount(new BigDecimal("450000")).build());
        quotation.addItem(QuotationItem.builder().category(QuoteItemCategory.SURCHARGE).itemName("Khiêng piano")
                .quantity(BigDecimal.ONE).unitPrice(new BigDecimal("300000")).lineAmount(new BigDecimal("300000"))
                .offCatalog(true).note("Đàn piano đứng, 4 người khiêng").build());
        Integer id = quotationRepository.saveAndFlush(quotation).getId();
        entityManager.clear();

        Quotation read = quotationRepository.findById(id).orElseThrow();
        assertThat(read.getStatus()).isEqualTo(QuotationStatus.SENT);
        assertThat(read.getDepositRequired()).isEqualByComparingTo("570000");
        assertThat(read.getEstimatedHours()).isEqualByComparingTo("4.5");
        assertThat(read.getServiceRadiusKm()).isEqualByComparingTo("20");
        assertThat(read.getWorkers()).isEqualTo(3);
        assertThat(read.getAlleyFromM()).isEqualTo(30);
        assertThat(read.getCreatedBy().getId()).isEqualTo(customerUserId);
        assertThat(read.getCreatedAt()).isNotNull();

        List<QuotationItem> items = quotationItemRepository.findAllByQuotationIdOrderByIdAsc(id);
        assertThat(items).extracting(QuotationItem::getCategory)
                .containsExactly(QuoteItemCategory.VEHICLE, QuoteItemCategory.LABOR, QuoteItemCategory.SURCHARGE);
        assertThat(items.get(1).getQuantity()).isEqualByComparingTo("4.5");
        assertThat(items.get(2).isOffCatalog()).isTrue();
        assertThat(items.get(2).getServiceId()).isNull();
        // Quan hệ items của Quotation cũng theo id tăng dần
        assertThat(read.getItems()).extracting(QuotationItem::getId).isSorted();
    }

    @Test
    @DisplayName("Mặc định khi lưu: trạng thái SENT, giảm giá 0")
    void prePersist_Defaults() {
        Quotation quotation = quotation(booking(BookingStatus.SURVEYED_PENDING_CONFIRM), 1, null, null);
        quotation.setDiscountAmount(null);

        Quotation saved = quotationRepository.saveAndFlush(quotation);

        assertThat(saved.getStatus()).isEqualTo(QuotationStatus.SENT);
        assertThat(saved.getDiscountAmount()).isEqualByComparingTo("0");
    }

    @Test
    @DisplayName("Unique (booking_id, version): trùng version → vi phạm")
    void duplicateVersion_Violation() {
        Booking booking = booking(BookingStatus.SURVEYED_PENDING_CONFIRM);
        quotationRepository.saveAndFlush(quotation(booking, 1, QuotationStatus.SUPERSEDED, null));

        assertThatThrownBy(() -> quotationRepository.saveAndFlush(quotation(booking, 1, QuotationStatus.SENT, null)))
                .isInstanceOf(DataIntegrityViolationException.class);
    }

    @Test
    @DisplayName("findMaxVersion, findTopByBookingIdAndStatus (bản ACCEPTED mới nhất), existsByBookingIdAndStatusIn")
    void versionQueries() {
        Booking booking = booking(BookingStatus.IN_TRANSIT);
        assertThat(quotationRepository.findMaxVersion(booking.getId())).isZero();
        quotationRepository.saveAndFlush(quotation(booking, 1, QuotationStatus.SUPERSEDED, null));
        quotationRepository.saveAndFlush(quotation(booking, 2, QuotationStatus.ACCEPTED, null));
        quotationRepository.saveAndFlush(quotation(booking, 3, QuotationStatus.REJECTED, null));

        assertThat(quotationRepository.findMaxVersion(booking.getId())).isEqualTo(3);
        assertThat(quotationRepository.findTopByBookingIdAndStatusOrderByVersionDesc(booking.getId(),
                QuotationStatus.ACCEPTED)).get().extracting(Quotation::getVersion).isEqualTo(2);
        assertThat(quotationRepository.existsByBookingIdAndStatusIn(booking.getId(),
                EnumSet.of(QuotationStatus.SENT))).isFalse();
    }

    @Test
    @DisplayName("Tìm đơn có báo giá quá hạn: SENT quá hạn mọi đơn; ACCEPTED / REJECTED quá hạn chỉ đơn chờ cọc; valid_until = now hoặc null không tính")
    void findBookingIdsWithOverdueQuotations() {
        Booking pendingSent = booking(BookingStatus.SURVEYED_PENDING_CONFIRM);
        quotationRepository.save(quotation(pendingSent, 1, QuotationStatus.SENT, NOW.minusMinutes(1)));
        Booking pendingAccepted = booking(BookingStatus.SURVEYED_PENDING_CONFIRM);
        quotationRepository.save(quotation(pendingAccepted, 1, QuotationStatus.ACCEPTED, NOW.minusHours(2)));
        Booking deposited = booking(BookingStatus.QUOTED_PENDING_SCHEDULE);
        quotationRepository.save(quotation(deposited, 1, QuotationStatus.ACCEPTED, NOW.minusDays(2)));
        Booking boundary = booking(BookingStatus.SURVEYED_PENDING_CONFIRM);
        quotationRepository.save(quotation(boundary, 1, QuotationStatus.SENT, NOW));
        Booking revision = booking(BookingStatus.IN_TRANSIT);
        quotationRepository.save(quotation(revision, 2, QuotationStatus.SENT, null));
        Booking pendingRejected = booking(BookingStatus.SURVEYED_PENDING_CONFIRM);
        quotationRepository.save(quotation(pendingRejected, 1, QuotationStatus.REJECTED, NOW.minusMinutes(5)));
        Booking depositedRejected = booking(BookingStatus.ASSIGNED);
        quotationRepository.save(quotation(depositedRejected, 2, QuotationStatus.REJECTED, NOW.minusDays(1)));
        quotationRepository.flush();

        List<Integer> ids = quotationRepository.findBookingIdsWithOverdueQuotations(NOW, QuotationStatus.SENT,
                EnumSet.of(QuotationStatus.ACCEPTED, QuotationStatus.REJECTED), BookingStatus.SURVEYED_PENDING_CONFIRM);

        assertThat(ids).contains(pendingSent.getId(), pendingAccepted.getId(), pendingRejected.getId())
                .doesNotContain(deposited.getId(), boundary.getId(), revision.getId(), depositedRejected.getId());
        assertThat(quotationRepository.findOverdue(pendingAccepted.getId(),
                EnumSet.of(QuotationStatus.SENT, QuotationStatus.ACCEPTED), NOW)).hasSize(1);
        assertThat(quotationRepository.findOverdue(deposited.getId(), EnumSet.of(QuotationStatus.SENT), NOW)).isEmpty();
    }

    @Test
    @DisplayName("findUserNames: tên người lập đọc từ users.full_name")
    void findUserNames() {
        assertThat(quotationRepository.findUserNames(List.of(customerUserId)))
                .singleElement()
                .satisfies(row -> assertThat(row.getFullName()).isEqualTo("Nguyễn Thị Lan"));
    }

    private Integer vehicleTypeId() {
        return jdbc.queryForObject("SELECT id FROM vehicle_types WHERE capacity_tons = 2.00", Integer.class);
    }

    private Integer serviceId(String code) {
        return jdbc.queryForObject("SELECT id FROM services WHERE code = ?", Integer.class, code);
    }

    @Test
    @DisplayName("Còn bản phát sinh chờ khách: chỉ bản SENT không hạn; bản SENT có hạn (báo giá trước cọc) không tính")
    void existsPendingRevision() {
        Booking booking = booking(BookingStatus.ASSIGNED);
        quotationRepository.save(quotation(booking, 1, QuotationStatus.SENT, NOW.plusHours(24)));
        assertThat(quotationRepository.existsByBookingIdAndStatusAndValidUntilIsNull(booking.getId(), QuotationStatus.SENT))
                .isFalse();

        quotationRepository.save(quotation(booking, 2, QuotationStatus.SENT, null));
        assertThat(quotationRepository.existsByBookingIdAndStatusAndValidUntilIsNull(booking.getId(), QuotationStatus.SENT))
                .isTrue();
    }
}
