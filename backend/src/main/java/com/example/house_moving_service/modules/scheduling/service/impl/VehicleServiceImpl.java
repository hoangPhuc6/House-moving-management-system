package com.example.house_moving_service.modules.scheduling.service.impl;

import com.example.house_moving_service.common.dto.PageResponse;
import com.example.house_moving_service.common.exception.AppException;
import com.example.house_moving_service.common.exception.ErrorCode;
import com.example.house_moving_service.modules.scheduling.dto.request.CreateVehicleRequest;
import com.example.house_moving_service.modules.scheduling.dto.request.UpdateVehicleRequest;
import com.example.house_moving_service.modules.scheduling.dto.request.UpdateVehicleStatusRequest;
import com.example.house_moving_service.modules.scheduling.dto.request.VehicleFilterRequest;
import com.example.house_moving_service.modules.scheduling.dto.response.VehicleResponse;
import com.example.house_moving_service.modules.scheduling.entity.Vehicle;
import com.example.house_moving_service.modules.scheduling.entity.VehicleType;
import com.example.house_moving_service.modules.scheduling.enums.VehicleStatus;
import com.example.house_moving_service.modules.scheduling.mapper.VehicleMapper;
import com.example.house_moving_service.modules.scheduling.repository.ScheduleVehicleAssignmentRepository;
import com.example.house_moving_service.modules.scheduling.repository.VehicleRepository;
import com.example.house_moving_service.modules.scheduling.repository.VehicleTypeRepository;
import com.example.house_moving_service.modules.scheduling.repository.specification.VehicleSpecification;
import com.example.house_moving_service.modules.scheduling.service.VehicleService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Locale;
import java.util.Objects;

@Slf4j
@Service
@RequiredArgsConstructor
public class VehicleServiceImpl implements VehicleService {

    private final VehicleRepository vehicleRepository;
    private final VehicleTypeRepository vehicleTypeRepository;
    private final ScheduleVehicleAssignmentRepository vehicleAssignmentRepository;
    private final VehicleMapper vehicleMapper;

    @Override
    @Transactional
    public VehicleResponse create(CreateVehicleRequest request) {
        String plate = normalizePlate(request.getLicensePlate());
        if (vehicleRepository.existsByLicensePlateIgnoreCase(plate)) {
            throw new AppException(ErrorCode.ERR_DUPLICATE_LICENSE_PLATE, plate);
        }

        VehicleType type = findActiveType(request.getVehicleTypeId());

        VehicleStatus status = request.getStatus() != null ? request.getStatus() : VehicleStatus.ACTIVE;

        Vehicle vehicle = Vehicle.builder()
                .licensePlate(plate)
                .vehicleType(type)
                .status(status)
                .note(trimToNull(request.getNote()))
                .build();

        Vehicle saved = vehicleRepository.save(vehicle);
        log.info("Vehicle created: id={}, plate={}, typeId={}", saved.getId(), plate, type.getId());
        return vehicleMapper.toResponse(saved);
    }

    @Override
    @Transactional(readOnly = true)
    public PageResponse<VehicleResponse> search(VehicleFilterRequest filter, Pageable pageable) {
        return PageResponse.from(vehicleRepository
                .findAll(VehicleSpecification.filter(filter), pageable)
                .map(vehicleMapper::toResponse));
    }

    @Override
    @Transactional(readOnly = true)
    public VehicleResponse getById(Integer id) {
        return vehicleMapper.toResponse(findOrThrow(id));
    }

    @Override
    @Transactional
    public VehicleResponse update(Integer id, UpdateVehicleRequest request) {
        Vehicle vehicle = findOrThrow(id);

        String plate = normalizePlate(request.getLicensePlate());
        if (vehicleRepository.existsByLicensePlateIgnoreCaseAndIdNot(plate, id)) {
            throw new AppException(ErrorCode.ERR_DUPLICATE_LICENSE_PLATE, plate);
        }

        // Giữ nguyên loại xe thì không cần loại đó còn hoạt động; đổi sang loại khác thì loại mới phải đang hoạt động
        if (!Objects.equals(vehicle.getVehicleType().getId(), request.getVehicleTypeId())) {
            // Xe đang ở chuyến được chọn theo loại xe trên báo giá, đổi loại sẽ làm chuyến sai xe
            if (vehicleAssignmentRepository.hasActiveTrip(id)) {
                throw new AppException(ErrorCode.ERR_VEHICLE_BUSY,
                        "đổi loại xe. Hãy đổi xe khác cho các chuyến đó trước");
            }
            vehicle.setVehicleType(findActiveType(request.getVehicleTypeId()));
        }

        vehicle.setLicensePlate(plate);
        vehicle.setNote(trimToNull(request.getNote()));

        Vehicle saved = vehicleRepository.save(vehicle);
        return vehicleMapper.toResponse(saved);
    }

    @Override
    @Transactional
    public VehicleResponse updateStatus(Integer id, UpdateVehicleStatusRequest request) {
        Vehicle vehicle = findOrThrow(id);
        changeStatus(vehicle, request.getStatus());
        if (request.getNote() != null) {
            vehicle.setNote(trimToNull(request.getNote()));
        }
        Vehicle saved = vehicleRepository.save(vehicle);
        return vehicleMapper.toResponse(saved);
    }

    @Override
    @Transactional
    public void softDelete(Integer id) {
        Vehicle vehicle = findOrThrow(id);
        changeStatus(vehicle, VehicleStatus.INACTIVE);
        vehicleRepository.save(vehicle);
    }

    /**
     * Quy tắc đổi trạng thái xe (schema v4 chỉ còn ACTIVE / INACTIVE): ngừng dùng xe khi xe còn nằm trong một chuyến
     * chưa bàn giao thì từ chối, phải đổi xe khác cho chuyến đó trước. Bảo dưỡng có thời hạn dùng lịch nghỉ.
     */
    private void changeStatus(Vehicle vehicle, VehicleStatus target) {
        if (vehicle.getStatus() == target) {
            return;
        }
        if (target == VehicleStatus.INACTIVE && vehicleAssignmentRepository.hasActiveTrip(vehicle.getId())) {
            throw new AppException(ErrorCode.ERR_VEHICLE_BUSY,
                    "ngừng dùng. Hãy đổi xe khác cho các chuyến đó trước");
        }

        log.info("Vehicle id={} status {} -> {}", vehicle.getId(), vehicle.getStatus(), target);
        vehicle.setStatus(target);
    }

    private Vehicle findOrThrow(Integer id) {
        return vehicleRepository.findWithTypeById(id)
                .orElseThrow(() -> new AppException(ErrorCode.ERR_VEHICLE_NOT_FOUND, id));
    }

    private VehicleType findActiveType(Integer typeId) {
        VehicleType type = vehicleTypeRepository.findById(typeId)
                .orElseThrow(() -> new AppException(ErrorCode.ERR_VEHICLE_TYPE_NOT_FOUND, typeId));
        if (!Boolean.TRUE.equals(type.getIsActive())) {
            throw new AppException(ErrorCode.ERR_VEHICLE_TYPE_INACTIVE, type.getName());
        }
        return type;
    }

    // " 51c-123.45 " -> "51C-123.45"; gộp nhiều khoảng trắng thành một
    static String normalizePlate(String raw) {
        return raw.trim().replaceAll("\\s+", " ").toUpperCase(Locale.ROOT);
    }

    private static String trimToNull(String value) {
        if (value == null) {
            return null;
        }
        String trimmed = value.trim();
        return trimmed.isEmpty() ? null : trimmed;
    }
}
