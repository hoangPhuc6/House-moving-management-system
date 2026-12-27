package com.example.house_moving_service.modules.scheduling.service.impl;

import com.example.house_moving_service.common.exception.AppException;
import com.example.house_moving_service.common.exception.ErrorCode;
import com.example.house_moving_service.modules.booking.dto.response.BookingSnapshot;
import com.example.house_moving_service.modules.booking.entity.Booking;
import com.example.house_moving_service.modules.booking.enums.BookingStatus;
import com.example.house_moving_service.modules.booking.service.BookingWorkflowService;
import com.example.house_moving_service.modules.identity.entity.Staff;
import com.example.house_moving_service.modules.inventory.service.MaterialSlipLookupService;
import com.example.house_moving_service.modules.scheduling.dto.response.CustomerMovingHistoryResponse;
import com.example.house_moving_service.modules.scheduling.dto.response.ManagementMovingHistoryResponse;
import com.example.house_moving_service.modules.scheduling.entity.MovingSchedule;
import com.example.house_moving_service.modules.scheduling.entity.ScheduleStaffAssignment;
import com.example.house_moving_service.modules.scheduling.entity.ScheduleVehicleAssignment;
import com.example.house_moving_service.modules.scheduling.entity.Vehicle;
import com.example.house_moving_service.modules.scheduling.entity.VehicleIncident;
import com.example.house_moving_service.modules.scheduling.enums.AssignmentStatus;
import com.example.house_moving_service.modules.scheduling.enums.FieldStage;
import com.example.house_moving_service.modules.scheduling.enums.IncidentStatus;
import com.example.house_moving_service.modules.scheduling.enums.StaffAssignmentRole;
import com.example.house_moving_service.modules.scheduling.enums.VehicleIncidentKind;
import com.example.house_moving_service.modules.scheduling.mapper.MovingScheduleMapper;
import com.example.house_moving_service.modules.scheduling.repository.MovingScheduleRepository;
import com.example.house_moving_service.modules.scheduling.repository.ScheduleStaffAssignmentRepository;
import com.example.house_moving_service.modules.scheduling.repository.ScheduleVehicleAssignmentRepository;
import com.example.house_moving_service.modules.scheduling.repository.VehicleIncidentRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class MovingHistoryServiceTest {

    private static final int BOOKING_ID = 7;
    private static final int SCHEDULE_ID = 50;
    private static final long CUSTOMER_ID = 20L;

    @Mock
    private MovingScheduleRepository movingScheduleRepository;
    @Mock
    private ScheduleStaffAssignmentRepository staffAssignmentRepository;
    @Mock
    private ScheduleVehicleAssignmentRepository vehicleAssignmentRepository;
    @Mock
    private VehicleIncidentRepository incidentRepository;
    @Mock
    private BookingWorkflowService bookingWorkflowService;
    @Mock
    private MaterialSlipLookupService materialSlipLookupService;

    private MovingHistoryServiceImpl service;
    private MovingSchedule schedule;
    private Vehicle truck;

    @BeforeEach
    void setUp() {
        service = new MovingHistoryServiceImpl(movingScheduleRepository, staffAssignmentRepository,
                vehicleAssignmentRepository, incidentRepository, bookingWorkflowService, new MovingScheduleMapper(),
                materialSlipLookupService);
        schedule = MovingSchedule.builder().id(SCHEDULE_ID)
                .booking(Booking.builder().id(BOOKING_ID).build())
                .scheduledStartAt(LocalDateTime.of(2026, 11, 20, 8, 0))
                .scheduledEndAt(LocalDateTime.of(2026, 11, 20, 13, 0))
                .fieldStage(FieldStage.MOVING)
                .note("[2026-11-02 09:00][CREATE][user#2] Lập lịch")
                .build();
        truck = Vehicle.builder().id(1).licensePlate("51C-001").build();
    }

    private void booking(Long owner) {
        when(bookingWorkflowService.getSnapshot(BOOKING_ID)).thenReturn(BookingSnapshot.builder().id(BOOKING_ID)
                .bookingCode("BK-0007").status(BookingStatus.IN_TRANSIT).customerUserId(owner).build());
    }

    private void tripData() {
        when(movingScheduleRepository.findByBookingId(BOOKING_ID)).thenReturn(Optional.of(schedule));
        Staff leader = Staff.builder().id(101L).userId(11L).fullName("Trưởng nhóm").phoneNumber("0911111111").build();
        when(staffAssignmentRepository.findAllWithStaffByScheduleIds(List.of(SCHEDULE_ID))).thenReturn(List.of(
                ScheduleStaffAssignment.builder().movingSchedule(schedule).staff(leader).role(StaffAssignmentRole.DRIVER)
                        .vehicle(truck).leader(true).status(AssignmentStatus.ASSIGNED).build()));
        when(vehicleAssignmentRepository.findAllWithVehicleByScheduleIds(List.of(SCHEDULE_ID))).thenReturn(List.of(
                ScheduleVehicleAssignment.builder().movingSchedule(schedule).vehicle(truck).status(AssignmentStatus.ASSIGNED).build()));
        when(incidentRepository.findAllOfSchedule(SCHEDULE_ID)).thenReturn(List.of(VehicleIncident.builder().id(3)
                .movingSchedule(schedule).vehicle(truck).kind(VehicleIncidentKind.TIRE).description("Nổ lốp trên cầu")
                .status(IncidentStatus.REPORTED).reportedBy(11L).reportedAt(LocalDateTime.of(2026, 11, 20, 10, 0)).build()));
    }

    @Test
    @DisplayName("Khách: đơn không phải của mình → ERR_BOOKING_FORBIDDEN")
    void customer_notOwner() {
        booking(99L);

        AppException ex = assertThrows(AppException.class, () -> service.getCustomerHistory(BOOKING_ID, CUSTOMER_ID));

        assertEquals(ErrorCode.ERR_BOOKING_FORBIDDEN, ex.getErrorCode());
    }

    @Test
    @DisplayName("Khách: đơn chưa xếp lịch → trip null, không có sự cố")
    void customer_noSchedule() {
        booking(CUSTOMER_ID);
        when(movingScheduleRepository.findByBookingId(BOOKING_ID)).thenReturn(Optional.empty());

        CustomerMovingHistoryResponse res = service.getCustomerHistory(BOOKING_ID, CUSTOMER_ID);

        assertNull(res.trip());
        assertTrue(res.vehicleIncidents().isEmpty());
    }

    @Test
    @DisplayName("Khách: bước hiện trường, biển số, liên hệ Leader; sự cố không có mô tả nội bộ")
    void customer_trip() {
        booking(CUSTOMER_ID);
        tripData();

        CustomerMovingHistoryResponse res = service.getCustomerHistory(BOOKING_ID, CUSTOMER_ID);

        assertEquals(FieldStage.MOVING, res.trip().fieldStage());
        assertEquals(List.of("51C-001"), res.trip().licensePlates());
        assertEquals("Trưởng nhóm", res.trip().leader().fullName());
        assertEquals("0911111111", res.trip().leader().phoneNumber());
        assertEquals(1, res.vehicleIncidents().size());
        assertEquals(VehicleIncidentKind.TIRE, res.vehicleIncidents().get(0).kind());
        assertNull(res.vehicleIncidents().get(0).description());
    }

    @Test
    @DisplayName("Điều phối: chuyến đầy đủ (nhật ký, đội) và sự cố có mô tả")
    void management_trip() {
        booking(CUSTOMER_ID);
        tripData();

        ManagementMovingHistoryResponse res = service.getManagementHistory(BOOKING_ID);

        assertEquals(SCHEDULE_ID, res.trip().id());
        assertEquals(1, res.trip().logs().size());
        assertEquals(1, res.trip().staff().size());
        assertEquals("Nổ lốp trên cầu", res.vehicleIncidents().get(0).description());
        assertEquals(BOOKING_ID, res.vehicleIncidents().get(0).bookingId());
    }
}
