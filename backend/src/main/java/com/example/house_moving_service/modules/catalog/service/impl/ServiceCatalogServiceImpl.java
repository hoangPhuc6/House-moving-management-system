package com.example.house_moving_service.modules.catalog.service.impl;

import com.example.house_moving_service.modules.catalog.dto.request.CreateServiceRequest;
import com.example.house_moving_service.modules.catalog.dto.request.UpdateServiceRequest;
import com.example.house_moving_service.modules.catalog.dto.request.UpdateServiceStatusRequest;
import com.example.house_moving_service.modules.catalog.dto.response.ServiceResponse;
import com.example.house_moving_service.modules.catalog.dto.response.ServiceTypeResponse;
import com.example.house_moving_service.modules.catalog.entity.Service;
import com.example.house_moving_service.modules.catalog.entity.ServiceType;
import com.example.house_moving_service.modules.catalog.enums.ServiceStatus;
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

        String trimmedName = req.getName().trim();
        if (serviceRepository.existsByNameAndServiceTypeId(trimmedName, req.getServiceTypeId())) {
            throw new AppException(ErrorCode.ERR_DUPLICATE_NAME, trimmedName);
        }

        Service service = Service.builder()
                .serviceType(serviceType)
                .name(trimmedName)
                .description(req.getDescription())
                .basePrice(req.getBasePrice())
                .status(ServiceStatus.ACTIVE)
                .build();

        Service saved = serviceRepository.save(service);
        return serviceMapper.toResponse(saved);
    }

    @Override
    @Transactional
    public ServiceResponse update(Integer id, UpdateServiceRequest req) {
        Service service = serviceRepository.findById(id)
                .orElseThrow(() -> new AppException(ErrorCode.ERR_SERVICE_NOT_FOUND, id));

        if (!service.getServiceType().getId().equals(req.getServiceTypeId())) {
            ServiceType newServiceType = serviceTypeRepository.findById(req.getServiceTypeId())
                    .orElseThrow(() -> new AppException(ErrorCode.ERR_SERVICE_TYPE_NOT_FOUND, req.getServiceTypeId()));

            if (!Boolean.TRUE.equals(newServiceType.getIsActive())) {
                throw new AppException(ErrorCode.ERR_SERVICE_TYPE_INACTIVE);
            }
            // Dịch vụ hệ thống chỉ được chuyển sang loại cùng mã, để phụ phí không bị cộng sai nhóm
            if (service.getCode() != null && newServiceType.getCode() != service.getServiceType().getCode()) {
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
        service.setBasePrice(req.getBasePrice());

        Service updated = serviceRepository.save(service);
        return serviceMapper.toResponse(updated);
    }

    @Override
    @Transactional
    public ServiceResponse updateStatus(Integer id, UpdateServiceStatusRequest req) {
        Service service = serviceRepository.findById(id)
                .orElseThrow(() -> new AppException(ErrorCode.ERR_SERVICE_NOT_FOUND, id));

        ServiceStatus newStatus = req.toServiceStatus();
        if (newStatus == ServiceStatus.INACTIVE && service.getCode() != null) {
            throw new AppException(ErrorCode.ERR_SERVICE_SYSTEM_PROTECTED, "ngừng kích hoạt");
        }
        if (newStatus == ServiceStatus.ACTIVE && !Boolean.TRUE.equals(service.getServiceType().getIsActive())) {
            throw new AppException(ErrorCode.ERR_SERVICE_TYPE_INACTIVE);
        }

        service.setStatus(newStatus);
        Service updated = serviceRepository.save(service);
        return serviceMapper.toResponse(updated);
    }

    @Override
    @Transactional
    public void softDelete(Integer id) {
        Service service = serviceRepository.findById(id)
                .orElseThrow(() -> new AppException(ErrorCode.ERR_SERVICE_NOT_FOUND, id));
        if (service.getCode() != null) {
            throw new AppException(ErrorCode.ERR_SERVICE_SYSTEM_PROTECTED, "xóa");
        }

        service.setStatus(ServiceStatus.INACTIVE);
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

        if (service.getStatus() != ServiceStatus.ACTIVE || !Boolean.TRUE.equals(service.getServiceType().getIsActive())) {
            throw new AppException(ErrorCode.ERR_SERVICE_INACTIVE);
        }
        return serviceMapper.toResponse(service);
    }

    @Override
    @Transactional(readOnly = true)
    public List<ServiceResponse> getAll(Integer typeId, ServiceStatus status) {
        List<Service> services;
        if (typeId != null && status != null) {
            services = serviceRepository.findAllByServiceTypeIdAndStatus(typeId, status);
        } else if (typeId != null) {
            services = serviceRepository.findAllByServiceTypeId(typeId);
        } else if (status != null) {
            services = serviceRepository.findAllByStatus(status);
        } else {
            services = serviceRepository.findAll();
        }
        return serviceMapper.toResponses(services);
    }

    @Override
    @Transactional(readOnly = true)
    public List<ServiceResponse> getActiveCatalog() {
        return serviceMapper.toResponses(serviceRepository.findAllByStatusAndServiceType_IsActiveTrue(ServiceStatus.ACTIVE));
    }

    @Override
    @Transactional(readOnly = true)
    public List<ServiceTypeResponse> getActiveCatalogGroupedByType() {
        return serviceTypeRepository.findAllByIsActive(true).stream()
                .map(type -> serviceTypeMapper.toResponse(type,
                        serviceRepository.findAllByServiceTypeIdAndStatus(type.getId(), ServiceStatus.ACTIVE)))
                .toList();
    }
}
