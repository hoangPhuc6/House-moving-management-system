package com.example.house_moving_service.modules.scheduling.service;

import com.example.house_moving_service.modules.scheduling.dto.request.ReplaceVehiclePriceTiersRequest;
import com.example.house_moving_service.modules.scheduling.dto.response.VehiclePriceTierResponse;

import java.util.List;

/** Bậc giá theo km của loại xe. Luôn đọc và ghi cả bộ, không sửa từng bậc lẻ. */
public interface VehiclePriceTierService {

    /** Tất cả bậc của loại xe, sắp theo fromKm tăng dần. */
    List<VehiclePriceTierResponse> getAll(Integer vehicleTypeId);

    /**
     * Ghi đè toàn bộ bậc của loại xe. Kiểm tra cả bộ trước, hợp lệ mới xóa bậc cũ và lưu bậc mới
     * (trong 1 transaction). Ghi cả bộ để không có lúc các bậc bị hở và tính sai tiền xe.
     */
    List<VehiclePriceTierResponse> replaceAll(Integer vehicleTypeId, ReplaceVehiclePriceTiersRequest request);
}
