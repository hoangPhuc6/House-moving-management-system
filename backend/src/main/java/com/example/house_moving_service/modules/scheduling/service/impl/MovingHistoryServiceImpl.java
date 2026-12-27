package com.example.house_moving_service.modules.scheduling.service.impl;

import com.example.house_moving_service.common.exception.AppException;
import com.example.house_moving_service.common.exception.ErrorCode;
import com.example.house_moving_service.modules.booking.dto.response.BookingSnapshot;
import com.example.house_moving_service.modules.booking.service.BookingWorkflowService;
import com.example.house_moving_service.modules.inventory.service.MaterialSlipLookupService;
import com.example.house_moving_service.modules.scheduling.dto.response.CustomerMovingHistoryResponse;
import com.example.house_moving_service.modules.scheduling.dto.response.ManagementMovingHistoryResponse;
import com.example.house_moving_service.modules.scheduling.entity.MovingSchedule;
import com.example.house_moving_service.modules.scheduling.entity.VehicleIncident;
import com.example.house_moving_service.modules.scheduling.mapper.MovingScheduleMapper;
import com.example.house_moving_service.modules.scheduling.repository.MovingScheduleRepository;
import com.example.house_moving_service.modules.scheduling.repository.ScheduleStaffAssignmentRepository;
import com.example.house_moving_service.modules.scheduling.repository.ScheduleVehicleAssignmentRepository;
import com.example.house_moving_service.modules.scheduling.repository.VehicleIncidentRepository;
import com.example.house_moving_service.modules.scheduling.service.MovingHistoryService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Optional;

@Service
@RequiredArgsConstructor
public class MovingHistoryServiceImpl implements MovingHistoryService {

    private final MovingScheduleRepository movingScheduleRepository;
    private final ScheduleStaffAssignmentRepository staffAssignmentRepository;
    private final ScheduleVehicleAssignmentRepository vehicleAssignmentRepository;
    private final VehicleIncidentRepository incidentRepository;
    private final BookingWorkflowService bookingWorkflowService;
    private final MovingScheduleMapper movingScheduleMapper;
    private final MaterialSlipLookupService materialSlipLookupService;

    @Override
    @Transactional(readOnly = true)
    public CustomerMovingHistoryResponse getCustomerHistory(Integer bookingId, Long customerUserId) {
        BookingSnapshot booking = bookingWorkflowService.getSnapshot(bookingId);
        if (booking.customerUserId() == null || !booking.customerUserId().equals(customerUserId)) {
            throw new AppException(ErrorCode.ERR_BOOKING_FORBIDDEN);
        }
        Optional<MovingSchedule> schedule = movingScheduleRepository.findByBookingId(bookingId);
        return CustomerMovingHistoryResponse.builder()
                .bookingId(booking.id())
                .bookingCode(booking.bookingCode())
                .bookingStatus(booking.status())
                .trip(schedule.map(s -> movingScheduleMapper.toCustomerTrip(s,
                                staffAssignmentRepository.findAllWithStaffByScheduleIds(List.of(s.getId())),
                                vehicleAssignmentRepository.findAllWithVehicleByScheduleIds(List.of(s.getId())),
                                materialSlipLookupService.needsPickup(bookingId)))
                        .orElse(null))
                .vehicleIncidents(incidentsOf(schedule).stream().map(movingScheduleMapper::toCustomerIncident).toList())
                .build();
    }

    @Override
    @Transactional(readOnly = true)
    public ManagementMovingHistoryResponse getManagementHistory(Integer bookingId) {
        BookingSnapshot booking = bookingWorkflowService.getSnapshot(bookingId);
        Optional<MovingSchedule> schedule = movingScheduleRepository.findByBookingId(bookingId);
        return ManagementMovingHistoryResponse.builder()
                .bookingId(booking.id())
                .bookingCode(booking.bookingCode())
                .bookingStatus(booking.status())
                .trip(schedule.map(s -> movingScheduleMapper.toManagementTrip(s,
                                staffAssignmentRepository.findAllWithStaffByScheduleIds(List.of(s.getId())),
                                vehicleAssignmentRepository.findAllWithVehicleByScheduleIds(List.of(s.getId()))))
                        .orElse(null))
                .vehicleIncidents(incidentsOf(schedule).stream().map(movingScheduleMapper::toIncidentResponse).toList())
                .build();
    }

    private List<VehicleIncident> incidentsOf(Optional<MovingSchedule> schedule) {
        return schedule.map(s -> incidentRepository.findAllOfSchedule(s.getId())).orElse(List.of());
    }
}
