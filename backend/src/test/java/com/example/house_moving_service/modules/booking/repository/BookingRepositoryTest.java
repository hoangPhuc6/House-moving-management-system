package com.example.house_moving_service.modules.booking.repository;

import com.example.house_moving_service.common.dto.PageResponse;
import com.example.house_moving_service.modules.booking.entity.Booking;
import com.example.house_moving_service.modules.booking.entity.BookingAuditLog;
import com.example.house_moving_service.modules.booking.entity.BookingRoute;
import com.example.house_moving_service.modules.booking.entity.BookingService;
import com.example.house_moving_service.modules.booking.enums.ActorRole;
import com.example.house_moving_service.modules.booking.enums.BookingStatus;
import com.example.house_moving_service.modules.booking.enums.HouseType;
import com.example.house_moving_service.modules.booking.enums.ServiceMode;
import com.example.house_moving_service.modules.booking.service.BookingWorkflowService;
import com.example.house_moving_service.modules.catalog.entity.Service;
import com.example.house_moving_service.modules.identity.entity.Customer;
import com.example.house_moving_service.modules.identity.entity.User;
import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Repository đơn trên PostgreSQL thật. Khách hàng, tài khoản lấy bằng SQL và gắn vào entity bằng reference (không nạp
 * entity tài khoản, phần đó còn theo schema cũ): khách 1 là lan.nguyen trong V2__seed.sql, khách 2 tạo bằng SQL.
 */
@SpringBootTest
@Transactional
class BookingRepositoryTest {

    private static final LocalDateTime START = LocalDateTime.of(2030, 3, 1, 8, 0);

    @Autowired
    private BookingRepository bookingRepository;
    @Autowired
    private BookingRouteRepository bookingRouteRepository;
    @Autowired
    private BookingServiceRepository bookingServiceRepository;
    @Autowired
    private BookingAuditLogRepository bookingAuditLogRepository;
    @Autowired
    private JdbcTemplate jdbc;
    @Autowired
    private EntityManager entityManager;
    @Autowired
    private BookingWorkflowService bookingWorkflowService;

    private Long customer1Id;
    private Long customer2Id;
    private Long customer1UserId;
    private Long customer2UserId;

    @BeforeEach
    void setUp() {
        customer1UserId = jdbc.queryForObject("SELECT id FROM users WHERE email = 'lan.nguyen@gmail.com'", Long.class);
        customer1Id = jdbc.queryForObject("SELECT id FROM customers WHERE user_id = ?", Long.class, customer1UserId);

        customer2UserId = jdbc.queryForObject("""
                INSERT INTO users (email, password, full_name, phone_number, is_active, created_at)
                VALUES ('repo.test.customer2@gmail.com', '$2a$10$dummyHashPassword123', 'Trần Khách Hàng 2',
                        '0902222222', true, now())
                RETURNING id""", Long.class);
        customer2Id = jdbc.queryForObject("""
                INSERT INTO customers (user_id, customer_code, created_at) VALUES (?, 'KH-REPO-002', now())
                RETURNING id""", Long.class, customer2UserId);
    }

    private Customer customerRef(Long id) {
        return entityManager.getReference(Customer.class, id);
    }

    private Booking newBooking(String code, Long customerId, BookingStatus status) {
        return Booking.builder()
                .bookingCode(code)
                .customer(customerRef(customerId))
                .serviceMode(ServiceMode.FULL_PACKAGE)
                .status(status)
                .desiredStartAt(START)
                .contactName("Anh Hùng")
                .contactPhone("0901234567")
                .build();
    }

