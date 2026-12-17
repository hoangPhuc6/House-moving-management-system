package com.example.house_moving_service.modules.inventory.service.impl;

import com.example.house_moving_service.common.dto.PageResponse;
import com.example.house_moving_service.common.exception.AppException;
import com.example.house_moving_service.common.exception.ErrorCode;
import com.example.house_moving_service.modules.catalog.entity.Service;
import com.example.house_moving_service.modules.catalog.enums.ServiceTypeCode;
import com.example.house_moving_service.modules.catalog.service.ServiceLookupService;
import com.example.house_moving_service.modules.inventory.dto.request.CreateMaterialRequest;
import com.example.house_moving_service.modules.inventory.dto.request.MaterialFilterRequest;
import com.example.house_moving_service.modules.inventory.dto.request.UpdateMaterialRequest;
import com.example.house_moving_service.modules.inventory.dto.request.UpdateMaterialStatusRequest;
import com.example.house_moving_service.modules.inventory.dto.response.MaterialResponse;
import com.example.house_moving_service.modules.inventory.entity.InventoryItem;
import com.example.house_moving_service.modules.inventory.enums.InventoryItemKind;
import com.example.house_moving_service.modules.inventory.mapper.MaterialMapper;
import com.example.house_moving_service.modules.inventory.repository.InventoryItemRepository;
import com.example.house_moving_service.modules.inventory.repository.specification.InventoryItemSpecification;
import com.example.house_moving_service.modules.inventory.service.MaterialService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Objects;

@Slf4j
@org.springframework.stereotype.Service
@RequiredArgsConstructor
public class MaterialServiceImpl implements MaterialService {

    static final Sort DEFAULT_SORT = Sort.by(Sort.Order.asc("name"), Sort.Order.asc("id"));

    private final InventoryItemRepository itemRepository;
    private final MaterialMapper materialMapper;
    private final ServiceLookupService serviceLookupService;
    private final Clock clock;

    @Override
    @Transactional(readOnly = true)
    public PageResponse<MaterialResponse> search(MaterialFilterRequest filter, Pageable pageable) {
        // Không truyền sort thì sắp theo tên
        Pageable sorted = pageable.getSort().isSorted()
                ? pageable
                : PageRequest.of(pageable.getPageNumber(), pageable.getPageSize(), DEFAULT_SORT);
        return PageResponse.from(itemRepository
                .findAll(InventoryItemSpecification.filter(filter), sorted)
                .map(materialMapper::toResponse));
    }

