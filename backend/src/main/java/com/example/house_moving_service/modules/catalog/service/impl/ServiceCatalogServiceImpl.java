package com.example.house_moving_service.modules.catalog.service.impl;

import com.example.house_moving_service.modules.catalog.dto.request.CreateServiceRequest;
import com.example.house_moving_service.modules.catalog.dto.request.UpdateServiceRequest;
import com.example.house_moving_service.modules.catalog.dto.request.UpdateServiceActiveRequest;
import com.example.house_moving_service.modules.catalog.dto.response.ServiceResponse;
import com.example.house_moving_service.modules.catalog.dto.response.ServiceTypeResponse;
import com.example.house_moving_service.modules.catalog.entity.Service;
import com.example.house_moving_service.modules.catalog.entity.ServiceType;
import com.example.house_moving_service.common.exception.AppException;
import com.example.house_moving_service.common.exception.ErrorCode;
import com.example.house_moving_service.modules.catalog.mapper.ServiceMapper;
import com.example.house_moving_service.modules.catalog.mapper.ServiceTypeMapper;
import com.example.house_moving_service.modules.catalog.repository.ServiceRepository;
import com.example.house_moving_service.modules.catalog.repository.ServiceTypeRepository;
import com.example.house_moving_service.modules.catalog.service.ServiceCatalogService;
import lombok.RequiredArgsConstructor;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

@org.springframework.stereotype.Service
@RequiredArgsConstructor
public class ServiceCatalogServiceImpl implements ServiceCatalogService {

    private final ServiceRepository serviceRepository;
    private final ServiceTypeRepository serviceTypeRepository;
    private final ServiceMapper serviceMapper;
    private final ServiceTypeMapper serviceTypeMapper;

    @Override
    @Transactional
    public ServiceResponse create(CreateServiceRequest req) {
        ServiceType serviceType = serviceTypeRepository.findById(req.getServiceTypeId())
                .orElseThrow(() -> new AppException(ErrorCode.ERR_SERVICE_TYPE_NOT_FOUND, req.getServiceTypeId()));

        if (!Boolean.TRUE.equals(serviceType.getIsActive())) {
            throw new AppException(ErrorCode.ERR_SERVICE_TYPE_INACTIVE);
        }

        // Dịch vụ tạo qua API luôn là dịch vụ thường; dịch vụ hệ thống chỉ thêm bằng migration
        if (req.getCode() != null) {
            throw new AppException(ErrorCode.ERR_SERVICE_CODE_READONLY);
        }

        String trimmedName = req.getName().trim();
        if (serviceRepository.existsByNameAndServiceTypeId(trimmedName, req.getServiceTypeId())) {
            throw new AppException(ErrorCode.ERR_DUPLICATE_NAME, trimmedName);
        }

        Service service = Service.builder()
                .serviceType(serviceType)
                .name(trimmedName)
                .description(req.getDescription())
                .unit(req.getUnit().trim())
                .basePrice(req.getBasePrice())
                .isActive(true)
                .build();

        Service saved = serviceRepository.save(service);
        return serviceMapper.toResponse(saved);
    }

    @Override
    @Transactional
    public ServiceResponse update(Integer id, UpdateServiceRequest req) {
        Service service = serviceRepository.findById(id)
                .orElseThrow(() -> new AppException(ErrorCode.ERR_SERVICE_NOT_FOUND, id));

        // Gửi kèm đúng mã hiện có thì cho qua (client gửi lại cả object); khác mã là đang cố đổi mã
        if (req.getCode() != null && !req.getCode().equals(service.getCode())) {
            throw new AppException(ErrorCode.ERR_SERVICE_CODE_READONLY);
        }

        if (!service.getServiceType().getId().equals(req.getServiceTypeId())) {
            ServiceType newServiceType = serviceTypeRepository.findById(req.getServiceTypeId())
                    .orElseThrow(() -> new AppException(ErrorCode.ERR_SERVICE_TYPE_NOT_FOUND, req.getServiceTypeId()));

            if (!Boolean.TRUE.equals(newServiceType.getIsActive())) {
                throw new AppException(ErrorCode.ERR_SERVICE_TYPE_INACTIVE);
            }
            // Dịch vụ hệ thống chỉ được chuyển sang loại cùng mã, để phụ phí không bị cộng sai nhóm
            if (service.isSystemService() && newServiceType.getCode() != service.getServiceType().getCode()) {
                throw new AppException(ErrorCode.ERR_SERVICE_SYSTEM_PROTECTED, "chuyển sang loại dịch vụ khác mã");
            }
            service.setServiceType(newServiceType);
        }

        String trimmedName = req.getName().trim();
        if (serviceRepository.existsByNameAndServiceTypeIdAndIdNot(trimmedName, req.getServiceTypeId(), id)) {
            throw new AppException(ErrorCode.ERR_DUPLICATE_NAME, trimmedName);
        }

        service.setName(trimmedName);
        service.setDescription(req.getDescription());
        service.setUnit(req.getUnit().trim());
        service.setBasePrice(req.getBasePrice());

        Service updated = serviceRepository.save(service);
        return serviceMapper.toResponse(updated);
    }

