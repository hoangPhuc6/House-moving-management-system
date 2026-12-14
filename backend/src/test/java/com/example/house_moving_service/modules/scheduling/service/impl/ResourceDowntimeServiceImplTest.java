package com.example.house_moving_service.modules.scheduling.service.impl;

import com.example.house_moving_service.common.exception.AppException;
import com.example.house_moving_service.common.exception.ErrorCode;
import com.example.house_moving_service.modules.identity.entity.Staff;
import com.example.house_moving_service.modules.identity.service.StaffLookupService;
import com.example.house_moving_service.modules.scheduling.dto.request.CreateResourceDowntimeRequest;
import com.example.house_moving_service.modules.scheduling.dto.request.UpdateResourceDowntimeRequest;
import com.example.house_moving_service.modules.scheduling.dto.response.ResourceDowntimeResponse;
import com.example.house_moving_service.modules.scheduling.entity.ResourceDowntime;
import com.example.house_moving_service.modules.scheduling.entity.Vehicle;
import com.example.house_moving_service.modules.scheduling.enums.DowntimeReason;
import com.example.house_moving_service.modules.scheduling.enums.DowntimeTarget;
import com.example.house_moving_service.modules.scheduling.repository.ResourceDowntimeRepository;
import com.example.house_moving_service.modules.scheduling.repository.ScheduleStaffAssignmentRepository;
import com.example.house_moving_service.modules.scheduling.repository.ScheduleVehicleAssignmentRepository;
import com.example.house_moving_service.modules.scheduling.repository.VehicleRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class ResourceDowntimeServiceImplTest {

    private static final LocalDate FROM = LocalDate.of(2026, 11, 20);
    private static final LocalDate TO = LocalDate.of(2026, 11, 22);

    @Mock
    private ResourceDowntimeRepository downtimeRepository;
    @Mock
    private VehicleRepository vehicleRepository;
    @Mock
    private ScheduleVehicleAssignmentRepository vehicleAssignmentRepository;
    @Mock
    private ScheduleStaffAssignmentRepository staffAssignmentRepository;
    @Mock
    private StaffLookupService staffLookupService;
    @Mock
    private ResourceLocks resourceLocks;

    private ResourceDowntimeServiceImpl service;
    private Vehicle vehicle;
    private Staff staff;

    @BeforeEach
    void setUp() {
        service = new ResourceDowntimeServiceImpl(downtimeRepository, vehicleRepository, vehicleAssignmentRepository,
                staffAssignmentRepository, staffLookupService, resourceLocks);
        vehicle = Vehicle.builder().id(1).licensePlate("51C-001").build();
        staff = Staff.builder().id(101L).userId(11L).fullName("Nhân viên A").build();
        when(vehicleRepository.findById(1)).thenReturn(Optional.of(vehicle));
        when(staffLookupService.findStaffId(11L)).thenReturn(Optional.of(101L));
        when(staffLookupService.getReference(11L)).thenReturn(staff);
        when(vehicleAssignmentRepository.findActiveBookingCodesOfVehicle(any(), any(), any())).thenReturn(List.of());
        when(staffAssignmentRepository.findActiveBookingCodesOfStaff(any(), any(), any())).thenReturn(List.of());
        when(downtimeRepository.save(any(ResourceDowntime.class))).thenAnswer(inv -> {
            ResourceDowntime d = inv.getArgument(0);
            if (d.getId() == null) {
                d.setId(5);
            }
            return d;
        });
    }

    private static CreateResourceDowntimeRequest.CreateResourceDowntimeRequestBuilder vehicleRequest() {
        return CreateResourceDowntimeRequest.builder().target(DowntimeTarget.VEHICLE).vehicleId(1)
                .reason(DowntimeReason.MAINTENANCE).fromDate(FROM).toDate(TO);
    }

    @Test
    @DisplayName("create: bảo dưỡng xe, khóa xe và kiểm tra chuyến trong [from 00:00, to + 1 ngày 00:00)")
    void create_vehicle() {
        ResourceDowntimeResponse res = service.create(vehicleRequest().note(" Thay dầu ").build(), 2L);

        assertEquals(5, res.id());
        assertEquals("51C-001", res.licensePlate());
        assertEquals("Thay dầu", res.note());
        assertEquals(2L, res.createdBy());
        verify(resourceLocks).lockVehicles(List.of(1));
        verify(vehicleAssignmentRepository).findActiveBookingCodesOfVehicle(1, FROM.atStartOfDay(), TO.plusDays(1).atStartOfDay());
    }

    @Test
    @DisplayName("create: nghỉ phép nhân viên theo users.id, lưu staff.id")
    void create_staff() {
        ResourceDowntimeResponse res = service.create(CreateResourceDowntimeRequest.builder().target(DowntimeTarget.STAFF)
                .staffUserId(11L).reason(DowntimeReason.LEAVE).fromDate(FROM).toDate(FROM).build(), 2L);

        assertEquals(101L, res.staffId());
        assertEquals(11L, res.staffUserId());
        verify(resourceLocks).lockStaff(List.of(101L));
    }

    @Test
    @DisplayName("create: lý do không hợp với đối tượng (xe nghỉ phép) → ERR_DOWNTIME_INVALID")
    void create_reasonMismatch() {
        AppException ex = assertThrows(AppException.class,
                () -> service.create(vehicleRequest().reason(DowntimeReason.LEAVE).build(), 2L));

        assertEquals(ErrorCode.ERR_DOWNTIME_INVALID, ex.getErrorCode());
    }

    @Test
    @DisplayName("create: ngày kết thúc trước ngày bắt đầu / quá 366 ngày → ERR_DOWNTIME_INVALID")
    void create_invalidDates() {
        assertEquals(ErrorCode.ERR_DOWNTIME_INVALID, assertThrows(AppException.class,
                () -> service.create(vehicleRequest().fromDate(TO).toDate(FROM).build(), 2L)).getErrorCode());
        assertEquals(ErrorCode.ERR_DOWNTIME_INVALID, assertThrows(AppException.class,
                () -> service.create(vehicleRequest().toDate(FROM.plusDays(400)).build(), 2L)).getErrorCode());
    }

    @Test
    @DisplayName("create: xe kèm staffUserId → ERR_DOWNTIME_INVALID")
    void create_bothResources() {
        AppException ex = assertThrows(AppException.class,
                () -> service.create(vehicleRequest().staffUserId(11L).build(), 2L));

        assertEquals(ErrorCode.ERR_DOWNTIME_INVALID, ex.getErrorCode());
    }

    @Test
    @DisplayName("create: tài khoản không có hồ sơ nhân viên → ERR_MOVING_STAFF_INVALID")
    void create_unknownStaff() {
        when(staffLookupService.findStaffId(99L)).thenReturn(Optional.empty());

        AppException ex = assertThrows(AppException.class, () -> service.create(CreateResourceDowntimeRequest.builder()
                .target(DowntimeTarget.STAFF).staffUserId(99L).reason(DowntimeReason.SICK).fromDate(FROM).toDate(TO).build(), 2L));

        assertEquals(ErrorCode.ERR_MOVING_STAFF_INVALID, ex.getErrorCode());
    }

    @Test
    @DisplayName("create: xe đang ở chuyến chưa bàn giao trùng ngày → ERR_DOWNTIME_CONFLICT kèm mã đơn")
    void create_conflictWithTrip() {
        when(vehicleAssignmentRepository.findActiveBookingCodesOfVehicle(any(), any(), any())).thenReturn(List.of("BK-0007"));

        AppException ex = assertThrows(AppException.class, () -> service.create(vehicleRequest().build(), 2L));

        assertEquals(ErrorCode.ERR_DOWNTIME_CONFLICT, ex.getErrorCode());
        assertTrue(ex.getMessage().contains("BK-0007"));
        verify(downtimeRepository, never()).save(any());
    }

    @Test
    @DisplayName("update: đổi khoảng ngày, kiểm tra trùng chuyến lại")
    void update_success() {
        ResourceDowntime existing = ResourceDowntime.builder().id(5).target(DowntimeTarget.VEHICLE).vehicle(vehicle)
                .reason(DowntimeReason.MAINTENANCE).fromDate(FROM).toDate(TO).build();
        when(downtimeRepository.findWithResourceById(5)).thenReturn(Optional.of(existing));

        ResourceDowntimeResponse res = service.update(5, UpdateResourceDowntimeRequest.builder()
                .reason(DowntimeReason.REPAIR).fromDate(FROM).toDate(TO.plusDays(2)).build());

        assertEquals(DowntimeReason.REPAIR, res.reason());
        assertEquals(TO.plusDays(2), res.toDate());
        verify(vehicleAssignmentRepository).findActiveBookingCodesOfVehicle(1, FROM.atStartOfDay(), TO.plusDays(3).atStartOfDay());
    }

    @Test
    @DisplayName("getById: không tồn tại → ERR_DOWNTIME_NOT_FOUND")
    void getById_notFound() {
        when(downtimeRepository.findWithResourceById(9)).thenReturn(Optional.empty());

        AppException ex = assertThrows(AppException.class, () -> service.getById(9));

        assertEquals(ErrorCode.ERR_DOWNTIME_NOT_FOUND, ex.getErrorCode());
    }
}
