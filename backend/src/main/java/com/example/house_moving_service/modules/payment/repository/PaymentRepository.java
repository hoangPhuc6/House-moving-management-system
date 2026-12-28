package com.example.house_moving_service.modules.payment.repository;

import com.example.house_moving_service.modules.booking.enums.BookingStatus;
import com.example.house_moving_service.modules.payment.entity.Payment;
import com.example.house_moving_service.modules.payment.enums.PaymentStatus;
import com.example.house_moving_service.modules.payment.enums.PaymentType;
import com.example.house_moving_service.modules.payment.repository.projection.BookingAmountByType;
import com.example.house_moving_service.modules.payment.repository.projection.ReceivableRow;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.math.BigDecimal;
import java.util.Collection;
import java.util.List;
import java.util.Optional;

public interface PaymentRepository extends JpaRepository<Payment, Integer>, JpaSpecificationExecutor<Payment> {

    List<Payment> findAllByBookingId(Integer bookingId);

    List<Payment> findAllByBookingIdOrderByCreatedAtDesc(Integer bookingId);

    List<Payment> findAllByClaimIdIn(Collection<Integer> claimIds);

    /** Các phiếu hoàn đã có tài khoản nhận của khách (users.id), mới nhất trước. */
    @Query("SELECT p FROM Payment p WHERE p.booking.customer.userId = :userId AND p.payeeAccountNumber IS NOT NULL "
            + "ORDER BY p.id DESC")
    List<Payment> findWithPayeeByCustomer(@Param("userId") Long userId, Pageable pageable);

    /** Tiền bồi thường khiếu nại theo đơn, chỉ phiếu ở trạng thái đã cho. */
    @Query("SELECT p.booking.id AS bookingId, p.paymentType AS paymentType, SUM(p.amount) AS total FROM Payment p "
            + "WHERE p.booking.id IN :bookingIds AND p.status = :status AND p.claimId IS NOT NULL "
            + "GROUP BY p.booking.id, p.paymentType")
    List<BookingAmountByType> sumCompensation(@Param("bookingIds") Collection<Integer> bookingIds,
                                              @Param("status") PaymentStatus status);

    Optional<Payment> findByTransactionCode(String transactionCode);

    /**
     * Tiền cọc SePay đã báo vào mà đơn chưa chốt cọc (khách chuyển thiếu, chờ chuyển nốt), cũ trước. Người gọi muốn sửa
     * thì khóa đơn trước.
     */
    @Query("SELECT p FROM Payment p WHERE p.booking.id = :bookingId "
            + "AND p.paymentType = com.example.house_moving_service.modules.payment.enums.PaymentType.DEPOSIT "
            + "AND p.status = com.example.house_moving_service.modules.payment.enums.PaymentStatus.PENDING "
            + "AND p.transactionCode LIKE 'SEPAY-%' ORDER BY p.id")
    List<Payment> findHeldDeposits(@Param("bookingId") Integer bookingId);

    /** Đơn của phiếu, đọc không nạp entity để người gọi khóa đơn trước rồi mới đọc phiếu. */
    @Query("SELECT p.booking.id FROM Payment p WHERE p.id = :id")
    Optional<Integer> findBookingIdById(@Param("id") Integer id);

    /** Tổng tiền các phiếu của đơn theo loại và trạng thái; không có phiếu nào thì 0. */
    @Query("SELECT COALESCE(SUM(p.amount), 0) FROM Payment p "
            + "WHERE p.booking.id = :bookingId AND p.paymentType = :type AND p.status = :status")
    BigDecimal sumAmount(@Param("bookingId") Integer bookingId, @Param("type") PaymentType type,
                         @Param("status") PaymentStatus status);

    /** Tổng tiền theo đơn và loại phiếu, chỉ phiếu ở trạng thái đã cho; đơn / loại không có phiếu thì không có dòng. */
    @Query("SELECT p.booking.id AS bookingId, p.paymentType AS paymentType, SUM(p.amount) AS total FROM Payment p "
            + "WHERE p.booking.id IN :bookingIds AND p.status = :status GROUP BY p.booking.id, p.paymentType")
    List<BookingAmountByType> sumByBookingAndType(@Param("bookingIds") Collection<Integer> bookingIds,
                                                  @Param("status") PaymentStatus status);

    /*
     * Đơn còn nợ (P-09), cùng công thức với P-07: final_amount + wait_fee − cọc SUCCESS − FINAL SUCCESS > 0, đơn
     * PENDING_PAYMENT_OR_CLAIM đã có giá chốt. Đọc phí chờ và lúc xác nhận quyết toán qua entity MovingSchedule (chỉ
     * đọc) để lọc và phân trang ngay trong DB. Nợ lâu nhất (xác nhận quyết toán sớm nhất) lên trước, chưa xác nhận xuống
     * cuối. keyword là mẫu LIKE đã viết thường, "%" khi không lọc.
     */
    String RECEIVABLE_FROM = " FROM Booking b LEFT JOIN MovingSchedule ms ON ms.booking = b "
            + "WHERE b.status = :status AND b.finalAmount IS NOT NULL "
            + "AND (LOWER(b.bookingCode) LIKE :keyword OR LOWER(COALESCE(b.contactName, '')) LIKE :keyword "
            + "OR COALESCE(b.contactPhone, '') LIKE :keyword) "
            + "AND b.finalAmount + COALESCE(ms.waitFee, 0) "
            + "- (SELECT COALESCE(SUM(d.amount), 0) FROM Payment d WHERE d.booking = b "
            + "AND d.paymentType = com.example.house_moving_service.modules.payment.enums.PaymentType.DEPOSIT "
            + "AND d.status = com.example.house_moving_service.modules.payment.enums.PaymentStatus.SUCCESS) "
            + "- (SELECT COALESCE(SUM(f.amount), 0) FROM Payment f WHERE f.booking = b "
            + "AND f.paymentType = com.example.house_moving_service.modules.payment.enums.PaymentType.FINAL "
            + "AND f.status = com.example.house_moving_service.modules.payment.enums.PaymentStatus.SUCCESS) > 0";

    @Query(value = "SELECT b.id AS bookingId, b.bookingCode AS bookingCode, b.contactName AS contactName, "
            + "b.contactPhone AS contactPhone, b.finalAmount AS finalAmount, "
            + "COALESCE(ms.waitFee, 0) AS waitFee, "
            + "(SELECT COALESCE(SUM(d.amount), 0) FROM Payment d WHERE d.booking = b "
            + "AND d.paymentType = com.example.house_moving_service.modules.payment.enums.PaymentType.DEPOSIT "
            + "AND d.status = com.example.house_moving_service.modules.payment.enums.PaymentStatus.SUCCESS) "
            + "AS depositPaid, "
            + "(SELECT COALESCE(SUM(f.amount), 0) FROM Payment f WHERE f.booking = b "
            + "AND f.paymentType = com.example.house_moving_service.modules.payment.enums.PaymentType.FINAL "
            + "AND f.status = com.example.house_moving_service.modules.payment.enums.PaymentStatus.SUCCESS) "
            + "AS finalPaid, "
            + "ms.handoverConfirmedAt AS handoverConfirmedAt"
            + RECEIVABLE_FROM
            + " ORDER BY ms.handoverConfirmedAt ASC NULLS LAST, b.id ASC",
            countQuery = "SELECT COUNT(b)" + RECEIVABLE_FROM)
    Page<ReceivableRow> findReceivables(@Param("status") BookingStatus status, @Param("keyword") String keyword,
                                        Pageable pageable);
}
