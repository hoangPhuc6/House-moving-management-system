package com.example.house_moving_service.modules.booking.service.impl;

import com.example.house_moving_service.modules.booking.repository.BookingRepository;
import com.example.house_moving_service.modules.booking.util.BookingStatusTransitions;
import com.example.house_moving_service.modules.booking.enums.BookingStatus;
import com.example.house_moving_service.modules.identity.service.AccountWorkloadGateway;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.util.Arrays;
import java.util.List;

/** Khách còn đơn chưa kết thúc thì không đổi sang vai trò khác được (sẽ không vào xem đơn được nữa). */
@Component
@RequiredArgsConstructor
public class BookingAccountWorkload implements AccountWorkloadGateway {

    private static final List<BookingStatus> OPEN = Arrays.stream(BookingStatus.values())
            .filter(s -> !BookingStatusTransitions.isTerminal(s))
            .toList();

    private final BookingRepository bookingRepository;

    @Override
    public List<String> findOpenWork(Long userId) {
        return bookingRepository.findCodesByCustomerUserIdAndStatusIn(userId, OPEN).stream()
                .map(code -> "đơn " + code + " của khách")
                .toList();
    }
}
