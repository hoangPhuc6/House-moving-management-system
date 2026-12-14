package com.example.house_moving_service.modules.inventory.service;

import com.example.house_moving_service.common.dto.PageResponse;
import com.example.house_moving_service.modules.inventory.dto.request.CreateMaterialRequest;
import com.example.house_moving_service.modules.inventory.dto.request.MaterialFilterRequest;
import com.example.house_moving_service.modules.inventory.dto.request.UpdateMaterialRequest;
import com.example.house_moving_service.modules.inventory.dto.request.UpdateMaterialStatusRequest;
import com.example.house_moving_service.modules.inventory.dto.response.MaterialResponse;
import org.springframework.data.domain.Pageable;

/** Quản lý danh mục hàng kho (Admin). Không đổi tồn: tồn chỉ đổi qua nhập / xuất / hoàn / kiểm kê. */
public interface MaterialService {

    PageResponse<MaterialResponse> search(MaterialFilterRequest filter, Pageable pageable);

    MaterialResponse getById(Integer id);

    /**
     * Tạo hàng với tồn = 0. CONSUMABLE bắt buộc serviceId tồn tại và chưa gắn hàng khác, TOOL không có serviceId
     * (ERR_INVENTORY_SERVICE_INVALID / ERR_INVENTORY_SERVICE_DUPLICATE).
     */
    MaterialResponse create(CreateMaterialRequest request);

    /** Sửa name, unit, minStock, serviceId (cùng quy tắc serviceId như tạo); không đổi kind, stock. */
    MaterialResponse update(Integer id, UpdateMaterialRequest request);

    MaterialResponse updateStatus(Integer id, UpdateMaterialStatusRequest request);
}
