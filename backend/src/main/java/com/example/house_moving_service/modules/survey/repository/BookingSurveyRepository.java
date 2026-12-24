package com.example.house_moving_service.modules.survey.repository;

import com.example.house_moving_service.modules.survey.entity.BookingSurvey;
import com.example.house_moving_service.modules.survey.enums.SurveyStatus;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.time.LocalDate;
import java.util.Collection;
import java.util.List;
import java.util.Optional;

@Repository
public interface BookingSurveyRepository extends JpaRepository<BookingSurvey, Integer>, JpaSpecificationExecutor<BookingSurvey> {

    /**
     * Tài khoản userId phân đi khảo sát được: có hồ sơ staff đang làm (ACTIVE), tài khoản còn hoạt động, vai trò STAFF
     * (tạm nhận cả MOVER của dữ liệu cũ). Đọc vai trò bằng SQL vì enum vai trò của phần tài khoản chưa có STAFF.
     */
    @Query(value = """
            SELECT EXISTS (
                SELECT 1 FROM staff s
                JOIN users u ON u.id = s.user_id
                JOIN user_roles ur ON ur.user_id = u.id
                JOIN roles r ON r.id = ur.role_id
                WHERE s.user_id = :userId
                  AND s.work_status = 'ACTIVE'
                  AND u.is_active = true
                  AND r.code IN ('STAFF', 'MOVER'))
            """, nativeQuery = true)
    boolean existsAssignableSurveyor(@Param("userId") Long userId);

    /** Một người chọn được để phân khảo sát, kèm số khảo sát qua ảnh đang giữ. */
    interface SurveyorOptionView {
        Long getUserId();

        String getStaffCode();

        String getFullName();

        Long getPhotoSurveysHeld();
    }

    /** Người phân đi khảo sát được (cùng điều kiện existsAssignableSurveyor), sắp theo họ tên. */
    @Query(value = """
            SELECT u.id AS "userId", st.staff_code AS "staffCode", st.full_name AS "fullName",
                   (SELECT COUNT(*) FROM booking_surveys bs
                    WHERE bs.survey_staff_id = st.id AND bs.status = 'ASSIGNED' AND bs.survey_method = 'PHOTO') AS "photoSurveysHeld"
            FROM staff st
            JOIN users u ON u.id = st.user_id
            WHERE st.work_status = 'ACTIVE'
              AND u.is_active = true
              AND EXISTS (SELECT 1 FROM user_roles ur JOIN roles r ON r.id = ur.role_id
                          WHERE ur.user_id = u.id AND r.code IN ('STAFF', 'MOVER'))
            ORDER BY st.full_name
            """, nativeQuery = true)
    List<SurveyorOptionView> findAssignableSurveyors();

    // Việc của người khảo sát: mọi lần đang được phân cho người đó (kể cả qua ảnh, không có ngày), phân lâu nhất trước
    @Query("""
            SELECT s FROM BookingSurvey s
            JOIN FETCH s.booking b
            LEFT JOIN FETCH b.route
            LEFT JOIN FETCH s.timeSlot
            WHERE s.surveyorUserId = :userId AND s.status = :status
            ORDER BY s.assignedAt ASC, s.id ASC
            """)
    List<BookingSurvey> findAssignedTo(@Param("userId") Long userId, @Param("status") SurveyStatus status);

    /** Hồ sơ staff của một tài khoản: staff.id, họ tên, mã nhân viên. */
    interface SurveyorView {
        Integer getStaffId();

        String getFullName();

        String getStaffCode();
    }

    /**
     * Khóa dòng staff của người khảo sát (SELECT ... FOR UPDATE) đến hết transaction: hai lượt phân / đổi lịch cùng một
     * người chạy lần lượt, lượt sau thấy lịch lượt trước vừa lưu. Bảng không có ràng buộc duy nhất người + ngày + khung giờ.
     */
    @Query(value = "SELECT st.id FROM staff st WHERE st.user_id = :userId FOR UPDATE", nativeQuery = true)
    Optional<Integer> lockSurveyorRow(@Param("userId") Long userId);

