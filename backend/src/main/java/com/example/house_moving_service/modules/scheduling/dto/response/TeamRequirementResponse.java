package com.example.house_moving_service.modules.scheduling.dto.response;

import com.fasterxml.jackson.annotation.JsonInclude;
import lombok.Builder;

import java.util.List;

/**
 * Đội của chuyến so với báo giá đang hiệu lực (bản ACCEPTED mới nhất): số xe từng loại (dòng VEHICLE), tổng số người
 * (requiredWorkers = max(quotations.workers, số xe), vì workers gồm tài xế và mỗi xe luôn cần 1 tài xế), mỗi xe 1 tài xế và đúng 1 Leader. complete = true thì đơn được chuyển ASSIGNED.
 */
@Builder
@JsonInclude(JsonInclude.Include.NON_NULL)
public record TeamRequirementResponse(
        boolean complete,
        Integer quotationId,
        Integer requiredWorkers,
        int assignedWorkers,
        List<VehicleTypeSlot> vehicles,
        // Lý do chưa đủ, dạng chữ để hiện cho điều phối
        List<String> missing
) {

    @Builder
    public record VehicleTypeSlot(Integer vehicleTypeId, String vehicleTypeName, int required, int assigned) {
    }
}