    @Override
    @Transactional(readOnly = true)
    public MaterialResponse getById(Integer id) {
        return materialMapper.toResponse(findOrThrow(id));
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public MaterialResponse create(CreateMaterialRequest request) {
        Service service = resolveService(request.getKind(), request.getServiceId(), null);

        // Tồn ban đầu luôn = 0: muốn có hàng phải nhập kho để có giao dịch IN đối soát
        InventoryItem item = InventoryItem.builder()
                .service(service)
                .name(request.getName().trim())
                .unit(request.getUnit().trim())
                .kind(request.getKind())
                .stock(0)
                .minStock(request.getMinStock() != null ? request.getMinStock() : 0)
                .isActive(true)
                .createdAt(LocalDateTime.now(clock))
                .build();

        InventoryItem saved = saveCheckingServiceUnique(item, request.getServiceId());
        log.info("Inventory item created: id={}, kind={}, serviceId={}", saved.getId(), saved.getKind(),
                request.getServiceId());
        return materialMapper.toResponse(saved);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public MaterialResponse update(Integer id, UpdateMaterialRequest request) {
        InventoryItem item = findOrThrow(id);

        // Không đụng kind, stock
        Integer oldServiceId = item.getService() != null ? item.getService().getId() : null;
        Service service;
        if (oldServiceId != null && oldServiceId.equals(request.getServiceId())) {
            // Giữ nguyên dịch vụ thì không kiểm lại: dịch vụ bị tắt sau này không được chặn việc sửa tên / minStock
            service = item.getService();
        } else {
            service = resolveService(item.getKind(), request.getServiceId(), id);
            log.info("Inventory item id={} serviceId {} -> {}", id, oldServiceId, request.getServiceId());
        }
        item.setService(service);
        item.setName(request.getName().trim());
        item.setUnit(request.getUnit().trim());
        item.setMinStock(request.getMinStock());

        return materialMapper.toResponse(saveCheckingServiceUnique(item, request.getServiceId()));
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public MaterialResponse updateStatus(Integer id, UpdateMaterialStatusRequest request) {
        InventoryItem item = findOrThrow(id);
        if (!Objects.equals(item.getIsActive(), request.getIsActive())) {
            log.info("Inventory item id={} isActive {} -> {}", id, item.getIsActive(), request.getIsActive());
            item.setIsActive(request.getIsActive());
            item = itemRepository.save(item);
        }
        return materialMapper.toResponse(item);
    }

    /**
     * Lưu và flush ngay để bắt UNIQUE service_id: hai Admin gắn cùng dịch vụ một lúc thì cả hai đều qua bước kiểm
     * existsByServiceId, người sau bị DB chặn. Đổi lỗi đó thành ERR_INVENTORY_SERVICE_DUPLICATE thay vì 500.
     */
    private InventoryItem saveCheckingServiceUnique(InventoryItem item, Integer serviceId) {
        try {
            return itemRepository.saveAndFlush(item);
        } catch (DataIntegrityViolationException ex) {
            if (serviceId != null && isServiceUniqueViolation(ex)) {
                throw new AppException(ErrorCode.ERR_INVENTORY_SERVICE_DUPLICATE, serviceId);
            }
            throw ex;
        }
    }

    private static boolean isServiceUniqueViolation(DataIntegrityViolationException ex) {
        String message = ex.getMostSpecificCause().getMessage();
        return message != null && message.contains("service_id");
    }

    private InventoryItem findOrThrow(Integer id) {
        return itemRepository.findById(id)
                .orElseThrow(() -> new AppException(ErrorCode.ERR_MATERIAL_NOT_FOUND, id));
    }

    /**
     * CONSUMABLE: serviceId bắt buộc, dịch vụ phải tồn tại, đang hoạt động, thuộc loại PACKING và chưa gắn với hàng
     * khác (bỏ qua chính hàng đang sửa).
     * TOOL: serviceId phải null.
     */
    private Service resolveService(InventoryItemKind kind, Integer serviceId, Integer currentItemId) {
        if (kind == InventoryItemKind.TOOL) {
            if (serviceId != null) {
                throw new AppException(ErrorCode.ERR_INVENTORY_SERVICE_INVALID, "dụng cụ không được gắn dịch vụ");
            }
            return null;
        }
        if (serviceId == null) {
            throw new AppException(ErrorCode.ERR_INVENTORY_SERVICE_INVALID, "vật tư bán cho khách phải gắn dịch vụ");
        }
        List<Service> found = serviceLookupService.findAllByIds(List.of(serviceId));
        if (found.isEmpty()) {
            throw new AppException(ErrorCode.ERR_INVENTORY_SERVICE_INVALID, "không tìm thấy dịch vụ " + serviceId);
        }
        Service service = found.get(0);
        if (!Boolean.TRUE.equals(service.getIsActive())) {
            throw new AppException(ErrorCode.ERR_INVENTORY_SERVICE_INVALID, "dịch vụ " + serviceId + " đang ngừng hoạt động");
        }
        // Vật tư bán cho khách chỉ gắn dịch vụ loại PACKING (findAllByIds đã tải sẵn serviceType)
        if (service.getServiceType() == null || service.getServiceType().getCode() != ServiceTypeCode.PACKING) {
            throw new AppException(ErrorCode.ERR_INVENTORY_SERVICE_INVALID,
                    "dịch vụ " + serviceId + " không thuộc loại vật tư đóng gói (PACKING)");
        }
        boolean taken = currentItemId == null
                ? itemRepository.existsByServiceId(serviceId)
                : itemRepository.existsByServiceIdAndIdNot(serviceId, currentItemId);
        if (taken) {
            throw new AppException(ErrorCode.ERR_INVENTORY_SERVICE_DUPLICATE, serviceId);
        }
        return service;
    }
}
