package com.example.house_moving_service.modules.scheduling.service.impl;

import com.example.house_moving_service.modules.quotation.dto.response.EffectiveQuotation;
import com.example.house_moving_service.modules.quotation.service.QuotationLookupService;
import com.example.house_moving_service.modules.scheduling.dto.StaffLeave;
import com.example.house_moving_service.modules.scheduling.dto.TripWork;
import com.example.house_moving_service.modules.scheduling.entity.MovingSchedule;
import com.example.house_moving_service.modules.scheduling.enums.AssignmentStatus;
import com.example.house_moving_service.modules.scheduling.repository.ResourceDowntimeRepository;
import com.example.house_moving_service.modules.scheduling.repository.ScheduleStaffAssignmentRepository;
import com.example.house_moving_service.modules.scheduling.service.StaffWorkLookupService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

@Service
@RequiredArgsConstructor
public class StaffWorkLookupServiceImpl implements StaffWorkLookupService {

    private final ScheduleStaffAssignmentRepository staffAssignmentRepository;
    private final ResourceDowntimeRepository downtimeRepository;
    private final QuotationLookupService quotationLookupService;

    @Override
    @Transactional(readOnly = true)
    public List<TripWork> findTripWork(LocalDateTime from, LocalDateTime to) {
        // Mỗi đơn một chuyến: đọc báo giá một lần cho cả đội
        Map<Integer, Optional<BigDecimal>> hoursByBooking = new HashMap<>();
        return staffAssignmentRepository.findWorkedInHandedOverTrips(from, to, AssignmentStatus.ASSIGNED).stream()
                .map(a -> {
                    MovingSchedule schedule = a.getMovingSchedule();
                    BigDecimal hours = hoursByBooking.computeIfAbsent(schedule.getBooking().getId(),
                            id -> quotationLookupService.findEffective(id).map(EffectiveQuotation::estimatedHours))
                            .orElse(null);
                    return new TripWork(schedule.getId(), schedule.getBooking().getBookingCode(), a.getStaff().getId(),
                            a.getRole(), !a.isActive(), schedule.getHandoverConfirmedAt(), hours);
                })
                .toList();
    }

    @Override
    @Transactional(readOnly = true)
    public List<StaffLeave> findLeaves(Long staffId, LocalDate fromDate, LocalDate toDate) {
        return downtimeRepository.findAllOfStaff(staffId, fromDate, toDate).stream()
                .map(d -> new StaffLeave(staffId, d.getReason(), d.getFromDate(), d.getToDate(), d.getNote()))
                .toList();
    }
}