    @Override
    @Transactional
    public ServiceResponse updateActive(Integer id, UpdateServiceActiveRequest req) {
        Service service = serviceRepository.findById(id)
                .orElseThrow(() -> new AppException(ErrorCode.ERR_SERVICE_NOT_FOUND, id));

        boolean activate = Boolean.TRUE.equals(req.getIsActive());
        if (!activate && service.isSystemService()) {
            throw new AppException(ErrorCode.ERR_SERVICE_SYSTEM_PROTECTED, "ngừng kích hoạt");
        }
        if (activate && !Boolean.TRUE.equals(service.getServiceType().getIsActive())) {
            throw new AppException(ErrorCode.ERR_SERVICE_TYPE_INACTIVE);
        }

        service.setIsActive(activate);
        Service updated = serviceRepository.save(service);
        return serviceMapper.toResponse(updated);
    }

    @Override
    @Transactional
    public void softDelete(Integer id) {
        Service service = serviceRepository.findById(id)
                .orElseThrow(() -> new AppException(ErrorCode.ERR_SERVICE_NOT_FOUND, id));
        if (service.isSystemService()) {
            throw new AppException(ErrorCode.ERR_SERVICE_SYSTEM_PROTECTED, "xóa");
        }

        // Bảng services không có cột deleted_at, xóa = ngừng hoạt động (dòng giá cũ còn được báo giá cũ tham chiếu)
        service.setIsActive(false);
        serviceRepository.save(service);
    }

    @Override
    @Transactional(readOnly = true)
    public ServiceResponse getById(Integer id) {
        Service service = serviceRepository.findById(id)
                .orElseThrow(() -> new AppException(ErrorCode.ERR_SERVICE_NOT_FOUND, id));
        return serviceMapper.toResponse(service);
    }

    @Override
    @Transactional(readOnly = true)
    public ServiceResponse getActiveServiceById(Integer id) {
        Service service = serviceRepository.findById(id)
                .orElseThrow(() -> new AppException(ErrorCode.ERR_SERVICE_NOT_FOUND, id));

        if (!Boolean.TRUE.equals(service.getIsActive()) || !Boolean.TRUE.equals(service.getServiceType().getIsActive())) {
            throw new AppException(ErrorCode.ERR_SERVICE_INACTIVE);
        }
        return serviceMapper.toResponse(service);
    }

    @Override
    @Transactional(readOnly = true)
    public List<ServiceResponse> getAll(Integer typeId, Boolean isActive) {
        List<Service> services;
        if (typeId != null && isActive != null) {
            services = serviceRepository.findAllByServiceTypeIdAndIsActive(typeId, isActive);
        } else if (typeId != null) {
            services = serviceRepository.findAllByServiceTypeId(typeId);
        } else if (isActive != null) {
            services = serviceRepository.findAllByIsActive(isActive);
        } else {
            services = serviceRepository.findAll();
        }
        return serviceMapper.toResponses(services);
    }

    @Override
    @Transactional(readOnly = true)
    public List<ServiceResponse> getActiveCatalog() {
        return serviceMapper.toResponses(serviceRepository.findAllByIsActiveTrueAndServiceType_IsActiveTrue());
    }

    @Override
    @Transactional(readOnly = true)
    public List<ServiceTypeResponse> getActiveCatalogGroupedByType() {
        return serviceTypeRepository.findAllByIsActive(true).stream()
                .map(type -> serviceTypeMapper.toResponse(type,
                        serviceRepository.findAllByServiceTypeIdAndIsActive(type.getId(), true)))
                .toList();
    }
}
