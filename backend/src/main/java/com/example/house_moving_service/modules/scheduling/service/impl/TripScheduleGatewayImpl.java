package com.example.house_moving_service.modules.scheduling.service.impl;

import com.example.house_moving_service.modules.booking.service.TripScheduleGateway;
import com.example.house_moving_service.modules.scheduling.repository.MovingScheduleRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.Optional;

/** Cài đặt điểm mở rộng của booking. Chỉ phụ thuộc repository để không tạo vòng bean. */
@Service
@RequiredArgsConstructor
public class TripScheduleGatewayImpl implements TripScheduleGateway {

    private final MovingScheduleRepository movingScheduleRepository;

    @Override
    @Transactional(rollbackFor = Exception.class)
    public Optional<LocalDateTime> lockScheduledStart(Integer bookingId) {
        return bookingId == null ? Optional.empty() : movingScheduleRepository.lockScheduledStartByBookingId(bookingId);
    }
}
