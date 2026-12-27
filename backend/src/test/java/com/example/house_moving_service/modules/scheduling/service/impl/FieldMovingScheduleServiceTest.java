package com.example.house_moving_service.modules.scheduling.service.impl;

import com.example.house_moving_service.common.exception.AppException;
import com.example.house_moving_service.common.exception.ErrorCode;
import com.example.house_moving_service.modules.booking.dto.response.BookingRouteResponse;
import com.example.house_moving_service.modules.booking.dto.response.BookingSnapshot;
import com.example.house_moving_service.modules.booking.entity.Booking;
import com.example.house_moving_service.modules.booking.enums.BookingStatus;
import com.example.house_moving_service.modules.booking.service.BookingWorkflowService;
import com.example.house_moving_service.modules.identity.entity.Staff;
import com.example.house_moving_service.modules.inventory.service.MaterialSlipLookupService;
import com.example.house_moving_service.modules.quotation.dto.response.RevisionSummary;
import com.example.house_moving_service.modules.quotation.enums.QuotationStatus;
import com.example.house_moving_service.modules.quotation.service.QuotationLookupService;
import com.example.house_moving_service.modules.scheduling.dto.response.FieldMovingScheduleResponse;
import com.example.house_moving_service.modules.scheduling.entity.MovingSchedule;
import com.example.house_moving_service.modules.scheduling.entity.ScheduleStaffAssignment;
import com.example.house_moving_service.modules.scheduling.entity.ScheduleVehicleAssignment;
import com.example.house_moving_service.modules.scheduling.entity.Vehicle;
import com.example.house_moving_service.modules.scheduling.entity.VehicleType;
import com.example.house_moving_service.modules.scheduling.enums.AssignmentStatus;
import com.example.house_moving_service.modules.scheduling.enums.FieldStage;
import com.example.house_moving_service.modules.scheduling.enums.StaffAssignmentRole;
import com.example.house_moving_service.modules.scheduling.enums.VehicleStatus;
import com.example.house_moving_service.modules.scheduling.mapper.MovingScheduleMapper;
import com.example.house_moving_service.modules.scheduling.repository.MovingScheduleRepository;
import com.example.house_moving_service.modules.scheduling.repository.ScheduleStaffAssignmentRepository;
import com.example.house_moving_service.modules.scheduling.repository.ScheduleVehicleAssignmentRepository;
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
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class FieldMovingScheduleServiceTest {

    private static final int SCHEDULE_ID = 50;
    private static final int BOOKING_ID = 7;
    private static final long USER_ID = 11L;

    @Mock
    private MovingScheduleRepository movingScheduleRepository;
    @Mock
    private ScheduleStaffAssignmentRepository staffAssignmentRepository;
    @Mock
    private ScheduleVehicleAssignmentRepository vehicleAssignmentRepository;
    @Mock
    private BookingWorkflowService bookingWorkflowService;

    @Mock
    private QuotationLookupService quotationLookupService;
    @Mock
    private MaterialSlipLookupService materialSlipLookupService;

    private FieldMovingScheduleServiceImpl service;
    private MovingSchedule schedule;
    private Vehicle truck;

    @BeforeEach
    void setUp() {
        service = new FieldMovingScheduleServiceImpl(movingScheduleRepository, staffAssignmentRepository,
                vehicleAssignmentRepository, bookingWorkflowService, new MovingScheduleMapper(), quotationLookupService,
                materialSlipLookupService);
        Booking booking = Booking.builder().id(BOOKING_ID).bookingCode("BK-0007").status(BookingStatus.ASSIGNED).build();
        schedule = MovingSchedule.builder().id(SCHEDULE_ID).booking(booking)
                .scheduledStartAt(LocalDateTime.of(2026, 11, 20, 8, 0))
                .scheduledEndAt(LocalDateTime.of(2026, 11, 20, 13, 0))
                .fieldStage(FieldStage.NOT_STARTED)
                .note("[2026-11-02 09:00][CREATE][user#2] Lập lịch")
                .build();
        truck = Vehicle.builder().id(1).licensePlate("51C-001").status(VehicleStatus.ACTIVE)
                .vehicleType(VehicleType.builder().id(1).name("Xe 1 tấn").build()).build();
    }

    private ScheduleStaffAssignment row(long staffId, long userId, StaffAssignmentRole role, boolean leader,
                                        AssignmentStatus status) {
        return ScheduleStaffAssignment.builder().id((int) staffId).movingSchedule(schedule)
                .staff(Staff.builder().id(staffId).userId(userId).fullName("NV " + userId).build())
                .role(role).vehicle(role == StaffAssignmentRole.DRIVER ? truck : null)
                .leader(leader).status(status).build();
    }

    @Test
    @DisplayName("getDetail: không được phân công (hoặc dòng đã hủy) → ERR_MOVING_FORBIDDEN")
    void getDetail_notAssigned() {
        when(movingScheduleRepository.findById(SCHEDULE_ID)).thenReturn(Optional.of(schedule));
        when(staffAssignmentRepository.findByMovingScheduleIdAndStaffUserId(SCHEDULE_ID, USER_ID))
                .thenReturn(Optional.of(row(101L, USER_ID, StaffAssignmentRole.LOADER, false, AssignmentStatus.CANCELLED)));

        AppException ex = assertThrows(AppException.class, () -> service.getDetail(SCHEDULE_ID, USER_ID));

        assertEquals(ErrorCode.ERR_MOVING_FORBIDDEN, ex.getErrorCode());
    }

    @Test
    @DisplayName("getDetail: chuyến không tồn tại → ERR_MOVING_SCHEDULE_NOT_FOUND")
    void getDetail_notFound() {
        when(movingScheduleRepository.findById(SCHEDULE_ID)).thenReturn(Optional.empty());

        AppException ex = assertThrows(AppException.class, () -> service.getDetail(SCHEDULE_ID, USER_ID));

        assertEquals(ErrorCode.ERR_MOVING_SCHEDULE_NOT_FOUND, ex.getErrorCode());
    }

    @Test
    @DisplayName("getDetail: vai trò của tôi, Leader, xe tôi lái; đội chỉ gồm dòng còn hiệu lực")
    void getDetail_success() {
        ScheduleStaffAssignment mine = row(101L, USER_ID, StaffAssignmentRole.DRIVER, true, AssignmentStatus.ASSIGNED);
        ScheduleStaffAssignment loader = row(102L, 12L, StaffAssignmentRole.LOADER, false, AssignmentStatus.ASSIGNED);
        ScheduleStaffAssignment removed = row(103L, 13L, StaffAssignmentRole.LOADER, false, AssignmentStatus.CANCELLED);
        when(movingScheduleRepository.findById(SCHEDULE_ID)).thenReturn(Optional.of(schedule));
        when(staffAssignmentRepository.findByMovingScheduleIdAndStaffUserId(SCHEDULE_ID, USER_ID)).thenReturn(Optional.of(mine));
        when(bookingWorkflowService.getSnapshot(BOOKING_ID)).thenReturn(BookingSnapshot.builder().id(BOOKING_ID)
                .bookingCode("BK-0007").status(BookingStatus.ASSIGNED).contactName("Chị Lan").contactPhone("0900000000").build());
        when(bookingWorkflowService.getRoute(BOOKING_ID)).thenReturn(BookingRouteResponse.builder().build());
        when(staffAssignmentRepository.findAllWithStaffByScheduleIds(List.of(SCHEDULE_ID))).thenReturn(List.of(mine, loader, removed));
        when(vehicleAssignmentRepository.findAllWithVehicleByScheduleIds(List.of(SCHEDULE_ID))).thenReturn(List.of(
                ScheduleVehicleAssignment.builder().movingSchedule(schedule).vehicle(truck).status(AssignmentStatus.ASSIGNED).build()));

        LocalDateTime startedAt = LocalDateTime.of(2026, 11, 20, 8, 30);
        schedule.setActualStartAt(startedAt);
        when(quotationLookupService.findRevisions(BOOKING_ID)).thenReturn(List.of(
                RevisionSummary.builder().version(3).status(QuotationStatus.SENT).createdAt(startedAt.plusHours(3)).build(),
                RevisionSummary.builder().version(2).status(QuotationStatus.ACCEPTED).createdAt(startedAt.minusMinutes(20)).build()));

        when(materialSlipLookupService.needsPickup(BOOKING_ID)).thenReturn(true);

        FieldMovingScheduleResponse res = service.getDetail(SCHEDULE_ID, USER_ID);

        // Bản lập sau khi bắt đầu làm là quyết toán, không phải phát sinh
        assertEquals(List.of(2), res.revisions().stream().map(RevisionSummary::version).toList());
        assertEquals(StaffAssignmentRole.DRIVER, res.myRole());
        assertTrue(res.iAmLeader());
        assertTrue(res.materialsRequired());
        assertEquals("51C-001", res.myLicensePlate());
        assertEquals(FieldStage.NOT_STARTED, res.fieldStage());
        assertEquals(2, res.staff().size());
        assertEquals(1, res.vehicles().size());
        assertEquals("Chị Lan", res.contactName());
        assertEquals(1, res.logs().size());
    }

    @Test
    @DisplayName("getMySchedules: các chuyến ASSIGNED của tôi, kèm vai trò")
    void getMySchedules() {
        when(staffAssignmentRepository.findAllActiveOfUser(USER_ID, AssignmentStatus.ASSIGNED)).thenReturn(List.of(
                row(101L, USER_ID, StaffAssignmentRole.LOADER, false, AssignmentStatus.ASSIGNED)));

        List<FieldMovingScheduleResponse> res = service.getMySchedules(USER_ID);

        assertEquals(1, res.size());
        assertEquals(SCHEDULE_ID, res.get(0).id());
        assertEquals("BK-0007", res.get(0).bookingCode());
        assertEquals(StaffAssignmentRole.LOADER, res.get(0).myRole());
    }
}
