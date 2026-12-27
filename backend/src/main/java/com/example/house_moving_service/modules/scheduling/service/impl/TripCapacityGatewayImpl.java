package com.example.house_moving_service.modules.scheduling.service.impl;

import com.example.house_moving_service.modules.booking.service.TripCapacityGateway;
import com.example.house_moving_service.modules.quotation.dto.response.TripNeeds;
import com.example.house_moving_service.modules.scheduling.service.TripCapacityService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Duration;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;

@Service
@RequiredArgsConstructor
public class TripCapacityGatewayImpl implements TripCapacityGateway {

    private final TripCapacityService tripCapacityService;

    @Override
    @Transactional(readOnly = true)
    public List<String> findShortages(LocalDateTime start, LocalDateTime end, Map<Integer, Integer> vehicles, int workers,
                                      Integer bookingId) {
        BigDecimal hours = BigDecimal.valueOf(Duration.between(start, end).toMinutes())
                .divide(BigDecimal.valueOf(60), 4, RoundingMode.CEILING);
        return tripCapacityService.findShortages(start, new TripNeeds(vehicles, workers, hours), bookingId);
    }
}
