package com.example.house_moving_service.modules.feedback.repository;

import com.example.house_moving_service.modules.feedback.entity.BookingFeedback;
import com.example.house_moving_service.modules.feedback.enums.FeedbackStatus;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.time.LocalDateTime;
import java.util.Collection;
import java.util.List;
import java.util.Optional;

@Repository
public interface BookingFeedbackRepository extends JpaRepository<BookingFeedback, Integer>,
        JpaSpecificationExecutor<BookingFeedback> {

    boolean existsByBookingId(Integer bookingId);

    @EntityGraph(attributePaths = {"booking", "customer", "customer.user"})
    Optional<BookingFeedback> findByBookingId(Integer bookingId);

    @EntityGraph(attributePaths = {"booking", "customer", "customer.user"})
    Optional<BookingFeedback> findWithDetailsById(Integer id);

    // Đánh giá công khai, kèm khách để hiện tên
    @EntityGraph(attributePaths = {"customer", "customer.user"})
    Page<BookingFeedback> findAllByStatus(FeedbackStatus status, Pageable pageable);

    /** Số đánh giá theo từng điểm; statuses lọc trạng thái, from / to theo ngày tạo [from, to). */
    @Query("SELECT f.rating AS rating, COUNT(f) AS total FROM BookingFeedback f "
            + "WHERE f.status IN :statuses AND f.createdAt >= :from AND f.createdAt < :to GROUP BY f.rating")
    List<RatingCount> countByRating(@Param("statuses") Collection<FeedbackStatus> statuses,
                                    @Param("from") LocalDateTime from, @Param("to") LocalDateTime to);

    long countByStatusAndCreatedAtGreaterThanEqualAndCreatedAtLessThan(FeedbackStatus status, LocalDateTime from,
                                                                       LocalDateTime to);

    interface RatingCount {
        Integer getRating();

        Long getTotal();
    }
}
