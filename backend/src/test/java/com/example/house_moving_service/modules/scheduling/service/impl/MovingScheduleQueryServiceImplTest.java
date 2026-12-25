package com.example.house_moving_service.modules.scheduling.service.impl;

import com.example.house_moving_service.common.exception.AppException;
import com.example.house_moving_service.common.exception.ErrorCode;
import com.example.house_moving_service.modules.identity.dto.response.StaffSummary;
import com.example.house_moving_service.modules.identity.enums.RoleCode;
import com.example.house_moving_service.modules.identity.enums.StaffSkill;
import com.example.house_moving_service.modules.identity.service.StaffLookupService;
import com.example.house_moving_service.modules.scheduling.dto.request.AvailabilityQuery;
import com.example.house_moving_service.modules.scheduling.dto.response.MovingStaffAvailabilityResponse;
import com.example.house_moving_service.modules.scheduling.dto.response.VehicleResponse;
import com.example.house_moving_service.modules.scheduling.entity.Vehicle;
import com.example.house_moving_service.modules.scheduling.entity.VehicleType;
import com.example.house_moving_service.modules.scheduling.enums.VehicleStatus;
import com.example.house_moving_service.modules.scheduling.mapper.MovingScheduleMapper;
import com.example.house_moving_service.modules.scheduling.mapper.VehicleMapper;
import com.example.house_moving_service.modules.scheduling.repository.MovingScheduleRepository;
import com.example.house_moving_service.modules.scheduling.repository.ResourceDowntimeRepository;
import com.example.house_moving_service.modules.scheduling.repository.ScheduleStaffAssignmentRepository;
import com.example.house_moving_service.modules.scheduling.repository.ScheduleVehicleAssignmentRepository;
import com.example.house_moving_service.modules.scheduling.repository.VehicleRepository;
import com.example.house_moving_service.modules.survey.service.SurveyStaffScheduleService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.LocalDateTime;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.anyCollection;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class MovingScheduleQueryServiceImplTest {

    private static final LocalDateTime START = LocalDateTime.of(2026, 11, 20, 8, 0);
    private static final LocalDateTime END = LocalDateTime.of(2026, 11, 20, 12, 0);

    @Mock
    private MovingScheduleRepository movingScheduleRepository;
    @Mock
    private ScheduleStaffAssignmentRepository staffAssignmentRepository;
    @Mock
    private ScheduleVehicleAssignmentRepository vehicleAssignmentRepository;
    @Mock
    private VehicleRepository vehicleRepository;
    @Mock
    private ResourceDowntimeRepository downtimeRepository;
    @Mock
    private StaffLookupService staffLookupService;
    @Mock
    private SurveyStaffScheduleService surveyStaffScheduleService;

    private MovingScheduleQueryServiceImpl service;

    @BeforeEach
    void setUp() {
        service = new MovingScheduleQueryServiceImpl(movingScheduleRepository, staffAssignmentRepository,
                vehicleAssignmentRepository, vehicleRepository, downtimeRepository, staffLookupService, surveyStaffScheduleService,
                new MovingScheduleMapper(), new VehicleMapper());
    }

    private static AvailabilityQuery query() {
        return AvailabilityQuery.builder().start(START).end(END).build();
    }

    private static Vehicle vehicle(int id, int typeId) {
        return Vehicle.builder().id(id).licensePlate("51C-00" + id).status(VehicleStatus.ACTIVE)
                .vehicleType(VehicleType.builder().id(typeId).name("Loại " + typeId).isActive(true).build()).build();
    }

    @Test
    @DisplayName("Thiếu start / end → ERR_MOVING_SCHEDULE_INVALID_TIME")
    void missingTime() {
        AppException ex = assertThrows(AppException.class,
                () -> service.findAvailableVehicles(AvailabilityQuery.builder().start(START).build()));

        assertEquals(ErrorCode.ERR_MOVING_SCHEDULE_INVALID_TIME, ex.getErrorCode());
    }

    @Test
    @DisplayName("end không sau start → ERR_MOVING_SCHEDULE_INVALID_TIME")
    void endBeforeStart() {
        AppException ex = assertThrows(AppException.class,
                () -> service.findStaffAvailability(AvailabilityQuery.builder().start(END).end(START).build()));

        assertEquals(ErrorCode.ERR_MOVING_SCHEDULE_INVALID_TIME, ex.getErrorCode());
    }

    @Test
    @DisplayName("Xe rảnh: lọc theo loại xe, không truyền excludeScheduleId thì dùng 0")
    void availableVehicles_filterByType() {
        when(vehicleRepository.findAvailable(START, END, 0))
                .thenReturn(List.of(vehicle(1, 1), vehicle(2, 2)));

        List<VehicleResponse> res = service.findAvailableVehicles(
                AvailabilityQuery.builder().start(START).end(END).vehicleTypeId(2).build());

        assertEquals(1, res.size());
        assertEquals(2, res.get(0).id());
    }

    @Test
    @DisplayName("Nhân viên: bận chuyến (MOVING, so theo staff.id), nghỉ (LEAVE), bận khảo sát (SURVEY, theo users.id), rảnh")
    void staffAvailability() {
        when(staffLookupService.findActiveByRole(RoleCode.STAFF)).thenReturn(List.of(
                staff(3L, 103L, "Lê Hoàng Nhân Công", "C"),
                staff(4L, 104L, "Phạm Minh Tài Xế", "C"),
                staff(5L, 105L, "Trần Nghỉ Phép", null),
                staff(6L, 106L, "Nguyễn Văn Rảnh", null)));
        when(staffAssignmentRepository.findConflictingStaffIds(anyCollection(), eq(START), eq(END), eq(0)))
                .thenReturn(List.of(103L));
        when(downtimeRepository.findDownStaffIds(anyCollection(), eq(START.toLocalDate()), eq(END.toLocalDate())))
                .thenReturn(List.of(105L));
        when(surveyStaffScheduleService.hasSurveyBetween(4L, START, END)).thenReturn(true);
        when(surveyStaffScheduleService.hasSurveyBetween(6L, START, END)).thenReturn(false);

        List<MovingStaffAvailabilityResponse> res = service.findStaffAvailability(query());

        assertEquals(MovingStaffAvailabilityResponse.BUSY_MOVING, res.get(0).busyReason());
        assertFalse(res.get(0).available());
        assertEquals(103L, res.get(0).staffId());
        assertEquals("C", res.get(0).licenseClass());
        assertEquals(List.of(StaffSkill.DRIVE, StaffSkill.LOAD), res.get(0).skills());
        assertEquals(MovingStaffAvailabilityResponse.BUSY_SURVEY, res.get(1).busyReason());
        assertEquals(MovingStaffAvailabilityResponse.BUSY_LEAVE, res.get(2).busyReason());
        assertTrue(res.get(3).available());
        assertNull(res.get(3).busyReason());
    }

    private static StaffSummary staff(Long userId, Long staffId, String name, String licenseClass) {
        return StaffSummary.builder().userId(userId).staffId(staffId).staffCode("STF-" + userId).fullName(name)
                .workStatus("ACTIVE").licenseClass(licenseClass)
                .skills(licenseClass != null ? List.of(StaffSkill.DRIVE, StaffSkill.LOAD) : List.of(StaffSkill.LOAD, StaffSkill.ASSEMBLY)).build();
    }

    @Test
    @DisplayName("Không có nhân viên hiện trường → danh sách rỗng, không truy vấn trùng lịch")
    void noMovers() {
        when(staffLookupService.findActiveByRole(RoleCode.STAFF)).thenReturn(List.of());

        assertTrue(service.findStaffAvailability(query()).isEmpty());
    }
}