    @Test
    @DisplayName("Lưu và truy vấn đơn cùng lộ trình, dịch vụ, nhật ký")
    void testSaveAndFindBooking_FullFlow_Success() {
        Booking booking = bookingRepository.save(Booking.builder()
                .bookingCode("BK-REPO-0001")
                .customer(customerRef(customer1Id))
                .serviceMode(ServiceMode.FULL_PACKAGE)
                .status(BookingStatus.NEW_PENDING_SURVEY)
                .desiredStartAt(START)
                .contactName("Anh Hùng")
                .contactPhone("0901234567")
                .note("Dọn nhà vào buổi sáng")
                .build());
        assertThat(booking.getId()).isNotNull();

        BookingRoute route = bookingRouteRepository.save(BookingRoute.builder()
                .booking(booking)
                .pickupProvince("TP. Hồ Chí Minh").pickupWard("Phường Sài Gòn").pickupStreet("123 Lê Lợi")
                .pickupAddress("123 Lê Lợi, Phường Sài Gòn, TP. Hồ Chí Minh")
                .pickupHouseType(HouseType.GROUND_FLOOR)
                .dropoffProvince("TP. Hồ Chí Minh").dropoffWard("Phường Bàn Cờ").dropoffStreet("456 CMT8")
                .dropoffAddress("456 CMT8, Phường Bàn Cờ, TP. Hồ Chí Minh")
                .dropoffHouseType(HouseType.APARTMENT).dropoffFloor(5)
                .estimatedDistanceKm(new BigDecimal("8.50"))
                .build());
        assertThat(route.getId()).isNotNull();

        Integer packingServiceId = jdbc.queryForObject("""
                SELECT s.id FROM services s JOIN service_types t ON t.id = s.service_type_id
                WHERE t.code = 'PACKING' ORDER BY s.id LIMIT 1""", Integer.class);
        BookingService bService = bookingServiceRepository.save(BookingService.builder()
                .booking(booking)
                .service(entityManager.getReference(Service.class, packingServiceId))
                .quantity(10)
                .build());
        assertThat(bService.getId()).isNotNull();

        BookingAuditLog history = bookingAuditLogRepository.save(BookingAuditLog.builder()
                .booking(booking)
                .actorUser(entityManager.getReference(User.class, customer1UserId))
                .actorRole(ActorRole.CUSTOMER)
                .action("CREATE")
                .newStatus(BookingStatus.NEW_PENDING_SURVEY)
                .detail("Khách hàng tạo đơn mới")
                .build());
        assertThat(history.getId()).isNotNull();

        entityManager.flush();
        entityManager.clear();

        Optional<Booking> found = bookingRepository.findByBookingCode("BK-REPO-0001");
        assertThat(found).isPresent();
        assertThat(found.get().getContactName()).isEqualTo("Anh Hùng");
        assertThat(found.get().getCustomer().getId()).isEqualTo(customer1Id);
        assertThat(bookingRouteRepository.findByBookingId(booking.getId())).get()
                .extracting(BookingRoute::getDropoffFloor).isEqualTo(5);
        assertThat(bookingServiceRepository.findAllByBookingId(booking.getId())).singleElement()
                .extracting(BookingService::getQuantity).isEqualTo(10);
    }

    @Test
    @DisplayName("findAllByCustomerUserId: phân trang, chỉ đơn của khách đó, đóng gói sang PageResponse")
    void testFindAllByCustomerId_WithPaginationAndPageResponse() {
        bookingRepository.save(newBooking("BK-REPO-PAGE1", customer1Id, BookingStatus.NEW_PENDING_SURVEY));
        bookingRepository.save(newBooking("BK-REPO-PAGE2", customer1Id, BookingStatus.QUOTED_PENDING_SCHEDULE));
        bookingRepository.save(newBooking("BK-REPO-PAGE3", customer2Id, BookingStatus.NEW_PENDING_SURVEY));

        Page<Booking> page = bookingRepository.findAllByCustomerUserId(customer1UserId, PageRequest.of(0, 10));
        assertThat(page.getContent()).extracting(Booking::getBookingCode)
                .contains("BK-REPO-PAGE1", "BK-REPO-PAGE2")
                .doesNotContain("BK-REPO-PAGE3");

        Page<Booking> customer2Page = bookingRepository.findAllByCustomerUserId(customer2UserId, PageRequest.of(0, 10));
        assertThat(customer2Page.getTotalElements()).isEqualTo(1);

        PageResponse<Booking> pageResponse = PageResponse.from(customer2Page);
        assertThat(pageResponse.getPageNo()).isEqualTo(1);
        assertThat(pageResponse.getPageSize()).isEqualTo(10);
        assertThat(pageResponse.getTotalElements()).isEqualTo(1);
        assertThat(pageResponse.getTotalPages()).isEqualTo(1);
        assertThat(pageResponse.isLast()).isTrue();
        assertThat(pageResponse.getItems()).hasSize(1);
    }

