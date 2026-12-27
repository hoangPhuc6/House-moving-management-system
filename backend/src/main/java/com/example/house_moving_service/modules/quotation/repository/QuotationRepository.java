package com.example.house_moving_service.modules.quotation.repository;

import com.example.house_moving_service.modules.booking.enums.BookingStatus;
import com.example.house_moving_service.modules.quotation.entity.Quotation;
import com.example.house_moving_service.modules.quotation.enums.QuotationStatus;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.time.LocalDateTime;
import java.util.Collection;
import java.util.List;
import java.util.Optional;

@Repository
public interface QuotationRepository extends JpaRepository<Quotation, Integer> {

    Optional<Quotation> findTopByBookingIdOrderByVersionDesc(Integer bookingId);

    /** Bản mới nhất theo trạng thái, ví dụ ACCEPTED mới nhất = báo giá đang có hiệu lực. */
    Optional<Quotation> findTopByBookingIdAndStatusOrderByVersionDesc(Integer bookingId, QuotationStatus status);

    List<Quotation> findAllByBookingIdOrderByVersionDesc(Integer bookingId);

    List<Quotation> findAllByBookingIdAndStatusIn(Integer bookingId, Collection<QuotationStatus> statuses);

    boolean existsByBookingIdAndStatus(Integer bookingId, QuotationStatus status);

    boolean existsByBookingIdAndStatusIn(Integer bookingId, Collection<QuotationStatus> statuses);

    @Query("SELECT COALESCE(MAX(q.version), 0) FROM Quotation q WHERE q.booking.id = :bookingId")
    int findMaxVersion(@Param("bookingId") Integer bookingId);

    Optional<Quotation> findByIdAndBookingId(Integer id, Integer bookingId);

    /**
     * Đơn có báo giá quá hạn cần xử lý: bản SENT quá valid_until (mọi đơn), hoặc bản thuộc pendingStatuses
     * (ACCEPTED, REJECTED) quá valid_until mà đơn còn chờ cọc. Bản ACCEPTED của đơn đã cọc không lấy (vẫn là báo giá
     * có hiệu lực). Job kiểm lại sau khi khóa đơn.
     */
    @Query("SELECT DISTINCT q.booking.id FROM Quotation q "
            + "WHERE q.validUntil IS NOT NULL AND q.validUntil < :now "
            + "AND (q.status = :sent OR (q.status IN :pendingStatuses AND q.booking.status = :pendingConfirm)) "
            + "ORDER BY q.booking.id")
    List<Integer> findBookingIdsWithOverdueQuotations(@Param("now") LocalDateTime now,
                                                      @Param("sent") QuotationStatus sent,
                                                      @Param("pendingStatuses") Collection<QuotationStatus> pendingStatuses,
                                                      @Param("pendingConfirm") BookingStatus pendingConfirm);

    /** Báo giá đang có hiệu lực (kèm đơn và các dòng) của mọi đơn ở một trạng thái. */
    @Query("SELECT DISTINCT q FROM Quotation q JOIN FETCH q.booking b LEFT JOIN FETCH q.items "
            + "WHERE q.status = :status AND b.status = :bookingStatus")
    List<Quotation> findAllWithItemsByStatusAndBookingStatus(@Param("status") QuotationStatus status,
                                                             @Param("bookingStatus") BookingStatus bookingStatus);

    /** Một dòng (id, họ tên) của bảng users. */
    interface UserNameView {
        Long getId();

        String getFullName();
    }

    /** Họ tên người lập báo giá theo users.id (đọc bằng SQL, không qua entity tài khoản). */
    @Query(value = "SELECT id AS \"id\", full_name AS \"fullName\" FROM users WHERE id IN (:ids)", nativeQuery = true)
    List<UserNameView> findUserNames(@Param("ids") Collection<Long> ids);

    /** Bản thuộc các trạng thái cho trước đã quá valid_until (bản có valid_until null không bao giờ quá hạn). */
    @Query("SELECT q FROM Quotation q WHERE q.booking.id = :bookingId AND q.status IN :statuses "
            + "AND q.validUntil IS NOT NULL AND q.validUntil < :now ORDER BY q.version")
    List<Quotation> findOverdue(@Param("bookingId") Integer bookingId,
                                @Param("statuses") Collection<QuotationStatus> statuses,
                                @Param("now") LocalDateTime now);

    // Các bản lập sau cọc (không hạn), mới nhất trước
    List<Quotation> findAllByBookingIdAndValidUntilIsNullOrderByVersionDesc(Integer bookingId);

    // Còn bản phát sinh chờ khách: SENT và không hạn (bản lập sau cọc)
    boolean existsByBookingIdAndStatusAndValidUntilIsNull(Integer bookingId, QuotationStatus status);

    // Bản phát sinh / quyết toán đang chờ khách (SENT, không hạn); mỗi đơn tối đa 1 bản SENT
    Optional<Quotation> findTopByBookingIdAndStatusAndValidUntilIsNullOrderByVersionDesc(Integer bookingId,
                                                                                         QuotationStatus status);
}