    /** Hồ sơ staff theo users.id (đọc bằng SQL, không qua entity tài khoản); không có hồ sơ → rỗng. */
    @Query(value = """
            SELECT st.id AS "staffId", st.full_name AS "fullName", st.staff_code AS "staffCode"
            FROM staff st WHERE st.user_id = :userId
            """, nativeQuery = true)
    Optional<SurveyorView> findSurveyorByUserId(@Param("userId") Long userId);

    Optional<BookingSurvey> findFirstByBookingIdAndStatusIn(Integer bookingId, Collection<SurveyStatus> statuses);

    // Lần khảo sát mới nhất của booking
    Optional<BookingSurvey> findTopByBookingIdOrderByCreatedAtDesc(Integer bookingId);

    // Lần ở một trạng thái, gần nhất của đơn (vd. lần SUBMITTED gần nhất: căn cứ của báo giá khách cọc)
    Optional<BookingSurvey> findFirstByBookingIdAndStatusOrderByCreatedAtDesc(Integer bookingId, SurveyStatus status);

    /** Mã đơn của các lần khảo sát đang ở một trạng thái của người khảo sát (users.id). */
    @Query("SELECT b.bookingCode FROM BookingSurvey s JOIN s.booking b WHERE s.surveyorUserId = :userId AND s.status = :status ORDER BY s.id")
    List<String> findBookingCodesOfSurveyor(@Param("userId") Long userId, @Param("status") SurveyStatus status);

    // Toàn bộ các lần khảo sát của booking, mới nhất trước
    List<BookingSurvey> findAllByBookingIdOrderByCreatedAtDesc(Integer bookingId);

    // Khung giờ có đang được dùng cho lịch khảo sát từ ngày fromDate trở đi không (chặn đổi giờ của khung giờ đó)
    boolean existsByTimeSlotIdAndStatusInAndSurveyDateGreaterThanEqual(Integer timeSlotId,
                                                                      Collection<SurveyStatus> statuses,
                                                                      LocalDate fromDate);

    // staffId ở đây và ở findByStaffAndDateRange là users.id của người khảo sát.
    // Trong ngày đó, khung giờ đó, nhân viên đó đã nhận lịch khảo sát nào ở các trạng thái truyền vào chưa.
    // excludeId: id của chính lịch đang đổi, null khi tạo mới 
    @Query("""
            SELECT COUNT(s) > 0 FROM BookingSurvey s
            WHERE s.surveyorUserId = :staffId
              AND s.surveyDate = :date
              AND s.timeSlot.id = :slotId
              AND s.status IN :statuses
              AND (:excludeId IS NULL OR s.id <> :excludeId)
            """)
    boolean existsSurveySlotConflict(@Param("staffId") Long staffId,
                                     @Param("date") LocalDate date,
                                     @Param("slotId") Integer slotId,
                                     @Param("statuses") Collection<SurveyStatus> statuses,
                                     @Param("excludeId") Integer excludeId);

    // Lịch khảo sát của nhân viên trong khoảng ngày, sắp theo ngày rồi giờ bắt đầu
    @Query("""
            SELECT s FROM BookingSurvey s JOIN FETCH s.timeSlot ts
            WHERE s.surveyorUserId = :staffId
              AND s.surveyDate BETWEEN :fromDate AND :toDate
              AND s.status IN :statuses
            ORDER BY s.surveyDate ASC, ts.startTime ASC
            """)
    List<BookingSurvey> findByStaffAndDateRange(@Param("staffId") Long staffId,
                                                @Param("fromDate") LocalDate fromDate,
                                                @Param("toDate") LocalDate toDate,
                                                @Param("statuses") Collection<SurveyStatus> statuses);

    // Khóa dòng (SELECT ... FOR UPDATE) đến hết transaction để hai thao tác đổi trạng thái không ghi đè nhau
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT s FROM BookingSurvey s WHERE s.id = :id")
    Optional<BookingSurvey> findByIdForUpdate(@Param("id") Integer id);
}
