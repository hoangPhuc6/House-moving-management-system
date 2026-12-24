package com.example.house_moving_service.modules.payment.service.impl;

import com.example.house_moving_service.common.exception.AppException;
import com.example.house_moving_service.common.exception.ErrorCode;
import com.example.house_moving_service.modules.payment.dto.response.BookingCollection;
import com.example.house_moving_service.modules.payment.enums.PaymentStatus;
import com.example.house_moving_service.modules.payment.enums.PaymentType;
import com.example.house_moving_service.modules.payment.repository.PaymentRepository;
import com.example.house_moving_service.modules.payment.repository.projection.BookingAmountByType;
import com.example.house_moving_service.modules.payment.service.PaymentLookupService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.util.Collection;
import java.util.EnumMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
public class PaymentLookupServiceImpl implements PaymentLookupService {

    private final PaymentRepository paymentRepository;

    @Override
    @Transactional(readOnly = true)
    public BookingCollection getCollection(Integer bookingId) {
        if (bookingId == null) {
            throw new AppException(ErrorCode.ERR_INVALID_INPUT, "bookingId không được để trống");
        }
        return getCollections(Set.of(bookingId)).get(bookingId);
    }

    @Override
    @Transactional(readOnly = true)
    public Map<Integer, BookingCollection> getCollections(Collection<Integer> bookingIds) {
        Set<Integer> ids = new LinkedHashSet<>();
        if (bookingIds != null) {
            bookingIds.stream().filter(Objects::nonNull).forEach(ids::add);
        }
        if (ids.isEmpty()) {
            return Map.of();
        }

        Map<Integer, Map<PaymentType, BigDecimal>> totals = new LinkedHashMap<>();
        for (BookingAmountByType row : paymentRepository.sumByBookingAndType(ids, PaymentStatus.SUCCESS)) {
            totals.computeIfAbsent(row.getBookingId(), id -> new EnumMap<>(PaymentType.class))
                    .put(row.getPaymentType(), row.getTotal());
        }

        Map<Integer, BigDecimal> compensated = paymentRepository.sumCompensation(ids, PaymentStatus.SUCCESS).stream()
                .collect(Collectors.toMap(BookingAmountByType::getBookingId, BookingAmountByType::getTotal));

        Map<Integer, BookingCollection> result = new LinkedHashMap<>();
        for (Integer id : ids) {
            Map<PaymentType, BigDecimal> byType = totals.getOrDefault(id, Map.of());
            result.put(id, new BookingCollection(id,
                    byType.getOrDefault(PaymentType.DEPOSIT, BigDecimal.ZERO),
                    byType.getOrDefault(PaymentType.FINAL, BigDecimal.ZERO),
                    byType.getOrDefault(PaymentType.REFUND, BigDecimal.ZERO)
                            .subtract(compensated.getOrDefault(id, BigDecimal.ZERO)),
                    compensated.getOrDefault(id, BigDecimal.ZERO)));
        }
        return result;
    }
}
