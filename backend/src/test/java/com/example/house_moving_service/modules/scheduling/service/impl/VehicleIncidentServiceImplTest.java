package com.example.house_moving_service.modules.scheduling.service.impl;

import com.example.house_moving_service.common.exception.AppException;
import com.example.house_moving_service.common.exception.ErrorCode;
import com.example.house_moving_service.modules.booking.dto.response.BookingSnapshot;
import com.example.house_moving_service.modules.booking.entity.Booking;
import com.example.house_moving_service.modules.booking.enums.BookingStatus;
import com.example.house_moving_service.modules.booking.service.BookingAuditLogger;
import com.example.house_moving_service.modules.booking.service.BookingWorkflowService;
import com.example.house_moving_service.modules.identity.entity.Staff;
import com.example.house_moving_service.modules.identity.enums.RoleCode;
import com.example.house_moving_service.modules.identity.service.StaffLookupService;
import com.example.house_moving_service.modules.scheduling.dto.request.ReportVehicleIncidentRequest;
import com.example.house_moving_service.modules.scheduling.dto.request.ResolveVehicleIncidentRequest;
import com.example.house_moving_service.modules.scheduling.dto.response.VehicleIncidentResponse;
import com.example.house_moving_service.modules.scheduling.entity.MovingSchedule;
import com.example.house_moving_service.modules.scheduling.entity.ResourceDowntime;
import com.example.house_moving_service.modules.scheduling.entity.ScheduleStaffAssignment;
import com.example.house_moving_service.modules.scheduling.entity.ScheduleVehicleAssignment;
import com.example.house_moving_service.modules.scheduling.entity.Vehicle;
import com.example.house_moving_service.modules.scheduling.entity.VehicleIncident;
import com.example.house_moving_service.modules.scheduling.entity.VehicleType;
import com.example.house_moving_service.modules.scheduling.enums.AssignmentStatus;
import com.example.house_moving_service.modules.scheduling.enums.DowntimeReason;
import com.example.house_moving_service.modules.scheduling.enums.DowntimeTarget;
import com.example.house_moving_service.modules.scheduling.enums.FieldStage;
import com.example.house_moving_service.modules.scheduling.enums.IncidentStatus;
import com.example.house_moving_service.modules.scheduling.enums.StaffAssignmentRole;
import com.example.house_moving_service.modules.scheduling.enums.VehicleIncidentKind;
import com.example.house_moving_service.modules.scheduling.enums.VehicleStatus;
import com.example.house_moving_service.modules.scheduling.mapper.MovingScheduleMapper;
import com.example.house_moving_service.modules.scheduling.repository.MovingScheduleRepository;
import com.example.house_moving_service.modules.scheduling.repository.ResourceDowntimeRepository;
import com.example.house_moving_service.modules.scheduling.repository.ScheduleStaffAssignmentRepository;
import com.example.house_moving_service.modules.scheduling.repository.ScheduleVehicleAssignmentRepository;
import com.example.house_moving_service.modules.scheduling.repository.VehicleIncidentRepository;
import com.example.house_moving_service.modules.scheduling.repository.VehicleRepository;
import com.example.house_moving_service.modules.scheduling.util.MovingAuditAction;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyCollection;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class VehicleIncidentServiceImplTest {

    private static final ZoneId ZONE = ZoneId.of("Asia/Ho_Chi_Minh");
    private static final LocalDateTime NOW = LocalDateTime.of(2026, 11, 20, 10, 0);
    private static final Clock CLOCK = Clock.fixed(NOW.atZone(ZONE).toInstant(), ZONE);
    private static final LocalDateTime START = LocalDateTime.of(2026, 11, 20, 8, 0);
    private static final LocalDateTime END = LocalDateTime.of(2026, 11, 20, 13, 0);
    private static final int BOOKING_ID = 7;
    private static final int SCHEDULE_ID = 50;
    private static final int INCIDENT_ID = 3;
    private static final long REPORTER = 11L;
    private static final long COORDINATOR = 2L;

    @Mock
    private VehicleIncidentRepository incidentRepository;
    @Mock
    private MovingScheduleRepository movingScheduleRepository;
    @Mock
    private ScheduleVehicleAssignmentRepository vehicleAssignmentRepository;
    @Mock
    private ScheduleStaffAssignmentRepository staffAssignmentRepository;
    @Mock
    private VehicleRepository vehicleRepository;
    @Mock
    private ResourceDowntimeRepository downtimeRepository;
    @Mock
    private BookingWorkflowService bookingWorkflowService;
    @Mock
    private BookingAuditLogger bookingAuditLogger;
    @Mock
    private StaffLookupService staffLookupService;
    @Mock
    private ResourceLocks resourceLocks;
    @Mock
    private ResourceConflictChecker conflictChecker;

    private VehicleIncidentServiceImpl service;
    private MovingSchedule schedule;
    private VehicleType type;
    private Vehicle broken;
    private ScheduleVehicleAssignment brokenRow;
    private ScheduleStaffAssignment driverRow;
    private Staff oldDriver;

    @BeforeEach
    void setUp() {
        service = new VehicleIncidentServiceImpl(incidentRepository, movingScheduleRepository, vehicleAssignmentRepository,
                staffAssignmentRepository, vehicleRepository, downtimeRepository, bookingWorkflowService, bookingAuditLogger,
                staffLookupService, resourceLocks, conflictChecker, new MovingScheduleMapper(), CLOCK);
        schedule = MovingSchedule.builder().id(SCHEDULE_ID).booking(Booking.builder().id(BOOKING_ID).build())
                .scheduledStartAt(START).scheduledEndAt(END).fieldStage(FieldStage.MOVING).build();
        type = VehicleType.builder().id(1).name("Xe 1 tấn").capacityTons(BigDecimal.ONE).maxWorkers(2).build();
        broken = Vehicle.builder().id(1).licensePlate("51C-001").vehicleType(type).status(VehicleStatus.ACTIVE).build();
        brokenRow = ScheduleVehicleAssignment.builder().id(1).movingSchedule(schedule).vehicle(broken)
                .status(AssignmentStatus.ASSIGNED).build();
        oldDriver = Staff.builder().id(101L).userId(REPORTER).fullName("Tài xế cũ").licenseClass("C").build();
        driverRow = ScheduleStaffAssignment.builder().id(1).movingSchedule(schedule).staff(oldDriver)
                .role(StaffAssignmentRole.DRIVER).vehicle(broken).leader(true).status(AssignmentStatus.ASSIGNED).build();

        when(movingScheduleRepository.findByIdForUpdate(SCHEDULE_ID)).thenReturn(Optional.of(schedule));
        when(movingScheduleRepository.existsById(SCHEDULE_ID)).thenReturn(true);
        when(vehicleAssignmentRepository.findAllByMovingScheduleId(SCHEDULE_ID)).thenReturn(new ArrayList<>(List.of(brokenRow)));
        when(staffAssignmentRepository.findAllByMovingScheduleId(SCHEDULE_ID)).thenReturn(new ArrayList<>(List.of(driverRow)));
        when(staffAssignmentRepository.findByMovingScheduleIdAndStaffUserId(SCHEDULE_ID, REPORTER)).thenReturn(Optional.of(driverRow));
        when(incidentRepository.save(any(VehicleIncident.class))).thenAnswer(inv -> {
            VehicleIncident i = inv.getArgument(0);
            if (i.getId() == null) {
                i.setId(INCIDENT_ID);
            }
            return i;
        });
        bookingStatus(BookingStatus.IN_TRANSIT);
    }

    private void bookingStatus(BookingStatus status) {
        BookingSnapshot snapshot = BookingSnapshot.builder().id(BOOKING_ID).bookingCode("BK-0007").status(status).build();
        when(bookingWorkflowService.getSnapshot(BOOKING_ID)).thenReturn(snapshot);
        when(bookingWorkflowService.lockForUpdate(BOOKING_ID)).thenReturn(snapshot);
    }

    private ReportVehicleIncidentRequest report(int vehicleId) {
        return ReportVehicleIncidentRequest.builder().vehicleId(vehicleId).kind(VehicleIncidentKind.TIRE)
                .description(" Nổ lốp ").build();
    }

    private VehicleIncident reported() {
        VehicleIncident incident = VehicleIncident.builder().id(INCIDENT_ID).movingSchedule(schedule).vehicle(broken)
                .kind(VehicleIncidentKind.ENGINE).description("Chết máy").status(IncidentStatus.REPORTED)
                .reportedBy(REPORTER).reportedAt(NOW.minusMinutes(30)).build();
        when(incidentRepository.findScheduleIdById(INCIDENT_ID)).thenReturn(Optional.of(SCHEDULE_ID));
        when(incidentRepository.findByIdForUpdate(INCIDENT_ID)).thenReturn(Optional.of(incident));
        return incident;
    }

    // ------------------------------------------------------------------ báo sự cố

    @Test
    @DisplayName("report: không được phân công → ERR_MOVING_FORBIDDEN")
    void report_notAssigned() {
        when(staffAssignmentRepository.findByMovingScheduleIdAndStaffUserId(SCHEDULE_ID, 99L)).thenReturn(Optional.empty());

        AppException ex = assertThrows(AppException.class, () -> service.report(SCHEDULE_ID, report(1), 99L));

        assertEquals(ErrorCode.ERR_MOVING_FORBIDDEN, ex.getErrorCode());
    }

    @Test
    @DisplayName("report: đã bàn giao / đơn chưa xếp đội → ERR_MOVING_INVALID_STATUS")
    void report_invalidState() {
        schedule.setFieldStage(FieldStage.HANDED_OVER);
        assertEquals(ErrorCode.ERR_MOVING_INVALID_STATUS, assertThrows(AppException.class,
                () -> service.report(SCHEDULE_ID, report(1), REPORTER)).getErrorCode());

        schedule.setFieldStage(FieldStage.NOT_STARTED);
        bookingStatus(BookingStatus.QUOTED_PENDING_SCHEDULE);
        assertEquals(ErrorCode.ERR_MOVING_INVALID_STATUS, assertThrows(AppException.class,
                () -> service.report(SCHEDULE_ID, report(1), REPORTER)).getErrorCode());
    }

    @Test
    @DisplayName("report: xe không chạy chuyến → ERR_MOVING_ASSIGNMENT_INVALID")
    void report_vehicleNotOnTrip() {
        AppException ex = assertThrows(AppException.class, () -> service.report(SCHEDULE_ID, report(9), REPORTER));

        assertEquals(ErrorCode.ERR_MOVING_ASSIGNMENT_INVALID, ex.getErrorCode());
    }

    @Test
    @DisplayName("report: xe còn sự cố chưa xử lý → ERR_INCIDENT_INVALID_STATUS")
    void report_duplicate() {
        when(incidentRepository.existsByMovingScheduleIdAndVehicleIdAndStatus(SCHEDULE_ID, 1, IncidentStatus.REPORTED))
                .thenReturn(true);

        AppException ex = assertThrows(AppException.class, () -> service.report(SCHEDULE_ID, report(1), REPORTER));

        assertEquals(ErrorCode.ERR_INCIDENT_INVALID_STATUS, ex.getErrorCode());
        verify(incidentRepository, never()).save(any());
    }

    @Test
    @DisplayName("report: lưu REPORTED, ghi nhật ký chuyến và VEHICLE_INCIDENT_REPORTED")
    void report_success() {
        VehicleIncidentResponse res = service.report(SCHEDULE_ID, report(1), REPORTER);

        assertEquals(INCIDENT_ID, res.id());
        assertEquals(IncidentStatus.REPORTED, res.status());
        assertEquals("Nổ lốp", res.description());
        assertEquals(REPORTER, res.reportedBy());
        assertEquals(NOW, res.reportedAt());
        assertTrue(schedule.getNote().contains("[VEHICLE_INCIDENT]"));
        verify(bookingAuditLogger).log(eq(BOOKING_ID), eq(REPORTER), eq(MovingAuditAction.VEHICLE_INCIDENT_REPORTED), anyString());
    }

    // ------------------------------------------------------------------ xử lý

    @Test
    @DisplayName("resolve: sự cố đã xử lý → ERR_INCIDENT_INVALID_STATUS")
    void resolve_alreadyResolved() {
        reported().setStatus(IncidentStatus.RESOLVED);

        AppException ex = assertThrows(AppException.class,
                () -> service.resolve(INCIDENT_ID, new ResolveVehicleIncidentRequest(), COORDINATOR));

        assertEquals(ErrorCode.ERR_INCIDENT_INVALID_STATUS, ex.getErrorCode());
    }

    @Test
    @DisplayName("resolve: không tồn tại → ERR_INCIDENT_NOT_FOUND")
    void resolve_notFound() {
        when(incidentRepository.findScheduleIdById(INCIDENT_ID)).thenReturn(Optional.empty());

        AppException ex = assertThrows(AppException.class,
                () -> service.resolve(INCIDENT_ID, new ResolveVehicleIncidentRequest(), COORDINATOR));

        assertEquals(ErrorCode.ERR_INCIDENT_NOT_FOUND, ex.getErrorCode());
    }

    @Test
    @DisplayName("resolve: sửa tại chỗ → RESOLVED, không đổi đội")
    void resolve_onSite() {
        VehicleIncident incident = reported();

        VehicleIncidentResponse res = service.resolve(INCIDENT_ID, new ResolveVehicleIncidentRequest(), COORDINATOR);

        assertEquals(IncidentStatus.RESOLVED, res.status());
        assertEquals(COORDINATOR, incident.getResolvedBy());
        assertEquals(NOW, incident.getResolvedAt());
        verify(vehicleAssignmentRepository, never()).saveAll(any());
        verify(bookingAuditLogger).log(eq(BOOKING_ID), eq(COORDINATOR), eq(MovingAuditAction.VEHICLE_INCIDENT_RESOLVED), anyString());
    }

    @Test
    @DisplayName("resolve: thay xe → xe hỏng bị gỡ, xe thay được gán, tài xế chuyển sang xe thay; kiểm tra phần còn lại của chuyến")
    void resolve_replaceVehicle() {
        reported();
        Vehicle spare = Vehicle.builder().id(2).licensePlate("51C-002").vehicleType(type).status(VehicleStatus.ACTIVE).build();
        when(vehicleRepository.findWithTypeById(2)).thenReturn(Optional.of(spare));

        VehicleIncidentResponse res = service.resolve(INCIDENT_ID,
                ResolveVehicleIncidentRequest.builder().replacementVehicleId(2).build(), COORDINATOR);

        assertEquals(AssignmentStatus.CANCELLED, brokenRow.getStatus());
        assertEquals(2, driverRow.getVehicle().getId());
        assertEquals("51C-002", res.replacementLicensePlate());
        verify(resourceLocks).lockVehicles(List.of(1, 2));
        // Chuyến đang chạy: kiểm tra từ bây giờ tới giờ hẹn kết thúc
        verify(conflictChecker).ensureVehiclesFree(anyCollection(), eq(NOW), eq(END), eq(SCHEDULE_ID));
    }

    @Test
    @DisplayName("resolve: xe thay đã ngừng dùng → ERR_MOVING_VEHICLE_UNAVAILABLE")
    void resolve_replacementInactive() {
        reported();
        when(vehicleRepository.findWithTypeById(2)).thenReturn(Optional.of(
                Vehicle.builder().id(2).licensePlate("51C-002").vehicleType(type).status(VehicleStatus.INACTIVE).build()));

        AppException ex = assertThrows(AppException.class, () -> service.resolve(INCIDENT_ID,
                ResolveVehicleIncidentRequest.builder().replacementVehicleId(2).build(), COORDINATOR));

        assertEquals(ErrorCode.ERR_MOVING_VEHICLE_UNAVAILABLE, ex.getErrorCode());
    }

    @Test
    @DisplayName("resolve: xe thay trùng chuyến khác → lỗi trùng lịch, sự cố vẫn REPORTED")
    void resolve_replacementBusy() {
        VehicleIncident incident = reported();
        when(vehicleRepository.findWithTypeById(2)).thenReturn(Optional.of(
                Vehicle.builder().id(2).licensePlate("51C-002").vehicleType(type).status(VehicleStatus.ACTIVE).build()));
        doThrow(new AppException(ErrorCode.ERR_MOVING_VEHICLE_CONFLICT, "51C-002"))
                .when(conflictChecker).ensureVehiclesFree(anyCollection(), any(), any(), eq(SCHEDULE_ID));

        AppException ex = assertThrows(AppException.class, () -> service.resolve(INCIDENT_ID,
                ResolveVehicleIncidentRequest.builder().replacementVehicleId(2).build(), COORDINATOR));

        assertEquals(ErrorCode.ERR_MOVING_VEHICLE_CONFLICT, ex.getErrorCode());
        assertEquals(IncidentStatus.REPORTED, incident.getStatus());
    }

    @Test
    @DisplayName("resolve: thay tài xế → người cũ bị gỡ, người mới lái xe đó và nhận Leader")
    void resolve_replaceDriver() {
        reported();
        Staff newDriver = Staff.builder().id(105L).userId(15L).fullName("Tài xế mới").licenseClass("C")
                .licenseExpiresAt(LocalDate.of(2030, 1, 1)).build();
        when(staffLookupService.isActiveStaffWithRole(15L, RoleCode.STAFF)).thenReturn(true);
        when(staffLookupService.getReference(15L)).thenReturn(newDriver);

        VehicleIncidentResponse res = service.resolve(INCIDENT_ID,
                ResolveVehicleIncidentRequest.builder().replacementDriverUserId(15L).build(), COORDINATOR);

        assertEquals(AssignmentStatus.CANCELLED, driverRow.getStatus());
        assertFalse(driverRow.isLeader());
        @SuppressWarnings("unchecked")
        ArgumentCaptor<List<ScheduleStaffAssignment>> captor = ArgumentCaptor.forClass(List.class);
        verify(staffAssignmentRepository).saveAll(captor.capture());
        ScheduleStaffAssignment added = captor.getValue().stream()
                .filter(a -> a.getStaff().getId() == 105L).findFirst().orElseThrow();
        assertEquals(StaffAssignmentRole.DRIVER, added.getRole());
        assertEquals(1, added.getVehicle().getId());
        assertTrue(added.isLeader());
        assertEquals(15L, res.replacementDriverUserId());
        verify(resourceLocks).lockStaff(List.of(105L));
    }

    @Test
    @DisplayName("resolve: tài xế thay không có bằng → ERR_MOVING_DRIVER_LICENSE")
    void resolve_replacementDriverNoLicense() {
        reported();
        when(staffLookupService.isActiveStaffWithRole(15L, RoleCode.STAFF)).thenReturn(true);
        when(staffLookupService.getReference(15L)).thenReturn(Staff.builder().id(105L).userId(15L).fullName("Không bằng").build());

        AppException ex = assertThrows(AppException.class, () -> service.resolve(INCIDENT_ID,
                ResolveVehicleIncidentRequest.builder().replacementDriverUserId(15L).build(), COORDINATOR));

        assertEquals(ErrorCode.ERR_MOVING_DRIVER_LICENSE, ex.getErrorCode());
    }

    @Test
    @DisplayName("resolve: repairUntil → lịch nghỉ REPAIR cho xe hỏng từ hôm nay")
    void resolve_repairDowntime() {
        reported();
        LocalDate until = NOW.toLocalDate().plusDays(3);

        service.resolve(INCIDENT_ID, ResolveVehicleIncidentRequest.builder().repairUntil(until).build(), COORDINATOR);

        ArgumentCaptor<ResourceDowntime> captor = ArgumentCaptor.forClass(ResourceDowntime.class);
        verify(downtimeRepository).save(captor.capture());
        ResourceDowntime downtime = captor.getValue();
        assertEquals(DowntimeTarget.VEHICLE, downtime.getTarget());
        assertEquals(DowntimeReason.REPAIR, downtime.getReason());
        assertEquals(broken, downtime.getVehicle());
        assertEquals(NOW.toLocalDate(), downtime.getFromDate());
        assertEquals(until, downtime.getToDate());
        assertEquals(COORDINATOR, downtime.getCreatedBy());
    }

    @Test
    @DisplayName("resolve: repairUntil ở quá khứ → ERR_DOWNTIME_INVALID")
    void resolve_repairInPast() {
        reported();

        AppException ex = assertThrows(AppException.class, () -> service.resolve(INCIDENT_ID,
                ResolveVehicleIncidentRequest.builder().repairUntil(NOW.toLocalDate().minusDays(1)).build(), COORDINATOR));

        assertEquals(ErrorCode.ERR_DOWNTIME_INVALID, ex.getErrorCode());
    }

    @Test
    @DisplayName("resolve: đã bàn giao thì không thay xe được → ERR_MOVING_INVALID_STATUS")
    void resolve_replaceAfterHandover() {
        reported();
        schedule.setFieldStage(FieldStage.HANDED_OVER);

        AppException ex = assertThrows(AppException.class, () -> service.resolve(INCIDENT_ID,
                ResolveVehicleIncidentRequest.builder().replacementVehicleId(2).build(), COORDINATOR));

        assertEquals(ErrorCode.ERR_MOVING_INVALID_STATUS, ex.getErrorCode());
    }
}