    @Test
    @DisplayName("findByIdAndCustomerUserId: bảo vệ quyền sở hữu, chống IDOR")
    void testFindByIdAndCustomerId_IdorProtection() {
        Booking booking = bookingRepository.save(newBooking("BK-REPO-IDOR", customer1Id, BookingStatus.NEW_PENDING_SURVEY));

        assertThat(bookingRepository.findByIdAndCustomerUserId(booking.getId(), customer1UserId)).isPresent();
        assertThat(bookingRepository.findByIdAndCustomerUserId(booking.getId(), customer2UserId)).isEmpty();
    }

    @Test
    @DisplayName("findAllByCustomerUserIdAndStatus: lọc đúng trạng thái")
    void testFindAllByCustomerIdAndStatus_FiltersProperly() {
        bookingRepository.save(newBooking("BK-REPO-ST1", customer2Id, BookingStatus.NEW_PENDING_SURVEY));
        bookingRepository.save(newBooking("BK-REPO-ST2", customer2Id, BookingStatus.QUOTED_PENDING_SCHEDULE));

        Page<Booking> pendingPage = bookingRepository.findAllByCustomerUserIdAndStatus(
                customer2UserId, BookingStatus.NEW_PENDING_SURVEY, PageRequest.of(0, 10));

        assertThat(pendingPage.getTotalElements()).isEqualTo(1);
        assertThat(pendingPage.getContent().get(0).getBookingCode()).isEqualTo("BK-REPO-ST1");
    }

    @Test
    @DisplayName("findByIdForUpdate: khóa dòng (SELECT ... FOR UPDATE) chạy được trên PostgreSQL và trả đúng đơn")
    void testFindByIdForUpdate_ReturnsBooking() {
        Booking booking = bookingRepository.save(newBooking("BK-REPO-LOCK", customer1Id, BookingStatus.NEW_PENDING_SURVEY));

        Optional<Booking> locked = bookingRepository.findByIdForUpdate(booking.getId());

        assertThat(locked).isPresent();
        assertThat(locked.get().getBookingCode()).isEqualTo("BK-REPO-LOCK");
        assertThat(bookingRepository.findByIdForUpdate(-1)).isEmpty();
    }

    @Test
    @DisplayName("Chủ đơn đọc bằng SQL: users.id và họ tên của tài khoản đặt đơn; getSnapshot dùng đúng giá trị đó")
    void testCustomerAccountAndSnapshot() {
        Booking booking = bookingRepository.saveAndFlush(newBooking("BK-REPO-SNAP", customer1Id, BookingStatus.NEW_PENDING_SURVEY));
        String expectedName = jdbc.queryForObject("SELECT full_name FROM users WHERE id = ?", String.class, customer1UserId);
        entityManager.clear();

        BookingRepository.CustomerAccountView account = bookingRepository.findCustomerAccount(booking.getId()).orElseThrow();
        assertThat(account.getUserId()).isEqualTo(customer1UserId);
        assertThat(account.getFullName()).isEqualTo(expectedName);

        var snapshot = bookingWorkflowService.getSnapshot(booking.getId());
        assertThat(snapshot.customerUserId()).isEqualTo(customer1UserId);
        assertThat(snapshot.customerName()).isEqualTo(expectedName);
        assertThat(snapshot.bookingCode()).isEqualTo("BK-REPO-SNAP");
    }

    @Test
    @DisplayName("findCustomerAccount: đơn không tồn tại → rỗng")
    void testCustomerAccount_NotFound() {
        assertThat(bookingRepository.findCustomerAccount(999_999)).isEmpty();
    }
}
