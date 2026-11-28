package com.example.house_moving_service.modules.scheduling.service;

import com.example.house_moving_service.modules.scheduling.dto.response.VehicleTypeCatalogResponse;

import java.util.List;

/** Bảng giá loại xe cho khách xem khi đặt đơn. */
public interface VehicleTypeCatalogService {

    /**
     * Loại xe đang hoạt động và đã có bậc giá, sắp theo tải trọng tăng dần, mỗi loại kèm bậc giá.
     * Loại xe chưa có bậc giá bị bỏ qua vì chưa tính được tiền.
     */
    List<VehicleTypeCatalogResponse> getActiveCatalog();
}
