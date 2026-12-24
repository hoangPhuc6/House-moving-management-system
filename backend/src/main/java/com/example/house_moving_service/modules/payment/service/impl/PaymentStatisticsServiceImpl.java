package com.example.house_moving_service.modules.payment.service.impl;

import com.example.house_moving_service.modules.booking.enums.BookingStatus;
import com.example.house_moving_service.modules.payment.dto.response.ReceivableSummary;
import com.example.house_moving_service.modules.payment.dto.response.RevenueSummary;
import com.example.house_moving_service.modules.payment.enums.PaymentStatus;
import com.example.house_moving_service.modules.payment.repository.PaymentRepository;
import com.example.house_moving_service.modules.payment.repository.projection.ReceivableRow;
import com.example.house_moving_service.modules.payment.service.PaymentStatisticsService;
import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.sql.Date;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

@Service
@RequiredArgsConstructor
public class PaymentStatisticsServiceImpl implements PaymentStatisticsService {

    private final PaymentRepository paymentRepository;

    @PersistenceContext
    private EntityManager entityManager;

    @Override
    @Transactional(readOnly = true)
    @SuppressWarnings("unchecked")
    public RevenueSummary summarizeRevenue(LocalDate from, LocalDate to) {
        List<Object[]> rows = entityManager.createNativeQuery("""
                        SELECT CAST(COALESCE(confirmed_at, created_at) AS date) AS day,
                               CASE WHEN claim_id IS NOT NULL THEN 'CLAIM' ELSE payment_type END AS kind, SUM(amount)
                        FROM payments
                        WHERE status = :success
                          AND COALESCE(confirmed_at, created_at) >= :from
                          AND COALESCE(confirmed_at, created_at) < :to
                          -- Cọc trừ từ khoản bảo lưu: tiền thật đã tính ở lần cọc đầu
                          AND COALESCE(transaction_code, '') NOT LIKE 'CREDIT-%'
                        GROUP BY 1, 2""")
                .setParameter("success", PaymentStatus.SUCCESS.name())
                .setParameter("from", from.atStartOfDay())
                .setParameter("to", to.plusDays(1).atStartOfDay())
                .getResultList();

        // Ngày → [thu, hoàn]; đủ mọi ngày trong khoảng
        Map<LocalDate, BigDecimal[]> byDay = new TreeMap<>();
        for (LocalDate day = from; !day.isAfter(to); day = day.plusDays(1)) {
            byDay.put(day, new BigDecimal[]{BigDecimal.ZERO, BigDecimal.ZERO});
        }
        BigDecimal deposit = BigDecimal.ZERO;
        BigDecimal finalPaid = BigDecimal.ZERO;
        BigDecimal refunded = BigDecimal.ZERO;
        BigDecimal compensated = BigDecimal.ZERO;
        for (Object[] row : rows) {
            LocalDate day = toLocalDate(row[0]);
            BigDecimal amount = row[2] != null ? new BigDecimal(row[2].toString()) : BigDecimal.ZERO;
            BigDecimal[] cell = byDay.computeIfAbsent(day, d -> new BigDecimal[]{BigDecimal.ZERO, BigDecimal.ZERO});
            switch ((String) row[1]) {
                case "DEPOSIT" -> {
                    deposit = deposit.add(amount);
                    cell[0] = cell[0].add(amount);
                }
                case "FINAL" -> {
                    finalPaid = finalPaid.add(amount);
                    cell[0] = cell[0].add(amount);
                }
                case "REFUND" -> {
                    refunded = refunded.add(amount);
                    cell[1] = cell[1].add(amount);
                }
                case "CLAIM" -> {
                    compensated = compensated.add(amount);
                    cell[1] = cell[1].add(amount);
                }
                default -> throw new IllegalStateException("Loại phiếu lạ: " + row[1]);
            }
        }
        List<RevenueSummary.Daily> daily = new ArrayList<>();
        byDay.forEach((day, cell) -> daily.add(RevenueSummary.Daily.builder()
                .date(day).collected(cell[0]).refunded(cell[1]).net(cell[0].subtract(cell[1])).build()));
        BigDecimal collected = deposit.add(finalPaid);
        return RevenueSummary.builder()
                .depositCollected(deposit)
                .finalCollected(finalPaid)
                .collected(collected)
                .refunded(refunded)
                .compensated(compensated)
                .net(collected.subtract(refunded).subtract(compensated))
                .daily(daily)
                .build();
    }

    @Override
    @Transactional(readOnly = true)
    public ReceivableSummary summarizeReceivables() {
        // Dùng lại truy vấn công nợ P-09 (không lọc từ khóa, không phân trang) để chắc chắn cùng công thức
        List<ReceivableRow> rows = paymentRepository
                .findReceivables(BookingStatus.PENDING_PAYMENT_OR_CLAIM, "%", Pageable.unpaged())
                .getContent();
        BigDecimal total = BigDecimal.ZERO;
        long awaiting = 0;
        for (ReceivableRow row : rows) {
            total = total.add(nz(row.getFinalAmount()).add(nz(row.getWaitFee()))
                    .subtract(nz(row.getDepositPaid())).subtract(nz(row.getFinalPaid())));
            if (row.getHandoverConfirmedAt() == null) {
                awaiting++;
            }
        }
        return ReceivableSummary.builder()
                .bookingCount(rows.size())
                .totalOutstanding(total)
                .awaitingHandoverConfirm(awaiting)
                .build();
    }

    private static BigDecimal nz(BigDecimal value) {
        return value != null ? value : BigDecimal.ZERO;
    }

    private static LocalDate toLocalDate(Object value) {
        if (value instanceof LocalDate date) {
            return date;
        }
        if (value instanceof Date date) {
            return date.toLocalDate();
        }
        return LocalDate.parse(value.toString().substring(0, 10));
    }
}
