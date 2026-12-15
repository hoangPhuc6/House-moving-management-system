package com.example.house_moving_service.modules.booking.service.impl;

import com.example.house_moving_service.modules.booking.dto.response.ServiceUsage;
import com.example.house_moving_service.modules.booking.enums.BookingStatus;
import com.example.house_moving_service.modules.booking.service.BookingStatisticsService;
import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.EnumMap;
import java.util.EnumSet;
import java.util.List;
import java.util.Map;

/** Truy vấn tổng hợp bằng JPQL trên entity của module booking; không đổi dữ liệu. */
@Service
public class BookingStatisticsServiceImpl implements BookingStatisticsService {

    @PersistenceContext
    private EntityManager entityManager;

    @Override
    @Transactional(readOnly = true)
    public Map<BookingStatus, Long> countByStatus() {
        List<Object[]> rows = entityManager.createQuery(
                        "SELECT b.status, COUNT(b) FROM Booking b GROUP BY b.status", Object[].class)
                .getResultList();
        return toStatusMap(rows);
    }

    @Override
    @Transactional(readOnly = true)
    public Map<BookingStatus, Long> countCreatedByStatus(LocalDateTime from, LocalDateTime to) {
        List<Object[]> rows = entityManager.createQuery(
                        "SELECT b.status, COUNT(b) FROM Booking b "
                                + "WHERE b.createdAt >= :from AND b.createdAt < :to GROUP BY b.status", Object[].class)
                .setParameter("from", from)
                .setParameter("to", to)
                .getResultList();
        return toStatusMap(rows);
    }

    @Override
    @Transactional(readOnly = true)
    public List<ServiceUsage> topServices(LocalDateTime from, LocalDateTime to, int limit) {
        List<Object[]> rows = entityManager.createQuery(
                        "SELECT s.id, s.code, s.name, COUNT(DISTINCT b.id), COALESCE(SUM(bs.quantity), 0) "
                                + "FROM BookingService bs JOIN bs.service s JOIN bs.booking b "
                                + "WHERE b.createdAt >= :from AND b.createdAt < :to AND b.status NOT IN :excluded "
                                + "GROUP BY s.id, s.code, s.name "
                                + "ORDER BY COUNT(DISTINCT b.id) DESC, s.id ASC", Object[].class)
                .setParameter("from", from)
                .setParameter("to", to)
                .setParameter("excluded", EnumSet.of(BookingStatus.CANCELLED, BookingStatus.EXPIRED))
                .setMaxResults(limit)
                .getResultList();
        return rows.stream()
                .map(r -> ServiceUsage.builder()
                        .serviceId((Integer) r[0])
                        .serviceCode((String) r[1])
                        .serviceName((String) r[2])
                        .bookingCount(((Number) r[3]).longValue())
                        .totalQuantity(((Number) r[4]).longValue())
                        .build())
                .toList();
    }

    private static Map<BookingStatus, Long> toStatusMap(List<Object[]> rows) {
        Map<BookingStatus, Long> result = new EnumMap<>(BookingStatus.class);
        for (BookingStatus status : BookingStatus.values()) {
            result.put(status, 0L);
        }
        for (Object[] row : rows) {
            result.put((BookingStatus) row[0], ((Number) row[1]).longValue());
        }
        return result;
    }
}
