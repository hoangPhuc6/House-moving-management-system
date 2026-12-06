package com.example.house_moving_service.modules.inventory.service;

import com.example.house_moving_service.modules.inventory.dto.request.ReturnMaterialSlipRequest;
import com.example.house_moving_service.modules.inventory.dto.response.MaterialSlipResponse;

/** Thao tác phiếu vật tư của Leader chuyến. Không phải Leader của chuyến → ERR_SLIP_NOT_LEADER. */
public interface FieldMaterialSlipService {

    MaterialSlipResponse getBySchedule(Integer scheduleId, Long userId);

    /** PREPARED → RECEIVED, không ghi sổ (tồn đã trừ lúc lập phiếu); chuyển field_stage → MATERIALS_PICKED. */
    MaterialSlipResponse receive(Integer slipId, Long userId);

    /** RECEIVED → RETURN_PENDING: lưu returned từng dòng (đủ mọi dòng, 0 ≤ returned ≤ issued), chưa ghi sổ. */
    MaterialSlipResponse declareReturn(Integer slipId, ReturnMaterialSlipRequest request, Long userId);
}
