package com.example.house_moving_service.modules.scheduling.service.impl;

import com.example.house_moving_service.common.exception.AppException;
import com.example.house_moving_service.common.exception.ErrorCode;
import com.example.house_moving_service.modules.scheduling.dto.request.CreateVehicleRequest;
import com.example.house_moving_service.modules.scheduling.dto.request.UpdateVehicleRequest;
import com.example.house_moving_service.modules.scheduling.dto.request.UpdateVehicleStatusRequest;
import com.example.house_moving_service.modules.scheduling.dto.response.VehicleResponse;
import com.example.house_moving_service.modules.scheduling.entity.Vehicle;
import com.example.house_moving_service.modules.scheduling.entity.VehicleType;
import com.example.house_moving_service.modules.scheduling.enums.VehicleStatus;
import com.example.house_moving_service.modules.scheduling.mapper.VehicleMapper;
import com.example.house_moving_service.modules.scheduling.repository.ScheduleVehicleAssignmentRepository;
import com.example.house_moving_service.modules.scheduling.repository.VehicleRepository;
import com.example.house_moving_service.modules.scheduling.repository.VehicleTypeRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class VehicleServiceImplTest {

    @Mock
    private VehicleRepository vehicleRepository;
    @Mock
    private VehicleTypeRepository vehicleTypeRepository;
    @Mock
    private ScheduleVehicleAssignmentRepository vehicleAssignmentRepository;

    private VehicleServiceImpl vehicleService;

    private VehicleType truck;

    @BeforeEach
    void setUp() {
        vehicleService = new VehicleServiceImpl(vehicleRepository, vehicleTypeRepository,
                vehicleAssignmentRepository, new VehicleMapper());
        truck = VehicleType.builder().id(1).name("Xe tải 1.25 tấn")
                .capacityTons(new BigDecimal("1.25")).minFare(new BigDecimal("100000.00"))
                .outOfAreaPricePerKm(new BigDecimal("5000.00")).maxWorkers(2).isActive(true).build();
    }

    private Vehicle vehicle(VehicleStatus status) {
        return Vehicle.builder().id(10).licensePlate("51C-123.45").vehicleType(truck)
                .status(status).build();
    }

    private void saveReturnsArgument() {
        when(vehicleRepository.save(any(Vehicle.class))).thenAnswer(inv -> {
            Vehicle v = inv.getArgument(0);
            if (v.getId() == null) {
                v.setId(10);
            }
            return v;
        });
    }

    @Test
    @DisplayName("create: chuẩn hóa biển số, tải trọng lấy theo loại xe, mặc định ACTIVE")
    void create_success() {
        when(vehicleRepository.existsByLicensePlateIgnoreCase("51C-123.45")).thenReturn(false);
        when(vehicleTypeRepository.findById(1)).thenReturn(Optional.of(truck));
        saveReturnsArgument();

        VehicleResponse res = vehicleService.create(CreateVehicleRequest.builder()
                .licensePlate("  51c-123.45 ").vehicleTypeId(1).build());

        assertEquals("51C-123.45", res.licensePlate());
        assertEquals(new BigDecimal("1.25"), res.capacityTons());
        assertEquals(VehicleStatus.ACTIVE, res.status());
        assertEquals("Xe tải 1.25 tấn", res.vehicleTypeName());
    }

    @Test
    @DisplayName("create: trùng biển số → ERR_DUPLICATE_LICENSE_PLATE")
    void create_duplicatePlate() {
        when(vehicleRepository.existsByLicensePlateIgnoreCase("51C-123.45")).thenReturn(true);

        AppException ex = assertThrows(AppException.class, () -> vehicleService.create(
                CreateVehicleRequest.builder().licensePlate("51c-123.45").vehicleTypeId(1).build()));

        assertEquals(ErrorCode.ERR_DUPLICATE_LICENSE_PLATE, ex.getErrorCode());
        verify(vehicleRepository, never()).save(any());
    }

    @Test
    @DisplayName("create: loại xe đã ngừng hoạt động → ERR_VEHICLE_TYPE_INACTIVE")
    void create_inactiveType() {
        truck.setIsActive(false);
        when(vehicleRepository.existsByLicensePlateIgnoreCase(any())).thenReturn(false);
        when(vehicleTypeRepository.findById(1)).thenReturn(Optional.of(truck));

        AppException ex = assertThrows(AppException.class, () -> vehicleService.create(
                CreateVehicleRequest.builder().licensePlate("51C-123.45").vehicleTypeId(1).build()));

        assertEquals(ErrorCode.ERR_VEHICLE_TYPE_INACTIVE, ex.getErrorCode());
    }

    @Test
    @DisplayName("create: tạo xe INACTIVE (chưa đưa vào dùng) được")
    void create_inactiveAllowed() {
        when(vehicleRepository.existsByLicensePlateIgnoreCase(any())).thenReturn(false);
        when(vehicleTypeRepository.findById(1)).thenReturn(Optional.of(truck));
        saveReturnsArgument();

        VehicleResponse res = vehicleService.create(CreateVehicleRequest.builder().licensePlate("51C-123.45")
                .vehicleTypeId(1).status(VehicleStatus.INACTIVE).build());

        assertEquals(VehicleStatus.INACTIVE, res.status());
    }

    @Test
    @DisplayName("update: biển số trùng với xe khác → ERR_DUPLICATE_LICENSE_PLATE")
    void update_duplicatePlate() {
        when(vehicleRepository.findWithTypeById(10)).thenReturn(Optional.of(vehicle(VehicleStatus.ACTIVE)));
        when(vehicleRepository.existsByLicensePlateIgnoreCaseAndIdNot("30A-999.99", 10)).thenReturn(true);

        AppException ex = assertThrows(AppException.class, () -> vehicleService.update(10,
                UpdateVehicleRequest.builder().licensePlate("30a-999.99").vehicleTypeId(1).build()));

        assertEquals(ErrorCode.ERR_DUPLICATE_LICENSE_PLATE, ex.getErrorCode());
    }

    @Test
    @DisplayName("update: giữ nguyên loại xe đã ngừng hoạt động vẫn cập nhật được")
    void update_keepInactiveType() {
        truck.setIsActive(false);
        when(vehicleRepository.findWithTypeById(10)).thenReturn(Optional.of(vehicle(VehicleStatus.ACTIVE)));
        when(vehicleRepository.existsByLicensePlateIgnoreCaseAndIdNot("51C-123.45", 10)).thenReturn(false);
        saveReturnsArgument();

        VehicleResponse res = vehicleService.update(10, UpdateVehicleRequest.builder()
                .licensePlate("51C-123.45").vehicleTypeId(1).note("Thùng kín").build());

        assertEquals("Thùng kín", res.note());
        verify(vehicleTypeRepository, never()).findById(any());
    }

    @Test
    @DisplayName("update: đổi loại xe khi xe còn ở chuyến chưa bàn giao → ERR_VEHICLE_BUSY")
    void update_typeChangeWithActiveTrip() {
        when(vehicleRepository.findWithTypeById(10)).thenReturn(Optional.of(vehicle(VehicleStatus.ACTIVE)));
        when(vehicleAssignmentRepository.hasActiveTrip(10)).thenReturn(true);

        AppException ex = assertThrows(AppException.class, () -> vehicleService.update(10,
                UpdateVehicleRequest.builder().licensePlate("51C-123.45").vehicleTypeId(2).build()));

        assertEquals(ErrorCode.ERR_VEHICLE_BUSY, ex.getErrorCode());
        verify(vehicleRepository, never()).save(any());
    }

    @Test
    @DisplayName("updateStatus: ngừng dùng xe còn ở chuyến chưa bàn giao → ERR_VEHICLE_BUSY")
    void updateStatus_inactiveWithActiveTrip() {
        when(vehicleRepository.findWithTypeById(10)).thenReturn(Optional.of(vehicle(VehicleStatus.ACTIVE)));
        when(vehicleAssignmentRepository.hasActiveTrip(10)).thenReturn(true);

        AppException ex = assertThrows(AppException.class, () -> vehicleService.updateStatus(10,
                UpdateVehicleStatusRequest.builder().status(VehicleStatus.INACTIVE).build()));

        assertEquals(ErrorCode.ERR_VEHICLE_BUSY, ex.getErrorCode());
        verify(vehicleRepository, never()).save(any());
    }

    @Test
    @DisplayName("updateStatus: xe rảnh ngừng dùng thành công, ghi đè ghi chú")
    void updateStatus_inactiveSuccess() {
        when(vehicleRepository.findWithTypeById(10)).thenReturn(Optional.of(vehicle(VehicleStatus.ACTIVE)));
        when(vehicleAssignmentRepository.hasActiveTrip(10)).thenReturn(false);
        saveReturnsArgument();

        VehicleResponse res = vehicleService.updateStatus(10, UpdateVehicleStatusRequest.builder()
                .status(VehicleStatus.INACTIVE).note("Thanh lý").build());

        assertEquals(VehicleStatus.INACTIVE, res.status());
        assertEquals("Thanh lý", res.note());
    }

    @Test
    @DisplayName("updateStatus: đưa xe INACTIVE dùng lại không cần kiểm tra chuyến")
    void updateStatus_reactivate() {
        when(vehicleRepository.findWithTypeById(10)).thenReturn(Optional.of(vehicle(VehicleStatus.INACTIVE)));
        saveReturnsArgument();

        VehicleResponse res = vehicleService.updateStatus(10, UpdateVehicleStatusRequest.builder()
                .status(VehicleStatus.ACTIVE).build());

        assertEquals(VehicleStatus.ACTIVE, res.status());
        verify(vehicleAssignmentRepository, never()).hasActiveTrip(any());
    }

    @Test
    @DisplayName("softDelete: chuyển xe sang INACTIVE")
    void softDelete_success() {
        Vehicle v = vehicle(VehicleStatus.ACTIVE);
        when(vehicleRepository.findWithTypeById(10)).thenReturn(Optional.of(v));
        when(vehicleAssignmentRepository.hasActiveTrip(10)).thenReturn(false);

        vehicleService.softDelete(10);

        assertEquals(VehicleStatus.INACTIVE, v.getStatus());
        verify(vehicleRepository).save(v);
    }

    @Test
    @DisplayName("getById: không tồn tại → ERR_VEHICLE_NOT_FOUND")
    void getById_notFound() {
        when(vehicleRepository.findWithTypeById(99)).thenReturn(Optional.empty());

        AppException ex = assertThrows(AppException.class, () -> vehicleService.getById(99));

        assertEquals(ErrorCode.ERR_VEHICLE_NOT_FOUND, ex.getErrorCode());
    }
}
