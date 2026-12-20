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
import com.example.house_moving_service.modules.identity.service.UserLookupService;
import com.example.house_moving_service.modules.scheduling.config.MovingProperties;
import com.example.house_moving_service.modules.scheduling.dto.request.AssignStaffRequest;
import com.example.house_moving_service.modules.scheduling.dto.request.AssignVehiclesRequest;
import com.example.house_moving_service.modules.scheduling.dto.request.CreateMovingScheduleRequest;
import com.example.house_moving_service.modules.scheduling.dto.request.RescheduleMovingRequest;
import com.example.house_moving_service.modules.scheduling.dto.response.ManagementMovingScheduleResponse;
import com.example.house_moving_service.modules.scheduling.dto.response.TeamRequirementResponse;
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
import java.util.Map;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyCollection;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class ManagementMovingScheduleServiceImplTest {

    private static final ZoneId ZONE = ZoneId.of("Asia/Ho_Chi_Minh");
    private static final LocalDateTime NOW = LocalDateTime.of(2026, 11, 2, 9, 0);
    private static final Clock CLOCK = Clock.fixed(NOW.atZone(ZONE).toInstant(), ZONE);
    private static final LocalDateTime START = LocalDateTime.of(2026, 11, 20, 8, 0);
    private static final LocalDateTime END = LocalDateTime.of(2026, 11, 20, 13, 0);
    private static final int BOOKING_ID = 7;
    private static final int SCHEDULE_ID = 50;
    private static final long ACTOR = 2L;

    @Mock
    private MovingScheduleRepository movingScheduleRepository;
    @Mock
    private ScheduleStaffAssignmentRepository staffAssignmentRepository;
    @Mock
    private ScheduleVehicleAssignmentRepository vehicleAssignmentRepository;
    @Mock
    private VehicleRepository vehicleRepository;
    @Mock
    private BookingWorkflowService bookingWorkflowService;
    @Mock
    private BookingAuditLogger bookingAuditLogger;
    @Mock
    private StaffLookupService staffLookupService;
    @Mock
    private UserLookupService userLookupService;
    @Mock
    private ResourceLocks resourceLocks;
    @Mock
    private ResourceConflictChecker conflictChecker;
    @Mock
    private TeamRequirementEvaluator teamEvaluator;

    private ManagementMovingScheduleServiceImpl service;
    private Booking booking;
    private VehicleType small;
    private VehicleType big;

    @BeforeEach
    void setUp() {
        service = new ManagementMovingScheduleServiceImpl(movingScheduleRepository, staffAssignmentRepository,
                vehicleAssignmentRepository, vehicleRepository, bookingWorkflowService, bookingAuditLogger,
                staffLookupService, userLookupService, resourceLocks, conflictChecker, teamEvaluator,
                new MovingScheduleMapper(), new MovingProperties(), CLOCK);
        booking = Booking.builder().id(BOOKING_ID).bookingCode("BK-0007").status(BookingStatus.QUOTED_PENDING_SCHEDULE).build();
        small = VehicleType.builder().id(1).name("Xe 1 tấn").capacityTons(new BigDecimal("1.00")).maxWorkers(2).isActive(true).build();
        big = VehicleType.builder().id(2).name("Xe 2.5 tấn").capacityTons(new BigDecimal("2.50")).maxWorkers(3).isActive(true).build();

        bookingStatus(BookingStatus.QUOTED_PENDING_SCHEDULE);
        when(bookingWorkflowService.getReference(BOOKING_ID)).thenReturn(booking);
        when(movingScheduleRepository.save(any(MovingSchedule.class))).thenAnswer(inv -> {
            MovingSchedule s = inv.getArgument(0);
            if (s.getId() == null) {
                s.setId(SCHEDULE_ID);
            }
            return s;
        });
        when(movingScheduleRepository.findByBookingId(BOOKING_ID)).thenReturn(Optional.empty());
        when(teamEvaluator.hasAcceptedQuote(BOOKING_ID)).thenReturn(true);
        team(false);
    }

    // ------------------------------------------------------------------ helpers

    private void bookingStatus(BookingStatus status) {
        BookingSnapshot snapshot = BookingSnapshot.builder().id(BOOKING_ID).bookingCode("BK-0007").status(status).build();
        when(bookingWorkflowService.getSnapshot(BOOKING_ID)).thenReturn(snapshot);
        when(bookingWorkflowService.lockForUpdate(BOOKING_ID)).thenReturn(snapshot);
    }

    private void team(boolean complete) {
        when(teamEvaluator.evaluate(eq(BOOKING_ID), anyList(), anyList())).thenReturn(TeamRequirementResponse.builder()
                .complete(complete).vehicles(List.of()).missing(complete ? List.of() : List.of("Thiếu người")).build());
    }

    private MovingSchedule schedule(FieldStage stage) {
        MovingSchedule schedule = MovingSchedule.builder().id(SCHEDULE_ID).booking(booking)
                .scheduledStartAt(START).scheduledEndAt(END).fieldStage(stage).build();
        when(movingScheduleRepository.findByIdForUpdate(SCHEDULE_ID)).thenReturn(Optional.of(schedule));
        when(movingScheduleRepository.findById(SCHEDULE_ID)).thenReturn(Optional.of(schedule));
        return schedule;
    }

    private static Vehicle vehicle(int id, VehicleType type) {
        return Vehicle.builder().id(id).licensePlate("51C-00" + id).vehicleType(type).status(VehicleStatus.ACTIVE).build();
    }

    private static Staff staff(long staffId, long userId, String name, boolean licensed) {
        return Staff.builder().id(staffId).userId(userId).fullName(name)
                .licenseClass(licensed ? "C" : null)
                .licenseExpiresAt(licensed ? LocalDate.of(2030, 1, 1) : null)
                .build();
    }

    private void activeStaff(Staff... list) {
        for (Staff s : list) {
            when(staffLookupService.isActiveStaffWithRole(s.getUserId(), RoleCode.STAFF)).thenReturn(true);
            when(staffLookupService.getReference(s.getUserId())).thenReturn(s);
        }
    }

    private void tripVehicles(MovingSchedule schedule, Vehicle... vehicles) {
        List<ScheduleVehicleAssignment> rows = new ArrayList<>();
        for (Vehicle v : vehicles) {
            rows.add(ScheduleVehicleAssignment.builder().movingSchedule(schedule).vehicle(v).status(AssignmentStatus.ASSIGNED).build());
        }
        when(vehicleAssignmentRepository.findAllByMovingScheduleId(SCHEDULE_ID)).thenReturn(rows);
    }

    private static AssignStaffRequest.Item driver(long userId, int vehicleId) {
        return AssignStaffRequest.Item.builder().userId(userId).role(StaffAssignmentRole.DRIVER).vehicleId(vehicleId).build();
    }

    private static AssignStaffRequest.Item loader(long userId) {
        return AssignStaffRequest.Item.builder().userId(userId).role(StaffAssignmentRole.LOADER).build();
    }

    @SuppressWarnings("unchecked")
    private List<ScheduleStaffAssignment> savedStaff() {
        ArgumentCaptor<List<ScheduleStaffAssignment>> captor = ArgumentCaptor.forClass(List.class);
        verify(staffAssignmentRepository).saveAll(captor.capture());
        return captor.getValue();
    }

    private static CreateMovingScheduleRequest createRequest(LocalDateTime start, LocalDateTime end) {
        return CreateMovingScheduleRequest.builder().scheduledStartAt(start).scheduledEndAt(end).build();
    }

    // ------------------------------------------------------------------ create

    @Test
    @DisplayName("create: đơn chưa đặt cọc → ERR_MOVING_BOOKING_NOT_SCHEDULABLE")
    void create_bookingNotDeposited() {
        bookingStatus(BookingStatus.SURVEYED_PENDING_CONFIRM);

        AppException ex = assertThrows(AppException.class,
                () -> service.create(BOOKING_ID, createRequest(START, END), ACTOR));

        assertEquals(ErrorCode.ERR_MOVING_BOOKING_NOT_SCHEDULABLE, ex.getErrorCode());
        verify(movingScheduleRepository, never()).save(any());
    }

    @Test
    @DisplayName("create: đơn đã có chuyến → ERR_MOVING_SCHEDULE_EXISTS")
    void create_alreadyScheduled() {
        when(movingScheduleRepository.findByBookingId(BOOKING_ID))
                .thenReturn(Optional.of(MovingSchedule.builder().id(9).build()));

        AppException ex = assertThrows(AppException.class,
                () -> service.create(BOOKING_ID, createRequest(START, END), ACTOR));

        assertEquals(ErrorCode.ERR_MOVING_SCHEDULE_EXISTS, ex.getErrorCode());
    }

    @Test
    @DisplayName("create: chưa có báo giá chấp nhận → ERR_MOVING_NO_ACCEPTED_QUOTE")
    void create_noAcceptedQuote() {
        when(teamEvaluator.hasAcceptedQuote(BOOKING_ID)).thenReturn(false);

        AppException ex = assertThrows(AppException.class,
                () -> service.create(BOOKING_ID, createRequest(START, END), ACTOR));

        assertEquals(ErrorCode.ERR_MOVING_NO_ACCEPTED_QUOTE, ex.getErrorCode());
    }

    @Test
    @DisplayName("create: bắt đầu ở quá khứ / kết thúc trước bắt đầu / quá 24h → ERR_MOVING_SCHEDULE_INVALID_TIME")
    void create_invalidTime() {
        assertEquals(ErrorCode.ERR_MOVING_SCHEDULE_INVALID_TIME, assertThrows(AppException.class,
                () -> service.create(BOOKING_ID, createRequest(NOW.minusHours(1), NOW.plusHours(2)), ACTOR)).getErrorCode());
        assertEquals(ErrorCode.ERR_MOVING_SCHEDULE_INVALID_TIME, assertThrows(AppException.class,
                () -> service.create(BOOKING_ID, createRequest(END, START), ACTOR)).getErrorCode());
        assertEquals(ErrorCode.ERR_MOVING_SCHEDULE_INVALID_TIME, assertThrows(AppException.class,
                () -> service.create(BOOKING_ID, createRequest(START, START.plusHours(25)), ACTOR)).getErrorCode());
    }

    @Test
    @DisplayName("create: lưu chuyến, ghi nhật ký CREATE và SCHEDULE_CREATED, đơn chưa đổi trạng thái")
    void create_success() {
        ManagementMovingScheduleResponse res = service.create(BOOKING_ID, CreateMovingScheduleRequest.builder()
                .scheduledStartAt(START).scheduledEndAt(END).note("Gọi trước 30 phút").build(), ACTOR);

        assertEquals(SCHEDULE_ID, res.schedule().id());
        assertEquals(FieldStage.NOT_STARTED, res.schedule().fieldStage());
        assertTrue(res.schedule().note().contains("[CREATE]"));
        assertTrue(res.schedule().note().contains("Gọi trước 30 phút"));
        verify(bookingAuditLogger).log(eq(BOOKING_ID), eq(ACTOR), eq(MovingAuditAction.SCHEDULE_CREATED), anyString());
        verify(bookingWorkflowService, never()).transitionStatus(any(), any(), any(), any(), any());
    }

    // ------------------------------------------------------------------ xe

    @Test
    @DisplayName("assignVehicles: đội đã bắt đầu → ERR_MOVING_INVALID_STATUS")
    void assignVehicles_started() {
        schedule(FieldStage.WORKING);

        AppException ex = assertThrows(AppException.class, () -> service.assignVehicles(SCHEDULE_ID,
                AssignVehiclesRequest.builder().vehicleIds(List.of(1)).build(), ACTOR));

        assertEquals(ErrorCode.ERR_MOVING_INVALID_STATUS, ex.getErrorCode());
    }

    @Test
    @DisplayName("assignVehicles: đơn đang chạy (IN_TRANSIT) → ERR_MOVING_BOOKING_NOT_SCHEDULABLE")
    void assignVehicles_bookingInTransit() {
        bookingStatus(BookingStatus.IN_TRANSIT);
        schedule(FieldStage.NOT_STARTED);

        AppException ex = assertThrows(AppException.class, () -> service.assignVehicles(SCHEDULE_ID,
                AssignVehiclesRequest.builder().vehicleIds(List.of(1)).build(), ACTOR));

        assertEquals(ErrorCode.ERR_MOVING_BOOKING_NOT_SCHEDULABLE, ex.getErrorCode());
    }

    @Test
    @DisplayName("assignVehicles: danh sách xe bị trùng → ERR_MOVING_ASSIGNMENT_INVALID")
    void assignVehicles_duplicate() {
        schedule(FieldStage.NOT_STARTED);

        AppException ex = assertThrows(AppException.class, () -> service.assignVehicles(SCHEDULE_ID,
                AssignVehiclesRequest.builder().vehicleIds(List.of(1, 1)).build(), ACTOR));

        assertEquals(ErrorCode.ERR_MOVING_ASSIGNMENT_INVALID, ex.getErrorCode());
    }

    @Test
    @DisplayName("assignVehicles: xe ngừng dùng → ERR_MOVING_VEHICLE_UNAVAILABLE")
    void assignVehicles_inactiveVehicle() {
        schedule(FieldStage.NOT_STARTED);
        Vehicle v = vehicle(1, small);
        v.setStatus(VehicleStatus.INACTIVE);
        when(vehicleRepository.findAllById(List.of(1))).thenReturn(List.of(v));

        AppException ex = assertThrows(AppException.class, () -> service.assignVehicles(SCHEDULE_ID,
                AssignVehiclesRequest.builder().vehicleIds(List.of(1)).build(), ACTOR));

        assertEquals(ErrorCode.ERR_MOVING_VEHICLE_UNAVAILABLE, ex.getErrorCode());
    }

    @Test
    @DisplayName("assignVehicles: xe trùng chuyến khác → lỗi của bộ kiểm tra, không lưu gì")
    void assignVehicles_conflict() {
        schedule(FieldStage.NOT_STARTED);
        when(vehicleRepository.findAllById(List.of(1))).thenReturn(List.of(vehicle(1, small)));
        doThrow(new AppException(ErrorCode.ERR_MOVING_VEHICLE_CONFLICT, "51C-001"))
                .when(conflictChecker).ensureVehiclesFree(anyCollection(), eq(START), eq(END), eq(SCHEDULE_ID));

        AppException ex = assertThrows(AppException.class, () -> service.assignVehicles(SCHEDULE_ID,
                AssignVehiclesRequest.builder().vehicleIds(List.of(1)).build(), ACTOR));

        assertEquals(ErrorCode.ERR_MOVING_VEHICLE_CONFLICT, ex.getErrorCode());
        verify(vehicleAssignmentRepository, never()).saveAll(any());
    }

    @Test
    @DisplayName("assignVehicles: bỏ xe cũ thì hủy dòng xe và gỡ tài xế của xe đó")
    void assignVehicles_replaceRemovesDriver() {
        MovingSchedule schedule = schedule(FieldStage.NOT_STARTED);
        Vehicle oldVehicle = vehicle(1, small);
        tripVehicles(schedule, oldVehicle);
        ScheduleStaffAssignment oldDriver = ScheduleStaffAssignment.builder().id(1).movingSchedule(schedule)
                .staff(staff(101L, 11L, "Tài xế cũ", true)).role(StaffAssignmentRole.DRIVER).vehicle(oldVehicle)
                .leader(true).status(AssignmentStatus.ASSIGNED).build();
        when(staffAssignmentRepository.findAllByMovingScheduleId(SCHEDULE_ID)).thenReturn(List.of(oldDriver));
        when(vehicleRepository.findAllById(List.of(2))).thenReturn(List.of(vehicle(2, big)));

        service.assignVehicles(SCHEDULE_ID, AssignVehiclesRequest.builder().vehicleIds(List.of(2)).build(), ACTOR);

        assertEquals(AssignmentStatus.CANCELLED, oldDriver.getStatus());
        assertFalse(oldDriver.isLeader());
        verify(resourceLocks).lockVehicles(List.of(2));
        assertTrue(schedule.getNote().contains("Gỡ tài xế của xe bị bỏ: Tài xế cũ"));
        verify(bookingAuditLogger).log(eq(BOOKING_ID), eq(ACTOR), eq(MovingAuditAction.TEAM_CHANGED), anyString());
    }

    // ------------------------------------------------------------------ người

    @Test
    @DisplayName("assignStaff: tài xế không lái xe của chuyến → ERR_MOVING_ASSIGNMENT_INVALID")
    void assignStaff_driverWithoutTripVehicle() {
        MovingSchedule schedule = schedule(FieldStage.NOT_STARTED);
        tripVehicles(schedule, vehicle(1, small));

        AppException ex = assertThrows(AppException.class, () -> service.assignStaff(SCHEDULE_ID,
                AssignStaffRequest.builder().assignments(List.of(driver(11L, 99))).build(), ACTOR));

        assertEquals(ErrorCode.ERR_MOVING_ASSIGNMENT_INVALID, ex.getErrorCode());
    }

    @Test
    @DisplayName("validateStaffItems: người bốc xếp kèm xe / 2 Leader / 2 tài xế một xe → ERR_MOVING_ASSIGNMENT_INVALID")
    void validateStaffItems_invalid() {
        Map<Integer, Vehicle> trip = Map.of(1, vehicle(1, small));
        AssignStaffRequest.Item loaderWithVehicle = AssignStaffRequest.Item.builder().userId(12L)
                .role(StaffAssignmentRole.LOADER).vehicleId(1).build();
        assertThrows(AppException.class, () -> ManagementMovingScheduleServiceImpl.validateStaffItems(
                List.of(driver(11L, 1), loaderWithVehicle), trip));

        AssignStaffRequest.Item leader1 = AssignStaffRequest.Item.builder().userId(11L).role(StaffAssignmentRole.DRIVER)
                .vehicleId(1).leader(true).build();
        AssignStaffRequest.Item leader2 = AssignStaffRequest.Item.builder().userId(12L).role(StaffAssignmentRole.LOADER)
                .leader(true).build();
        assertThrows(AppException.class, () -> ManagementMovingScheduleServiceImpl.validateStaffItems(
                List.of(leader1, leader2), trip));

        assertThrows(AppException.class, () -> ManagementMovingScheduleServiceImpl.validateStaffItems(
                List.of(driver(11L, 1), driver(12L, 1)), trip));
    }

    @Test
    @DisplayName("assignStaff: không phải STAFF đang làm việc → ERR_MOVING_STAFF_INVALID")
    void assignStaff_notActiveStaff() {
        MovingSchedule schedule = schedule(FieldStage.NOT_STARTED);
        tripVehicles(schedule, vehicle(1, small));
        when(staffLookupService.isActiveStaffWithRole(anyLong(), eq(RoleCode.STAFF))).thenReturn(false);

        AppException ex = assertThrows(AppException.class, () -> service.assignStaff(SCHEDULE_ID,
                AssignStaffRequest.builder().assignments(List.of(loader(12L))).build(), ACTOR));

        assertEquals(ErrorCode.ERR_MOVING_STAFF_INVALID, ex.getErrorCode());
    }

    @Test
    @DisplayName("assignStaff: tài xế không có bằng → ERR_MOVING_DRIVER_LICENSE")
    void assignStaff_driverWithoutLicense() {
        MovingSchedule schedule = schedule(FieldStage.NOT_STARTED);
        tripVehicles(schedule, vehicle(1, small));
        activeStaff(staff(101L, 11L, "Không bằng", false));

        AppException ex = assertThrows(AppException.class, () -> service.assignStaff(SCHEDULE_ID,
                AssignStaffRequest.builder().assignments(List.of(driver(11L, 1))).build(), ACTOR));

        assertEquals(ErrorCode.ERR_MOVING_DRIVER_LICENSE, ex.getErrorCode());
    }

    @Test
    @DisplayName("ensureDriverLicense: bằng hết hạn trước ngày chạy → ERR_MOVING_DRIVER_LICENSE")
    void ensureDriverLicense_expired() {
        Staff expired = Staff.builder().id(1L).fullName("Hết hạn").licenseClass("C")
                .licenseExpiresAt(LocalDate.of(2026, 11, 19)).build();

        AppException ex = assertThrows(AppException.class,
                () -> ManagementMovingScheduleServiceImpl.ensureDriverLicense(expired, START.toLocalDate()));

        assertEquals(ErrorCode.ERR_MOVING_DRIVER_LICENSE, ex.getErrorCode());
    }

    @Test
    @DisplayName("assignStaff: vượt số chỗ của các xe → ERR_MOVING_ASSIGNMENT_INVALID")
    void assignStaff_overSeats() {
        MovingSchedule schedule = schedule(FieldStage.NOT_STARTED);
        tripVehicles(schedule, vehicle(1, small));
        activeStaff(staff(101L, 11L, "A", true), staff(102L, 12L, "B", false), staff(103L, 13L, "C", false));

        AppException ex = assertThrows(AppException.class, () -> service.assignStaff(SCHEDULE_ID,
                AssignStaffRequest.builder().assignments(List.of(driver(11L, 1), loader(12L), loader(13L))).build(), ACTOR));

        assertEquals(ErrorCode.ERR_MOVING_ASSIGNMENT_INVALID, ex.getErrorCode());
    }

    @Test
    @DisplayName("assignStaff: đủ đội → đơn ASSIGNED; không chọn Leader thì lấy tài xế xe lớn nhất")
    void assignStaff_completeTeam() {
        MovingSchedule schedule = schedule(FieldStage.NOT_STARTED);
        tripVehicles(schedule, vehicle(1, small), vehicle(2, big));
        activeStaff(staff(101L, 11L, "Tài xế nhỏ", true), staff(102L, 12L, "Tài xế lớn", true),
                staff(103L, 13L, "Bốc xếp", false));
        team(true);

        service.assignStaff(SCHEDULE_ID, AssignStaffRequest.builder()
                .assignments(List.of(driver(11L, 1), driver(12L, 2), loader(13L))).build(), ACTOR);

        List<ScheduleStaffAssignment> saved = savedStaff();
        assertEquals(3, saved.size());
        ScheduleStaffAssignment bigDriver = saved.stream()
                .filter(a -> a.getStaff().getId() == 102L).findFirst().orElseThrow();
        assertTrue(bigDriver.isLeader());
        assertEquals(2, bigDriver.getVehicle().getId());
        assertEquals(1, saved.stream().filter(ScheduleStaffAssignment::isLeader).count());
        verify(resourceLocks).lockStaff(List.of(101L, 102L, 103L));
        verify(conflictChecker).ensureStaffFree(anyCollection(), eq(START), eq(END), eq(SCHEDULE_ID));
        verify(bookingWorkflowService).transitionStatus(eq(BOOKING_ID), eq(BookingStatus.ASSIGNED), eq(ACTOR),
                eq(MovingAuditAction.TEAM_ASSIGNED), anyString());
    }

    @Test
    @DisplayName("assignStaff: người được đánh dấu leader được làm Leader")
    void assignStaff_markedLeader() {
        MovingSchedule schedule = schedule(FieldStage.NOT_STARTED);
        tripVehicles(schedule, vehicle(2, big));
        activeStaff(staff(102L, 12L, "Tài xế", true), staff(103L, 13L, "Trưởng nhóm", false));

        service.assignStaff(SCHEDULE_ID, AssignStaffRequest.builder().assignments(List.of(driver(12L, 2),
                AssignStaffRequest.Item.builder().userId(13L).role(StaffAssignmentRole.LOADER).leader(true).build())).build(), ACTOR);

        ScheduleStaffAssignment leader = savedStaff().stream().filter(ScheduleStaffAssignment::isLeader).findFirst().orElseThrow();
        assertEquals(103L, leader.getStaff().getId());
    }

    @Test
    @DisplayName("assignStaff: đơn đang ASSIGNED mà đội thiếu lại → QUOTED_PENDING_SCHEDULE")
    void assignStaff_teamBecomesIncomplete() {
        bookingStatus(BookingStatus.ASSIGNED);
        MovingSchedule schedule = schedule(FieldStage.NOT_STARTED);
        tripVehicles(schedule, vehicle(1, small));
        activeStaff(staff(101L, 11L, "Tài xế", true));
        team(false);

        service.assignStaff(SCHEDULE_ID, AssignStaffRequest.builder().assignments(List.of(driver(11L, 1))).build(), ACTOR);

        verify(bookingWorkflowService).transitionStatus(eq(BOOKING_ID), eq(BookingStatus.QUOTED_PENDING_SCHEDULE),
                eq(ACTOR), eq(MovingAuditAction.TEAM_INCOMPLETE), anyString());
    }

    @Test
    @DisplayName("assignStaff: người không còn trong danh sách bị hủy, dòng cũ được dùng lại")
    void assignStaff_overwrite() {
        MovingSchedule schedule = schedule(FieldStage.NOT_STARTED);
        tripVehicles(schedule, vehicle(1, small));
        Staff kept = staff(101L, 11L, "Giữ lại", true);
        Staff removed = staff(102L, 12L, "Bị bỏ", false);
        ScheduleStaffAssignment keptRow = ScheduleStaffAssignment.builder().id(1).movingSchedule(schedule).staff(kept)
                .role(StaffAssignmentRole.LOADER).status(AssignmentStatus.CANCELLED).build();
        ScheduleStaffAssignment removedRow = ScheduleStaffAssignment.builder().id(2).movingSchedule(schedule).staff(removed)
                .role(StaffAssignmentRole.LOADER).leader(true).status(AssignmentStatus.ASSIGNED).build();
        when(staffAssignmentRepository.findAllByMovingScheduleId(SCHEDULE_ID)).thenReturn(List.of(keptRow, removedRow));
        activeStaff(kept);

        service.assignStaff(SCHEDULE_ID, AssignStaffRequest.builder().assignments(List.of(driver(11L, 1))).build(), ACTOR);

        assertEquals(AssignmentStatus.CANCELLED, removedRow.getStatus());
        assertFalse(removedRow.isLeader());
        assertEquals(AssignmentStatus.ASSIGNED, keptRow.getStatus());
        assertEquals(StaffAssignmentRole.DRIVER, keptRow.getRole());
        assertTrue(keptRow.isLeader());
    }

    // ------------------------------------------------------------------ đổi giờ

    @Test
    @DisplayName("reschedule: giờ mới trùng giờ cũ → ERR_MOVING_SCHEDULE_INVALID_TIME")
    void reschedule_sameTime() {
        schedule(FieldStage.NOT_STARTED);

        AppException ex = assertThrows(AppException.class, () -> service.reschedule(SCHEDULE_ID,
                RescheduleMovingRequest.builder().scheduledStartAt(START).scheduledEndAt(END).reason("Khách đổi").build(), ACTOR));

        assertEquals(ErrorCode.ERR_MOVING_SCHEDULE_INVALID_TIME, ex.getErrorCode());
    }

    @Test
    @DisplayName("reschedule: kiểm tra lại xe, người ở giờ mới rồi ghi nhật ký RESCHEDULE")
    void reschedule_success() {
        MovingSchedule schedule = schedule(FieldStage.NOT_STARTED);
        Vehicle truck = vehicle(1, small);
        tripVehicles(schedule, truck);
        when(staffAssignmentRepository.findAllByMovingScheduleId(SCHEDULE_ID)).thenReturn(List.of(
                ScheduleStaffAssignment.builder().movingSchedule(schedule).staff(staff(101L, 11L, "Tài xế", true))
                        .role(StaffAssignmentRole.DRIVER).vehicle(truck).status(AssignmentStatus.ASSIGNED).build()));
        LocalDateTime newStart = START.plusDays(1);
        LocalDateTime newEnd = END.plusDays(1);

        service.reschedule(SCHEDULE_ID, RescheduleMovingRequest.builder()
                .scheduledStartAt(newStart).scheduledEndAt(newEnd).reason("Khách đổi ngày").build(), ACTOR);

        assertEquals(newStart, schedule.getScheduledStartAt());
        verify(conflictChecker).ensureVehiclesFree(anyCollection(), eq(newStart), eq(newEnd), eq(SCHEDULE_ID));
        verify(conflictChecker).ensureStaffFree(anyCollection(), eq(newStart), eq(newEnd), eq(SCHEDULE_ID));
        assertTrue(schedule.getNote().contains("[RESCHEDULE]"));
        verify(bookingAuditLogger).log(eq(BOOKING_ID), eq(ACTOR), eq(MovingAuditAction.SCHEDULE_RESCHEDULED), anyString());
    }

    @Test
    @DisplayName("getByBooking: đơn chưa có chuyến → null (không phải lỗi)")
    void getByBooking_noSchedule() {
        when(movingScheduleRepository.findByBookingId(BOOKING_ID)).thenReturn(Optional.empty());

        assertNull(service.getByBooking(BOOKING_ID));
    }

    @Test
    @DisplayName("getByBooking: đơn không tồn tại → ERR_BOOKING_NOT_FOUND")
    void getByBooking_bookingNotFound() {
        when(bookingWorkflowService.getSnapshot(BOOKING_ID))
                .thenThrow(new AppException(ErrorCode.ERR_BOOKING_NOT_FOUND, BOOKING_ID));

        AppException ex = assertThrows(AppException.class, () -> service.getByBooking(BOOKING_ID));

        assertEquals(ErrorCode.ERR_BOOKING_NOT_FOUND, ex.getErrorCode());
    }
}
